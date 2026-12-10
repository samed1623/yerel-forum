package com.yerel.forum.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.yerel.forum.ui.ForumViewModel
import com.yerel.forum.ui.Ic
import com.yerel.forum.ui.LocalBackdrop
import com.yerel.forum.ui.Screen
import com.yerel.forum.ui.liquidGlass
import com.yerel.forum.ui.theme.LocalBubble

/*
 * Balon stilinin "kabuğu": yüzen cam üst çubuk (kaydırınca büyük başlık küçülür),
 * kaydırınca gizlenen alt çubuk, açılır pencerelerde arkayı bulanıklaştırma.
 */

/** Ekran kabuğunun anlık durumu (MainActivity tutar) */
@Stable
class Chrome {
    /** 0 = büyük başlık açık, 1 = tamamen küçülmüş */
    var collapse by mutableFloatStateOf(0f)
    var navHidden by mutableStateOf(false)
    /** Açık cam pencere/menü sayısı: 0'dan büyükse arka plan bulanıklaşır */
    var scrims by mutableIntStateOf(0)
    private var offset = 0f

    fun reset() { offset = 0f; collapse = 0f; navHidden = false }

    /** Kaydırmaları dinler: aşağı kayınca başlık küçülür ve alt çubuk gizlenir, yukarı kayınca geri gelir */
    fun connection(rangePx: Float) = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            val dy = consumed.y
            offset = (offset - dy).coerceIn(0f, rangePx)
            collapse = if (rangePx > 0f) offset / rangePx else 0f
            if (dy < -6f) navHidden = true else if (dy > 6f) navHidden = false
            if (available.y > 0f) { offset = 0f; collapse = 0f; navHidden = false } // en üstte çekince
            return Offset.Zero
        }
    }
}

val LocalChrome = staticCompositionLocalOf<Chrome?> { null }

/** Balon stilinde yüzen üst çubuğun (büyük başlıklı) yüksekliği: kaydırılan içeriğin başına bu kadar boşluk eklenir */
val LocalTopOverlay = staticCompositionLocalOf { 0.dp }

/** Büyük başlık alanı (küçülen kısım) */
val LargeTitleHeight = 46.dp
val TopRowHeight = 60.dp

@Composable
fun topOverlayHeight(): Dp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + TopRowHeight + LargeTitleHeight + 8.dp

/** Ekranın başlığı (iOS'taki büyük başlık gibi) */
fun screenTitle(vm: ForumViewModel): String {
    val forumName = vm.info?.name ?: if (vm.isDemo) "Demo Forum" else "Forum FENA"
    return when (val s = vm.screen) {
        Screen.Index -> forumName
        is Screen.Forum -> vm.forum.data?.takeIf { it.fid == s.fid }?.name ?: "Forum"
        is Screen.Thread -> vm.thread.data?.thread?.subject ?: "Konu"
        is Screen.NewThread -> "Yeni Konu"
        is Screen.Login -> if (s.register) "Kayıt Ol" else "Giriş Yap"
        is Screen.Profile -> vm.profile.data?.username ?: "Profil"
        Screen.Search -> "Ara"
        is Screen.EditPost -> "Mesajı Düzenle"
        Screen.Members -> "Üyeler"
        is Screen.PmList -> "Mesajlar"
        is Screen.PmRead -> "Mesaj"
        is Screen.PmCompose -> "Yeni Mesaj"
        Screen.ModCP -> "Moderatör Paneli"
        Screen.Admin -> "Yönetim Paneli"
        Screen.Portal -> "Portal"
        is Screen.Calendar -> "Takvim"
        is Screen.Event -> "Etkinlik"
        Screen.Team -> "Forum Ekibi"
        Screen.Leaderboard -> "Lider Tablosu"
        Screen.Online -> "Kimler Çevrimiçi"
        is Screen.Announcement -> "Duyuru"
        Screen.UserCP -> "Kontrol Paneli"
        Screen.Notices -> "Bildirimler"
        Screen.Subscriptions -> "Takip Edilenler"
        Screen.Bookmarks -> "Kaydedilenler"
        is Screen.Rules -> "Site Kuralları"
        is Screen.UserContent -> s.name
        Screen.LostPassword -> "Şifremi Unuttum"
        is Screen.Latest -> if (s.mode == "new") "Yeni Mesajlar" else "Bugün"
        Screen.Drafts -> "Taslaklar"
        Screen.Settings -> "Ayarlar"
    }
}

/**
 * Yüzen cam üst çubuk: arkasından kayan içeriği bulanıklaştırır.
 * Üst sırada geri, küçük başlık (küçülünce görünür), bildirim, ayarlar, avatar; altında büyük başlık.
 */
