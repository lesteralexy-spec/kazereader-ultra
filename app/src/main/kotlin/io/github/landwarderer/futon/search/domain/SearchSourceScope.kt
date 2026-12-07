package io.github.landwarderer.futon.search.domain

import io.github.landwarderer.futon.core.model.unwrap
import io.github.landwarderer.futon.mihon.model.MihonMangaSource
import org.koitharu.kotatsu.parsers.model.MangaSource

/**
 * Filter scope for unified multi-source global search across Kotatsu-Redo built-in parsers
 * and installed Mihon / Keiyoushi extensions.
 */
enum class SearchSourceScope {
	ALL,
	BUILTIN_ONLY,
	MIHON_ONLY,
	;

	fun matches(source: MangaSource): Boolean {
		val unwrapped = source.unwrap()
		val isMihon = unwrapped is MihonMangaSource || unwrapped.name.startsWith("MIHON_")
		return when (this) {
			ALL -> true
			BUILTIN_ONLY -> !isMihon
			MIHON_ONLY -> isMihon
		}
	}
}
