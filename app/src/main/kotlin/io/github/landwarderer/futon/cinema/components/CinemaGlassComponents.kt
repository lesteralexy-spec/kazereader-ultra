package io.github.landwarderer.futon.cinema.components

import android.view.HapticFeedbackConstants
import android.widget.ImageView
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.landwarderer.futon.R
import io.github.landwarderer.futon.cinema.theme.LocalKazePalette
import io.github.landwarderer.futon.core.model.MangaSourceInfo
import io.github.landwarderer.futon.core.model.getTitle
import io.github.landwarderer.futon.core.model.isNsfw
import io.github.landwarderer.futon.core.ui.image.FaviconView
import io.github.landwarderer.futon.image.ui.CoverImageView
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaSource

/**
 * Reusable Cinema Glass frosted surface with specular top-to-bottom rim highlight.
 * Uses high-legibility translucent opacity (>=80%) per NN/g glassmorphism accessibility guidance.
 */
@Composable
fun CinemaGlassSurface(
	modifier: Modifier = Modifier,
	shape: Shape = RoundedCornerShape(999.dp),
	strong: Boolean = false,
	accentBorder: Boolean = false,
	content: @Composable BoxScope.() -> Unit,
) {
	val p = LocalKazePalette.current
	val borderBrush = if (accentBorder) {
		Brush.verticalGradient(listOf(p.accent.copy(alpha = 0.85f), p.accent.copy(alpha = 0.35f)))
	} else {
		Brush.verticalGradient(listOf(p.glassRimTop, p.glassRimEdge))
	}
	Box(
		modifier = modifier
			.clip(shape)
			.background(if (strong) p.glassStrongFill else p.glassFill)
			.border(1.dp, borderBrush, shape),
		content = content,
	)
}

/**
 * Interactive tactile Cinema Glass pill with spring press animation & clock-tick haptics.
 */
@Composable
fun CinemaGlassPill(
	text: String,
	onClick: () -> Unit,
	modifier: Modifier = Modifier,
	selected: Boolean = false,
	leadingDotColor: Color? = null,
	@DrawableRes leadingIcon: Int? = null,
) {
	val p = LocalKazePalette.current
	val view = LocalView.current
	val interaction = remember { MutableInteractionSource() }
	val pressed by interaction.collectIsPressedAsState()
	val scale by animateFloatAsState(
		targetValue = if (pressed) 0.94f else 1f,
		animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
		label = "pillScale",
	)

	val bgColor = if (selected) p.accent else p.glassFill
	val fgColor = if (selected) p.onAccent else p.textPrimary
	val borderBrush = if (selected) {
		Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.42f), p.accent))
	} else {
		Brush.verticalGradient(listOf(p.glassRimTop, p.glassRimEdge))
	}

	Row(
		modifier = modifier
			.scale(scale)
			.heightIn(min = 38.dp)
			.clip(RoundedCornerShape(999.dp))
			.background(bgColor)
			.border(1.dp, borderBrush, RoundedCornerShape(999.dp))
			.clickable(interactionSource = interaction, indication = null) {
				view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
				onClick()
			}
			.padding(horizontal = 14.dp, vertical = 8.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(6.dp),
	) {
		if (leadingDotColor != null) {
			Box(
				modifier = Modifier
					.size(6.dp)
					.clip(CircleShape)
					.background(if (selected) Color.White else leadingDotColor),
			)
		}
		if (leadingIcon != null) {
			Icon(
				painter = painterResource(leadingIcon),
				contentDescription = null,
				tint = fgColor,
				modifier = Modifier.size(15.dp),
			)
		}
		Text(
			text = text,
			style = MaterialTheme.typography.labelLarge,
			color = fgColor,
			maxLines = 1,
			overflow = TextOverflow.Ellipsis,
		)
	}
}

/**
 * Circular frosted icon button adhering to M3 >= 48dp minimum touch target size.
 */
