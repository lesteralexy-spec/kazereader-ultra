package io.github.landwarderer.futon.cinema.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.landwarderer.futon.R
import io.github.landwarderer.futon.cinema.components.CinemaGlassPill
import io.github.landwarderer.futon.cinema.components.CinemaGlassSurface
import io.github.landwarderer.futon.cinema.components.KazeCoverImage
import io.github.landwarderer.futon.cinema.theme.LocalKazePalette
import io.github.landwarderer.futon.core.model.getTitle
import org.koitharu.kotatsu.parsers.model.Manga

@Composable
fun FeedCinemaTab(
	state: KazeCinemaFeedState,
	bottomContentPadding: Dp,
	onRefresh: () -> Unit,
	onClear: () -> Unit,
	onOpenItem: (Long, Manga) -> Unit,
	onOpenReader: (Long, Manga) -> Unit,
) {
	val p = LocalKazePalette.current
	val context = LocalContext.current

	LazyColumn(
		modifier = Modifier
			.fillMaxSize()
			.background(p.background),
		contentPadding = PaddingValues(
			start = 14.dp,
			end = 14.dp,
			bottom = bottomContentPadding,
		),
		verticalArrangement = Arrangement.spacedBy(10.dp),
	) {
		item(key = "feed_header") {
			Row(
				modifier = Modifier
					.fillMaxWidth()
					.statusBarsPadding()
					.padding(top = 10.dp, bottom = 6.dp),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.SpaceBetween,
			) {
				Column {
					Text(
						text = "Updates",
						style = MaterialTheme.typography.headlineSmall,
						color = p.textPrimary,
					)
					Text(
						text = if (state.unreadCount > 0) "${state.unreadCount} unread chapter releases" else "Fresh chapters from your library",
						style = MaterialTheme.typography.bodySmall,
						color = p.textSecondary,
					)
				}
				Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
					CinemaGlassPill(
						text = if (state.isRefreshing) "Checking…" else "Refresh",
						selected = state.isRefreshing,
						leadingIcon = R.drawable.ic_sync,
						onClick = onRefresh,
					)
					if (state.items.isNotEmpty()) {
						CinemaGlassPill(
							text = "Clear",
							onClick = onClear,
						)
					}
				}
			}
		}

		if (state.items.isEmpty()) {
			item(key = "feed_empty") {
				Box(
					modifier = Modifier
						.fillMaxWidth()
						.padding(vertical = 84.dp),
					contentAlignment = Alignment.Center,
				) {
					Column(
						horizontalAlignment = Alignment.CenterHorizontally,
						verticalArrangement = Arrangement.spacedBy(10.dp),
					) {
						Text(
							text = "No new chapters yet",
							style = MaterialTheme.typography.titleMedium,
							color = p.textPrimary,
						)
						Text(
							text = "Add titles to Favorites and tap Refresh to track releases.",
							style = MaterialTheme.typography.bodySmall,
							color = p.textSecondary,
						)
					}
				}
			}
		} else {
			items(state.items, key = { it.id }) { logItem ->
				val sourceName = remember(logItem.manga.source.name) { logItem.manga.source.getTitle(context) }
				CinemaGlassSurface(
					modifier = Modifier
						.fillMaxWidth()
						.clickable { onOpenItem(logItem.id, logItem.manga) },
					shape = RoundedCornerShape(20.dp),
					accentBorder = logItem.isNew,
				) {
					Row(
						modifier = Modifier
							.fillMaxWidth()
							.padding(10.dp),
						verticalAlignment = Alignment.CenterVertically,
						horizontalArrangement = Arrangement.spacedBy(12.dp),
					) {
						KazeCoverImage(
							url = logItem.manga.coverUrl,
							manga = logItem.manga,
							modifier = Modifier
								.width(54.dp)
								.height(74.dp)
								.clip(RoundedCornerShape(12.dp))
								.border(1.dp, p.glassRimEdge, RoundedCornerShape(12.dp)),
						)
						Column(
							modifier = Modifier.weight(1f),
							verticalArrangement = Arrangement.spacedBy(4.dp),
						) {
							Row(
								verticalAlignment = Alignment.CenterVertically,
								horizontalArrangement = Arrangement.spacedBy(6.dp),
							) {
								if (logItem.isNew) {
									Box(
										modifier = Modifier
											.size(7.dp)
											.clip(CircleShape)
											.background(p.accent),
									)
								}
								Text(
									text = sourceName.uppercase(),
									style = MaterialTheme.typography.labelSmall,
									color = if (logItem.isNew) p.accent else p.textTertiary,
									maxLines = 1,
								)
							}
							Text(
								text = logItem.manga.title,
								style = MaterialTheme.typography.titleSmall,
								color = p.textPrimary,
								maxLines = 1,
								overflow = TextOverflow.Ellipsis,
							)
							if (logItem.chapters.isNotEmpty()) {
								Text(
									text = logItem.chapters.take(2).joinToString(" · "),
									style = MaterialTheme.typography.bodySmall,
									color = p.textSecondary,
									maxLines = 2,
									overflow = TextOverflow.Ellipsis,
								)
							}
						}
						CinemaGlassPill(
							text = "Read",
							selected = logItem.isNew,
							onClick = { onOpenReader(logItem.id, logItem.manga) },
						)
					}
				}
			}
		}
	}
}
