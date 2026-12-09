package com.yerel.forum.ui.theme

import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yerel.forum.data.AppTheme

/*
 * İki tema:
 *  - Klasik MyBB: MyBB 1.8 varsayılan temasının renkleri (mavi başlık şeridi, gri "tcat" satırları,
 *    açık zebra tablolar, mavi bağlantılar), Material 3 bileşenleriyle.
 *  - Gece Asidi: koyu zemin, asit yeşili vurgu, asimetrik köşeler.
 */

/** MyBB'ye özgü tablo renkleri (thead / tcat / trow1 / trow2) */
@Immutable
data class BoardColors(
    val header: Brush,        // en üstteki forum başlığı şeridi
    val onHeader: Color,
    val thead: Brush,         // kategori başlığı
    val onThead: Color,
    val tcat: Color,          // sütun başlığı satırı
    val onTcat: Color,
    val trow1: Color,
    val trow2: Color,
    val border: Color,
    val link: Color,
    val sticky: Color,        // sabit konu satırı
    val star: Color,
    val quoteBg: Color,
    val codeBg: Color,
)

val LocalBoard = staticCompositionLocalOf { mybbBoard }

private val mybbBoard = BoardColors(
    header = Brush.verticalGradient(listOf(Color(0xFF0F5C8E), Color(0xFF0B4A72))),
    onHeader = Color.White,
    thead = Brush.verticalGradient(listOf(Color(0xFF0066A2), Color(0xFF0F5C8E))),
    onThead = Color.White,
    tcat = Color(0xFFDDDDDD),
    onTcat = Color(0xFF333333),
    trow1 = Color(0xFFF5F5F5),
    trow2 = Color(0xFFEFEFEF),
    border = Color(0xFFCCCCCC),
    link = Color(0xFF0072BC),
    sticky = Color(0xFFFFF6BF),
    star = Color(0xFFF2B01E),
    quoteBg = Color(0xFFFFFFFF),
    codeBg = Color(0xFFF7F7F7),
)

// ---- Gece Asidi ----
val Ink = Color(0xFF0F0E17)
val InkRaised = Color(0xFF1B1A26)
val InkHigh = Color(0xFF26243A)
val Line = Color(0xFF2C2A3A)
val Acid = Color(0xFFC6F432)
val Violet = Color(0xFFA78BFA)
val Coral = Color(0xFFFF7A6B)
val Paper = Color(0xFFF2F0FF)
val Muted = Color(0xFF9B97B5)

private val acidBoard = BoardColors(
    header = Brush.verticalGradient(listOf(Ink, Ink)),
    onHeader = Paper,
    thead = Brush.horizontalGradient(listOf(Color(0xFF2E3A0A), InkRaised)),
    onThead = Acid,
    tcat = InkHigh,
    onTcat = Muted,
    trow1 = InkRaised,
    trow2 = Color(0xFF16151F),
    border = Line,
    link = Acid,
    sticky = Color(0xFF2A2440),
    star = Acid,
    quoteBg = Color(0xFF14131C),
    codeBg = Color(0xFF0A0A10),
)

private val AcidScheme = darkColorScheme(
    primary = Acid, onPrimary = Ink,
    primaryContainer = Color(0xFF2E3A0A), onPrimaryContainer = Acid,
    secondary = Violet, onSecondary = Ink,
    secondaryContainer = Color(0xFF2D2450), onSecondaryContainer = Color(0xFFE4DAFF),
    tertiary = Coral, onTertiary = Ink,
    background = Ink, onBackground = Paper,
    surface = Ink, onSurface = Paper,
    surfaceVariant = InkRaised, onSurfaceVariant = Muted,
    surfaceContainerLowest = Ink, surfaceContainerLow = InkRaised, surfaceContainer = InkRaised,
    surfaceContainerHigh = InkHigh, surfaceContainerHighest = InkHigh,
    outline = Line, outlineVariant = Line,
    error = Coral, onError = Ink,
)

private val MybbScheme = lightColorScheme(
    primary = Color(0xFF0F5C8E), onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E8F5), onPrimaryContainer = Color(0xFF0B4A72),
    secondary = Color(0xFF0072BC), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3F0FA), onSecondaryContainer = Color(0xFF0B4A72),
    tertiary = Color(0xFFCC0000), onTertiary = Color.White,
    background = Color(0xFFE9E9E9), onBackground = Color(0xFF333333),
    surface = Color.White, onSurface = Color(0xFF333333),
    surfaceVariant = Color(0xFFF5F5F5), onSurfaceVariant = Color(0xFF666666),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF5F5F5), surfaceContainer = Color(0xFFF5F5F5),
    surfaceContainerHigh = Color(0xFFEFEFEF), surfaceContainerHighest = Color(0xFFE3E3E3),
    outline = Color(0xFFCCCCCC), outlineVariant = Color(0xFFDDDDDD),
    error = Color(0xFFCC0000), onError = Color.White,
)

// Eski ekranlarla uyum için şekil sabitleri
val LeafShape = RoundedCornerShape(topStart = 28.dp, topEnd = 8.dp, bottomEnd = 28.dp, bottomStart = 8.dp)
val LeafShapeFlip = RoundedCornerShape(topStart = 8.dp, topEnd = 28.dp, bottomEnd = 8.dp, bottomStart = 28.dp)
val Pill = RoundedCornerShape(50)