@Composable
fun CinemaGlassIconButton(
	@DrawableRes iconRes: Int,
	contentDescription: String,
	onClick: () -> Unit,
	modifier: Modifier = Modifier,
	size: Dp = 44.dp,
	accent: Boolean = false,
	tint: Color? = null,
) {
	val p = LocalKazePalette.current
	val view = LocalView.current
	val interaction = remember { MutableInteractionSource() }
	val pressed by interaction.collectIsPressedAsState()
	val scale by animateFloatAsState(
		targetValue = if (pressed) 0.90f else 1f,
		animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
		label = "iconBtnScale",
	)

	Box(
		modifier = modifier
			.size(48.dp)
			.scale(scale)
			.clickable(interactionSource = interaction, indication = null) {
				view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
				onClick()
			},
		contentAlignment = Alignment.Center,
	) {
		CinemaGlassSurface(
			modifier = Modifier.size(size),
			shape = CircleShape,
			strong = true,
			accentBorder = accent,
		) {
			Icon(
				painter = painterResource(iconRes),
				contentDescription = contentDescription,
				tint = tint ?: if (accent) p.accent else p.textPrimary,
				modifier = Modifier
					.size(20.dp)
					.align(Alignment.Center),
			)
		}
	}
}

/**
 * Edge-to-edge top status bar protection scrim matching the active theme background
 * per Android Developers Edge-to-Edge guidelines (prevents icon clash over scrolling covers).
 */
@Composable
fun CinemaStatusBarScrim(modifier: Modifier = Modifier) {
	val p = LocalKazePalette.current
	Box(
		modifier = modifier
			.fillMaxWidth()
			.statusBarsPadding()
			.height(22.dp)
			.background(
				Brush.verticalGradient(
					colors = listOf(p.background.copy(alpha = 0.72f), Color.Transparent),
				),
			),
	)
}

/**
 * Memoized Coil CoverImageView wrapper that preserves Referer headers & AVIF decoding.
 */
@Composable
fun KazeCoverImage(
	url: String?,
	manga: Manga,
	modifier: Modifier = Modifier,
	alpha: Float = 1f,
) {
	val key = "${manga.id}:$url"
	AndroidView(
		factory = { ctx ->
			CoverImageView(ctx).apply {
				scaleType = ImageView.ScaleType.CENTER_CROP
				this.alpha = alpha
			}
		},
		update = { view ->
			view.alpha = alpha
			if (view.tag != key) {
				view.tag = key
				view.setImageAsync(url, manga)
			}
		},
		modifier = modifier,
	)
}

/**
 * Memoized Coil FaviconView wrapper for source tiles & chips.
 */
@Composable
fun KazeFaviconImage(
	source: MangaSource,
	modifier: Modifier = Modifier,
) {
	AndroidView(
		factory = { ctx ->
			FaviconView(ctx).apply {
				scaleType = ImageView.ScaleType.FIT_CENTER
			}
		},
		update = { view ->
			if (view.tag != source.name) {
				view.tag = source.name
				view.setImageAsync(source)
			}
		},
		modifier = modifier,
	)
}

