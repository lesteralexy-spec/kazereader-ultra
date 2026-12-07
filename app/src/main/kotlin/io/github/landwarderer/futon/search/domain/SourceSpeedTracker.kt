package io.github.landwarderer.futon.search.domain

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Adaptive latency & health tracker for unified global search across built-in Kotatsu parsers
 * and Mihon extensions.
 *
 * Tracks an exponential moving average (EMA) response time and consecutive failure count per
 * source so fast, healthy sources execute first and slow/dead sources are deprioritized via a
 * soft circuit-breaker cooldown instead of stalling results.
 */
@Singleton
class SourceSpeedTracker(
	private val clockMillis: () -> Long,
) {

	@Inject
	constructor() : this(System::currentTimeMillis)

	data class SourceStats(
		val emaLatencyMs: Double,
		val consecutiveFailures: Int,
		val lastFailureAtMs: Long,
		val successCount: Int,
	)

	private val stats = ConcurrentHashMap<String, SourceStats>()

	fun recordSuccess(sourceName: String, durationMs: Long) {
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
		val s = stats[sourceName] ?: return false
		val now = clockMillis()
		return s.consecutiveFailures >= CIRCUIT_BREAKER_THRESHOLD &&
			(now - s.lastFailureAtMs) < FAILURE_COOLDOWN_MS
	}

	fun snapshot(sourceName: String): SourceStats? = stats[sourceName]

	fun clear() {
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
