package com.yerel.forum.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yerel.forum.ui.theme.LocalBubble
import android.view.HapticFeedbackConstants
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView

/*
 * Balon stili (iOS × Android 17) yardımcıları:
 *  - bubbleClick: basınca yaylanarak küçülüp geri gelen dokunma (iOS hissi, M3 Expressive yay hareketi)
 *  - glass: yarı saydam "cam" yüzey + üstten ışık alan ince kenar + yumuşak gölge
 */

/** Titreşim ayarı (Ayarlar → Görünüm → Titreşim) */
val LocalHaptics = staticCompositionLocalOf { true }

/** Hafif "tık" titreşimi; ayar kapalıysa hiçbir şey yapmaz. [long] uzun basma için daha belirgin */
@Composable
fun rememberHaptic(): (long: Boolean) -> Unit {
    val view = LocalView.current
    val on = LocalHaptics.current
    return remember(view, on) {
        { long -> if (on) view.performHapticFeedback(if (long) HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.KEYBOARD_TAP) }
    }
}

/** Yaylı dokunma: basılıyken %95'e küçülür, bırakınca zıplayarak geri gelir */
fun Modifier.bubbleClick(enabled: Boolean = true, pressedScale: Float = 0.95f, onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val bubble = LocalBubble.current
    val haptic = rememberHaptic()
    val scale by animateFloatAsState(
        targetValue = if (pressed && bubble) pressedScale else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "baloncuk",
    )
    this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(interactionSource = source, indication = LocalIndication.current, enabled = enabled) { haptic(false); onClick() }
}

/** Cam yüzey: koyu temada hafif aydınlık, açık temada beyazımsı; üst kenarı parlak */
@Composable
fun Modifier.glass(shape: Shape = CircleShape, elevation: Dp = 10.dp, alpha: Float = 0.86f): Modifier {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminanceApprox() < 0.5f
    val fill = if (dark) cs.surfaceContainerHighest.copy(alpha = alpha) else Color.White.copy(alpha = alpha)
    val edge = Brush.verticalGradient(
        listOf(Color.White.copy(alpha = if (dark) 0.16f else 0.9f), Color.White.copy(alpha = if (dark) 0.03f else 0.4f)),
    )
    return this
        .shadow(elevation, shape, ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = Color.Black.copy(alpha = 0.35f))
        .clip(shape)
        .background(fill)
        .border(1.dp, edge, shape)
}

/** Seçili öğe için yaylı renk geçişi */
@Composable
fun animatedBubbleColor(selected: Boolean, on: Color, off: Color): Color =
    animateColorAsState(if (selected) on else off, spring(stiffness = Spring.StiffnessMediumLow), label = "renk").value

private fun Color.luminanceApprox() = red * 0.299f + green * 0.587f + blue * 0.114f