private val MybbShapes = Shapes(
    extraSmall = RoundedCornerShape(3.dp),
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(6.dp),
    large = RoundedCornerShape(8.dp),
    extraLarge = RoundedCornerShape(12.dp),
)
private val AcidShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(12.dp),
    medium = LeafShape,
    large = RoundedCornerShape(topStart = 36.dp, topEnd = 12.dp, bottomEnd = 36.dp, bottomStart = 12.dp),
    extraLarge = RoundedCornerShape(40.dp),
)

private val Mono = FontFamily.Monospace

private val MybbType = Typography().run {
    copy(
        titleLarge = titleLarge.copy(fontWeight = FontWeight.Bold, fontSize = 20.sp),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 15.sp),
        titleSmall = titleSmall.copy(fontWeight = FontWeight.Bold, fontSize = 14.sp),
        bodyLarge = bodyLarge.copy(fontSize = 15.sp, lineHeight = 22.sp),
        bodyMedium = bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
        labelMedium = labelMedium.copy(fontSize = 12.sp),
        labelSmall = labelSmall.copy(fontSize = 11.sp, letterSpacing = 0.2.sp),
    )
}

private val AcidType = Typography().run {
    copy(
        displayLarge = displayLarge.copy(fontWeight = FontWeight.Black, letterSpacing = (-3).sp, fontSize = 64.sp, lineHeight = 60.sp),
        displayMedium = displayMedium.copy(fontWeight = FontWeight.Black, letterSpacing = (-2).sp),
        headlineLarge = headlineLarge.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.5).sp),
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-1).sp),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.Bold),
        titleSmall = titleSmall.copy(fontWeight = FontWeight.Bold),
        labelLarge = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 0.5.sp),
        labelMedium = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Medium, fontSize = 12.sp, letterSpacing = 0.5.sp),
        labelSmall = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 0.8.sp),
    )
}

// ================= ForumFena M3 Zero (forumfena.com teması) =================
// Koyu zemin (#0B0E17, sitenin theme-color'ı), düz kartlar, tek vurgu rengi, yuvarlak köşeler.
private data class FenaPalette(val bg: Color, val surface: Color, val high: Color, val line: Color, val text: Color, val muted: Color)
private val FenaDark = FenaPalette(Color(0xFF0B0E17), Color(0xFF121726), Color(0xFF1A2033), Color(0xFF252C42), Color(0xFFE8EAF2), Color(0xFF8C93AB))
private val FenaLight = FenaPalette(Color(0xFFF4F6FB), Color(0xFFFFFFFF), Color(0xFFEEF1F7), Color(0xFFE1E5EE), Color(0xFF151A2B), Color(0xFF5D6478))

private val FenaShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private val FenaType = Typography().run {
    copy(
        titleLarge = titleLarge.copy(fontWeight = FontWeight.Bold, fontSize = 20.sp, letterSpacing = (-0.3).sp),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
        titleSmall = titleSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
        bodyLarge = bodyLarge.copy(fontSize = 15.sp, lineHeight = 22.sp),
        bodyMedium = bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
        labelMedium = labelMedium.copy(fontSize = 12.sp),
        labelSmall = labelSmall.copy(fontSize = 11.sp),
    )
}

/** Vurgu rengi üstündeki yazı: açık vurgularda koyu, koyularda beyaz */
private fun onAccent(c: Color) = if (c.red * 0.299f + c.green * 0.587f + c.blue * 0.114f > 0.6f) Color(0xFF0B0E17) else Color.White

@Composable
fun ForumTheme(accent: com.yerel.forum.data.Accent = com.yerel.forum.data.Accent.COBALT, dark: Boolean = true, content: @Composable () -> Unit) {
    val p = if (dark) FenaDark else FenaLight
    val a = Color(accent.argb)
    val onA = onAccent(a)
    val soft = a.copy(alpha = if (dark) 0.16f else 0.12f)
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = a, onPrimary = onA,
        primaryContainer = soft.compositeOver(p.surface), onPrimaryContainer = if (dark) a else p.text,
        secondary = a, onSecondary = onA,
        secondaryContainer = soft.compositeOver(p.surface), onSecondaryContainer = p.text,
        tertiary = Color(0xFFFFC145), onTertiary = Color(0xFF0B0E17),
        background = p.bg, onBackground = p.text,
        surface = p.surface, onSurface = p.text,
        surfaceVariant = p.high, onSurfaceVariant = p.muted,
        surfaceContainerLowest = p.bg, surfaceContainerLow = p.surface, surfaceContainer = p.surface,
        surfaceContainerHigh = p.high, surfaceContainerHighest = p.high,
        outline = p.line, outlineVariant = p.line,
        error = Color(0xFFFF5C6C), onError = Color.White,
    )
    val board = BoardColors(
        header = Brush.verticalGradient(listOf(p.bg, p.bg)),
        onHeader = p.text,
        thead = Brush.verticalGradient(listOf(p.surface, p.surface)),
        onThead = p.text,
        tcat = p.high, onTcat = p.muted,
        trow1 = p.surface, trow2 = p.surface,
        border = p.line,
        link = a,
        sticky = soft.compositeOver(p.surface),
        star = Color(0xFFFFC145),
        quoteBg = p.high,
        codeBg = if (dark) Color(0xFF080A11) else Color(0xFFF0F2F7),
    )
    CompositionLocalProvider(LocalBoard provides board) {
        MaterialTheme(colorScheme = scheme, typography = FenaType, shapes = FenaShapes, content = content)
    }
}

/** Ekranlarda kısa erişim */
val board: BoardColors @Composable get() = LocalBoard.current
