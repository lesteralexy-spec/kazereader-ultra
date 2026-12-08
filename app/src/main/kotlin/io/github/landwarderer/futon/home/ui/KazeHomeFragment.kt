package io.github.landwarderer.futon.home.ui

import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import dagger.hilt.android.AndroidEntryPoint
import io.github.landwarderer.futon.core.model.LocalMangaSource
import io.github.landwarderer.futon.core.model.LocalNovelSource
import io.github.landwarderer.futon.core.model.MangaSourceInfo
import io.github.landwarderer.futon.core.model.getTitle
import io.github.landwarderer.futon.core.model.isNsfw
import io.github.landwarderer.futon.core.nav.router
import io.github.landwarderer.futon.core.ui.image.FaviconView
import io.github.landwarderer.futon.core.util.ext.observeEvent
import io.github.landwarderer.futon.history.domain.model.MangaWithHistory
import io.github.landwarderer.futon.image.ui.CoverImageView
import kotlinx.coroutines.flow.MutableStateFlow
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaSource
import kotlin.math.roundToInt

private val ObsidianBg = Color(0xFF090A0F)
private val ObsidianCard = Color(0xFF131622)
private val ObsidianCardHigh = Color(0xFF1A1E2E)
private val ObsidianRim = Color(0xFF282F47)
private val CrimsonPrimary = Color(0xFFFF4263)
private val CrimsonGlow = Color(0x38FF4263)
private val IndigoAccent = Color(0xFF818CF8)
private val TextPrimary = Color(0xFFF3F5FA)
private val TextSecondary = Color(0xFF9AA3B8)

@AndroidEntryPoint
class KazeHomeFragment : Fragment() {

	private val viewModel by viewModels<KazeHomeViewModel>()
	private val bottomInsetDp = MutableStateFlow(96)

	override fun onCreateView(
		inflater: LayoutInflater,
		container: ViewGroup?,
		savedInstanceState: Bundle?,
	): View {
		return ComposeView(requireContext()).apply {
			setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
			ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
				val sys = insets.getInsets(WindowInsetsCompat.Type.systemBars())
				val density = resources.displayMetrics.density
				bottomInsetDp.value = ((sys.bottom / density).roundToInt() + 92).coerceAtLeast(96)
				insets
			}
			setContent {
				val state by viewModel.uiState.collectAsState()
				val bottomPad by bottomInsetDp.collectAsState()
				KazeStudioDashboardScreen(
					state = state,
					bottomPaddingDp = bottomPad,
					onResumeManga = { router.openReader(it) },
					onOpenDetails = { router.openDetails(it) },
					onOpenSource = { source ->
						router.openList(source, null, null, source.getTitle(requireContext()))
					},
					onOpenCatalog = { router.openSourcesCatalog() },
					onOpenDownloads = { router.openDownloads() },
					onOpenHistory = { router.openHistory() },
					onOpenFavorites = { router.openFavorites() },
					onOpenBookmarks = { router.openBookmarks() },
					onOpenLocal = {
						val local = if (state.isNovelMode) LocalNovelSource else LocalMangaSource
						router.openList(local, null, null)
					},
					onOpenExtensions = { router.openExtensionDownloader() },
					onOpenRandom = { viewModel.openRandom() },
					onOpenAbout = { router.openAboutSettings() },
				)
			}
		}
	}

	override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
		super.onViewCreated(view, savedInstanceState)
		viewModel.onOpenManga.observeEvent(viewLifecycleOwner) { manga ->
			router.openDetails(manga)
		}
	}
}

