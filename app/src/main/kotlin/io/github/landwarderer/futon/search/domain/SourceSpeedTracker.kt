package io.github.landwarderer.futon.search.domain

import io.github.landwarderer.futon.core.rust.KazeNativeCore
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Adaptive latency & health tracker for unified global search across built-in Kotatsu parsers
 * and Mihon extensions.
 *
 * Uses the Rust `libkaze_core.so` lock-free RwLock native speed table and single-call batch ranker
 * on device, with a deterministic JVM fallback for mock-clock unit tests.
 */
@Singleton
class SourceSpeedTracker(
	private val clockMillis: () -> Long,
	private val useNative: Boolean = false,
) {

	@Inject
	constructor() : this(System::currentTimeMillis, useNative = true)

	data class SourceStats(
		val emaLatencyMs: Double,
		val consecutiveFailures: Int,
		val lastFailureAtMs: Long,
		val successCount: Int,
	)

	private val stats = ConcurrentHashMap<String, SourceStats>()

	private val nativeEnabled: Boolean
		get() = useNative && KazeNativeCore.isLoaded

	fun recordSuccess(sourceName: String, durationMs: Long) {
		if (nativeEnabled && KazeNativeCore.recordSourceSuccess(sourceName, durationMs)) {
			return
		}
		val clampedMs = durationMs.coerceIn(1L, MAX_TRACKED_LATENCY_MS).toDouble()
		stats.compute(sourceName) { _, existing ->
			if (existing == null) {
				SourceStats(
					emaLatencyMs = clampedMs,
					consecutiveFailures = 0,
					lastFailureAtMs = 0L,
					successCount = 1,
				)
			} else {
				val nextEma = existing.emaLatencyMs * (1.0 - EMA_ALPHA) + clampedMs * EMA_ALPHA
				existing.copy(
					emaLatencyMs = nextEma,
					consecutiveFailures = 0,
					successCount = existing.successCount + 1,
				)
			}
		}
	}

	fun recordFailure(sourceName: String, durationMs: Long) {
		if (nativeEnabled && KazeNativeCore.recordSourceFailure(sourceName, durationMs)) {
			return
		}
		val now = clockMillis()
		val penalizedMs = maxOf(durationMs, FAILURE_LATENCY_FLOOR_MS)
			.coerceAtMost(MAX_TRACKED_LATENCY_MS)
			.toDouble()
		stats.compute(sourceName) { _, existing ->
			if (existing == null) {
				SourceStats(
					emaLatencyMs = penalizedMs,
					consecutiveFailures = 1,
					lastFailureAtMs = now,
					successCount = 0,
				)
			} else {
				val nextEma = existing.emaLatencyMs * (1.0 - EMA_ALPHA) + penalizedMs * EMA_ALPHA
				existing.copy(
					emaLatencyMs = nextEma,
					consecutiveFailures = (existing.consecutiveFailures + 1).coerceAtMost(MAX_FAILURE_STREAK),
					lastFailureAtMs = now,
				)
			}
		}
	}

	/**
	 * Lower score means higher priority (faster and healthier source).
	 * Unknown sources start at [DEFAULT_UNKNOWN_LATENCY_MS] so they get sampled fairly.
	 */
	fun priorityScore(sourceName: String): Double {
		if (nativeEnabled) {
			KazeNativeCore.getSourcePriorityScore(sourceName)?.let { return it }
		}
		val s = stats[sourceName] ?: return DEFAULT_UNKNOWN_LATENCY_MS
		val now = clockMillis()
		val activeFailurePenalty = if (s.consecutiveFailures > 0 && now - s.lastFailureAtMs < FAILURE_COOLDOWN_MS) {
			s.consecutiveFailures * FAILURE_PENALTY_MS
		} else {
			0.0
		}
		return s.emaLatencyMs + activeFailurePenalty
	}

	fun isCircuitDeprioritized(sourceName: String): Boolean {
		if (nativeEnabled) {
			KazeNativeCore.isSourceDeprioritized(sourceName)?.let { return it }
		}
		val s = stats[sourceName] ?: return false
		val now = clockMillis()
		return s.consecutiveFailures >= CIRCUIT_BREAKER_THRESHOLD &&
			(now - s.lastFailureAtMs) < FAILURE_COOLDOWN_MS
	}

	/**
	 * Ranks a list of items in a single Rust JNI call when native core is active,
	 * avoiding repeated lock acquisitions across hundreds of sources.
	 */
	fun <T> rankBySpeed(
		items: List<T>,
		nameOf: (T) -> String,
		basePriorityOf: (T) -> Int,
	): List<T> {
		if (items.size <= 1) return items
		if (nativeEnabled) {
			val names = Array(items.size) { nameOf(items[it]) }
			val prios = IntArray(items.size) { basePriorityOf(items[it]) }
			val order = KazeNativeCore.rankSources(names, prios)
			if (order != null && order.size == items.size) {
				return List(items.size) { items[order[it]] }
			}
		}
		return items.sortedWith(
			compareBy<T>(
				{ isCircuitDeprioritized(nameOf(it)) },
				{ -basePriorityOf(it) },
				{ priorityScore(nameOf(it)) },
			),
		)
	}

	fun snapshot(sourceName: String): SourceStats? = stats[sourceName]

	fun clear() {
		if (nativeEnabled) {
			KazeNativeCore.clearSpeedStats()
		}
		stats.clear()
	}

	companion object {
		private const val EMA_ALPHA = 0.35
		private const val DEFAULT_UNKNOWN_LATENCY_MS = 1_500.0
		private const val FAILURE_LATENCY_FLOOR_MS = 6_000L
		private const val MAX_TRACKED_LATENCY_MS = 20_000L
		private const val FAILURE_PENALTY_MS = 10_000.0
		private const val MAX_FAILURE_STREAK = 5
		private const val CIRCUIT_BREAKER_THRESHOLD = 3
		val FAILURE_COOLDOWN_MS: Long = TimeUnit.MINUTES.toMillis(3)
	}
}
