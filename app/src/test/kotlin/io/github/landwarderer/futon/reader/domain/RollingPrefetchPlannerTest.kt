package io.github.landwarderer.futon.reader.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RollingPrefetchPlannerTest {

	private data class FakePage(val id: Long)

	@Test
	fun planOrdersNextPrevAheadBehindWithRollingChunkSizes() {
		val pages = (0L until 20L).map(::FakePage)
		val plan = RollingPrefetchPlanner.plan(
			items = pages,
			selectedIndex = 5,
			aheadCount = 8,
			behindCount = 2,
			startChunkSize = 1,
			maxChunkSize = 4,
			includeSelected = false,
			idSelector = FakePage::id,
		)

		val flattened = plan.chunks.flatten().map(FakePage::id)
		// Expected priority: next(6), prev(4), ahead(7..13), behind(3)
		assertEquals(listOf(6L, 4L, 7L, 8L, 9L, 10L, 11L, 12L, 13L, 3L), flattened)
		// Rolling chunk sizes: 1, 2, 3, 4 (1+2+3+4 = 10)
		assertEquals(listOf(1, 2, 3, 4), plan.chunks.map { it.size })
		// Active window includes selected (5) plus behind (3,4) and ahead (6..13)
		assertEquals((3L..13L).toSet(), plan.windowIds)
	}

	@Test
	fun planClampsAtBoundaries() {
		val pages = (0L until 4L).map(::FakePage)
		val plan = RollingPrefetchPlanner.plan(
			items = pages,
			selectedIndex = 0,
			aheadCount = 10,
			behindCount = 2,
			startChunkSize = 1,
			maxChunkSize = 6,
			idSelector = FakePage::id,
		)

		assertEquals(listOf(1L, 2L, 3L), plan.chunks.flatten().map(FakePage::id))
		assertEquals(listOf(1, 2), plan.chunks.map { it.size })
		assertEquals(setOf(0L, 1L, 2L, 3L), plan.windowIds)
	}

	@Test
	fun planHandlesEmptyOrInvalidSelection() {
		val pages = listOf(FakePage(1L), FakePage(2L))
		assertTrue(
			RollingPrefetchPlanner.plan(emptyList<FakePage>(), 0, 5, idSelector = FakePage::id).chunks.isEmpty(),
		)
		assertTrue(
			RollingPrefetchPlanner.plan(pages, 10, 5, idSelector = FakePage::id).chunks.isEmpty(),
		)
	}
}
