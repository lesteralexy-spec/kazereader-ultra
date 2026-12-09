package io.github.landwarderer.futon.cinema.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.landwarderer.futon.R
import io.github.landwarderer.futon.cinema.components.CinemaCoverCard
import io.github.landwarderer.futon.cinema.components.CinemaGlassPill
import io.github.landwarderer.futon.cinema.components.CinemaGlassSurface
import io.github.landwarderer.futon.cinema.theme.LocalKazePalette
import org.koitharu.kotatsu.parsers.model.Manga

@Composable
fun LibraryCinemaTab(
	state: KazeCinemaLibraryState,
	gridColumns: Int,
	bottomContentPadding: Dp,
	onSelectCategory: (Long) -> Unit,
	onToggleGridColumns: () -> Unit,
	onToggleBatchMode: () -> Unit,
	onToggleSelection: (Long) -> Unit,
	onOpenDetails: (Manga) -> Unit,
	onQuickPeek: (Manga) -> Unit,
	onBatchDownload: () -> Unit,
	onBatchCategories: () -> Unit,
	onBatchRemove: () -> Unit,
	onOpenBrowseTab: () -> Unit,
) {
	val p = LocalKazePalette.current

	LazyVerticalGrid(
		columns = GridCells.Fixed(gridColumns),
		modifier = Modifier
			.fillMaxSize()
			.background(p.background),
		contentPadding = PaddingValues(
			start = 10.dp,
			end = 10.dp,
			bottom = bottomContentPadding,
		),
		horizontalArrangement = Arrangement.spacedBy(8.dp),
		verticalArrangement = Arrangement.spacedBy(8.dp),
	) {
		// Minimal Edge-to-Edge Header Row (NO heavy Toolbar!)
		item(key = "lib_header", span = { GridItemSpan(gridColumns) }) {
			Column(
				modifier = Modifier
					.fillMaxWidth()
					.statusBarsPadding()
					.padding(top = 10.dp, bottom = 6.dp, start = 4.dp, end = 4.dp),
				verticalArrangement = Arrangement.spacedBy(12.dp),
			) {
				Row(
					modifier = Modifier.fillMaxWidth(),
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.SpaceBetween,
				) {
					Column {
						Text(
							text = "Library",
							style = MaterialTheme.typography.headlineSmall,
							color = p.textPrimary,
						)
						Text(
							text = "${state.items.size} titles · hold any cover to Peek",
							style = MaterialTheme.typography.bodySmall,
							color = p.textSecondary,
						)
					}
					Row(
						horizontalArrangement = Arrangement.spacedBy(8.dp),
						verticalAlignment = Alignment.CenterVertically,
					) {
						CinemaGlassPill(
							text = "${gridColumns}×",
							onClick = onToggleGridColumns,
						)
						CinemaGlassPill(
							text = if (state.isBatchMode) "Done (${state.selectedIds.size})" else "Batch",
							selected = state.isBatchMode,
							onClick = onToggleBatchMode,
						)
					}
				}

				// Category Filter Chips
				LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
					item(key = "cat_all") {
						CinemaGlassPill(
							text = "All Favorites",
							selected = state.selectedCategoryId == KazeCinemaLibraryState.LIBRARY_ALL_ID,
							onClick = { onSelectCategory(KazeCinemaLibraryState.LIBRARY_ALL_ID) },
						)
					}
					item(key = "cat_hist") {
						CinemaGlassPill(
							text = "History",
							selected = state.selectedCategoryId == KazeCinemaLibraryState.LIBRARY_HISTORY_ID,
							onClick = { onSelectCategory(KazeCinemaLibraryState.LIBRARY_HISTORY_ID) },
						)
					}
					items(state.categories, key = { it.id }) { cat ->
						CinemaGlassPill(
							text = cat.title,
							selected = state.selectedCategoryId == cat.id,
							onClick = { onSelectCategory(cat.id) },
						)
					}
				}

				// Animated Frosted Batch Actions Bar
				AnimatedVisibility(
					visible = state.isBatchMode,
					enter = fadeIn() + expandVertically(),
					exit = fadeOut() + shrinkVertically(),
				) {
					CinemaGlassSurface(
						modifier = Modifier.fillMaxWidth(),
						shape = RoundedCornerShape(18.dp),
						strong = true,
						accentBorder = state.selectedIds.isNotEmpty(),
					) {
						Row(
							modifier = Modifier
								.fillMaxWidth()
								.padding(8.dp),
							horizontalArrangement = Arrangement.spacedBy(8.dp),
						) {
							CinemaGlassPill(
								text = "Download (${state.selectedIds.size})",
								selected = state.selectedIds.isNotEmpty(),
								leadingIcon = R.drawable.ic_download,
								onClick = onBatchDownload,
								modifier = Modifier.weight(1f),
							)
							CinemaGlassPill(
								text = "Move",
								leadingIcon = R.drawable.ic_list_group,
								onClick = onBatchCategories,
							)
							CinemaGlassPill(
								text = "Remove",
								leadingIcon = R.drawable.ic_delete,
								onClick = onBatchRemove,
							)
						}
					}
				}
			}
		}

		if (state.items.isEmpty()) {
			item(key = "lib_empty", span = { GridItemSpan(gridColumns) }) {
				Box(
					modifier = Modifier
						.fillMaxWidth()
						.padding(vertical = 72.dp),
					contentAlignment = Alignment.Center,
				) {
					Column(
						horizontalAlignment = Alignment.CenterHorizontally,
						verticalArrangement = Arrangement.spacedBy(12.dp),
					) {
						Text(
							text = "Your shelf is empty",
							style = MaterialTheme.typography.titleMedium,
							color = p.textPrimary,
						)
						Text(
							text = "Bookmark manga from Hitomi.La or any of 1,370+ sources to see them here.",
							style = MaterialTheme.typography.bodySmall,
							color = p.textSecondary,
						)
						CinemaGlassPill(
							text = "Explore Sources",
							selected = true,
							onClick = onOpenBrowseTab,
						)
					}
				}
			}
		} else {
			items(state.items, key = { it.id }) { manga ->
				val progress = state.progressByMangaId[manga.id]
				val pctBadge = progress?.takeIf { it > 0f }?.let { "${(it * 100).toInt()}%" }
				CinemaCoverCard(
					manga = manga,
					badgeText = pctBadge,
					badgeAccent = progress != null && progress > 0f && progress < 0.99f,
					progress = progress,
					isBatchMode = state.isBatchMode,
					isSelected = manga.id in state.selectedIds,
					onClick = {
						if (state.isBatchMode) {
							onToggleSelection(manga.id)
						} else {
							onOpenDetails(manga)
						}
					},
					onLongClick = {
						if (state.isBatchMode) {
							onToggleSelection(manga.id)
						} else {
							onQuickPeek(manga)
						}
					},
				)
			}
		}
	}
}
