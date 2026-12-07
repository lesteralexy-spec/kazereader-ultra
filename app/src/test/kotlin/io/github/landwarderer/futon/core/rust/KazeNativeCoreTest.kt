package io.github.landwarderer.futon.core.rust

import io.github.landwarderer.futon.core.util.AlphanumComparator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KazeNativeCoreTest {

	@Test
	fun engineVersionNeverThrowsWhenLoadedOrFallback() {
		val version = KazeNativeCore.getEngineVersion()
		assertTrue(version.isNotBlank())
		if (KazeNativeCore.isLoaded) {
			assertTrue(version.startsWith("kaze-core/"))
		} else {
			assertEquals("jvm-fallback", version)
		}
	}

	@Test
	fun zeroAllocAlphanumComparatorMatchesNaturalPageOrder() {
		val pages = listOf("ch_10.jpg", "ch_2.jpg", "ch_1.jpg", "ch_100.jpg", "ch_11.jpg")
		val sorted = pages.sortedWith(AlphanumComparator())
		assertEquals(
			listOf("ch_1.jpg", "ch_2.jpg", "ch_10.jpg", "ch_11.jpg", "ch_100.jpg"),
			sorted,
		)
	}

	@Test
	fun nativeBridgeFunctionsExecuteCleanlyWhenHostLibraryPresent() {
		if (!KazeNativeCore.isLoaded) return
		val hash = KazeNativeCore.blake3Hex("kazereader-ultra".toByteArray())
		assertEquals(64, hash?.length)

		val sim = KazeNativeCore.computeBestTitleSimilarity(
			arrayOf("Solo Leveling", "Na Honjaman Level Up"),
			arrayOf("Solo Leveling"),
		)
		assertEquals(1.0f, sim)

		val order = KazeNativeCore.naturalSortOrder(arrayOf("p10.jpg", "p2.jpg", "p1.jpg"))!!
		assertEquals(listOf(2, 1, 0), order.toList())
	}
}