@Composable
private fun KazeStudioDashboardScreen(
	state: KazeHomeUiState,
	bottomPaddingDp: Int,
	onResumeManga: (Manga) -> Unit,
	onOpenDetails: (Manga) -> Unit,
	onOpenSource: (MangaSource) -> Unit,
	onOpenCatalog: () -> Unit,
	onOpenDownloads: () -> Unit,
	onOpenHistory: () -> Unit,
	onOpenFavorites: () -> Unit,
	onOpenBookmarks: () -> Unit,
	onOpenLocal: () -> Unit,
	onOpenExtensions: () -> Unit,
	onOpenRandom: () -> Unit,
	onOpenAbout: () -> Unit,
) {
	Box(
		modifier = Modifier
			.fillMaxSize()
			.background(
				Brush.verticalGradient(
					colors = listOf(Color(0xFF140B14), ObsidianBg, ObsidianBg),
					startY = 0f,
					endY = 620f,
				),
			),
	) {
		LazyColumn(
			modifier = Modifier.fillMaxSize(),
			contentPadding = PaddingValues(top = 10.dp, bottom = bottomPaddingDp.dp),
			verticalArrangement = Arrangement.spacedBy(22.dp),
		) {
			// 1. Hero Continue Reading Banner OR Kaze Studio Launchpad
			item(key = "hero") {
				val hero = state.heroItem
				if (hero != null) {
					HeroContinueCard(
						item = hero,
						onResume = { onResumeManga(hero.manga) },
						onOpenDetails = { onOpenDetails(hero.manga) },
					)
				} else {
					HeroWelcomeCard(
						state = state,
						onOpenHitomi = { state.hitomiSource?.let(onOpenSource) ?: onOpenCatalog() },
						onOpenCatalog = onOpenCatalog,
						onOpenAbout = onOpenAbout,
					)
				}
			}

			// 2. Quick-Action Glass Pill Rail
			item(key = "quick_actions") {
				QuickActionsRail(
					isRandomLoading = state.isRandomLoading,
					onCatalog = onOpenCatalog,
					onDownloads = onOpenDownloads,
					onHistory = onOpenHistory,
					onLocal = onOpenLocal,
					onBookmarks = onOpenBookmarks,
					onExtensions = onOpenExtensions,
					onRandom = onOpenRandom,
				)
			}

			// 3. Quick Sources Carousel (Pinned Hitomi.La & Top Sources)
			if (state.quickSources.isNotEmpty()) {
				item(key = "quick_sources") {
					Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
						SectionHeader(
							title = "Quick Sources",
							actionLabel = "Catalog →",
							onAction = onOpenCatalog,
						)
						LazyRow(
							contentPadding = PaddingValues(horizontal = 16.dp),
							horizontalArrangement = Arrangement.spacedBy(10.dp),
						) {
							items(state.quickSources, key = { it.mangaSource.name }) { info ->
								QuickSourceCard(
									info = info,
									onClick = { onOpenSource(info.mangaSource) },
								)
							}
							item(key = "add_source") {
								AddMoreSourcesCard(onClick = onOpenCatalog)
							}
						}
					}
				}
			}

			// 4. Jump Back In (Recent Reading Poster Carousel)
			if (state.recentHistory.isNotEmpty()) {
				item(key = "recent_history") {
					Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
						SectionHeader(
							title = "Jump Back In",
							actionLabel = "History →",
							onAction = onOpenHistory,
						)
						LazyRow(
							contentPadding = PaddingValues(horizontal = 16.dp),
							horizontalArrangement = Arrangement.spacedBy(12.dp),
						) {
							items(state.recentHistory, key = { it.manga.id }) { item ->
								PosterCarouselCard(
									manga = item.manga,
									progress = item.history.percent.takeIf { it > 0f },
									onClick = { onOpenDetails(item.manga) },
								)
							}
						}
					}
				}
			}

			// 5. Library Favorites Poster Carousel
			if (state.favorites.isNotEmpty()) {
				item(key = "favorites") {
					Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
						SectionHeader(
							title = "Library Favorites",
							actionLabel = "See All →",
							onAction = onOpenFavorites,
						)
						LazyRow(
							contentPadding = PaddingValues(horizontal = 16.dp),
							horizontalArrangement = Arrangement.spacedBy(12.dp),
						) {
							items(state.favorites, key = { it.id }) { manga ->
								PosterCarouselCard(
									manga = manga,
									progress = null,
									onClick = { onOpenDetails(manga) },
								)
							}
						}
					}
				}
			}
		}
	}
}

