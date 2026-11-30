package com.yerel.forum.ui.theme

import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*  "Gece Asidi" teması — Material 3'ün standart mor/pastel görüntüsünden bilerek uzak:
 *  koyu mürekkep zemin, asit yeşili vurgu, asimetrik "yaprak" köşeler, dev sıkışık başlıklar
 *  ve monospace etiketler. Ayarlardan Material You (duvar kağıdı renkleri) açılabilir.
 */

val Ink = Color(0xFF0F0E17)
val InkRaised = Color(0xFF1B1A26)
val InkHigh = Color(0xFF26243A)
val Line = Color(0xFF2C2A3A)
val Acid = Color(0xFFC6F432)
val Violet = Color(0xFFA78BFA)
val Coral = Color(0xFFFF7A6B)
val Paper = Color(0xFFF2F0FF)
val Muted = Color(0xFF9B97B5)

private val AcidScheme = darkColorScheme(
    primary = Acid, onPrimary = Ink,
    primaryContainer = Color(0xFF2E3A0A), onPrimaryContainer = Acid,
    secondary = Violet, onSecondary = Ink,
    secondaryContainer = Color(0xFF2D2450), onSecondaryContainer = Color(0xFFE4DAFF),
    tertiary = Coral, onTertiary = Ink,
    background = Ink, onBackground = Paper,
    surface = Ink, onSurface = Paper,
    surfaceVariant = InkRaised, onSurfaceVariant = Muted,
    surfaceContainerLowest = Ink,
    surfaceContainerLow = InkRaised,
    surfaceContainer = InkRaised,
    surfaceContainerHigh = InkHigh,
    surfaceContainerHighest = InkHigh,
    outline = Line, outlineVariant = Line,
    error = Coral, onError = Ink,
)

/** Uygulamanın imza şekli: çapraz köşeler yuvarlak, diğerleri keskin. */
val LeafShape = RoundedCornerShape(topStart = 28.dp, topEnd = 8.dp, bottomEnd = 28.dp, bottomStart = 8.dp)
val LeafShapeFlip = RoundedCornerShape(topStart = 8.dp, topEnd = 28.dp, bottomEnd = 8.dp, bottomStart = 28.dp)
val Pill = RoundedCornerShape(50)

private val ForumShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(12.dp),
    medium = LeafShape,
    large = RoundedCornerShape(topStart = 36.dp, topEnd = 12.dp, bottomEnd = 36.dp, bottomStart = 12.dp),
    extraLarge = RoundedCornerShape(40.dp),
)

private val Mono = FontFamily.Monospace

private val ForumType = Typography().run {
    copy(
        displayLarge = displayLarge.copy(fontWeight = FontWeight.Black, letterSpacing = (-3).sp, fontSize = 64.sp, lineHeight = 60.sp),
        displayMedium = displayMedium.copy(fontWeight = FontWeight.Black, letterSpacing = (-2).sp),
        headlineLarge = headlineLarge.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.5).sp),
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-1).sp),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.Bold),
        labelLarge = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 0.5.sp),
        labelMedium = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Medium, fontSize = 12.sp, letterSpacing = 0.5.sp),
        labelSmall = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 0.8.sp),
    )
}

@Composable
fun ForumTheme(dynamicColor: Boolean = false, content: @Composable () -> Unit) {
    val scheme = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        dynamicDarkColorScheme(LocalContext.current)
    } else AcidScheme

    MaterialTheme(colorScheme = scheme, typography = ForumType, shapes = ForumShapes, content = content)
}
