package io.github.landwarderer.futon.core.rust

import android.graphics.Bitmap
import android.graphics.Rect
import java.io.File

/**
 * Direct JNI bridge into `libkaze_core.so` (Rust native performance engine).
 *
 * Provides zero-GC native implementations for:
 * - Zero-copy image border detection (`AndroidBitmap_lockPixels` + SIMD file decoding)
 * - Single-syscall magic-byte MIME & zero-decode dimensions probing
 * - LRU-cached CBZ/ZIP archive indexing, natural page sorting & extraction
 * - SIMD BLAKE3 hashing
 * - Mihon-inspired rolling-chunk prefetch planning & EMA source speed ranking
 * - Native Tokio + Reqwest (Rustls HTTP/2 + Brotli) zero-GC direct-to-disk image streaming
 * - Zero-allocation natural sorting & pruned Levenshtein title matching
 *
 * Safely degrades (`isLoaded == false`) on JVM unit-test hosts where the native `.so` is absent.
 */
object KazeNativeCore {

	data class NativeImageProbe(
		val mimeType: String,
		val width: Int,
		val height: Int,
	)

	val isLoaded: Boolean = runCatching {
		System.loadLibrary("kaze_core")
		true
	}.getOrDefault(false)

	fun getEngineVersion(): String = if (isLoaded) {
		runCatching { engineVersion() }.getOrNull() ?: "kaze-core/unavailable"
	} else {
		"jvm-fallback"
	}

	fun detectTrimBounds(
		file: File,
		tolerance: Int = 16,
		allowDarkBorder: Boolean = false,
	): Rect? {
		if (!isLoaded || !file.isFile) return null
		val raw = detectTrimBoundsFile(file.absolutePath, tolerance, allowDarkBorder) ?: return null
		if (raw.size != 4) return null
		return Rect(raw[0], raw[1], raw[2], raw[3])
	}

	fun detectTrimBounds(
		bitmap: Bitmap,
		tolerance: Int = 16,
		allowDarkBorder: Boolean = false,
	): Rect? {
		if (!isLoaded || bitmap.isRecycled) return null
		val raw = detectTrimBoundsBitmap(bitmap, tolerance, allowDarkBorder) ?: return null
		if (raw.size != 4) return null
		return Rect(raw[0], raw[1], raw[2], raw[3])
	}

	fun probeImage(file: File): NativeImageProbe? {
		if (!isLoaded || !file.isFile) return null
		val encoded = probeImageFile(file.absolutePath) ?: return null
		val parts = encoded.split('|')
		if (parts.size != 3) return null
		return NativeImageProbe(
			mimeType = parts[0],
			width = parts[1].toIntOrNull() ?: 0,
			height = parts[2].toIntOrNull() ?: 0,
		)
	}

	/** Returns uncompressed byte size (`>= 0`), `-1L` if entry not found, or `null` if native core unavailable. */
	fun zipEntrySizeOrNull(zipFile: File, entryName: String): Long? {
		if (!isLoaded) return null
		return zipEntrySize(zipFile.absolutePath, entryName)
	}

	fun zipListImages(zipFile: File): List<String>? {
		if (!isLoaded || !zipFile.isFile) return null
		return zipListImagesSorted(zipFile.absolutePath)?.asList()
	}

	fun zipExtract(zipFile: File, entryName: String): ByteArray? {
		if (!isLoaded || !zipFile.isFile) return null
		return zipExtractEntry(zipFile.absolutePath, entryName)
	}

	fun naturalSortOrder(items: Array<String>): IntArray? {
		if (!isLoaded) return null
		return naturalSortIndices(items)
	}

	fun computeBestTitleSimilarity(candidates: Array<String>, references: Array<String>): Float? {
		if (!isLoaded) return null
		return bestTitleSimilarity(candidates, references)
	}

	fun blake3Hex(data: ByteArray): String? {
		if (!isLoaded) return null
		return blake3Bytes(data)
	}

	fun blake3Hex(file: File): String? {
		if (!isLoaded || !file.isFile) return null
		return blake3File(file.absolutePath)
	}