@Composable
private fun HeroContinueCard(
	item: MangaWithHistory,
	onResume: () -> Unit,
	onOpenDetails: () -> Unit,
) {
	val context = LocalContext.current
	val view = LocalView.current
	val manga = item.manga
	val pct = (item.history.percent.coerceIn(0f, 1f) * 100f).roundToInt()
	val interaction = remember { MutableInteractionSource() }
	val pressed by interaction.collectIsPressedAsState()
	val scale by animateFloatAsState(
		targetValue = if (pressed) 0.985f else 1f,
		animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
		label = "heroScale",
	)

	Surface(
		modifier = Modifier
			.fillMaxWidth()
			.padding(horizontal = 16.dp)
			.height(216.dp)
			.scale(scale)
			.clickable(interactionSource = interaction, indication = null) {
				view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
				onOpenDetails()
			},
		shape = RoundedCornerShape(24.dp),
		color = ObsidianCard,
		border = BorderStroke(1.dp, ObsidianRim),
	) {
		Box(modifier = Modifier.fillMaxSize()) {
			// Full-bleed atmospheric backdrop
			KazeCoverImage(
				url = manga.largeCoverUrl ?: manga.coverUrl,
				manga = manga,
				modifier = Modifier.fillMaxSize(),
				alpha = 0.34f,
			)
			Box(
				modifier = Modifier
					.fillMaxSize()
					.background(
						Brush.horizontalGradient(
							colors = listOf(
								Color(0xE8090A0F),
								Color(0xCC0D101B),
								Color(0x99160A14),
							),
						),
					),
			)
			Row(
				modifier = Modifier
					.fillMaxSize()
					.padding(16.dp),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(16.dp),
			) {
				// Crisp elevated cover poster
				Box(
					modifier = Modifier
						.width(104.dp)
						.height(152.dp)
						.clip(RoundedCornerShape(14.dp))
						.border(1.dp, Color(0x44FFFFFF), RoundedCornerShape(14.dp))
						.background(ObsidianCardHigh),
				) {
					KazeCoverImage(
						url = manga.coverUrl,
						manga = manga,
						modifier = Modifier.fillMaxSize(),
					)
				}

				Column(
					modifier = Modifier
						.weight(1f)
						.height(152.dp),
					verticalArrangement = Arrangement.SpaceBetween,
				) {
					Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
						Row(
							verticalAlignment = Alignment.CenterVertically,
							horizontalArrangement = Arrangement.spacedBy(6.dp),
						) {
							Box(
								modifier = Modifier
									.size(6.dp)
									.clip(CircleShape)
									.background(CrimsonPrimary),
							)
							Text(
								text = "CONTINUE READING",
								color = CrimsonPrimary,
								fontSize = 10.sp,
								fontWeight = FontWeight.Bold,
								letterSpacing = 1.2.sp,
							)
						}
						Text(
							text = manga.title,
							color = TextPrimary,
							fontSize = 18.sp,
							fontWeight = FontWeight.Bold,
							lineHeight = 22.sp,
							maxLines = 2,
							overflow = TextOverflow.Ellipsis,
						)
						Text(
							text = "${manga.source.getTitle(context)} · $pct% read",
							color = TextSecondary,
							fontSize = 12.sp,
							maxLines = 1,
							overflow = TextOverflow.Ellipsis,
						)
					}

					Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
						LinearProgressIndicator(
							progress = { item.history.percent.coerceIn(0.03f, 1f) },
							modifier = Modifier
								.fillMaxWidth()
								.height(4.dp)
								.clip(RoundedCornerShape(99.dp)),
							color = CrimsonPrimary,
							trackColor = Color(0x33FFFFFF),
						)
						Button(
							onClick = {
								view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
								onResume()
							},
							shape = RoundedCornerShape(14.dp),
							colors = ButtonDefaults.buttonColors(
								containerColor = CrimsonPrimary,
								contentColor = Color.White,
							),
							contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
							modifier = Modifier.height(38.dp),
						) {
							Text(
								text = "▶  Resume",
								fontSize = 13.sp,
								fontWeight = FontWeight.SemiBold,
							)
						}
					}
				}
			}
		}
	}
}

