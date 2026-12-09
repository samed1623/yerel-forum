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

// ================= ForumFena M3 Expressive (forumfena.com teması) =================
// Material 3 Expressive: tonal katmanlı yüzeyler, büyük yuvarlak köşeler, dolgun başlıklar,
// vurgu renginden türetilen kap (container) renkleri. Zemin #0B0E17 (sitenin theme-color'ı).
private data class FenaPalette(
    val bg: Color, val low: Color, val surface: Color, val high: Color, val highest: Color,
    val line: Color, val text: Color, val muted: Color,
)
private val FenaDark = FenaPalette(
    bg = Color(0xFF0B0E17), low = Color(0xFF10141F), surface = Color(0xFF151A27), high = Color(0xFF1C2232),
    highest = Color(0xFF242B3E), line = Color(0xFF2A3146), text = Color(0xFFE9ECF5), muted = Color(0xFF959CB4),
)
private val FenaLight = FenaPalette(
    bg = Color(0xFFF6F7FC), low = Color(0xFFF0F2F9), surface = Color(0xFFFFFFFF), high = Color(0xFFE9ECF5),
    highest = Color(0xFFE1E5F0), line = Color(0xFFD6DBE8), text = Color(0xFF12172A), muted = Color(0xFF5A6178),
)

/** Expressive şekil ölçeği: her şey daha yuvarlak; düğmeler zaten hap (pill) şeklinde */
private val FenaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

/** Expressive tipografi: ağır başlıklar, sıkı harf aralığı, okunaklı gövde */
private val FenaType = Typography().run {
    copy(
        displaySmall = displaySmall.copy(fontWeight = FontWeight.Black, letterSpacing = (-1).sp),
        headlineLarge = headlineLarge.copy(fontWeight = FontWeight.Black, letterSpacing = (-1).sp),
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.8).sp),
        headlineSmall = headlineSmall.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, letterSpacing = (-0.4).sp),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 16.sp, letterSpacing = (-0.1).sp),
        titleSmall = titleSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
        bodyLarge = bodyLarge.copy(fontSize = 15.sp, lineHeight = 23.sp),
        bodyMedium = bodyMedium.copy(fontSize = 14.sp, lineHeight = 21.sp),
        labelLarge = labelLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, letterSpacing = 0.1.sp),
        labelMedium = labelMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 12.sp),
        labelSmall = labelSmall.copy(fontWeight = FontWeight.Medium, fontSize = 11.sp),
    )
}

/** Vurgu rengi üstündeki yazı: açık vurgularda koyu, koyularda beyaz */
private fun onAccent(c: Color) = if (c.red * 0.299f + c.green * 0.587f + c.blue * 0.114f > 0.6f) Color(0xFF0B0E17) else Color.White

/** Vurgu rengini zemine karıştırarak tonal kap rengi üretir (M3 "container") */
private fun tone(accent: Color, over: Color, amount: Float) = accent.copy(alpha = amount).compositeOver(over)

/** Balon stili açık mı (iOS × Android 17 görünümü) */
val LocalBubble = staticCompositionLocalOf { true }

/** Balon stili şekilleri: her şey baloncuk gibi yumuşak ve büyük köşeli */
private val BubbleShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(24.dp),
    large = RoundedCornerShape(32.dp),
    extraLarge = RoundedCornerShape(44.dp),
)

@Composable
fun ForumTheme(
    accent: com.yerel.forum.data.Accent = com.yerel.forum.data.Accent.COBALT, dark: Boolean = true,
    bubble: Boolean = true, content: @Composable () -> Unit,
) {
    val p = if (dark) FenaDark else FenaLight
    val a = Color(accent.argb)
    val onA = onAccent(a)
    // İkincil ve üçüncül renkler: vurgunun yanına yakışan sabit eşler
    val second = if (accent == com.yerel.forum.data.Accent.VIOLET) Color(0xFF3D7BFF) else Color(0xFF9B6BFF)
    val third = if (accent == com.yerel.forum.data.Accent.GOLD) Color(0xFFFF6F61) else Color(0xFFFFC145)
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = a, onPrimary = onA,
        primaryContainer = tone(a, p.surface, if (dark) 0.26f else 0.18f), onPrimaryContainer = if (dark) Color.White else p.text,
        inversePrimary = a,
        secondary = second, onSecondary = Color.White,
        secondaryContainer = tone(a, p.high, if (dark) 0.14f else 0.10f), onSecondaryContainer = p.text,
        tertiary = third, onTertiary = Color(0xFF0B0E17),
        tertiaryContainer = tone(third, p.surface, if (dark) 0.22f else 0.20f), onTertiaryContainer = p.text,
        background = p.bg, onBackground = p.text,
        surface = p.bg, onSurface = p.text,
        surfaceVariant = p.high, onSurfaceVariant = p.muted,
        surfaceTint = a,
        surfaceDim = p.bg, surfaceBright = p.highest,
        surfaceContainerLowest = p.bg, surfaceContainerLow = p.low, surfaceContainer = p.surface,
        surfaceContainerHigh = p.high, surfaceContainerHighest = p.highest,
        // Balon stilinde kenar çizgileri cam üstünde kaybolmasın diye biraz daha açık
        outline = if (bubble && dark) Color(0xFF46507A) else p.line, outlineVariant = p.line.copy(alpha = 0.6f).compositeOver(p.bg),
        error = Color(0xFFFF5C6C), onError = Color.White,
        errorContainer = tone(Color(0xFFFF5C6C), p.surface, 0.2f), onErrorContainer = p.text,
    )
    val board = BoardColors(
        header = Brush.verticalGradient(listOf(p.bg, p.bg)),
        onHeader = p.text,
        thead = Brush.verticalGradient(listOf(p.surface, p.surface)),
        onThead = p.text,
        tcat = if (bubble) p.high.copy(alpha = 0.45f) else p.high, onTcat = p.muted,
        // Balon stilinde satırlar saydam: kartın camı ve arkadaki renkler görünsün
        trow1 = if (bubble) Color.Transparent else p.surface, trow2 = if (bubble) Color.Transparent else p.surface,
        border = p.line.copy(alpha = 0.55f).compositeOver(p.surface),
        link = a,
        sticky = tone(a, p.surface, 0.12f),
        star = Color(0xFFFFC145),
        quoteBg = p.high,
        codeBg = if (dark) Color(0xFF080A11) else Color(0xFFEEF0F6),
    )
    CompositionLocalProvider(LocalBoard provides board, LocalBubble provides bubble) {
        MaterialTheme(colorScheme = scheme, typography = FenaType, shapes = if (bubble) BubbleShapes else FenaShapes, content = content)
    }
}

/** Ekranlarda kısa erişim */
val board: BoardColors @Composable get() = LocalBoard.current