/**
 * Full-bleed high-density 13:18 Cinema Glass poster cover card.
 * Supports tap (open details / toggle batch) AND long-press (Quick-Peek preview or batch select).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CinemaCoverCard(
	manga: Manga,
	onClick: () -> Unit,
	onLongClick: () -> Unit,
	modifier: Modifier = Modifier,
	badgeText: String? = null,
	badgeAccent: Boolean = false,
	progress: Float? = null,
	isBatchMode: Boolean = false,
	isSelected: Boolean = false,
) {
	val p = LocalKazePalette.current
	val view = LocalView.current
	val interaction = remember { MutableInteractionSource() }
	val pressed by interaction.collectIsPressedAsState()
	val scale by animateFloatAsState(
		targetValue = if (pressed) 0.95f else 1f,
		animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
		label = "coverScale",
	)
	val shape = RoundedCornerShape(14.dp)

	Box(
		modifier = modifier
			.fillMaxWidth()
			.aspectRatio(13f / 18f)
			.scale(scale)
			.clip(shape)
			.background(p.surface)
			.border(
				width = if (isSelected) 2.dp else 1.dp,
				color = if (isSelected) p.accent else p.glassRimEdge,
				shape = shape,
			)
			.combinedClickable(
				interactionSource = interaction,
				indication = null,
				onClick = {
					view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
					onClick()
				},
				onLongClick = {
					view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
					onLongClick()
				},
			),
	) {
		KazeCoverImage(
			url = manga.coverUrl,
			manga = manga,
			modifier = Modifier.fillMaxSize(),
		)

		// Bottom readability scrim
		Box(
			modifier = Modifier
				.fillMaxWidth()
				.height(84.dp)
				.align(Alignment.BottomCenter)
				.background(
					Brush.verticalGradient(
						colors = listOf(Color.Transparent, Color(0xCC050608), Color(0xF5050608)),
					),
				),
		)

		// Top-left frosted badge (unread count, NSFW, or rating)
		if (!badgeText.isNullOrBlank()) {
			Box(
				modifier = Modifier
					.align(Alignment.TopStart)
					.padding(6.dp)
					.clip(RoundedCornerShape(7.dp))
					.background(if (badgeAccent) p.accent else p.badgeBg)
					.padding(horizontal = 6.dp, vertical = 2.dp),
			) {
				Text(
					text = badgeText,
					style = MaterialTheme.typography.labelSmall,
					color = Color.White,
					maxLines = 1,
				)
			}
		}

		// Top-right selection badge in batch mode
		if (isBatchMode) {
			Box(
				modifier = Modifier
					.align(Alignment.TopEnd)
					.padding(6.dp)
					.size(22.dp)
					.clip(CircleShape)
					.background(if (isSelected) p.accent else Color(0xA6080A10))
					.border(1.dp, Color.White.copy(alpha = 0.65f), CircleShape),
				contentAlignment = Alignment.Center,
			) {
				if (isSelected) {
					Icon(
						painter = painterResource(R.drawable.ic_check),
						contentDescription = null,
						tint = Color.White,
						modifier = Modifier.size(13.dp),
					)
				}
			}
		}

		// Bottom title + optional progress bar
		Column(
			modifier = Modifier
				.fillMaxWidth()
				.align(Alignment.BottomStart)
				.padding(horizontal = 8.dp, vertical = 7.dp),
			verticalArrangement = Arrangement.spacedBy(4.dp),
		) {
			Text(
				text = manga.title,
				color = Color.White,
				fontSize = 11.5.sp,
				fontWeight = FontWeight.SemiBold,
				lineHeight = 14.sp,
				maxLines = 2,
				overflow = TextOverflow.Ellipsis,
			)
			if (progress != null && progress > 0f) {
				LinearProgressIndicator(
					progress = { progress.coerceIn(0.04f, 1f) },
					modifier = Modifier
						.fillMaxWidth()
						.height(3.dp)
						.clip(RoundedCornerShape(99.dp)),
					color = p.accent,
					trackColor = Color.White.copy(alpha = 0.24f),
				)
			}
		}
	}
}

/**
 * Universal Bottom-First Thumb-Zone Chrome:
 * 1) Instant swipeable Source Switcher glass pills
 * 2) Floating Liquid-Glass 4-Tab Dock + Detached Glowing Universal Search Orb
 */