@Composable
private fun HeroWelcomeCard(
	state: KazeHomeUiState,
	onOpenHitomi: () -> Unit,
	onOpenCatalog: () -> Unit,
	onOpenAbout: () -> Unit,
) {
	val view = LocalView.current
	Surface(
		modifier = Modifier
			.fillMaxWidth()
			.padding(horizontal = 16.dp),
		shape = RoundedCornerShape(24.dp),
		color = ObsidianCard,
		border = BorderStroke(1.dp, ObsidianRim),
	) {
		Box(
			modifier = Modifier
				.fillMaxWidth()
				.background(
					Brush.linearGradient(
						colors = listOf(Color(0xFF1F0C18), Color(0xFF121526), Color(0xFF0E1019)),
					),
				)
				.padding(20.dp),
		) {
			Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
				Row(
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.spacedBy(8.dp),
					modifier = Modifier
						.clip(RoundedCornerShape(999.dp))
						.background(CrimsonGlow)
						.border(1.dp, Color(0x66FF4263), RoundedCornerShape(999.dp))
						.clickable { onOpenAbout() }
						.padding(horizontal = 10.dp, vertical = 4.dp),
				) {
					Box(
						modifier = Modifier
							.size(7.dp)
							.clip(CircleShape)
							.background(if (state.isRustActive) Color(0xFF34D399) else CrimsonPrimary),
					)
					Text(
						text = if (state.isRustActive) "RUST JNI ACTIVE · ${state.rustEngineVersion}" else "KAZE STUDIO",
						color = TextPrimary,
						fontSize = 10.sp,
						fontWeight = FontWeight.Bold,
						letterSpacing = 0.8.sp,
					)
				}
				Text(
					text = "Your Ultra-Fast Reading Studio",
					color = TextPrimary,
					fontSize = 22.sp,
					fontWeight = FontWeight.ExtraBold,
					lineHeight = 27.sp,
				)
				Text(
					text = "1,370+ official Kotatsu-Redo sources + Mihon extensions, powered by native Rust HTTP/2 & zero-GC image decoding.",
					color = TextSecondary,
					fontSize = 13.sp,
					lineHeight = 18.sp,
				)
				Row(
					horizontalArrangement = Arrangement.spacedBy(10.dp),
					modifier = Modifier.padding(top = 4.dp),
				) {
					Button(
						onClick = {
							view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
							onOpenHitomi()
						},
						shape = RoundedCornerShape(14.dp),
						colors = ButtonDefaults.buttonColors(
							containerColor = CrimsonPrimary,
							contentColor = Color.White,
						),
						modifier = Modifier.weight(1f),
					) {
						Text(
							text = if (state.hitomiSource != null) "Open Hitomi.La" else "Browse Sources",
							fontWeight = FontWeight.SemiBold,
							fontSize = 13.sp,
						)
					}
					OutlinedButton(
						onClick = {
							view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
							onOpenCatalog()
						},
						shape = RoundedCornerShape(14.dp),
						border = BorderStroke(1.dp, ObsidianRim),
						colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
						modifier = Modifier.weight(1f),
					) {
						Text(
							text = "All Sources",
							fontWeight = FontWeight.Medium,
							fontSize = 13.sp,
						)
					}
				}
			}
		}
	}
}

@Composable
private fun QuickActionsRail(
	isRandomLoading: Boolean,
	onCatalog: () -> Unit,
	onDownloads: () -> Unit,
	onHistory: () -> Unit,
	onLocal: () -> Unit,
	onBookmarks: () -> Unit,
	onExtensions: () -> Unit,
	onRandom: () -> Unit,
) {
	val actions = listOf(
		Triple("Catalog", CrimsonPrimary, onCatalog),
		Triple("Extensions", IndigoAccent, onExtensions),
		Triple("History", TextPrimary, onHistory),
		Triple("Downloads", TextPrimary, onDownloads),
		Triple("Local", TextPrimary, onLocal),
		Triple("Bookmarks", TextPrimary, onBookmarks),
		Triple(if (isRandomLoading) "Rolling…" else "Random", CrimsonPrimary, onRandom),
	)
	LazyRow(
		contentPadding = PaddingValues(horizontal = 16.dp),
		horizontalArrangement = Arrangement.spacedBy(8.dp),
	) {
		items(actions, key = { it.first }) { (label, accent, action) ->
			GlassPillButton(label = label, accent = accent, onClick = action)
		}
	}
}