@Composable
fun GlassTopBar(vm: ForumViewModel, chrome: Chrome) {
    val cs = MaterialTheme.colorScheme
    val me = vm.me
    val title = screenTitle(vm)
    val c by animateFloatAsState(chrome.collapse, spring(dampingRatio = 1f, stiffness = Spring.StiffnessLow), label = "başlık")
    val status = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val shape = RoundedCornerShape(bottomStart = 30.dp, bottomEnd = 30.dp)
    Column(
        Modifier.fillMaxWidth()
            .liquidGlass(LocalBackdrop.current, shape, elevation = (6 + 10 * c).dp)
            .padding(top = status),
    ) {
        Row(Modifier.fillMaxWidth().height(TopRowHeight).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val pill = Modifier.padding(horizontal = 5.dp).size(42.dp).clip(CircleShape).background(cs.onSurface.copy(alpha = 0.08f))
            if (vm.canGoBack) IconButton(onClick = vm::back, modifier = pill) { Icon(Ic.Back, "Geri", tint = cs.onSurface) }
            else Spacer(Modifier.width(8.dp))
            // Küçük başlık: büyük başlık kaybolurken belirir
            Column(Modifier.weight(1f).padding(horizontal = 10.dp).alpha(c).clickable(enabled = c > 0.5f) { vm.resetTo(Screen.Index) }) {
                androidx.compose.animation.Crossfade(title, animationSpec = androidx.compose.animation.core.tween(250), label = "küçük başlık") { t ->
                    Text(t, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = cs.onSurface)
                }
            }
            if (me != null) IconButton(onClick = { vm.go(Screen.Notices) }, modifier = pill) {
                BadgedBox(badge = { if (vm.unreadNotices > 0) Badge { Text("${vm.unreadNotices.coerceAtMost(99)}") } }) {
                    Icon(if (vm.unreadNotices > 0) Ic.BellOn else Ic.BellOutlined, "Bildirimler", tint = cs.onSurface)
                }
            }
            IconButton(onClick = { vm.go(Screen.Settings) }, modifier = pill) { Icon(Ic.SettingsOutlined, "Ayarlar", tint = cs.onSurface) }
            if (me != null) Box(Modifier.padding(start = 6.dp, end = 6.dp).clip(CircleShape).clickable { vm.go(Screen.UserCP) }) {
                Avatar(me.second, null, size = 38, url = vm.myProfile?.avatar.orEmpty())
            } else IconButton(onClick = { vm.go(Screen.Login()) }, modifier = pill.background(cs.primary, CircleShape)) {
                Icon(Ic.Login, "Giriş", tint = cs.onPrimary)
            }
        }
        // Büyük başlık: kaydırınca yukarı kayıp sönerek kapanır
        Box(Modifier.fillMaxWidth().height(LargeTitleHeight * (1f - c) + 8.dp)) {
            Row(Modifier.padding(horizontal = 20.dp).graphicsLayer {
                alpha = 1f - c; translationY = -24.dp.toPx() * c
                scaleX = 1f - 0.12f * c; scaleY = 1f - 0.12f * c; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
            }) {
                // ana sayfada sitenin F logosu
                if (vm.screen == Screen.Index) {
                    androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(logoRes()), null, Modifier.padding(end = 10.dp).size(34.dp, 38.dp))
                }
                Column {
                androidx.compose.animation.Crossfade(title, animationSpec = androidx.compose.animation.core.tween(280), label = "büyük başlık") { t ->
                    Text(t, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, color = cs.onSurface)
                }
                if (vm.isDemo && vm.screen == Screen.Index) Text("demo modu · sahte veriler", color = cs.primary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/** Cam pencere/menü açıkken arkadaki ekranın bulanıklaşmasını ister */
@Composable
fun GlassScrim() {
    val chrome = LocalChrome.current ?: return
    DisposableEffect(chrome) { chrome.scrims++; onDispose { chrome.scrims-- } }
}

/**
 * Cam uyarı penceresi: Material 3 AlertDialog'un aynısı (Android düğmeleri ve davranışı korunur),
 * balon stilinde yarı saydam cam zemin, parlak kenar ve arkasında bulanık ekran.
 */
@Composable
fun AlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    properties: DialogProperties = DialogProperties(),
) {
    val bubble = LocalBubble.current
    if (bubble) GlassScrim()
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(36.dp)
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismissRequest, confirmButton = confirmButton,
        modifier = if (bubble) modifier.androidBorder(shape) else modifier,
        dismissButton = dismissButton, icon = icon, title = title, text = text,
        shape = if (bubble) shape else androidx.compose.material3.AlertDialogDefaults.shape,
        containerColor = if (bubble) cs.surfaceContainerHigh.copy(alpha = 0.88f) else androidx.compose.material3.AlertDialogDefaults.containerColor,
        properties = properties,
    )
}

/** Cam kenarı: üstten ışık alan ince çizgi */
fun Modifier.androidBorder(shape: androidx.compose.ui.graphics.Shape): Modifier =
    this.border(BorderStroke(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.3f), Color.White.copy(alpha = 0.04f)))), shape)
