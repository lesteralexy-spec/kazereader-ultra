package io.github.landwarderer.futon.core.rust

import io.github.landwarderer.futon.core.model.getActiveParsersBundle
import io.github.landwarderer.futon.core.prefs.ColorScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.koitharu.kotatsu.parsers.model.ContentType

class HitomiAndThemeDefaultsTest {

	@Test
	fun hitomiLaSourceExistsAndIsHealthyInParsersBundle() {
		val bundle = getActiveParsersBundle()
		val hitomi = bundle.findSource("HITOMILA")
		assertNotNull("HITOMILA source must be registered in active ParsersBundle", hitomi)
		requireNotNull(hitomi)
		assertEquals("Hitomi.La", hitomi.title)
		assertEquals(ContentType.HENTAI, hitomi.contentType)
		assertFalse("HITOMILA must not be marked broken", hitomi.isBroken)
		assertEquals("7106b015db", bundle.revision)
	}

	@Test
	fun defaultColorSchemeIsMidnightCrimsonAndHomeIsFirstTab() {
		assertEquals(ColorScheme.DEFAULT, ColorScheme.default)
		assertEquals(
			io.github.landwarderer.futon.core.prefs.NavItem.HOME,
			io.github.landwarderer.futon.core.prefs.NavItem.entries.first(),
		)
	}

	@Test
	fun rustNativeCoreLoadsAndReportsEngineVersion() {
		assertTrue("Host Rust JNI library must load in unit tests", KazeNativeCore.isLoaded)
		assertTrue(
			"Engine version should identify kaze-core rust jni",
			KazeNativeCore.getEngineVersion().contains("rust-jni", ignoreCase = true),
		)
	}
}
