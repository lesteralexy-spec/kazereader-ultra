package io.github.landwarderer.futon.cinema.ui

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.landwarderer.futon.R
import io.github.landwarderer.futon.cinema.components.CinemaCoverCard
import io.github.landwarderer.futon.cinema.components.CinemaGlassIconButton
import io.github.landwarderer.futon.cinema.components.CinemaGlassPill
import io.github.landwarderer.futon.cinema.components.CinemaGlassSurface
import io.github.landwarderer.futon.cinema.components.KazeCoverImage
import io.github.landwarderer.futon.cinema.components.KazeFaviconImage
import io.github.landwarderer.futon.cinema.theme.LocalKazePalette
import io.github.landwarderer.futon.core.model.MangaSourceInfo
import io.github.landwarderer.futon.core.model.getTitle
import io.github.landwarderer.futon.core.model.isNsfw
import io.github.landwarderer.futon.history.domain.model.MangaWithHistory
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaSource
import kotlin.math.roundToInt

@Composable
fun HomeCinemaTab(
	state: KazeCinemaHomeState,
	isPaperLight: Boolean,
	gridColumns: Int,
	bottomContentPadding: Dp,
	onToggleTheme: () -> Unit,
	onOpenSettings: () -> Unit,
	onOpenAbout: () -> Unit,
	onResumeManga: (Manga) -> Unit,
	onOpenDetails: (Manga) -> Unit,
	onQuickPeek: (Manga) -> Unit,
	onSelectSourceInBrowse: (MangaSource) -> Unit,
	onOpenCatalog: () -> Unit,
	onOpenExtensions: () -> Unit,
	onOpenDownloads: () -> Unit,
	onOpenHistory: () -> Unit,
	onOpenBookmarks: () -> Unit,
	onOpenLocal: () -> Unit,
	onOpenRandom: () -> Unit,
	onOpenLibraryTab: () -> Unit,
) {
	val p = LocalKazePalette.current

	LazyColumn(
		modifier = Modifier
			.fillMaxSize()
			.background(p.background),
		contentPadding = PaddingValues(bottom = bottomContentPadding),
		verticalArrangement = Arrangement.spacedBy(22.dp),
	) {
		// 1. Full-Bleed Edge-to-Edge Cinema Hero (ZERO Top AppBar!)
		item(key = "cinema_hero") {
			val hero = state.heroItem
			if (hero != null) {
				FullBleedContinueHero(
					item = hero,
					isPaperLight = isPaperLight,
					isRustActive = state.isRustActive,
					onToggleTheme = onToggleTheme,
					onOpenSettings = onOpenSettings,
					onOpenAbout = onOpenAbout,
					onResume = { onResumeManga(hero.manga) },
					onDetails = { onOpenDetails(hero.manga) },
				)
			} else {
				FullBleedWelcomeHero(
					state = state,
					isPaperLight = isPaperLight,
					onToggleTheme = onToggleTheme,
					onOpenSettings = onOpenSettings,
					onOpenAbout = onOpenAbout,
					onOpenHitomi = {
						state.hitomiSource?.let(onSelectSourceInBrowse) ?: onOpenCatalog()
					},
					onOpenCatalog = onOpenCatalog,
				)
			}
		}

		// 2. Pinned Sources Frosted Squircle Row
		if (state.quickSources.isNotEmpty()) {
			item(key = "pinned_sources") {
				Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
					CinemaSectionHeader(
						title = "Pinned Sources",
						actionText = "1,370+ Catalog →",
						onAction = onOpenCatalog,
					)
					LazyRow(
						contentPadding = PaddingValues(horizontal = 16.dp),
						horizontalArrangement = Arrangement.spacedBy(10.dp),
					) {
						items(state.quickSources.take(12), key = { it.mangaSource.name }) { info ->
							PinnedSourceSquircle(
								info = info,
								onClick = { onSelectSourceInBrowse(info.mangaSource) },
							)
						}
					}
				}
			}
		}

		// 3. Compact Power-Reader Utility Strip
		item(key = "utility_strip") {
			LazyRow(
				contentPadding = PaddingValues(horizontal = 16.dp),
				horizontalArrangement = Arrangement.spacedBy(8.dp),
			) {
				item(key = "u_ext") {
					CinemaGlassPill("Extensions", onClick = onOpenExtensions, leadingIcon = R.drawable.ic_extension_puzzle)
				}
				item(key = "u_dl") {
					CinemaGlassPill("Downloads", onClick = onOpenDownloads, leadingIcon = R.drawable.ic_download)
				}
				item(key = "u_hist") {
					CinemaGlassPill("History", onClick = onOpenHistory, leadingIcon = R.drawable.ic_history)
				}
				item(key = "u_local") {
					CinemaGlassPill("Local", onClick = onOpenLocal, leadingIcon = R.drawable.ic_storage)
				}
				item(key = "u_bm") {
					CinemaGlassPill("Bookmarks", onClick = onOpenBookmarks, leadingIcon = R.drawable.ic_bookmark)
				}
				item(key = "u_rnd") {
					CinemaGlassPill(
						text = if (state.isRandomLoading) "Rolling…" else "Random",
						onClick = onOpenRandom,
						leadingIcon = R.drawable.ic_dice,
					)
				}
			}
		}

		// 4. Jump Back In — High-Density Poster Grid
		if (state.recentHistory.isNotEmpty()) {
			item(key = "recent_hdr") {
				CinemaSectionHeader(
					title = "Jump Back In",
					actionText = "History →",
					onAction = onOpenHistory,
				)
			}
			val recentRows = state.recentHistory.take(gridColumns * 2).chunked(gridColumns)
			items(recentRows, key = { row -> "rec_${row.first().manga.id}" }) { row ->
				PosterGridRow(
					items = row.map { it.manga to it.history.percent },
					columns = gridColumns,
					onClick = onOpenDetails,
					onLongClick = onQuickPeek,
				)
			}
		}

		// 5. Library Favorites — High-Density Poster Grid
		if (state.favorites.isNotEmpty()) {
			item(key = "fav_hdr") {
				CinemaSectionHeader(
					title = "Your Library",
					actionText = "Open Library →",
					onAction = onOpenLibraryTab,
				)
			}
			val favRows = state.favorites.take(gridColumns * 3).chunked(gridColumns)
			items(favRows, key = { row -> "fav_${row.first().id}" }) { row ->
				PosterGridRow(
					items = row.map { it to null },
					columns = gridColumns,
					onClick = onOpenDetails,
					onLongClick = onQuickPeek,
				)
			}
		}
	}
}

