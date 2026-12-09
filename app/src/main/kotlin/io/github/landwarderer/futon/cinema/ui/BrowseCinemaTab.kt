package io.github.landwarderer.futon.cinema.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.landwarderer.futon.R
import io.github.landwarderer.futon.cinema.components.CinemaCoverCard
import io.github.landwarderer.futon.cinema.components.CinemaGlassIconButton
import io.github.landwarderer.futon.cinema.components.CinemaGlassPill
import io.github.landwarderer.futon.cinema.components.CinemaGlassSurface
import io.github.landwarderer.futon.cinema.theme.LocalKazePalette
import io.github.landwarderer.futon.core.model.getTitle
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaSource

@Composable
fun BrowseCinemaTab(
	state: KazeCinemaBrowseState,
	gridColumns: Int,
	bottomContentPadding: Dp,
	onCycleHitomiLanguage: () -> Unit,
	onToggleGridColumns: () -> Unit,
	onRefresh: () -> Unit,
	onLoadMore: () -> Unit,
	onOpenFullSourceScreen: (MangaSource) -> Unit,
	onOpenCatalog: () -> Unit,
	onOpenDetails: (Manga) -> Unit,
	onQuickPeek: (Manga) -> Unit,
) {
	val p = LocalKazePalette.current
	val context = LocalContext.current
	val activeSource = state.activeSource
	val sourceTitle = remember(activeSource?.name) {
		activeSource?.getTitle(context) ?: "Browse"
	}
	val isHitomi = activeSource?.name == "HITOMILA"

	Box(
		modifier = Modifier
			.fillMaxSize()
			.background(p.background),
	) {
		when {
			state.isLoading && state.items.isEmpty() -> {
				Box(
					modifier = Modifier.fillMaxSize(),
					contentAlignment = Alignment.Center,
				) {
					Column(
						horizontalAlignment = Alignment.CenterHorizontally,
						verticalArrangement = Arrangement.spacedBy(12.dp),
					) {
						CircularProgressIndicator(
							color = p.accent,
							strokeWidth = 2.5.dp,
							modifier = Modifier.size(34.dp),
						)
						Text(
							text = "Loading $sourceTitle${if (isHitomi) " (${state.hitomiLanguage.code})" else ""}…",
							style = MaterialTheme.typography.bodySmall,
							color = p.textSecondary,
						)
					}
				}
			}

			state.errorMessage != null && state.items.isEmpty() -> {
				Box(
					modifier = Modifier
						.fillMaxSize()
						.padding(horizontal = 24.dp),
					contentAlignment = Alignment.Center,
				) {
					CinemaGlassSurface(
						modifier = Modifier.fillMaxWidth(),
						shape = RoundedCornerShape(24.dp),
						strong = true,
					) {
						Column(
							modifier = Modifier
								.fillMaxWidth()
								.padding(20.dp),
							horizontalAlignment = Alignment.CenterHorizontally,
							verticalArrangement = Arrangement.spacedBy(12.dp),
						) {
							Text(
								text = "Couldn't load $sourceTitle",
								style = MaterialTheme.typography.titleMedium,
								color = p.textPrimary,
							)
							Text(
								text = state.errorMessage,
								style = MaterialTheme.typography.bodySmall,
								color = p.textSecondary,
								textAlign = TextAlign.Center,
							)
							Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
								CinemaGlassPill(
									text = "Retry",
									selected = true,
									leadingIcon = R.drawable.ic_retry,
									onClick = onRefresh,
								)
								if (activeSource != null) {
									CinemaGlassPill(
										text = "Open Filters",
										leadingIcon = R.drawable.ic_filter_menu,
										onClick = { onOpenFullSourceScreen(activeSource) },
									)
								}
							}
						}
					}
				}
			}

			else -> {
				LazyVerticalGrid(
					columns = GridCells.Fixed(gridColumns),
					modifier = Modifier.fillMaxSize(),
					contentPadding = PaddingValues(
						start = 8.dp,
						end = 8.dp,
						top = 92.dp, // leaves room under floating top glass pills while scrolling edge-to-edge behind them
						bottom = bottomContentPadding,
					),
					horizontalArrangement = Arrangement.spacedBy(7.dp),
					verticalArrangement = Arrangement.spacedBy(7.dp),
				) {
					itemsIndexed(state.items, key = { _, m -> m.id }) { index, manga ->
						if (index >= state.items.size - 6 && state.canLoadMore && !state.isLoadingMore) {
							LaunchedEffect(state.items.size) {
								onLoadMore()
							}
						}
						CinemaCoverCard(
							manga = manga,
							badgeText = if (isHitomi) state.hitomiLanguage.code else null,
							onClick = { onOpenDetails(manga) },
							onLongClick = { onQuickPeek(manga) },
						)
					}

					if (state.isLoadingMore) {
						item(key = "browse_more", span = { GridItemSpan(gridColumns) }) {
							Box(
								modifier = Modifier
									.fillMaxWidth()
									.padding(vertical = 18.dp),
								contentAlignment = Alignment.Center,
							) {
								CircularProgressIndicator(
									color = p.accent,
									strokeWidth = 2.dp,
									modifier = Modifier.size(24.dp),
								)
							}
						}
					}
				}
			}
		}

		// Floating Minimal Top Corner Glass Pills (ZERO Solid Top Toolbar!)
		Row(
			modifier = Modifier
				.align(Alignment.TopCenter)
				.fillMaxWidth()
				.statusBarsPadding()
				.padding(horizontal = 12.dp, vertical = 8.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.SpaceBetween,
		) {
			CinemaGlassPill(
				text = sourceTitle,
				leadingDotColor = p.accent,
				onClick = {
					if (activeSource != null) onOpenFullSourceScreen(activeSource) else onOpenCatalog()
				},
			)
			Row(
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(6.dp),
			) {
				if (isHitomi) {
					CinemaGlassPill(
						text = "${state.hitomiLanguage.code} ▾",
						selected = state.hitomiLanguage == HitomiLanguageFilter.EN,
						onClick = onCycleHitomiLanguage,
					)
				}
				CinemaGlassPill(
					text = "${gridColumns}×",
					onClick = onToggleGridColumns,
				)
				if (activeSource != null) {
					CinemaGlassIconButton(
						iconRes = R.drawable.ic_filter_menu,
						contentDescription = "Source Filters",
						onClick = { onOpenFullSourceScreen(activeSource) },
					)
				}
			}
		}
	}
}
