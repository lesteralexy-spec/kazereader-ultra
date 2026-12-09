package io.github.landwarderer.futon.cinema.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class KazePalette(
	val isPaperLight: Boolean,
	val background: Color,
	val surface: Color,
	val surfaceElevated: Color,
	val glassFill: Color,
	val glassStrongFill: Color,
	val glassRimTop: Color,
	val glassRimEdge: Color,
	val accent: Color,
	val accentSoft: Color,
	val onAccent: Color,
	val textPrimary: Color,
	val textSecondary: Color,
	val textTertiary: Color,
	val heroScrimTop: Color,
	val heroScrimMid: Color,
	val heroScrimBottom: Color,
	val badgeBg: Color,
	val badgeText: Color,
	val success: Color,
	val divider: Color,
)

val KazeCinemaDarkPalette = KazePalette(
	isPaperLight = false,
	background = Color(0xFF050608),
	surface = Color(0xFF10131C),
	surfaceElevated = Color(0xFF181C2A),
	glassFill = Color(0xCC131622),
	glassStrongFill = Color(0xEB0D1018),
	glassRimTop = Color(0x40FFFFFF),
	glassRimEdge = Color(0x1CFFFFFF),
	accent = Color(0xFFFF3B5C),
	accentSoft = Color(0x2EFF3B5C),
	onAccent = Color(0xFFFFFFFF),
	textPrimary = Color(0xFFF6F7FB),
	textSecondary = Color(0xFFA7B0C4),
	textTertiary = Color(0xFF727C92),
	heroScrimTop = Color(0x4D050608),
	heroScrimMid = Color(0x88050608),
	heroScrimBottom = Color(0xFF050608),
	badgeBg = Color(0xC4080A10),
	badgeText = Color(0xFFFFFFFF),
	success = Color(0xFF34D399),
	divider = Color(0x1EFFFFFF),
)

val KazeWarmPaperPalette = KazePalette(
	isPaperLight = true,
	background = Color(0xFFF5F0E6),
	surface = Color(0xFFECE4D6),
	surfaceElevated = Color(0xFFFFFBF4),
	glassFill = Color(0xE0FFFBF4),
	glassStrongFill = Color(0xF5FAF5EC),
	glassRimTop = Color(0xEBFFFFFF),
	glassRimEdge = Color(0x241C1812),
	accent = Color(0xFFD92D4A),
	accentSoft = Color(0x1FD92D4A),
	onAccent = Color(0xFFFFFFFF),
	textPrimary = Color(0xFF181614),
	textSecondary = Color(0xFF544D45),
	textTertiary = Color(0xFF786F64),
	heroScrimTop = Color(0x33050608),
	heroScrimMid = Color(0x88F5F0E6),
	heroScrimBottom = Color(0xFFF5F0E6),
	badgeBg = Color(0xC9181614),
	badgeText = Color(0xFFFFFBF4),
	success = Color(0xFF059669),
	divider = Color(0x1A181614),
)

val LocalKazePalette = staticCompositionLocalOf { KazeCinemaDarkPalette }

val KazeTypography = Typography(
	headlineSmall = TextStyle(
		fontWeight = FontWeight.ExtraBold,
		fontSize = 24.sp,
		lineHeight = 30.sp,
		letterSpacing = (-0.4).sp,
	),
	titleLarge = TextStyle(
		fontWeight = FontWeight.Bold,
		fontSize = 20.sp,
		lineHeight = 26.sp,
		letterSpacing = (-0.2).sp,
	),
	titleMedium = TextStyle(
		fontWeight = FontWeight.SemiBold,
		fontSize = 16.sp,
		lineHeight = 22.sp,
		letterSpacing = 0.sp,
	),
	titleSmall = TextStyle(
		fontWeight = FontWeight.SemiBold,
		fontSize = 14.sp,
		lineHeight = 20.sp,
		letterSpacing = 0.1.sp,
	),
	bodyLarge = TextStyle(
		fontWeight = FontWeight.Normal,
		fontSize = 15.sp,
		lineHeight = 22.sp,
	),
	bodyMedium = TextStyle(
		fontWeight = FontWeight.Normal,
		fontSize = 14.sp,
		lineHeight = 20.sp,
	),
	bodySmall = TextStyle(
		fontWeight = FontWeight.Normal,
		fontSize = 12.sp,
		lineHeight = 16.sp,
	),
	labelLarge = TextStyle(
		fontWeight = FontWeight.SemiBold,
		fontSize = 13.sp,
		lineHeight = 18.sp,
		letterSpacing = 0.1.sp,
	),
	labelMedium = TextStyle(
		fontWeight = FontWeight.SemiBold,
		fontSize = 12.sp,
		lineHeight = 16.sp,
		letterSpacing = 0.3.sp,
	),
	labelSmall = TextStyle(
		fontWeight = FontWeight.Bold,
		fontSize = 11.sp,
		lineHeight = 14.sp,
		letterSpacing = 0.5.sp,
		fontFamily = FontFamily.Monospace,
	),
)

val KazeShapes = Shapes(
	extraSmall = RoundedCornerShape(6.dp),
	small = RoundedCornerShape(12.dp),
	medium = RoundedCornerShape(16.dp),
	large = RoundedCornerShape(22.dp),
	extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun KazeCinemaTheme(
	isPaperLight: Boolean,
	content: @Composable () -> Unit,
) {
	val palette = if (isPaperLight) KazeWarmPaperPalette else KazeCinemaDarkPalette
	val colorScheme = if (isPaperLight) {
		lightColorScheme(
			primary = palette.accent,
			onPrimary = palette.onAccent,
			primaryContainer = palette.accentSoft,
			onPrimaryContainer = palette.accent,
			background = palette.background,
			onBackground = palette.textPrimary,
			surface = palette.surface,
			onSurface = palette.textPrimary,
			surfaceVariant = palette.surfaceElevated,
			onSurfaceVariant = palette.textSecondary,
			outline = palette.glassRimEdge,
		)
	} else {
		darkColorScheme(
			primary = palette.accent,
			onPrimary = palette.onAccent,
			primaryContainer = palette.accentSoft,
			onPrimaryContainer = palette.accent,
			background = palette.background,
			onBackground = palette.textPrimary,
			surface = palette.surface,
			onSurface = palette.textPrimary,
			surfaceVariant = palette.surfaceElevated,
			onSurfaceVariant = palette.textSecondary,
			outline = palette.glassRimEdge,
		)
	}

	CompositionLocalProvider(LocalKazePalette provides palette) {
		MaterialTheme(
			colorScheme = colorScheme,
			typography = KazeTypography,
			shapes = KazeShapes,
			content = content,
		)
	}
}
