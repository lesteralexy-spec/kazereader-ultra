// Adapted from https://github.com/mihonapp/mihon (HttpPageLoader rolling-chunk priority scheduler)
// Copyright Mihon Open Source Project, Apache-2.0
package io.github.landwarderer.futon.reader.domain

/**
 * Priority-ordered rolling-chunk prefetch planner inspired by Mihon's HttpPageLoader.
 *
 * Orders upcoming pages by reading urgency (next page first, then previous, then forward
 * lookahead, then backward buffer) and splits them into progressively larger concurrent batches
 * (1 -> 2 -> 3 -> ... -> maxChunkSize) so immediate page turns never contend with distant
 * speculative prefetches while still saturating HTTP/2 multiplexing.
 */
object RollingPrefetchPlanner {

	data class Plan<T>(
		val chunks: List<List<T>>,
		val windowIds: Set<Long>,
	)

	fun <T> plan(
		items: List<T>,
		selectedIndex: Int,
		aheadCount: Int,
		behindCount: Int = 2,
		startChunkSize: Int = 1,
		maxChunkSize: Int = 6,
		includeSelected: Boolean = false,
		idSelector: (T) -> Long,
	): Plan<T> {
		require(startChunkSize >= 1) { "startChunkSize must be >= 1, was $startChunkSize" }
		require(maxChunkSize >= startChunkSize) { "maxChunkSize ($maxChunkSize) must be >= startChunkSize ($startChunkSize)" }
		if (items.isEmpty() || selectedIndex !in items.indices) {
			return Plan(emptyList(), emptySet())
		}

		val minIndex = (selectedIndex - behindCount.coerceAtLeast(0)).coerceAtLeast(0)
		val maxIndex = (selectedIndex + aheadCount.coerceAtLeast(0)).coerceAtMost(items.lastIndex)

		val ordered = ArrayList<T>(maxIndex - minIndex + 1)
		val windowIds = HashSet<Long>(maxIndex - minIndex + 1)

		windowIds.add(idSelector(items[selectedIndex]))
		if (includeSelected) {
			ordered.add(items[selectedIndex])
		}

		if (selectedIndex + 1 <= maxIndex) {
			val next = items[selectedIndex + 1]
			ordered.add(next)
			windowIds.add(idSelector(next))
		}
		if (selectedIndex - 1 >= minIndex) {
			val prev = items[selectedIndex - 1]
			ordered.add(prev)
			windowIds.add(idSelector(prev))
		}
		for (i in (selectedIndex + 2)..maxIndex) {
			val item = items[i]
			ordered.add(item)
			windowIds.add(idSelector(item))
		}
		for (i in (selectedIndex - 2) downTo minIndex) {
			val item = items[i]
			ordered.add(item)
			windowIds.add(idSelector(item))
		}

		return Plan(
			chunks = rollingChunked(ordered, startChunkSize, maxChunkSize),
			windowIds = windowIds,
		)
	}

	fun <T> rollingChunked(
		items: List<T>,
		startSize: Int,
		endSize: Int,
	): List<List<T>> {
		require(startSize >= 1) { "startSize must be at least 1, was $startSize" }
		require(endSize >= startSize) { "endSize ($endSize) must be >= startSize ($startSize)" }
		val size = items.size
		if (size == 0) return emptyList()
		val result = ArrayList<List<T>>()
		var chunkSize = startSize
		var index = 0
		while (index < size) {
			val localSize = chunkSize.coerceAtMost(size - index)
			result.add(items.subList(index, index + localSize))
			index += localSize
			if (chunkSize < endSize) {
				chunkSize += 1
			}
		}
		return result
	}
}