@Composable
private fun FullBleedContinueHero(
	item: MangaWithHistory,
	isPaperLight: Boolean,
	isRustActive: Boolean,
	onToggleTheme: () -> Unit,
	onOpenSettings: () -> Unit,
	onOpenAbout: () -> Unit,
	onResume: () -> Unit,
	onDetails: () -> Unit,
) {
	val p = LocalKazePalette.current
	val context = LocalContext.current
	val view = LocalView.current
	val manga = item.manga
	val pct = (item.history.percent.coerceIn(0f, 1f) * 100f).roundToInt()

	Box(
		modifier = Modifier
			.fillMaxWidth()
			.height(392.dp),
	) {
		// Edge-to-edge full-bleed cover backdrop
		KazeCoverImage(
			url = manga.largeCoverUrl ?: manga.coverUrl,
			manga = manga,
			modifier = Modifier.fillMaxSize(),
		)
		// Smooth Cinema fade into OLED Black or Warm Washi Paper
		Box(
			modifier = Modifier
				.fillMaxSize()
				.background(
					Brush.verticalGradient(
						0.0f to p.heroScrimTop,
						0.45f to p.heroScrimMid,
						0.86f to p.heroScrimBottom.copy(alpha = 0.94f),
						1.0f to p.heroScrimBottom,
					),
				),
		)

		// Floating Minimal Top Corner Frosted Controls (NO Top AppBar!)
		HeroTopControls(
			isPaperLight = isPaperLight,
			isRustActive = isRustActive,
			onToggleTheme = onToggleTheme,
			onOpenAbout = onOpenAbout,
			onOpenSettings = onOpenSettings,
			modifier = Modifier
				.align(Alignment.TopCenter)
				.fillMaxWidth()
				.statusBarsPadding()
				.padding(horizontal = 14.dp, vertical = 8.dp),
		)

		// Bottom Overlaid Poster + Title + Glowing Crimson Resume Pill
		Row(
			modifier = Modifier
				.align(Alignment.BottomStart)
				.fillMaxWidth()
				.padding(horizontal = 16.dp, vertical = 12.dp),
			verticalAlignment = Alignment.Bottom,
			horizontalArrangement = Arrangement.spacedBy(14.dp),
		) {
			Box(
				modifier = Modifier
					.width(98.dp)
					.height(140.dp)
					.clip(RoundedCornerShape(16.dp))
					.border(1.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(16.dp))
					.clickable(onClick = onDetails),
			) {
				KazeCoverImage(
					url = manga.coverUrl,
					manga = manga,
					modifier = Modifier.fillMaxSize(),
				)
			}

			Column(
				modifier = Modifier.weight(1f),
				verticalArrangement = Arrangement.spacedBy(6.dp),
			) {
				Text(
					text = "CONTINUE READING",
					style = MaterialTheme.typography.labelSmall,
					color = p.accent,
				)
				Text(
					text = manga.title,
					style = MaterialTheme.typography.titleLarge,
					color = p.textPrimary,
					maxLines = 2,
					overflow = TextOverflow.Ellipsis,
				)
				Text(
					text = "${manga.source.getTitle(context)} · $pct% read",
					style = MaterialTheme.typography.bodySmall,
					color = p.textSecondary,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
				)
				LinearProgressIndicator(
					progress = { item.history.percent.coerceIn(0.03f, 1f) },
					modifier = Modifier
						.fillMaxWidth()
						.height(3.5.dp)
						.clip(RoundedCornerShape(99.dp)),
					color = p.accent,
					trackColor = p.textTertiary.copy(alpha = 0.28f),
				)
				Row(
					horizontalArrangement = Arrangement.spacedBy(8.dp),
					verticalAlignment = Alignment.CenterVertically,
					modifier = Modifier.padding(top = 4.dp),
				) {
					Button(
						onClick = {
							view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
							onResume()
						},
						shape = RoundedCornerShape(999.dp),
						colors = ButtonDefaults.buttonColors(
							containerColor = p.accent,
							contentColor = p.onAccent,
						),
						contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
						modifier = Modifier.height(44.dp),
					) {
						Icon(
							painter = painterResource(R.drawable.ic_play),
							contentDescription = null,
							modifier = Modifier.size(15.dp),
						)
						Spacer(Modifier.width(6.dp))
						Text("Resume", style = MaterialTheme.typography.labelLarge)
					}
					CinemaGlassPill(
						text = "Details",
						onClick = onDetails,
					)
				}
			}
		}
	}
}