	fun planRollingPrefetchNative(
		itemIds: LongArray,
		selectedIndex: Int,
		aheadCount: Int,
		behindCount: Int,
		startChunkSize: Int,
		maxChunkSize: Int,
		includeSelected: Boolean,
	): LongArray? {
		if (!isLoaded) return null
		return planRollingPrefetch(
			itemIds,
			selectedIndex,
			aheadCount,
			behindCount,
			startChunkSize,
			maxChunkSize,
			includeSelected,
		)
	}

	fun recordSourceSuccess(sourceName: String, durationMs: Long): Boolean {
		if (!isLoaded) return false
		speedRecordSuccess(sourceName, durationMs)
		return true
	}

	fun recordSourceFailure(sourceName: String, durationMs: Long): Boolean {
		if (!isLoaded) return false
		speedRecordFailure(sourceName, durationMs)
		return true
	}

	fun getSourcePriorityScore(sourceName: String): Double? {
		if (!isLoaded) return null
		return speedPriorityScore(sourceName)
	}

	fun isSourceDeprioritized(sourceName: String): Boolean? {
		if (!isLoaded) return null
		return speedIsDeprioritized(sourceName)
	}

	fun rankSources(sourceNames: Array<String>, basePriorities: IntArray): IntArray? {
		if (!isLoaded) return null
		return speedRankIndices(sourceNames, basePriorities)
	}

	fun clearSpeedStats() {
		if (isLoaded) {
			speedClear()
		}
	}

	fun fetchUrlToFile(
		url: String,
		headers: Map<String, String>,
		destFile: File,
		timeoutMs: Long = 20_000L,
	): String? {
		if (!isLoaded) return null
		val names = Array(headers.size) { "" }
		val values = Array(headers.size) { "" }
		var i = 0
		for ((k, v) in headers) {
			names[i] = k
			values[i] = v
			i++
		}
		return httpFetchToFile(url, names, values, destFile.absolutePath, timeoutMs)
	}

	@JvmStatic
	private external fun engineVersion(): String?

	@JvmStatic
	private external fun detectTrimBoundsFile(path: String, tolerance: Int, allowDarkBorder: Boolean): IntArray?

	@JvmStatic
	private external fun detectTrimBoundsBitmap(bitmap: Bitmap, tolerance: Int, allowDarkBorder: Boolean): IntArray?

	@JvmStatic
	private external fun probeImageFile(path: String): String?

	@JvmStatic
	private external fun zipEntrySize(zipPath: String, entryName: String): Long

	@JvmStatic
	private external fun zipListImagesSorted(zipPath: String): Array<String>?

	@JvmStatic
	private external fun zipExtractEntry(zipPath: String, entryName: String): ByteArray?

	@JvmStatic
	private external fun naturalSortIndices(items: Array<String>): IntArray?

	@JvmStatic
	private external fun bestTitleSimilarity(candidates: Array<String>, references: Array<String>): Float

	@JvmStatic
	private external fun blake3Bytes(data: ByteArray): String?

	@JvmStatic
	private external fun blake3File(path: String): String?

	@JvmStatic
	private external fun planRollingPrefetch(
		itemIds: LongArray,
		selectedIndex: Int,
		aheadCount: Int,
		behindCount: Int,
		startChunkSize: Int,
		maxChunkSize: Int,
		includeSelected: Boolean,
	): LongArray?

	@JvmStatic
	private external fun speedRecordSuccess(sourceName: String, durationMs: Long)

	@JvmStatic
	private external fun speedRecordFailure(sourceName: String, durationMs: Long)

	@JvmStatic
	private external fun speedPriorityScore(sourceName: String): Double

	@JvmStatic
	private external fun speedIsDeprioritized(sourceName: String): Boolean

	@JvmStatic
	private external fun speedRankIndices(sourceNames: Array<String>, basePriorities: IntArray): IntArray?

	@JvmStatic
	private external fun speedClear()

	@JvmStatic
	private external fun httpFetchToFile(
		url: String,
		headerNames: Array<String>,
		headerValues: Array<String>,
		destPath: String,
		timeoutMs: Long,
	): String?
}
