package com.yerel.forum.ui

import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * Cam baloncuk (iOS "Liquid Glass" × Android 17) altyapısı:
 *  - Backdrop: ekran içeriği bir GraphicsLayer'a kaydedilir.
 *  - liquidGlass: bu kaydı kendi konumuna göre kaydırıp bulanıklaştırarak (Android 12+ RenderEffect)
 *    kendi arkasına çizer; üstüne ince renk, parlak üst ışık ve parlayan kenar ekler.
 *    Android 12'den eskilerde bulanıklık yok, yarı saydam dolgu kullanılır.
 *  - GlassBackdrop: camın arkasında görünsün diye yavaşça süzülen renkli ışık lekeleri.
 */

@Stable
class Backdrop(val layer: GraphicsLayer) {
    var origin by mutableStateOf(Offset.Zero)
    /** İçerik her yeniden çizildiğinde artar; cam yüzeyler buna bakıp kendini tazeler */
    var tick by mutableIntStateOf(0)
}

val LocalBackdrop = staticCompositionLocalOf<Backdrop?> { null }

@Composable
fun rememberBackdrop(): Backdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { Backdrop(layer) }
}

/** Bu öğenin çizimini arka plan kaydı olarak sakla (camların arkasında görünecek içerik) */
fun Modifier.backdropSource(b: Backdrop): Modifier = this
    .onGloballyPositioned { b.origin = it.positionInRoot() }
    .drawWithContent {
        b.layer.record { this@drawWithContent.drawContent() }
        drawLayer(b.layer)
        b.tick++
    }

private val canBlur get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** Sıvı cam yüzey: arkasını bulanıklaştırır, hafif renk ve parlak kenar ekler */
fun Modifier.liquidGlass(
    backdrop: Backdrop?,
    shape: Shape,
    blur: Dp = 26.dp,
    elevation: Dp = 16.dp,
): Modifier = composed {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.red * 0.299f + cs.background.green * 0.587f + cs.background.blue * 0.114f < 0.5f
    val blurLayer = rememberGraphicsLayer()
    var pos by remember { mutableStateOf(Offset.Zero) }
    val blurs = canBlur && backdrop != null
    // Bulanıklık varsa daha saydam; yoksa okunaklı kalsın diye daha dolu
    val tint = if (dark) cs.surfaceContainerHighest.copy(alpha = if (blurs) 0.42f else 0.9f)
    else Color.White.copy(alpha = if (blurs) 0.5f else 0.92f)
    val shine = Brush.verticalGradient(
        0f to Color.White.copy(alpha = if (dark) 0.14f else 0.55f),
        0.45f to Color.White.copy(alpha = 0f),
    )
    val rim = Brush.linearGradient(
        listOf(
            Color.White.copy(alpha = if (dark) 0.24f else 0.9f),
            Color.White.copy(alpha = if (dark) 0.03f else 0.2f),
            Color.White.copy(alpha = if (dark) 0.1f else 0.5f),
        ),
    )
    this
        .onGloballyPositioned { pos = it.positionInRoot() }
        .shadow(elevation, shape, ambientColor = Color.Black.copy(alpha = 0.45f), spotColor = Color.Black.copy(alpha = 0.45f))
        .clip(shape)
        .drawBehind {
            val b = backdrop ?: return@drawBehind
            val tick = b.tick // içerik değişince yeniden çiz
            if (tick < 0) return@drawBehind
            if (canBlur) {
                val r = blur.toPx()
                blurLayer.renderEffect = BlurEffect(r, r, TileMode.Clamp)
                blurLayer.record {
                    translate(b.origin.x - pos.x, b.origin.y - pos.y) { drawLayer(b.layer) }
                }
                drawLayer(blurLayer)
            }
        }
        .background(tint)
        .background(shine)
        .border(1.dp, rim, shape)
}