@Composable
private fun FullBleedWelcomeHero(
	state: KazeCinemaHomeState,
	isPaperLight: Boolean,
	onToggleTheme: () -> Unit,
	onOpenSettings: () -> Unit,
	onOpenAbout: () -> Unit,
	onOpenHitomi: () -> Unit,
	onOpenCatalog: () -> Unit,
) {
	val p = LocalKazePalette.current
	val view = LocalView.current
	val bgBrush = if (isPaperLight) {
		Brush.verticalGradient(listOf(Color(0xFFEADBC8), Color(0xFFF2E9DC), p.background))
	} else {
		Brush.verticalGradient(listOf(Color(0xFF280B18), Color(0xFF101322), p.background))
	}

	Box(
		modifier = Modifier
			.fillMaxWidth()
			.background(bgBrush),
	) {
		Column(
			modifier = Modifier
				.fillMaxWidth()
				.statusBarsPadding()
				.padding(horizontal = 16.dp, vertical = 8.dp),
			verticalArrangement = Arrangement.spacedBy(16.dp),
		) {
			HeroTopControls(
				isPaperLight = isPaperLight,
				isRustActive = state.isRustActive,
				onToggleTheme = onToggleTheme,
				onOpenAbout = onOpenAbout,
				onOpenSettings = onOpenSettings,
				modifier = Modifier.fillMaxWidth(),
			)

			Column(
				modifier = Modifier.padding(top = 12.dp, bottom = 10.dp),
				verticalArrangement = Arrangement.spacedBy(10.dp),
			) {
				Text(
					text = "KAZE CINEMA GLASS",
					style = MaterialTheme.typography.labelSmall,
					color = p.accent,
				)
				Text(
					text = "Art-First Reading,\nPowered by Rust.",
					style = MaterialTheme.typography.headlineSmall.copy(fontSize = 28.sp, lineHeight = 34.sp),
					color = p.textPrimary,
				)
				Text(
					text = "1,370+ official Kotatsu-Redo sources & Mihon extensions. Swipe left/right between tabs, hold any cover to Quick-Peek, or tap the bottom orb to search.",
					style = MaterialTheme.typography.bodyMedium,
					color = p.textSecondary,
				)
				Row(
					horizontalArrangement = Arrangement.spacedBy(10.dp),
					modifier = Modifier.padding(top = 6.dp),
				) {
					Button(
						onClick = {
							view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
							onOpenHitomi()
						},
						shape = RoundedCornerShape(999.dp),
						colors = ButtonDefaults.buttonColors(
							containerColor = p.accent,
							contentColor = p.onAccent,
						),
						modifier = Modifier
							.weight(1f)
							.height(48.dp),
					) {
						Text(
							text = if (state.hitomiSource != null) "Browse Hitomi.La" else "Browse Sources",
							style = MaterialTheme.typography.labelLarge,
						)
					}
					OutlinedButton(
						onClick = {
							view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
							onOpenCatalog()
						},
						shape = RoundedCornerShape(999.dp),
						border = BorderStroke(1.dp, p.glassRimEdge),
						colors = ButtonDefaults.outlinedButtonColors(contentColor = p.textPrimary),
						modifier = Modifier
							.weight(1f)
							.height(48.dp),
					) {
						Text("All Sources", style = MaterialTheme.typography.labelLarge)
					}
				}
			}
		}
	}
}

