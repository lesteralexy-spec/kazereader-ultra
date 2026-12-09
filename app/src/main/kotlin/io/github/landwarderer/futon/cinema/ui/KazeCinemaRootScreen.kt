package io.github.landwarderer.futon.cinema.ui

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import io.github.landwarderer.futon.cinema.components.CinemaBottomChrome
import io.github.landwarderer.futon.cinema.components.CinemaBottomSearchSheet
import io.github.landwarderer.futon.cinema.components.CinemaQuickPeekModal
import io.github.landwarderer.futon.cinema.components.CinemaStatusBarScrim
import io.github.landwarderer.futon.cinema.theme.KazeCinemaTheme
import io.github.landwarderer.futon.cinema.theme.LocalKazePalette
import kotlinx.coroutines.launch
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaSource

@Composable
fun KazeCinemaRootScreen(
	viewModel: KazeCinemaViewModel,
	onPaperModeChanged: (Boolean) -> Unit,
	onSearchOpenChanged: (Boolean) -> Unit,
	onOpenDetails: (Manga) -> Unit,
	onOpenReader: (Manga) -> Unit,
	onOpenSourceFullList: (MangaSource) -> Unit,
	onOpenSearchEverywhere: (String) -> Unit,
	onOpenSearchInSource: (MangaSource, String) -> Unit,
	onOpenCatalog: () -> Unit,
	onOpenExtensions: () -> Unit,
	onOpenDownloads: () -> Unit,
	onOpenHistory: () -> Unit,
	onOpenBookmarks: () -> Unit,
	onOpenLocal: (Boolean) -> Unit,
	onOpenSettings: () -> Unit,
	onOpenAbout: () -> Unit,
	onShowFavoriteDialog: (Collection<Manga>) -> Unit,
	onShowDownloadDialog: (Collection<Manga>) -> Unit,
) {
	val isPaperLight by viewModel.isPaperLight.collectAsState()
	val gridColumns by viewModel.gridColumns.collectAsState()
	val homeState by viewModel.homeState.collectAsState()
	val browseState by viewModel.browseState.collectAsState()
	val libraryState by viewModel.libraryState.collectAsState()
	val feedState by viewModel.feedState.collectAsState()
	val quickPeekState by viewModel.quickPeekState.collectAsState()
	val searchState by viewModel.searchState.collectAsState()

	LaunchedEffect(isPaperLight) {
		onPaperModeChanged(isPaperLight)
	}
	LaunchedEffect(searchState.isOpen) {
		onSearchOpenChanged(searchState.isOpen)
	}

	val snackbarHostState = remember { SnackbarHostState() }
	LaunchedEffect(Unit) {
		viewModel.onOpenManga.collect { event ->
			event?.consume { manga -> onOpenDetails(manga) }
		}
	}
	LaunchedEffect(Unit) {
		viewModel.onToast.collect { event ->
			event?.consume { message ->
				if (message.isNotBlank()) {
					snackbarHostState.showSnackbar(message)
				}
			}
		}
	}

	KazeCinemaTheme(isPaperLight = isPaperLight) {
		val p = LocalKazePalette.current
		val view = LocalView.current
		val scope = rememberCoroutineScope()
		val pagerState = rememberPagerState(initialPage = 0, pageCount = { 4 })

		// Deliberate pull-down overscroll at top of any tab triggers Universal Search
		var pullDownAccum by remember { mutableFloatStateOf(0f) }
		val pullDownToSearch = remember {
			object : NestedScrollConnection {
				override fun onPostScroll(
					consumed: Offset,
					available: Offset,
					source: NestedScrollSource,
				): Offset {
					if (source == NestedScrollSource.UserInput && available.y > 0f && consumed.y == 0f) {
						pullDownAccum += available.y
						if (pullDownAccum > 160f) {
							pullDownAccum = 0f
							view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
							viewModel.openSearch()
						}
					} else if (consumed.y != 0f || available.y < 0f) {
						pullDownAccum = 0f
					}
					return Offset.Zero
				}

				override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
					pullDownAccum = 0f
					return Velocity.Zero
				}
			}
		}

		// Clean layered back navigation
		BackHandler(
			enabled = quickPeekState.manga != null ||
				searchState.isOpen ||
				libraryState.isBatchMode ||
				pagerState.currentPage != 0,
		) {
			when {
				quickPeekState.manga != null -> viewModel.dismissQuickPeek()
				searchState.isOpen -> viewModel.closeSearch()
				libraryState.isBatchMode -> viewModel.exitBatchMode()
				pagerState.currentPage != 0 -> scope.launch { pagerState.animateScrollToPage(0) }
			}
		}

		val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
		val bottomContentPadding = navBarBottom + 136.dp

		Box(
			modifier = Modifier
				.fillMaxSize()
				.background(p.background)
				.nestedScroll(pullDownToSearch),
		) {
			// Gesture-Driven Swipeable 4-Tab Pager
			HorizontalPager(
				state = pagerState,
				beyondViewportPageCount = 1,
				modifier = Modifier.fillMaxSize(),
			) { page ->
				when (page) {
					0 -> HomeCinemaTab(
						state = homeState,
						isPaperLight = isPaperLight,
						gridColumns = gridColumns,
						bottomContentPadding = bottomContentPadding,
						onToggleTheme = viewModel::togglePaperTheme,
						onOpenSettings = onOpenSettings,
						onOpenAbout = onOpenAbout,
						onResumeManga = onOpenReader,
						onOpenDetails = onOpenDetails,
						onQuickPeek = viewModel::openQuickPeek,
						onSelectSourceInBrowse = { src ->
							viewModel.selectBrowseSource(src)
							scope.launch { pagerState.animateScrollToPage(2) }
						},
						onOpenCatalog = onOpenCatalog,
						onOpenExtensions = onOpenExtensions,
						onOpenDownloads = onOpenDownloads,
						onOpenHistory = onOpenHistory,
						onOpenBookmarks = onOpenBookmarks,
						onOpenLocal = { onOpenLocal(homeState.isNovelMode) },
						onOpenRandom = viewModel::openRandom,
						onOpenLibraryTab = { scope.launch { pagerState.animateScrollToPage(1) } },
					)

					1 -> LibraryCinemaTab(
						state = libraryState,
						gridColumns = gridColumns,
						bottomContentPadding = bottomContentPadding,
						onSelectCategory = viewModel::selectLibraryCategory,
						onToggleGridColumns = viewModel::toggleGridColumns,
						onToggleBatchMode = { viewModel.toggleBatchMode() },
						onToggleSelection = viewModel::toggleBatchSelection,
						onOpenDetails = onOpenDetails,
						onQuickPeek = viewModel::openQuickPeek,
						onBatchDownload = {
							val selected = viewModel.getSelectedLibraryManga()
							if (selected.isNotEmpty()) {
								onShowDownloadDialog(selected)
								viewModel.exitBatchMode()
							}
						},
						onBatchCategories = {
							val selected = viewModel.getSelectedLibraryManga()
							if (selected.isNotEmpty()) {
								onShowFavoriteDialog(selected)
								viewModel.exitBatchMode()
							}
						},
						onBatchRemove = viewModel::removeSelectedFromLibrary,
						onOpenBrowseTab = { scope.launch { pagerState.animateScrollToPage(2) } },
					)

					2 -> BrowseCinemaTab(
						state = browseState,
						gridColumns = gridColumns,
						bottomContentPadding = bottomContentPadding,
						onCycleHitomiLanguage = viewModel::cycleHitomiLanguage,
						onToggleGridColumns = viewModel::toggleGridColumns,
						onRefresh = viewModel::refreshBrowse,
						onLoadMore = viewModel::loadNextBrowsePage,
						onOpenFullSourceScreen = onOpenSourceFullList,
						onOpenCatalog = onOpenCatalog,
						onOpenDetails = onOpenDetails,
						onQuickPeek = viewModel::openQuickPeek,
					)

					3 -> FeedCinemaTab(
						state = feedState,
						bottomContentPadding = bottomContentPadding,
						onRefresh = viewModel::refreshFeed,
						onClear = viewModel::clearFeed,
						onOpenItem = { id, manga ->
							viewModel.markFeedItemRead(id)
							onOpenDetails(manga)
						},
						onOpenReader = { id, manga ->
							viewModel.markFeedItemRead(id)
							onOpenReader(manga)
						},
					)
				}
			}

			// Edge-to-Edge Status Bar Gradient Scrim
			CinemaStatusBarScrim(modifier = Modifier.align(Alignment.TopCenter))

			// Universal Bottom-First Thumb-Zone Chrome
			CinemaBottomChrome(
				selectedTabIndex = pagerState.currentPage,
				unreadFeedCount = feedState.unreadCount,
				quickSources = homeState.quickSources,
				activeBrowseSource = browseState.activeSource,
				onSelectTab = { idx ->
					scope.launch { pagerState.animateScrollToPage(idx) }
				},
				onSelectQuickSource = { src ->
					viewModel.selectBrowseSource(src)
					scope.launch { pagerState.animateScrollToPage(2) }
				},
				onOpenCatalog = onOpenCatalog,
				onOpenSearch = viewModel::openSearch,
				modifier = Modifier.align(Alignment.BottomCenter),
			)

			// Snackbar feedback above bottom chrome
			SnackbarHost(
				hostState = snackbarHostState,
				modifier = Modifier
					.align(Alignment.TopCenter)
					.statusBarsPadding()
					.padding(top = 56.dp, start = 16.dp, end = 16.dp),
			)

			// Universal Bottom-Anchored Frosted Search Sheet
			CinemaBottomSearchSheet(
				visible = searchState.isOpen,
				query = searchState.query,
				matchingLibrary = searchState.matchingLibrary,
				matchingSources = searchState.matchingSources,
				activeSource = browseState.activeSource,
				onQueryChange = viewModel::updateSearchQuery,
				onDismiss = viewModel::closeSearch,
				onSearchEverywhere = { q ->
					viewModel.closeSearch()
					onOpenSearchEverywhere(q)
				},
				onSearchInSource = { src, q ->
					viewModel.closeSearch()
					onOpenSearchInSource(src, q)
				},
				onOpenManga = { manga ->
					viewModel.closeSearch()
					onOpenDetails(manga)
				},
				onOpenSource = { src ->
					viewModel.closeSearch()
					viewModel.selectBrowseSource(src)
					scope.launch { pagerState.animateScrollToPage(2) }
				},
			)

			// Long-Press Quick-Peek Frosted Modal
			CinemaQuickPeekModal(
				manga = quickPeekState.manga,
				isFavorite = quickPeekState.isFavorite,
				onDismiss = viewModel::dismissQuickPeek,
				onReadNow = { manga ->
					viewModel.dismissQuickPeek()
					onOpenReader(manga)
				},
				onOpenDetails = { manga ->
					viewModel.dismissQuickPeek()
					onOpenDetails(manga)
				},
				onToggleFavorite = { manga ->
					viewModel.dismissQuickPeek()
					onShowFavoriteDialog(setOf(manga))
				},
				onDownload = { manga ->
					viewModel.dismissQuickPeek()
					onShowDownloadDialog(setOf(manga))
				},
			)
		}
	}
}
