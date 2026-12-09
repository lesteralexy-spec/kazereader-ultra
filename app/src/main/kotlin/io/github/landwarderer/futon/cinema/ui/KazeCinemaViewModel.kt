package io.github.landwarderer.futon.cinema.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.landwarderer.futon.core.model.FavouriteCategory
import io.github.landwarderer.futon.core.model.LocalMangaSource
import io.github.landwarderer.futon.core.model.MangaSourceInfo
import io.github.landwarderer.futon.core.model.isNovelSource
import io.github.landwarderer.futon.core.parser.MangaRepository
import io.github.landwarderer.futon.core.prefs.AppSettings
import io.github.landwarderer.futon.core.prefs.observeAsStateFlow
import io.github.landwarderer.futon.core.rust.KazeNativeCore
import io.github.landwarderer.futon.core.ui.BaseViewModel
import io.github.landwarderer.futon.core.util.ext.MutableEventFlow
import io.github.landwarderer.futon.core.util.ext.call
import io.github.landwarderer.futon.explore.data.MangaSourcesRepository
import io.github.landwarderer.futon.explore.domain.ExploreRepository
import io.github.landwarderer.futon.favourites.domain.FavouritesRepository
import io.github.landwarderer.futon.history.data.HistoryRepository
import io.github.landwarderer.futon.history.domain.model.MangaWithHistory
import io.github.landwarderer.futon.list.domain.ListSortOrder
import io.github.landwarderer.futon.tracker.domain.TrackingRepository
import io.github.landwarderer.futon.tracker.domain.model.TrackingLogItem
import io.github.landwarderer.futon.tracker.work.TrackWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaListFilter
import org.koitharu.kotatsu.parsers.model.MangaSource
import org.koitharu.kotatsu.parsers.util.runCatchingCancellable
import java.util.Locale
import javax.inject.Inject

enum class HitomiLanguageFilter(val code: String, val locale: Locale?) {
	EN("EN", Locale.ENGLISH),
	ALL("ALL", null),
	JP("JP", Locale.JAPANESE),
	ZH("ZH", Locale.CHINESE),
	KO("KO", Locale.KOREAN);

	fun next(): HitomiLanguageFilter = entries[(ordinal + 1) % entries.size]
}

@Immutable
data class KazeCinemaHomeState(
	val heroItem: MangaWithHistory? = null,
	val recentHistory: List<MangaWithHistory> = emptyList(),
	val favorites: List<Manga> = emptyList(),
	val quickSources: List<MangaSourceInfo> = emptyList(),
	val hitomiSource: MangaSource? = null,
	val isNovelMode: Boolean = false,
	val isRandomLoading: Boolean = false,
	val isRustActive: Boolean = KazeNativeCore.isLoaded,
	val rustEngineVersion: String = KazeNativeCore.getEngineVersion(),
)

@Immutable
data class KazeCinemaBrowseState(
	val activeSource: MangaSource? = null,
	val hitomiLanguage: HitomiLanguageFilter = HitomiLanguageFilter.EN,
	val items: List<Manga> = emptyList(),
	val isLoading: Boolean = false,
	val isLoadingMore: Boolean = false,
	val canLoadMore: Boolean = true,
	val errorMessage: String? = null,
)

@Immutable
data class KazeCinemaLibraryState(
	val categories: List<FavouriteCategory> = emptyList(),
	val selectedCategoryId: Long = LIBRARY_ALL_ID,
	val items: List<Manga> = emptyList(),
	val progressByMangaId: Map<Long, Float> = emptyMap(),
	val isBatchMode: Boolean = false,
	val selectedIds: Set<Long> = emptySet(),
) {
	companion object {
		const val LIBRARY_ALL_ID = 0L
		const val LIBRARY_HISTORY_ID = -1L
	}
}

@Immutable
data class KazeCinemaFeedState(
	val items: List<TrackingLogItem> = emptyList(),
	val unreadCount: Int = 0,
	val isRefreshing: Boolean = false,
)

@Immutable
data class KazeQuickPeekState(
	val manga: Manga? = null,
	val isFavorite: Boolean = false,
)

@Immutable
data class KazeSearchState(
	val isOpen: Boolean = false,
	val query: String = "",
	val matchingLibrary: List<Manga> = emptyList(),
	val matchingSources: List<MangaSource> = emptyList(),
)