@Composable
private fun HeroTopControls(
	isPaperLight: Boolean,
	isRustActive: Boolean,
	onToggleTheme: () -> Unit,
	onOpenAbout: () -> Unit,
	onOpenSettings: () -> Unit,
	modifier: Modifier = Modifier,
) {
	val p = LocalKazePalette.current
	Row(
		modifier = modifier,
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.SpaceBetween,
	) {
		CinemaGlassPill(
			text = if (isPaperLight) "Paper" else "OLED",
			leadingDotColor = if (isPaperLight) Color(0xFFD97706) else p.accent,
			onClick = onToggleTheme,
		)
		Row(
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(6.dp),
		) {
			if (isRustActive) {
				CinemaGlassPill(
					text = "RUST",
					leadingDotColor = p.success,
					onClick = onOpenAbout,
				)
			}
			CinemaGlassIconButton(
				iconRes = R.drawable.ic_settings,
				contentDescription = "Settings",
				onClick = onOpenSettings,
			)
		}
	}
}

@Composable
private fun PinnedSourceSquircle(
	info: MangaSourceInfo,
	onClick: () -> Unit,
) {
	val p = LocalKazePalette.current
	val context = LocalContext.current
	val title = remember(info.mangaSource.name) { info.mangaSource.getTitle(context) }
	val isNsfw = remember(info.mangaSource.name) { info.mangaSource.isNsfw() }
	val isHitomi = info.mangaSource.name == "HITOMILA"

	CinemaGlassSurface(
		modifier = Modifier
			.width(92.dp)
			.clickable(onClick = onClick),
		shape = RoundedCornerShape(20.dp),
		accentBorder = isHitomi,
	) {
		Column(
			horizontalAlignment = Alignment.CenterHorizontally,
			verticalArrangement = Arrangement.spacedBy(7.dp),
			modifier = Modifier
				.fillMaxWidth()
				.padding(horizontal = 8.dp, vertical = 11.dp),
		) {
			Box(contentAlignment = Alignment.TopEnd) {
				KazeFaviconImage(
					source = info.mangaSource,
					modifier = Modifier
						.size(44.dp)
						.clip(RoundedCornerShape(12.dp))
						.background(p.surfaceElevated),
				)
				if (isNsfw) {
					Box(
						modifier = Modifier
							.size(9.dp)
							.clip(CircleShape)
							.background(p.accent),
					)
				}
			}
			Text(
				text = title,
				style = MaterialTheme.typography.labelMedium,
				color = p.textPrimary,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
			)
		}
	}
}

@Composable
private fun CinemaSectionHeader(
	title: String,
	actionText: String,
	onAction: () -> Unit,
) {
	val p = LocalKazePalette.current
	Row(
		modifier = Modifier
			.fillMaxWidth()
			.padding(horizontal = 16.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.SpaceBetween,
	) {
		Text(
			text = title,
			style = MaterialTheme.typography.titleMedium,
			color = p.textPrimary,
		)
		Text(
			text = actionText,
			style = MaterialTheme.typography.labelLarge,
			color = p.accent,
			modifier = Modifier
				.clip(RoundedCornerShape(8.dp))
				.clickable(onClick = onAction)
				.padding(horizontal = 6.dp, vertical = 4.dp),
		)
	}
}

@Composable
private fun PosterGridRow(
	items: List<Pair<Manga, Float?>>,
	columns: Int,
	onClick: (Manga) -> Unit,
	onLongClick: (Manga) -> Unit,
) {
	Row(
		modifier = Modifier
			.fillMaxWidth()
			.padding(horizontal = 12.dp),
		horizontalArrangement = Arrangement.spacedBy(8.dp),
	) {
		for (i in 0 until columns) {
			val entry = items.getOrNull(i)
			if (entry != null) {
				val (manga, progress) = entry
				CinemaCoverCard(
					manga = manga,
					progress = progress,
					onClick = { onClick(manga) },
					onLongClick = { onLongClick(manga) },
					modifier = Modifier.weight(1f),
				)
			} else {
				Spacer(Modifier.weight(1f))
			}
		}
	}
}
