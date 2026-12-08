package io.github.landwarderer.futon.home.ui

import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.landwarderer.futon.core.model.MangaSourceInfo
import io.github.landwarderer.futon.core.model.isNovelSource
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.plus
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaSource
import javax.inject.Inject

data class KazeHomeUiState(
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

@HiltViewModel
class KazeHomeViewModel @Inject constructor(
	private val historyRepository: HistoryRepository,
	private val favouritesRepository: FavouritesRepository,
	private val sourcesRepository: MangaSourcesRepository,
	private val exploreRepository: ExploreRepository,
	settings: AppSettings,
) : BaseViewModel() {

	val onOpenManga = MutableEventFlow<Manga>()
	private val isRandomLoading = MutableStateFlow(false)

	private val appMode = settings.observeAsStateFlow(
		scope = viewModelScope + Dispatchers.IO,
		key = AppSettings.KEY_APP_MODE,
		valueProducer = { appMode },
	)

	val uiState: StateFlow<KazeHomeUiState> = combine(
		historyRepository.observeAllWithHistory(ListSortOrder.LAST_READ, emptySet(), 14),
		favouritesRepository.observeAll(ListSortOrder.NEWEST, emptySet(), 14),
		sourcesRepository.observeEnabledSources(),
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
		KazeHomeUiState(
			heroItem = modeHistory.firstOrNull(),
			recentHistory = modeHistory.drop(1).ifEmpty { modeHistory }.take(12),
			favorites = modeFavs.take(12),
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
		initialValue = KazeHomeUiState(),
	)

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
