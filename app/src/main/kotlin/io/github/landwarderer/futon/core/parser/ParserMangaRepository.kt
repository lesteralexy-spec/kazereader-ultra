package io.github.landwarderer.futon.core.parser

import kotlinx.coroutines.Dispatchers
import okhttp3.Interceptor
import okhttp3.Response
import io.github.landwarderer.futon.core.cache.MemoryContentCache
import io.github.landwarderer.futon.core.exceptions.CloudFlareProtectedException
import io.github.landwarderer.futon.core.exceptions.InteractiveActionRequiredException
import io.github.landwarderer.futon.core.exceptions.ProxyConfigException
import io.github.landwarderer.futon.core.prefs.SourceSettings
import org.koitharu.kotatsu.parsers.MangaParser
import org.koitharu.kotatsu.parsers.MangaParserAuthProvider
import org.koitharu.kotatsu.parsers.config.ConfigKey
import org.koitharu.kotatsu.parsers.exception.AuthRequiredException
import org.koitharu.kotatsu.parsers.model.Favicons
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaChapter
import org.koitharu.kotatsu.parsers.model.MangaListFilter
import org.koitharu.kotatsu.parsers.model.MangaListFilterCapabilities
import org.koitharu.kotatsu.parsers.model.MangaListFilterOptions
import org.koitharu.kotatsu.parsers.model.MangaPage
import org.koitharu.kotatsu.parsers.model.ParserMangaSource
import org.koitharu.kotatsu.parsers.model.SortOrder
import org.koitharu.kotatsu.parsers.util.runCatchingCancellable
import org.koitharu.kotatsu.parsers.util.suspendlazy.suspendLazy

class ParserMangaRepository(
	private val parser: MangaParser,
	private val mirrorSwitcher: MirrorSwitcher,
	cache: MemoryContentCache,
) : CachingMangaRepository(cache), Interceptor {

	private val filterOptionsLazy = suspendLazy(Dispatchers.IO) {
		withMirrors {
			parser.getFilterOptions()
		}
	}

	override val source: ParserMangaSource
		get() = parser.source

	override val sortOrders: Set<SortOrder>
		get() = parser.availableSortOrders

	override val filterCapabilities: MangaListFilterCapabilities
		get() = parser.filterCapabilities

	override var defaultSortOrder: SortOrder
		get() = getConfig().defaultSortOrder ?: sortOrders.first()
		set(value) {
			getConfig().defaultSortOrder = value
		}

	var domain: String
		get() = parser.domain
		set(value) {
			getConfig()[parser.configKeyDomain] = value
		}

	val domains: Array<out String>
		get() = parser.configKeyDomain.presetValues

	val hasCustomInterceptor: Boolean by lazy(LazyThreadSafetyMode.PUBLICATION) {
		runCatching {
			val declaring = parser.javaClass.getMethod("intercept", Interceptor.Chain::class.java).declaringClass.name
			!declaring.startsWith("org.koitharu.kotatsu.parsers.core.") &&
				declaring != "org.koitharu.kotatsu.parsers.MangaParser"
		}.getOrDefault(true)
	}

	override fun intercept(chain: Interceptor.Chain): Response = parser.intercept(chain)

	override suspend fun getList(offset: Int, order: SortOrder?, filter: MangaListFilter?): List<Manga> {
		val effectiveFilter = adjustHitomiFilter(filter ?: MangaListFilter.EMPTY)
		return withMirrors {
			parser.getList(offset, order ?: defaultSortOrder, effectiveFilter)
		}
	}

	private fun adjustHitomiFilter(filter: MangaListFilter): MangaListFilter {
		if (source.name != "HITOMILA") return filter
		val query = filter.query?.trim()
		val locale = filter.locale
		if (!query.isNullOrEmpty() && locale != null && !query.contains("language:", ignoreCase = true)) {
			val siteLang = HITOMI_LANG_MAP[locale.language.lowercase()]
			if (siteLang != null) {
				return filter.copy(query = "$query language:$siteLang")
			}
		}
		return filter
	}

	override suspend fun getPagesImpl(
		chapter: MangaChapter
	): List<MangaPage> = withMirrors {
		parser.getPages(chapter)
	}

	override suspend fun getPageUrl(page: MangaPage): String = withMirrors {
		parser.getPageUrl(page).also { result ->
			check(result.isNotEmpty()) { "Page url is empty" }
		}
	}

	override suspend fun getFilterOptions(): MangaListFilterOptions = filterOptionsLazy.get()

	suspend fun getFavicons(): Favicons = withMirrors {
		parser.getFavicons()
	}

	override suspend fun getRelatedMangaImpl(seed: Manga): List<Manga> = parser.getRelatedManga(seed)

	override suspend fun getDetailsImpl(manga: Manga): Manga = withMirrors {
		parser.getDetails(manga)
	}

	fun getAuthProvider(): MangaParserAuthProvider? = parser.authorizationProvider

	fun getRequestHeaders() = parser.getRequestHeaders()

	fun getConfigKeys(): List<ConfigKey<*>> = ArrayList<ConfigKey<*>>().also {
		parser.onCreateConfig(it)
	}

	fun getAvailableMirrors(): List<String> {
		return parser.configKeyDomain.presetValues.toList()
	}

	fun isSlowdownEnabled(): Boolean {
		return getConfig().isSlowdownEnabled
	}

	fun getConfig() = parser.config as SourceSettings

	private suspend fun <T : Any> withMirrors(block: suspend () -> T): T {
		if (!mirrorSwitcher.isEnabled) {
			return block()
		}
		val initialResult = runCatchingCancellable { block() }
		if (initialResult.isValidResult()) {
			return initialResult.getOrThrow()
		}
		val newResult = mirrorSwitcher.trySwitchMirror(this, block)
		return newResult ?: initialResult.getOrThrow()
	}

	private fun Result<Any>.isValidResult() = fold(
		onSuccess = {
			when (it) {
				is Collection<*> -> it.isNotEmpty()
				else -> true
			}
		},
		onFailure = {
			when (it.cause) {
				is CloudFlareProtectedException,
				is AuthRequiredException,
				is InteractiveActionRequiredException,
				is ProxyConfigException -> true

				else -> false
			}
		},
	)

	private companion object {
		val HITOMI_LANG_MAP = mapOf(
			"id" to "indonesian",
			"jv" to "javanese",
			"ca" to "catalan",
			"ceb" to "cebuano",
			"cs" to "czech",
			"da" to "danish",
			"de" to "german",
			"et" to "estonian",
			"en" to "english",
			"es" to "spanish",
			"eo" to "esperanto",
			"fr" to "french",
			"it" to "italian",
			"hi" to "hindi",
			"hu" to "hungarian",
			"pl" to "polish",
			"pt" to "portuguese",
			"vi" to "vietnamese",
			"tr" to "turkish",
			"ru" to "russian",
			"uk" to "ukrainian",
			"ar" to "arabic",
			"ko" to "korean",
			"zh" to "chinese",
			"ja" to "japanese",
		)
	}
}