@Composable
private fun GlassPillButton(
	label: String,
	accent: Color,
	onClick: () -> Unit,
) {
	val view = LocalView.current
	val interaction = remember { MutableInteractionSource() }
	val pressed by interaction.collectIsPressedAsState()
	val scale by animateFloatAsState(
		targetValue = if (pressed) 0.94f else 1f,
		animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
		label = "pillScale",
	)
	Surface(
		modifier = Modifier
			.scale(scale)
			.clickable(interactionSource = interaction, indication = null) {
				view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
				onClick()
			},
		shape = RoundedCornerShape(999.dp),
		color = ObsidianCardHigh,
		border = BorderStroke(1.dp, ObsidianRim),
	) {
		Row(
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(6.dp),
			modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
		) {
			Box(
				modifier = Modifier
					.size(6.dp)
					.clip(CircleShape)
					.background(accent),
			)
			Text(
				text = label,
				color = TextPrimary,
				fontSize = 13.sp,
				fontWeight = FontWeight.Medium,
			)
		}
	}
}

@Composable
private fun SectionHeader(
	title: String,
	actionLabel: String,
	onAction: () -> Unit,
) {
	Row(
		modifier = Modifier
			.fillMaxWidth()
			.padding(horizontal = 18.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.SpaceBetween,
	) {
		Text(
			text = title,
			color = TextPrimary,
			fontSize = 17.sp,
			fontWeight = FontWeight.Bold,
			letterSpacing = (-0.2).sp,
		)
		Text(
			text = actionLabel,
			color = CrimsonPrimary,
			fontSize = 13.sp,
			fontWeight = FontWeight.SemiBold,
			modifier = Modifier
				.clip(RoundedCornerShape(8.dp))
				.clickable(onClick = onAction)
				.padding(horizontal = 6.dp, vertical = 3.dp),
		)
	}
}

@Composable
private fun QuickSourceCard(
	info: MangaSourceInfo,
	onClick: () -> Unit,
) {
	val context = LocalContext.current
	val view = LocalView.current
	val title = remember(info.mangaSource.name) { info.mangaSource.getTitle(context) }
	val isNsfw = remember(info.mangaSource.name) { info.mangaSource.isNsfw() }
	val interaction = remember { MutableInteractionSource() }
	val pressed by interaction.collectIsPressedAsState()
	val scale by animateFloatAsState(
		targetValue = if (pressed) 0.94f else 1f,
		animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
		label = "srcScale",
	)

	Surface(
		modifier = Modifier
			.width(106.dp)
			.scale(scale)
			.clickable(interactionSource = interaction, indication = null) {
				view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
				onClick()
			},
		shape = RoundedCornerShape(18.dp),
		color = ObsidianCard,
		border = BorderStroke(
			width = 1.dp,
			color = if (info.mangaSource.name == "HITOMILA") Color(0x77FF4263) else ObsidianRim,
		),
	) {
		Column(
			horizontalAlignment = Alignment.CenterHorizontally,
			verticalArrangement = Arrangement.spacedBy(8.dp),
			modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
		) {
			Box(contentAlignment = Alignment.TopEnd) {
				AndroidView(
					factory = { ctx ->
						FaviconView(ctx).apply {
							scaleType = ImageView.ScaleType.FIT_CENTER
						}
					},
					update = { fav ->
						fav.setImageAsync(info.mangaSource)
					},
					modifier = Modifier
						.size(48.dp)
						.clip(RoundedCornerShape(12.dp))
						.background(ObsidianCardHigh),
				)
				if (isNsfw) {
					Text(
						text = "18+",
						color = Color.White,
						fontSize = 8.sp,
						fontWeight = FontWeight.Bold,
						modifier = Modifier
							.clip(RoundedCornerShape(6.dp))
							.background(CrimsonPrimary)
							.padding(horizontal = 4.dp, vertical = 1.dp),
					)
				}
			}
			Text(
				text = title,
				color = TextPrimary,
				fontSize = 12.sp,
				fontWeight = FontWeight.SemiBold,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
			)
		}
	}
}

@Composable
private fun AddMoreSourcesCard(onClick: () -> Unit) {
	Surface(
		modifier = Modifier
			.width(96.dp)
			.height(100.dp)
			.clickable(onClick = onClick),
		shape = RoundedCornerShape(18.dp),
		color = Color(0x18FF4263),
		border = BorderStroke(1.dp, Color(0x55FF4263)),
	) {
		Column(
			horizontalAlignment = Alignment.CenterHorizontally,
			verticalArrangement = Arrangement.Center,
			modifier = Modifier.fillMaxSize(),
		) {
			Text(
				text = "+",
				color = CrimsonPrimary,
				fontSize = 26.sp,
				fontWeight = FontWeight.Light,
			)
			Text(
				text = "Add More",
				color = TextPrimary,
				fontSize = 11.sp,
				fontWeight = FontWeight.SemiBold,
			)
		}
	}
}

@Composable
private fun PosterCarouselCard(
	manga: Manga,
	progress: Float?,
	onClick: () -> Unit,
) {
	val view = LocalView.current
	val interaction = remember { MutableInteractionSource() }
	val pressed by interaction.collectIsPressedAsState()
	val scale by animateFloatAsState(
		targetValue = if (pressed) 0.95f else 1f,
		animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
		label = "posterScale",
	)

	Surface(
		modifier = Modifier
			.width(122.dp)
			.height(176.dp)
			.scale(scale)
			.clickable(interactionSource = interaction, indication = null) {
				view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
				onClick()
			},
		shape = RoundedCornerShape(16.dp),
		color = ObsidianCard,
		border = BorderStroke(1.dp, ObsidianRim),
	) {
		Box(modifier = Modifier.fillMaxSize()) {
			KazeCoverImage(
				url = manga.coverUrl,
				manga = manga,
				modifier = Modifier.fillMaxSize(),
			)
			Box(
				modifier = Modifier
					.fillMaxWidth()
					.height(92.dp)
					.align(Alignment.BottomCenter)
					.background(
						Brush.verticalGradient(
							colors = listOf(Color.Transparent, Color(0xCC090A0F), Color(0xF5090A0F)),
						),
					),
			)
			Column(
				modifier = Modifier
					.fillMaxWidth()
					.align(Alignment.BottomStart)
					.padding(horizontal = 9.dp, vertical = 8.dp),
				verticalArrangement = Arrangement.spacedBy(5.dp),
			) {
				Text(
					text = manga.title,
					color = Color.White,
					fontSize = 12.sp,
					fontWeight = FontWeight.SemiBold,
					lineHeight = 15.sp,
					maxLines = 2,
					overflow = TextOverflow.Ellipsis,
				)
				if (progress != null) {
					LinearProgressIndicator(
						progress = { progress.coerceIn(0.05f, 1f) },
						modifier = Modifier
							.fillMaxWidth()
							.height(3.dp)
							.clip(RoundedCornerShape(99.dp)),
						color = CrimsonPrimary,
						trackColor = Color(0x33FFFFFF),
					)
				}
			}
		}
	}
}

@Composable
private fun KazeCoverImage(
	url: String?,
	manga: Manga,
	modifier: Modifier = Modifier,
	alpha: Float = 1f,
) {
	AndroidView(
		factory = { ctx ->
			CoverImageView(ctx).apply {
				scaleType = ImageView.ScaleType.CENTER_CROP
				this.alpha = alpha
			}
		},
		update = { view ->
			view.alpha = alpha
			view.setImageAsync(url, manga)
		},
		modifier = modifier,
	)
}