@Composable
fun CinemaBottomChrome(
	selectedTabIndex: Int,
	unreadFeedCount: Int,
	quickSources: List<MangaSourceInfo>,
	activeBrowseSource: MangaSource?,
	onSelectTab: (Int) -> Unit,
	onSelectQuickSource: (MangaSource) -> Unit,
	onOpenCatalog: () -> Unit,
	onOpenSearch: () -> Unit,
	modifier: Modifier = Modifier,
) {
	val p = LocalKazePalette.current
	val context = LocalContext.current
	val view = LocalView.current

	Column(
		modifier = modifier
			.fillMaxWidth()
			.background(
				Brush.verticalGradient(
					colors = listOf(
						Color.Transparent,
						p.background.copy(alpha = 0.78f),
						p.background.copy(alpha = 0.96f),
					),
				),
			)
			.navigationBarsPadding()
			.padding(top = 14.dp, bottom = 10.dp),
		verticalArrangement = Arrangement.spacedBy(8.dp),
	) {
		// 1. Instant Thumb-Zone Source Switcher Rail
		if (quickSources.isNotEmpty()) {
			LazyRow(
				contentPadding = PaddingValues(horizontal = 14.dp),
				horizontalArrangement = Arrangement.spacedBy(8.dp),
			) {
				items(quickSources.take(10), key = { it.mangaSource.name }) { info ->
					val src = info.mangaSource
					val isActive = selectedTabIndex == 2 && activeBrowseSource?.name == src.name
					val title = remember(src.name) { src.getTitle(context) }
					CinemaGlassPill(
						text = title,
						selected = isActive,
						leadingDotColor = if (src.name == "HITOMILA") p.accent else null,
						onClick = { onSelectQuickSource(src) },
					)
				}
				item(key = "all_sources_chip") {
					CinemaGlassPill(
						text = "All Sources",
						leadingIcon = R.drawable.ic_add,
						onClick = onOpenCatalog,
					)
				}
			}
		}

		// 2. Floating Liquid-Glass 4-Tab Dock + Detached Glowing Search Orb
		Row(
			modifier = Modifier
				.fillMaxWidth()
				.padding(horizontal = 14.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(10.dp),
		) {
			CinemaGlassSurface(
				modifier = Modifier
					.weight(1f)
					.height(56.dp),
				shape = RoundedCornerShape(999.dp),
				strong = true,
			) {
				Row(
					modifier = Modifier
						.fillMaxSize()
						.padding(horizontal = 6.dp),
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.SpaceEvenly,
				) {
					DockTabItem(
						iconRes = if (selectedTabIndex == 0) R.drawable.ic_home_checked else R.drawable.ic_home_normal,
						label = "Home",
						selected = selectedTabIndex == 0,
						onClick = { onSelectTab(0) },
						modifier = Modifier.weight(1f),
					)
					DockTabItem(
						iconRes = if (selectedTabIndex == 1) R.drawable.ic_heart else R.drawable.ic_heart_outline,
						label = "Library",
						selected = selectedTabIndex == 1,
						onClick = { onSelectTab(1) },
						modifier = Modifier.weight(1f),
					)
					DockTabItem(
						iconRes = if (selectedTabIndex == 2) R.drawable.ic_explore_checked else R.drawable.ic_explore_normal,
						label = "Browse",
						selected = selectedTabIndex == 2,
						onClick = { onSelectTab(2) },
						modifier = Modifier.weight(1f),
					)
					DockTabItem(
						iconRes = R.drawable.ic_feed,
						label = "Updates",
						selected = selectedTabIndex == 3,
						badgeCount = unreadFeedCount,
						onClick = { onSelectTab(3) },
						modifier = Modifier.weight(1f),
					)
				}
			}

			// Detached Glowing Universal Search Orb (56dp touch target)
			val searchInteraction = remember { MutableInteractionSource() }
			val searchPressed by searchInteraction.collectIsPressedAsState()
			val searchScale by animateFloatAsState(
				targetValue = if (searchPressed) 0.90f else 1f,
				animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
				label = "searchOrbScale",
			)
			CinemaGlassSurface(
				modifier = Modifier
					.size(56.dp)
					.scale(searchScale)
					.clickable(interactionSource = searchInteraction, indication = null) {
						view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
						onOpenSearch()
					},
				shape = CircleShape,
				strong = true,
				accentBorder = true,
			) {
				Icon(
					painter = painterResource(R.drawable.ic_kaze_search),
					contentDescription = "Search",
					tint = p.accent,
					modifier = Modifier
						.size(22.dp)
						.align(Alignment.Center),
				)
			}
		}
	}
}

@Composable
private fun DockTabItem(
	@DrawableRes iconRes: Int,
	label: String,
	selected: Boolean,
	onClick: () -> Unit,
	modifier: Modifier = Modifier,
	badgeCount: Int = 0,
) {
	val p = LocalKazePalette.current
	val view = LocalView.current
	Box(
		modifier = modifier
			.height(44.dp)
			.clip(RoundedCornerShape(999.dp))
			.background(if (selected) p.accentSoft else Color.Transparent)
			.clickable {
				view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
				onClick()
			},
		contentAlignment = Alignment.Center,
	) {
		Box(contentAlignment = Alignment.TopEnd) {
			Icon(
				painter = painterResource(iconRes),
				contentDescription = label,
				tint = if (selected) p.accent else p.textSecondary,
				modifier = Modifier.size(22.dp),
			)
			if (badgeCount > 0) {
				Box(
					modifier = Modifier
						.size(8.dp)
						.clip(CircleShape)
						.background(p.accent),
				)
			}
		}
	}
}

/**
 * Long-press Quick-Peek Cinema Glass modal card — lets users inspect tags, read, favorite, or download
 * without navigating away from the grid.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CinemaQuickPeekModal(
	manga: Manga?,
	isFavorite: Boolean,
	onDismiss: () -> Unit,
	onReadNow: (Manga) -> Unit,
	onOpenDetails: (Manga) -> Unit,
	onToggleFavorite: (Manga) -> Unit,
	onDownload: (Manga) -> Unit,
) {
	val p = LocalKazePalette.current
	val context = LocalContext.current

	AnimatedVisibility(
		visible = manga != null,
		enter = fadeIn() + scaleIn(initialScale = 0.92f),
		exit = fadeOut() + scaleOut(targetScale = 0.94f),
	) {
		val current = manga ?: return@AnimatedVisibility
		Box(
			modifier = Modifier
				.fillMaxSize()
				.background(Color.Black.copy(alpha = 0.68f))
				.clickable(onClick = onDismiss)
				.padding(horizontal = 22.dp),
			contentAlignment = Alignment.Center,
		) {
			CinemaGlassSurface(
				modifier = Modifier
					.fillMaxWidth()
					.clickable(enabled = false, onClick = {}),
				shape = RoundedCornerShape(26.dp),
				strong = true,
			) {
				Column(modifier = Modifier.fillMaxWidth()) {
					// Top artwork preview banner
					Box(
						modifier = Modifier
							.fillMaxWidth()
							.height(210.dp),
					) {
						KazeCoverImage(
							url = current.largeCoverUrl ?: current.coverUrl,
							manga = current,
							modifier = Modifier.fillMaxSize(),
						)
						Box(
							modifier = Modifier
								.fillMaxSize()
								.background(
									Brush.verticalGradient(
										colors = listOf(Color(0x33050608), Color(0x88050608), Color(0xEE050608)),
									),
								),
						)
						Row(
							modifier = Modifier
								.align(Alignment.TopStart)
								.padding(14.dp)
								.clip(RoundedCornerShape(999.dp))
								.background(p.accent)
								.padding(horizontal = 10.dp, vertical = 4.dp),
							verticalAlignment = Alignment.CenterVertically,
							horizontalArrangement = Arrangement.spacedBy(5.dp),
						) {
							Text(
								text = "QUICK-PEEK · ${current.source.getTitle(context).uppercase()}",
								style = MaterialTheme.typography.labelSmall,
								color = Color.White,
							)
						}
						Column(
							modifier = Modifier
								.align(Alignment.BottomStart)
								.padding(16.dp),
							verticalArrangement = Arrangement.spacedBy(3.dp),
						) {
							Text(
								text = current.title,
								style = MaterialTheme.typography.titleLarge,
								color = Color.White,
								maxLines = 2,
								overflow = TextOverflow.Ellipsis,
							)
							val subtitle = buildList {
								current.authors.firstOrNull()?.takeIf { it.isNotBlank() }?.let(::add)
								current.state?.name?.lowercase()?.replaceFirstChar { it.uppercase() }?.let(::add)
							}.joinToString(" · ")
							if (subtitle.isNotBlank()) {
								Text(
									text = subtitle,
									style = MaterialTheme.typography.bodySmall,
									color = Color.White.copy(alpha = 0.78f),
									maxLines = 1,
									overflow = TextOverflow.Ellipsis,
								)
							}
						}
					}

					// Tags & Action buttons
					Column(
						modifier = Modifier.padding(16.dp),
						verticalArrangement = Arrangement.spacedBy(14.dp),
					) {
						if (current.tags.isNotEmpty()) {
							FlowRow(
								horizontalArrangement = Arrangement.spacedBy(6.dp),
								verticalArrangement = Arrangement.spacedBy(6.dp),
							) {
								current.tags.take(8).forEach { tag ->
									Box(
										modifier = Modifier
											.clip(RoundedCornerShape(999.dp))
											.background(p.surfaceElevated)
											.border(1.dp, p.glassRimEdge, RoundedCornerShape(999.dp))
											.padding(horizontal = 10.dp, vertical = 4.dp),
									) {
										Text(
											text = tag.title,
											style = MaterialTheme.typography.labelMedium,
											color = p.textSecondary,
											maxLines = 1,
										)
									}
								}
							}
						}

						Row(
							modifier = Modifier.fillMaxWidth(),
							horizontalArrangement = Arrangement.spacedBy(8.dp),
							verticalAlignment = Alignment.CenterVertically,
						) {
							Button(
								onClick = { onReadNow(current) },
								shape = RoundedCornerShape(999.dp),
								colors = ButtonDefaults.buttonColors(
									containerColor = p.accent,
									contentColor = p.onAccent,
								),
								modifier = Modifier
									.weight(1f)
									.height(48.dp),
							) {
								Icon(
									painter = painterResource(R.drawable.ic_play),
									contentDescription = null,
									modifier = Modifier.size(16.dp),
								)
								Spacer(Modifier.width(6.dp))
								Text("Read Now", style = MaterialTheme.typography.labelLarge)
							}

							CinemaGlassIconButton(
								iconRes = if (isFavorite) R.drawable.ic_heart else R.drawable.ic_heart_outline,
								contentDescription = "Favorite",
								accent = isFavorite,
								onClick = { onToggleFavorite(current) },
							)
							CinemaGlassIconButton(
								iconRes = R.drawable.ic_download,
								contentDescription = "Download",
								onClick = { onDownload(current) },
							)
							CinemaGlassIconButton(
								iconRes = R.drawable.ic_info_outline,
								contentDescription = "Details",
								onClick = { onOpenDetails(current) },
							)
						}
					}
				}
			}
		}
	}
}

/**
 * Bottom-Anchored Universal Frosted Search Sheet (triggered by Search orb OR top pull-down gesture).
 * Search field stays right at the bottom above the keyboard for effortless one-handed typing.
 */
@Composable
fun CinemaBottomSearchSheet(
	visible: Boolean,
	query: String,
	matchingLibrary: List<Manga>,
	matchingSources: List<MangaSource>,
	activeSource: MangaSource?,
	onQueryChange: (String) -> Unit,
	onDismiss: () -> Unit,
	onSearchEverywhere: (String) -> Unit,
	onSearchInSource: (MangaSource, String) -> Unit,
	onOpenManga: (Manga) -> Unit,
	onOpenSource: (MangaSource) -> Unit,
) {
	val p = LocalKazePalette.current
	val context = LocalContext.current
	val focusRequester = remember { FocusRequester() }

	AnimatedVisibility(
		visible = visible,
		enter = fadeIn() + slideInVertically { it / 2 },
		exit = fadeOut() + slideOutVertically { it / 2 },
	) {
		LaunchedEffect(Unit) {
			runCatching { focusRequester.requestFocus() }
		}

		Box(
			modifier = Modifier
				.fillMaxSize()
				.background(Color.Black.copy(alpha = 0.56f))
				.clickable(onClick = onDismiss),
			contentAlignment = Alignment.BottomCenter,
		) {
			CinemaGlassSurface(
				modifier = Modifier
					.fillMaxWidth()
					.heightIn(max = 580.dp)
					.clickable(enabled = false, onClick = {}),
				shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
				strong = true,
			) {
				Column(
					modifier = Modifier
						.fillMaxWidth()
						.navigationBarsPadding()
						.imePadding()
						.padding(horizontal = 16.dp, vertical = 14.dp),
					verticalArrangement = Arrangement.spacedBy(12.dp),
				) {
					// Drag handle + header
					Box(
						modifier = Modifier
							.width(38.dp)
							.height(4.dp)
							.clip(CircleShape)
							.background(p.textTertiary.copy(alpha = 0.45f))
							.align(Alignment.CenterHorizontally),
					)
					Row(
						modifier = Modifier.fillMaxWidth(),
						verticalAlignment = Alignment.CenterVertically,
						horizontalArrangement = Arrangement.SpaceBetween,
					) {
						Text(
							text = "UNIVERSAL SEARCH",
							style = MaterialTheme.typography.labelSmall,
							color = p.textSecondary,
						)
						Text(
							text = "Done",
							style = MaterialTheme.typography.labelLarge,
							color = p.accent,
							modifier = Modifier
								.clip(RoundedCornerShape(999.dp))
								.clickable(onClick = onDismiss)
								.padding(horizontal = 10.dp, vertical = 4.dp),
						)
					}

					// Live Results List (Library + Sources + Remote Search CTAs)
					LazyColumn(
						modifier = Modifier
							.fillMaxWidth()
							.weight(1f, fill = false),
						verticalArrangement = Arrangement.spacedBy(8.dp),
					) {
						val trimmed = query.trim()
						if (trimmed.isNotEmpty()) {
							item(key = "global_search_cta") {
								Surface(
									onClick = { onSearchEverywhere(trimmed) },
									shape = RoundedCornerShape(16.dp),
									color = p.accentSoft,
									border = BorderStroke(1.dp, p.accent.copy(alpha = 0.45f)),
									modifier = Modifier.fillMaxWidth(),
								) {
									Row(
										modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
										verticalAlignment = Alignment.CenterVertically,
										horizontalArrangement = Arrangement.spacedBy(10.dp),
									) {
										Icon(
											painter = painterResource(R.drawable.ic_kaze_search),
											contentDescription = null,
											tint = p.accent,
											modifier = Modifier.size(18.dp),
										)
										Text(
											text = "Search all 1,370+ sources for \"$trimmed\"",
											style = MaterialTheme.typography.labelLarge,
											color = p.textPrimary,
											maxLines = 1,
											overflow = TextOverflow.Ellipsis,
										)
									}
								}
							}
							if (activeSource != null) {
								item(key = "source_search_cta") {
									val srcName = remember(activeSource.name) { activeSource.getTitle(context) }
									Surface(
										onClick = { onSearchInSource(activeSource, trimmed) },
										shape = RoundedCornerShape(16.dp),
										color = p.surfaceElevated,
										border = BorderStroke(1.dp, p.glassRimEdge),
										modifier = Modifier.fillMaxWidth(),
									) {
										Row(
											modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
											verticalAlignment = Alignment.CenterVertically,
											horizontalArrangement = Arrangement.spacedBy(10.dp),
										) {
											KazeFaviconImage(
												source = activeSource,
												modifier = Modifier
													.size(22.dp)
													.clip(RoundedCornerShape(6.dp)),
											)
											Text(
												text = "Search $srcName for \"$trimmed\"",
												style = MaterialTheme.typography.labelLarge,
												color = p.textPrimary,
												maxLines = 1,
												overflow = TextOverflow.Ellipsis,
											)
										}
									}
								}
							}
						}

						if (matchingSources.isNotEmpty()) {
							item(key = "src_hdr") {
								Text(
									text = "SOURCES",
									style = MaterialTheme.typography.labelSmall,
									color = p.textTertiary,
									modifier = Modifier.padding(top = 4.dp),
								)
							}
							item(key = "src_row") {
								LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
									items(matchingSources.take(10), key = { it.name }) { src ->
										CinemaGlassPill(
											text = remember(src.name) { src.getTitle(context) },
											leadingDotColor = if (src.isNsfw()) p.accent else p.success,
											onClick = { onOpenSource(src) },
										)
									}
								}
							}
						}

						if (matchingLibrary.isNotEmpty()) {
							item(key = "lib_hdr") {
								Text(
									text = if (trimmed.isEmpty()) "RECENT & LIBRARY" else "IN YOUR LIBRARY",
									style = MaterialTheme.typography.labelSmall,
									color = p.textTertiary,
									modifier = Modifier.padding(top = 4.dp),
								)
							}
							items(matchingLibrary.take(12), key = { it.id }) { manga ->
								Row(
									modifier = Modifier
										.fillMaxWidth()
										.clip(RoundedCornerShape(16.dp))
										.background(p.surfaceElevated)
										.border(1.dp, p.glassRimEdge, RoundedCornerShape(16.dp))
										.clickable { onOpenManga(manga) }
										.padding(8.dp),
									verticalAlignment = Alignment.CenterVertically,
									horizontalArrangement = Arrangement.spacedBy(12.dp),
								) {
									KazeCoverImage(
										url = manga.coverUrl,
										manga = manga,
										modifier = Modifier
											.width(42.dp)
											.height(58.dp)
											.clip(RoundedCornerShape(10.dp)),
									)
									Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
										Text(
											text = manga.title,
											style = MaterialTheme.typography.titleSmall,
											color = p.textPrimary,
											maxLines = 1,
											overflow = TextOverflow.Ellipsis,
										)
										Text(
											text = remember(manga.source.name) { manga.source.getTitle(context) },
											style = MaterialTheme.typography.bodySmall,
											color = p.textSecondary,
											maxLines = 1,
										)
									}
									Icon(
										painter = painterResource(R.drawable.ic_arrow_forward),
										contentDescription = null,
										tint = p.accent,
										modifier = Modifier.size(16.dp),
									)
								}
							}
						}
					}

					// Bottom-Anchored Input Field (closest to thumb & keyboard!)
					Row(
						modifier = Modifier
							.fillMaxWidth()
							.heightIn(min = 50.dp)
							.clip(RoundedCornerShape(18.dp))
							.background(p.surfaceElevated)
							.border(1.5.dp, p.accent, RoundedCornerShape(18.dp))
							.padding(horizontal = 14.dp, vertical = 12.dp),
						verticalAlignment = Alignment.CenterVertically,
						horizontalArrangement = Arrangement.spacedBy(10.dp),
					) {
						Icon(
							painter = painterResource(R.drawable.ic_kaze_search),
							contentDescription = null,
							tint = p.accent,
							modifier = Modifier.size(18.dp),
						)
						Box(modifier = Modifier.weight(1f)) {
							if (query.isEmpty()) {
								Text(
									text = "Search Hitomi.La, Library, or 1,370+ sources...",
									style = MaterialTheme.typography.bodyMedium,
									color = p.textTertiary,
									maxLines = 1,
									overflow = TextOverflow.Ellipsis,
								)
							}
							BasicTextField(
								value = query,
								onValueChange = onQueryChange,
								singleLine = true,
								textStyle = MaterialTheme.typography.bodyMedium.copy(color = p.textPrimary),
								cursorBrush = SolidColor(p.accent),
								keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
								keyboardActions = KeyboardActions(
									onSearch = {
										val t = query.trim()
										if (t.isNotEmpty()) onSearchEverywhere(t)
									},
								),
								modifier = Modifier
									.fillMaxWidth()
									.focusRequester(focusRequester),
							)
						}
						if (query.isNotEmpty()) {
							Text(
								text = "✕",
								color = p.textSecondary,
								fontSize = 14.sp,
								modifier = Modifier
									.clickable { onQueryChange("") }
									.padding(horizontal = 4.dp),
							)
						}
					}
				}
			}
		}
	}
}