@HiltViewModel
class KazeCinemaViewModel @Inject constructor(
	private val settings: AppSettings,
	private val historyRepository: HistoryRepository,
	private val favouritesRepository: FavouritesRepository,
	private val sourcesRepository: MangaSourcesRepository,
	private val exploreRepository: ExploreRepository,
	private val trackingRepository: TrackingRepository,
	private val trackScheduler: TrackWorker.Scheduler,
	private val mangaRepositoryFactory: MangaRepository.Factory,
) : BaseViewModel() {

	val onOpenManga = MutableEventFlow<Manga>()
	val onToast = MutableEventFlow<String>()

	val isPaperLight: StateFlow<Boolean> = settings.observeAsStateFlow(
		scope = viewModelScope + Dispatchers.IO,
		key = AppSettings.KEY_CINEMA_PAPER_MODE,
		valueProducer = { isCinemaPaperMode },
	)

	val gridColumns: StateFlow<Int> = settings.observeAsStateFlow(
		scope = viewModelScope + Dispatchers.IO,
		key = AppSettings.KEY_CINEMA_GRID_COLUMNS,
		valueProducer = { cinemaGridColumns },
	)

	private val appMode = settings.observeAsStateFlow(
		scope = viewModelScope + Dispatchers.IO,
		key = AppSettings.KEY_APP_MODE,
		valueProducer = { appMode },
	)

	private val isRandomLoading = MutableStateFlow(false)
	private val selectedCategoryId = MutableStateFlow(KazeCinemaLibraryState.LIBRARY_ALL_ID)
	private val isBatchMode = MutableStateFlow(false)
	private val selectedMangaIds = MutableStateFlow<Set<Long>>(emptySet())

	private val _browseState = MutableStateFlow(KazeCinemaBrowseState())
	val browseState: StateFlow<KazeCinemaBrowseState> = _browseState.asStateFlow()

	private val _quickPeekState = MutableStateFlow(KazeQuickPeekState())
	val quickPeekState: StateFlow<KazeQuickPeekState> = _quickPeekState.asStateFlow()

	private val _searchOpen = MutableStateFlow(false)
	private val _searchQuery = MutableStateFlow("")

	private var browseJob: Job? = null

	private val recentHistoryFlow = historyRepository.observeAllWithHistory(
		ListSortOrder.LAST_READ,
		emptySet(),
		60,
	)

	private val allFavoritesFlow = favouritesRepository.observeAll(
		ListSortOrder.NEWEST,
		emptySet(),
		200,
	)

	private val enabledSourcesFlow = sourcesRepository.observeEnabledSources()

	val homeState: StateFlow<KazeCinemaHomeState> = combine(
		recentHistoryFlow,
		allFavoritesFlow,
		enabledSourcesFlow,
		appMode,
		isRandomLoading,
	) { history, favs, sources, mode, randomBusy ->
		val isNovel = mode.isNovel
		val modeHistory = history.filter { it.manga.source.isNovelSource == isNovel }
		val modeFavs = favs.filter { it.source.isNovelSource == isNovel }
		val modeSources = sources
			.filter { it.mangaSource.isNovelSource == isNovel }
			.sortedWith(
				compareByDescending<MangaSourceInfo> { it.mangaSource.name == "HITOMILA" }
					.thenByDescending { it.isPinned },
			)
		val hitomi = sourcesRepository.allMangaSources.find { it.name == "HITOMILA" && !it.isBroken }
		KazeCinemaHomeState(
			heroItem = modeHistory.firstOrNull(),
			recentHistory = modeHistory.drop(1).ifEmpty { modeHistory }.take(15),
			favorites = modeFavs.take(15),
			quickSources = modeSources.take(16),
			hitomiSource = hitomi,
			isNovelMode = isNovel,
			isRandomLoading = randomBusy,
			isRustActive = KazeNativeCore.isLoaded,
			rustEngineVersion = KazeNativeCore.getEngineVersion(),
		)
	}.stateIn(
		scope = viewModelScope + Dispatchers.IO,
		started = SharingStarted.WhileSubscribed(5_000),
		initialValue = KazeCinemaHomeState(),
	)

	private val libraryItemsFlow = selectedCategoryId.flatMapLatest { catId ->
		when (catId) {
			KazeCinemaLibraryState.LIBRARY_ALL_ID -> allFavoritesFlow
			KazeCinemaLibraryState.LIBRARY_HISTORY_ID -> recentHistoryFlow.map { list -> list.map { it.manga } }
			else -> favouritesRepository.observeAll(catId, ListSortOrder.NEWEST, emptySet(), 200)
		}
	}

	val libraryState: StateFlow<KazeCinemaLibraryState> = combine(
		favouritesRepository.observeCategoriesForLibrary(),
		selectedCategoryId,
		libraryItemsFlow,
		recentHistoryFlow,
		combine(isBatchMode, selectedMangaIds, ::Pair),
	) { categories, catId, items, history, batchPair ->
		val progressMap = history.associate { it.manga.id to it.history.percent }
		KazeCinemaLibraryState(
			categories = categories,
			selectedCategoryId = catId,
			items = items,
			progressByMangaId = progressMap,
			isBatchMode = batchPair.first,
			selectedIds = batchPair.second,
		)
	}.stateIn(
		scope = viewModelScope + Dispatchers.IO,
		started = SharingStarted.WhileSubscribed(5_000),
		initialValue = KazeCinemaLibraryState(),
	)

	val feedState: StateFlow<KazeCinemaFeedState> = combine(
		trackingRepository.observeTrackingLog(60, emptySet()),
		trackingRepository.observeUnreadUpdatesCount(),
		trackScheduler.observeIsRunning(),
	) { items, unread, running ->
		KazeCinemaFeedState(
			items = items,
			unreadCount = unread,
			isRefreshing = running,
		)
	}.stateIn(
		scope = viewModelScope + Dispatchers.IO,
		started = SharingStarted.WhileSubscribed(5_000),
		initialValue = KazeCinemaFeedState(),
	)

	val searchState: StateFlow<KazeSearchState> = combine(
		_searchOpen,
		_searchQuery,
		recentHistoryFlow,
		allFavoritesFlow,
		enabledSourcesFlow,
	) { isOpen, query, history, favs, enabledSources ->
		val q = query.trim().lowercase(Locale.ROOT)
		val combinedLib = LinkedHashMap<Long, Manga>()
		for (h in history) combinedLib[h.manga.id] = h.manga
		for (f in favs) combinedLib.putIfAbsent(f.id, f)

		val matchedLib = if (q.isEmpty()) {
			combinedLib.values.take(10)
		} else {
			combinedLib.values.filter {
				it.title.lowercase(Locale.ROOT).contains(q) ||
					it.altTitles.any { alt -> alt.lowercase(Locale.ROOT).contains(q) }
			}.take(16)
		}

		val allSources = buildList {
			enabledSources.forEach { add(it.mangaSource) }
			sourcesRepository.allMangaSources.forEach { src ->
				if (none { it.name == src.name }) add(src)
			}
			add(LocalMangaSource)
		}
		val matchedSources = if (q.isEmpty()) {
			enabledSources.sortedByDescending { it.mangaSource.name == "HITOMILA" }
				.take(8)
				.map { it.mangaSource }
		} else {
			allSources.filter {
				it.name.lowercase(Locale.ROOT).contains(q)
			}.take(12)
		}

		KazeSearchState(
			isOpen = isOpen,
			query = query,
			matchingLibrary = matchedLib,
			matchingSources = matchedSources,
		)
	}.stateIn(
		scope = viewModelScope + Dispatchers.IO,
		started = SharingStarted.WhileSubscribed(5_000),
		initialValue = KazeSearchState(),
	)

	init {
		// Pre-select Hitomi.La (or top enabled source) for the Browse tab
		viewModelScope.launch(Dispatchers.IO) {
			val hitomi = sourcesRepository.allMangaSources.find { it.name == "HITOMILA" && !it.isBroken }
			val initial = hitomi ?: sourcesRepository.getEnabledSources().firstOrNull()
			if (initial != null && _browseState.value.activeSource == null) {
				selectBrowseSource(initial)
			}
		}
	}

	fun togglePaperTheme() {
		settings.isCinemaPaperMode = !settings.isCinemaPaperMode
	}

	fun toggleGridColumns() {
		settings.cinemaGridColumns = if (settings.cinemaGridColumns == 3) 4 else 3
	}

	fun selectLibraryCategory(categoryId: Long) {
		selectedCategoryId.value = categoryId
		if (isBatchMode.value) {
			selectedMangaIds.value = emptySet()
		}
	}

	fun toggleBatchMode(initialSelectId: Long? = null) {
		val enable = !isBatchMode.value || initialSelectId != null
		isBatchMode.value = enable
		selectedMangaIds.value = if (enable && initialSelectId != null) {
			setOf(initialSelectId)
		} else {
			emptySet()
		}
	}

	fun exitBatchMode() {
		isBatchMode.value = false
		selectedMangaIds.value = emptySet()
	}

	fun toggleBatchSelection(mangaId: Long) {
		selectedMangaIds.update { current ->
			if (mangaId in current) current - mangaId else current + mangaId
		}
	}

	fun getSelectedLibraryManga(): List<Manga> {
		val ids = selectedMangaIds.value
		return libraryState.value.items.filter { it.id in ids }
	}

	fun removeSelectedFromLibrary() {
		val ids = selectedMangaIds.value
		if (ids.isEmpty()) return
		val catId = selectedCategoryId.value
		launchJob(Dispatchers.IO) {
			if (catId == KazeCinemaLibraryState.LIBRARY_HISTORY_ID) {
				historyRepository.delete(ids)
			} else if (catId == KazeCinemaLibraryState.LIBRARY_ALL_ID) {
				favouritesRepository.removeFromFavourites(ids)
			} else {
				favouritesRepository.removeFromCategory(catId, ids)
			}
			isBatchMode.value = false
			selectedMangaIds.value = emptySet()
			onToast.call("Removed ${ids.size} titles")
		}
	}

	fun selectBrowseSource(source: MangaSource) {
		val prev = _browseState.value
		if (prev.activeSource?.name == source.name && prev.items.isNotEmpty() && prev.errorMessage == null) {
			return
		}
		_browseState.value = prev.copy(
			activeSource = source,
			items = emptyList(),
			isLoading = true,
			isLoadingMore = false,
			canLoadMore = true,
			errorMessage = null,
		)
		loadBrowsePage(source = source, offset = 0, append = false)
	}

	fun cycleHitomiLanguage() {
		val current = _browseState.value
		val nextLang = current.hitomiLanguage.next()
		val source = current.activeSource ?: return
		_browseState.value = current.copy(
			hitomiLanguage = nextLang,
			items = emptyList(),
			isLoading = true,
			isLoadingMore = false,
			canLoadMore = true,
			errorMessage = null,
		)
		onToast.call("Hitomi.La → ${nextLang.code}")
		loadBrowsePage(source = source, offset = 0, append = false)
	}

	fun refreshBrowse() {
		val source = _browseState.value.activeSource ?: return
		_browseState.update {
			it.copy(isLoading = true, isLoadingMore = false, canLoadMore = true, errorMessage = null)
		}
		loadBrowsePage(source = source, offset = 0, append = false)
	}

	fun loadNextBrowsePage() {
		val current = _browseState.value
		val source = current.activeSource ?: return
		if (current.isLoading || current.isLoadingMore || !current.canLoadMore) return
		_browseState.update { it.copy(isLoadingMore = true) }
		loadBrowsePage(source = source, offset = current.items.size, append = true)
	}

	private fun loadBrowsePage(source: MangaSource, offset: Int, append: Boolean) {
		browseJob?.cancel()
		browseJob = viewModelScope.launch(Dispatchers.IO) {
			val filter = if (source.name == "HITOMILA") {
				MangaListFilter(locale = _browseState.value.hitomiLanguage.locale)
			} else {
				null
			}
			val result = runCatchingCancellable {
				val repo = mangaRepositoryFactory.create(source)
				repo.getList(offset = offset, order = null, filter = filter)
			}
			result.onSuccess { fetched ->
				_browseState.update { state ->
					val merged = if (append) {
						val existingIds = state.items.mapTo(HashSet(state.items.size)) { it.id }
						state.items + fetched.filter { it.id !in existingIds }
					} else {
						fetched
					}
					state.copy(
						items = merged,
						isLoading = false,
						isLoadingMore = false,
						canLoadMore = fetched.isNotEmpty(),
						errorMessage = null,
					)
				}
			}.onFailure { err ->
				_browseState.update { state ->
					state.copy(
						isLoading = false,
						isLoadingMore = false,
						errorMessage = err.localizedMessage ?: err.javaClass.simpleName,
					)
				}
			}
		}
	}

	fun openSearch() {
		_searchOpen.value = true
	}

	fun closeSearch() {
		_searchOpen.value = false
	}

	fun updateSearchQuery(q: String) {
		_searchQuery.value = q
	}

	fun openQuickPeek(manga: Manga) {
		_quickPeekState.value = KazeQuickPeekState(manga = manga, isFavorite = false)
		viewModelScope.launch(Dispatchers.IO) {
			val fav = runCatchingCancellable { favouritesRepository.isFavorite(manga.id) }.getOrDefault(false)
			_quickPeekState.update { state ->
				if (state.manga?.id == manga.id) state.copy(isFavorite = fav) else state
			}
		}
	}

	fun dismissQuickPeek() {
		_quickPeekState.value = KazeQuickPeekState()
	}

	fun refreshFeed() {
		trackScheduler.startNow()
		onToast.call("Checking for new chapters…")
	}

	fun markFeedItemRead(id: Long) {
		launchJob(Dispatchers.IO) {
			trackingRepository.markAsRead(id)
		}
	}

	fun clearFeed() {
		launchJob(Dispatchers.IO) {
			trackingRepository.clearLogs()
			trackingRepository.clearCounters()
			onToast.call("Updates feed cleared")
		}
	}

	fun openRandom() {
		if (isRandomLoading.value) return
		launchJob(Dispatchers.IO) {
			isRandomLoading.value = true
			try {
				val manga = exploreRepository.findRandomManga(tagsLimit = 8)
				onOpenManga.call(manga)
			} finally {
				isRandomLoading.value = false
			}
		}
	}
}