/** Kartlar için hafif cam: yarı saydam dolgu + üstten ışık alan kenar (arkadaki renkli lekeler görünür) */
@Composable
fun Modifier.glassCard(shape: Shape): Modifier {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.red * 0.299f + cs.background.green * 0.587f + cs.background.blue * 0.114f < 0.5f
    val rim = Brush.verticalGradient(
        listOf(Color.White.copy(alpha = if (dark) 0.16f else 0.9f), Color.White.copy(alpha = if (dark) 0.02f else 0.3f)),
    )
    val shine = Brush.verticalGradient(0f to Color.White.copy(alpha = if (dark) 0.06f else 0.35f), 0.3f to Color.Transparent)
    return this
        .clip(shape)
        .background(if (dark) cs.surfaceContainer.copy(alpha = 0.62f) else Color.White.copy(alpha = 0.62f))
        .background(shine)
        .border(1.dp, rim, shape)
}

/** Arka plan görselinin dosyası (Ayarlar → Görünüm → Galeriden seç) */
fun backgroundFile(ctx: android.content.Context) = java.io.File(ctx.filesDir, "cam_arka_plan.jpg")

/**
 * Camın arkasındaki zemin. mode: "lights" süzülen renkli ışıklar, "still" sabit ışıklar,
 * "plain" düz renk, "image" galeriden seçilen görsel (üstünde okunaklılık için hafif karartma).
 */
@Composable
fun GlassBackdrop(mode: String = "lights", imageVer: Long = 0, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.red * 0.299f + cs.background.green * 0.587f + cs.background.blue * 0.114f < 0.5f
    androidx.compose.foundation.layout.Box(modifier.fillMaxSize().background(cs.background)) {
        if (mode == "image") {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val f = remember(imageVer) { backgroundFile(ctx) }
            if (f.exists()) coil3.compose.AsyncImage(
                model = coil3.request.ImageRequest.Builder(ctx).data(f).memoryCacheKey("bg$imageVer").diskCacheKey("bg$imageVer").build(),
                contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize(),
            )
            androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(cs.background.copy(alpha = if (dark) 0.55f else 0.45f)))
            return@Box
        }
        if (mode == "site") {
            // forumfena.com temasının hero görseli (ffm3/images/hero-bg.jpg)
            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.yerel.forum.R.drawable.ff_hero_bg), null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize())
            androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
                cs.background.copy(alpha = if (dark) 0.35f else 0.55f), cs.background.copy(alpha = if (dark) 0.7f else 0.8f)))))
            return@Box
        }
        if (mode == "plain") return@Box
        val mesh = com.yerel.forum.ui.theme.LocalBrand.current.mesh
        val animated = mode != "still"
        val t = rememberInfiniteTransition(label = "lekeler")
        val aa by t.animateFloat(0f, 1f, infiniteRepeatable(tween(22000, easing = LinearEasing), RepeatMode.Reverse), label = "a")
        val cc by t.animateFloat(0f, 1f, infiniteRepeatable(tween(31000, easing = LinearEasing), RepeatMode.Reverse), label = "c")
        val strength = if (dark) 0.36f else 0.3f
        Canvas(Modifier.fillMaxSize()) {
            val a = if (animated) aa else 0.35f
            val c = if (animated) cc else 0.6f
            val w = size.width; val h = size.height
            fun blob(color: Color, x: Float, y: Float, r: Float) = drawCircle(
                Brush.radialGradient(listOf(color.copy(alpha = strength), color.copy(alpha = 0f)), center = Offset(x, y), radius = r),
                radius = r, center = Offset(x, y),
            )
            // sitenin --ff-mesh-1/2/3 ışıkları (sitede tam sayfa gradyan; burada daha görünür olsun diye güçlendirildi)
            fun m(i: Int) = mesh[i].copy(alpha = (mesh[i].alpha * 3.2f).coerceAtMost(1f))
            blob(m(0), w * (0.15f + 0.5f * a), h * (0.12f + 0.15f * c), w * 0.75f)
            blob(m(1), w * (0.95f - 0.4f * c), h * (0.45f + 0.2f * a), w * 0.7f)
            // üçüncü leke: altın yerine ikincil rengin açığı (çamurlu kahverengi görünmesin)
            blob(m(2), w * (0.2f + 0.3f * c), h * (0.88f - 0.15f * a), w * 0.6f)
        }
    }
}

/** Modifier zinciri dışından kullanmak için */
fun backdropSourceModifier(b: Backdrop): Modifier = Modifier.backdropSource(b)
