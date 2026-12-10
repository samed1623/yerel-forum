package com.yerel.forum.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.NavigationBarItem
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.vector.ImageVector
import com.yerel.forum.ui.Ic
import com.yerel.forum.ui.bubbleClick
import com.yerel.forum.ui.glass
import com.yerel.forum.ui.glassCard
import com.yerel.forum.ui.liquidGlass
import com.yerel.forum.ui.LocalBackdrop
import com.yerel.forum.ui.animatedBubbleColor
import com.yerel.forum.ui.theme.LocalBubble
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import com.yerel.forum.ui.IcText
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import coil3.compose.AsyncImage
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yerel.forum.data.ForumRef
import com.yerel.forum.ui.ForumViewModel
import com.yerel.forum.ui.Screen
import com.yerel.forum.ui.theme.board
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// ---------------- MyBB tarzı ortak parçalar ----------------

private val tr = Locale("tr", "TR")

/** Balon stilinde yüzen alt çubuğun kapladığı yükseklik: kaydırılan içeriğin sonuna bu kadar boşluk eklenir */
val LocalNavOverlay = androidx.compose.runtime.staticCompositionLocalOf { 0.dp }

/** Tarih görünümü tercihi (KP → Tercihler). MainActivity ayarlardan günceller. */
object DateStyle { @Volatile var relative = false }

/** MyBB biçimi: "Bugün, 14:05" · "Dün, 09:12" · "12-03-2025, 18:40" — ya da göreli: "5 dk önce" */
fun mybbDate(ms: Long): String {
    if (ms <= 0) return "-"
    if (DateStyle.relative) {
        val sec = (System.currentTimeMillis() - ms) / 1000
        return when {
            sec < 60 -> "az önce"
            sec < 3600 -> "${sec / 60} dk önce"
            sec < 86400 -> "${sec / 3600} saat önce"
            sec < 30 * 86400 -> "${sec / 86400} gün önce"
            sec < 365 * 86400 -> "${sec / (30 * 86400)} ay önce"
            else -> "${sec / (365 * 86400)} yıl önce"
        }
    }
    val c = Calendar.getInstance(); val today = c.get(Calendar.DAY_OF_YEAR) to c.get(Calendar.YEAR)
    c.add(Calendar.DAY_OF_YEAR, -1); val yesterday = c.get(Calendar.DAY_OF_YEAR) to c.get(Calendar.YEAR)
    c.timeInMillis = ms; val d = c.get(Calendar.DAY_OF_YEAR) to c.get(Calendar.YEAR)
    val time = SimpleDateFormat("HH:mm", tr).format(Date(ms))
    return when (d) {
        today -> "Bugün, $time"
        yesterday -> "Dün, $time"
        else -> SimpleDateFormat("dd-MM-yyyy, HH:mm", tr).format(Date(ms))
    }
}

fun monthYear(ms: Long): String = if (ms <= 0) "-" else SimpleDateFormat("MMMM yyyy", tr).format(Date(ms))

fun groupColor(hex: String?): Color? = hex?.removePrefix("#")?.let {
    when (it.length) {
        6 -> it.toLongOrNull(16)?.let { v -> Color(0xFF000000 or v) }
        3 -> "${it[0]}${it[0]}${it[1]}${it[1]}${it[2]}${it[2]}".toLongOrNull(16)?.let { v -> Color(0xFF000000 or v) }
        else -> null
    }
}

/** Grup rengiyle kullanıcı adı (MyBB'de yönetici kırmızı/kalın gibi) */
@Composable
fun UserName(name: String, color: String?, size: Int = 14, onClick: (() -> Unit)? = null) {
    val c = groupColor(color)
    Text(
        name,
        color = c ?: board.link,
        fontWeight = if (c != null) FontWeight.Bold else FontWeight.SemiBold,
        fontSize = size.sp,
        maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
    )
}

@Composable
fun Stars(n: Int) {
    if (n > 0) Row(horizontalArrangement = Arrangement.spacedBy((-1).dp)) {
        repeat(n.coerceAtMost(10)) { Icon(Ic.Star, null, tint = board.star, modifier = Modifier.size(13.dp)) }
    }
}

@Composable
fun Avatar(name: String, color: String?, size: Int = 40, url: String = "") {
    val bg = groupColor(color) ?: MaterialTheme.colorScheme.primary
    Box(Modifier.size(size.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
        Text(name.firstOrNull()?.uppercase() ?: "?", color = Color.White, fontWeight = FontWeight.Black, fontSize = (size / 2.3).sp)
        // Resim varsa harfin üstüne çizilir; yüklenemezse harf görünür kalır
        if (url.isNotBlank()) AsyncImage(
            model = url, contentDescription = name, contentScale = ContentScale.Crop,
            modifier = Modifier.size(size.dp).clip(CircleShape),
        )
    }
}

/** Forum/konu durum ikonu: tonal yuvarlak kare; yeni mesaj varsa vurgu renginde dolu */
@Composable
fun StatusIcon(active: Boolean, locked: Boolean = false, sticky: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    val bg = if (active) cs.primary else cs.surfaceContainerHighest
    val fg = if (active) cs.onPrimary else cs.onSurfaceVariant
    Box(
        Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            when { locked -> Ic.Lock; sticky -> Ic.Pin; active -> Ic.Forum; else -> Ic.Chat },
            contentDescription = null, tint = fg, modifier = Modifier.size(21.dp),
        )
    }
}

/** Bölüm kartı: tonal yüzey, büyük köşeler, ikonlu başlık */
@Composable
fun TableBox(
    title: String?, modifier: Modifier = Modifier, subtitle: String? = null, icon: ImageVector? = null,
    /** Başlık şeridinin arkasındaki görsel (sitedeki kategori/istatistik başlık çizimleri) */
    cover: Int? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    Column(
        modifier.fillMaxWidth().then(
            if (LocalBubble.current) Modifier.glassCard(shape) // cam baloncuk kart
            else Modifier.clip(shape).background(cs.surfaceContainer)),
    ) {
        if (title != null) Row(
            Modifier.fillMaxWidth()
                .then(if (cover != null) Modifier.coverImage(cover, cs.surfaceContainer) else Modifier)
                .padding(start = 16.dp, end = 16.dp, top = if (cover != null) 22.dp else 16.dp, bottom = if (cover != null) 16.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(cs.primaryContainer), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = cs.primary, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, color = cs.onSurface, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                if (!subtitle.isNullOrBlank()) Text(subtitle, color = cs.onSurfaceVariant, fontSize = 12.sp)
            }
        }
        content()
    }
}

/** Başlık arkasına görsel + aşağı doğru kartın rengine eriyen gradyan (ffm3 "ambient banner artworks") */
@Composable
private fun Modifier.coverImage(res: Int, fade: Color): Modifier {
    val painter = androidx.compose.ui.res.painterResource(res)
    // görsel yalnız başlık şeridinin içinde kalsın (taşıp alttaki satırların üstüne binmesin)
    return this.clipToBounds().drawBehind {
        val ps = painter.intrinsicSize
        // genişliğe göre ölçekle, dikeyde ortadan kırp
        val sc = maxOf(size.width / ps.width, size.height / ps.height)
        val w = ps.width * sc; val h = ps.height * sc
        translate((size.width - w) / 2f, (size.height - h) / 2f) { with(painter) { draw(androidx.compose.ui.geometry.Size(w, h), alpha = 0.85f) } }
        drawRect(Brush.horizontalGradient(listOf(fade.copy(alpha = 0.92f), fade.copy(alpha = 0.55f), fade.copy(alpha = 0.15f))))
        // alt kenar kartın rengine erisin (keskin çizgi kalmasın)
        drawRect(Brush.verticalGradient(0.55f to Color.Transparent, 1f to fade))
    }
}

/** Sütun başlığı satırı (MyBB "tcat"): küçük, sönük, isteğe bağlı ikonlu */
@Composable
fun Tcat(text: String, right: String? = null, icon: ImageVector? = null) {
    val b = board
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp)); Spacer(Modifier.width(6.dp)) }
        Text(text.uppercase(java.util.Locale("tr")), color = b.onTcat, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 0.8.sp, modifier = Modifier.weight(1f))
        if (right != null) Text(right.uppercase(java.util.Locale("tr")), color = b.onTcat, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 0.8.sp)
    }
}

@Composable
fun rowColor(i: Int) = if (i % 2 == 0) board.trow1 else board.trow2

@Composable
fun RowDivider() = Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(board.border))

/** Üst çubuk: geri, forum adı, bildirim, ayarlar ve avatar */
@Composable
fun BoardHeader(vm: ForumViewModel) {
    // Balon stilinde üst çubuğu MainActivity yüzen cam olarak çizer
    if (LocalBubble.current && LocalChrome.current != null) return
    val b = board
    val cs = MaterialTheme.colorScheme
    val me = vm.me
    val bubble = LocalBubble.current
    // Balon stilinde üst düğmeler cam baloncuk içinde (iOS gibi)
    val pill = if (bubble) Modifier.padding(horizontal = 3.dp).size(42.dp).glass(elevation = 4.dp) else Modifier
    Column(Modifier.fillMaxWidth().background(if (bubble) Color.Transparent else cs.background).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (vm.canGoBack && bubble) IconButton(onClick = vm::back, modifier = Modifier.padding(start = 6.dp).then(pill)) {
                Icon(Ic.Back, "Geri", tint = b.onHeader)
            } else if (vm.canGoBack) androidx.compose.material3.FilledTonalIconButton(onClick = vm::back, modifier = Modifier.padding(start = 4.dp)) {
                Icon(Ic.Back, "Geri")
            } else Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).padding(start = 8.dp).clickable { vm.resetTo(Screen.Index) }) {
                Text(vm.info?.name ?: if (vm.isDemo) "Demo Forum" else "Forum FENA", color = b.onHeader,
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (vm.isDemo) Text("demo modu · sahte veriler", color = cs.primary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (me != null) IconButton(onClick = { vm.go(Screen.Notices) }, modifier = pill) {
                BadgedBox(badge = { if (vm.unreadNotices > 0) Badge { Text("${vm.unreadNotices.coerceAtMost(99)}") } }) {
                    Icon(if (vm.unreadNotices > 0) Ic.BellOn else Ic.BellOutlined, "Bildirimler", tint = b.onHeader)
                }
            }
            IconButton(onClick = { vm.go(Screen.Settings) }, modifier = pill) { Icon(Ic.SettingsOutlined, "Ayarlar", tint = b.onHeader) }
            if (me != null) {
                val av = vm.myProfile?.avatar.orEmpty()
                Box(Modifier.padding(start = 2.dp, end = 10.dp).clip(CircleShape).clickable { vm.go(Screen.UserCP) }) { Avatar(me.second, null, size = 34, url = av) }
            } else if (vm.canGoBack) androidx.compose.material3.FilledTonalIconButton(onClick = { vm.go(Screen.Login()) }, modifier = Modifier.padding(end = 6.dp)) {
                Icon(Ic.Login, "Giriş")
            } else androidx.compose.material3.FilledTonalButton(onClick = { vm.go(Screen.Login()) }, modifier = Modifier.padding(end = 8.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp)) {
                Icon(Ic.Login, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Giriş")
            }
        }
    }
}

/** Aşağı çekip yenileme; gösterge yüzen cam üst çubuğun altında görünür */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun RefreshBox(isRefreshing: Boolean, onRefresh: () -> Unit, modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) {
    val st = androidx.compose.material3.pulltorefresh.rememberPullToRefreshState()
    val top = LocalTopOverlay.current
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = isRefreshing, onRefresh = onRefresh, modifier = modifier, state = st,
        indicator = {
            androidx.compose.material3.pulltorefresh.PullToRefreshDefaults.Indicator(
                state = st, isRefreshing = isRefreshing, modifier = Modifier.align(Alignment.TopCenter).padding(top = top))
        },
        content = content,
    )
}

/** Gezinti yolu: Forum › Kategori › Forum (hap şeklinde çipler) */
@Composable
fun Breadcrumb(vm: ForumViewModel, items: List<ForumRef>, current: String? = null) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val link = board.link
        Row(Modifier.clip(CircleShape).background(cs.surfaceContainerHigh).clickable { vm.resetTo(Screen.Index) }.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(Ic.Home, null, tint = link, modifier = Modifier.size(15.dp)); Spacer(Modifier.width(4.dp))
            Text(vm.info?.name ?: "Forum", color = link, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        val sep: @Composable () -> Unit = { Icon(Ic.Forward, null, tint = cs.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp).size(14.dp)) }
        items.forEachIndexed { i, r ->
            sep()
            val isCategory = i == 0 // en üstteki öğe kategoridir (tıklanmaz)
            Text(r.name, color = if (isCategory) cs.onSurfaceVariant else link, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = if (isCategory) Modifier else Modifier.clip(CircleShape).clickable { vm.go(Screen.Forum(r.fid)) }.padding(horizontal = 4.dp, vertical = 5.dp))
        }
        if (current != null) {
            sep()
            Text(current, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
        }
    }
}

/** Sayfalama: hap şeklinde sayfa düğmeleri */
@Composable
fun Pager(page: Int, pages: Int, onPage: (Int) -> Unit) {
    if (pages <= 1) return
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Sayfa $page / $pages", fontSize = 12.sp, color = cs.onSurfaceVariant, modifier = Modifier.padding(end = 4.dp))
        val shown = (1..pages).filter { it == 1 || it == pages || kotlin.math.abs(it - page) <= 2 }
        var prev = 0
        for (p in shown) {
            if (p - prev > 1) Text("…", fontSize = 12.sp, color = cs.onSurfaceVariant)
            val cur = p == page
            Box(
                Modifier.size(36.dp).clip(if (cur) RoundedCornerShape(12.dp) else CircleShape)
                    .background(if (cur) cs.primary else cs.surfaceContainerHigh)
                    .clickable(enabled = !cur) { onPage(p) },
                contentAlignment = Alignment.Center,
            ) {
                Text("$p", fontSize = 13.sp, fontWeight = if (cur) FontWeight.Black else FontWeight.SemiBold,
                    color = if (cur) cs.onPrimary else cs.onSurface)
            }
            prev = p
        }
    }
}

@Composable
fun LoadingBox() {
    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(strokeWidth = 5.dp) }
}

@Composable
fun ErrorBox(message: String, onRetry: (() -> Unit)? = null) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(72.dp).clip(RoundedCornerShape(24.dp)).background(cs.errorContainer), contentAlignment = Alignment.Center) {
            Icon(Ic.Error, null, tint = cs.error, modifier = Modifier.size(38.dp))
        }
        Text(message, textAlign = TextAlign.Center, color = cs.onSurfaceVariant)
        if (onRetry != null) Button(onClick = onRetry) { Icon(Ic.Undo, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Tekrar dene") }
    }
}

/** Uyarı / bilgi kutusu (MyBB "pm_alert" gibi): tonal kap + ikon */
@Composable
fun InfoBar(text: String, action: String? = null, icon: ImageVector? = null, onAction: (() -> Unit)? = null) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
            .background(cs.secondaryContainer)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon ?: Ic.Error, null, tint = cs.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Text(text, fontSize = 13.sp, color = cs.onSecondaryContainer, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) androidx.compose.material3.FilledTonalButton(onClick = onAction, modifier = Modifier.padding(start = 8.dp)) { Text(action) }
    }
}


/** Sitenin üst yazısı (MyBB'de ayar yok; forumfena.com temasındaki slogan) */
const val FENA_TAGLINE = "Sorularını paylaş, toplulukla tartış ve en güncel konuları keşfet."
fun boardTagline(vm: ForumViewModel): String = vm.info?.description?.takeIf { it.isNotBlank() } ?: FENA_TAGLINE

/** Alt gezinme çubuğu: Ana Sayfa · Yeni · Mesajlar · Ara · Menü (seçili ikon dolu, diğerleri çizgi) */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun BottomNav(vm: ForumViewModel) {
    val me = vm.me
    var menu by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    val s = vm.screen
    if (LocalBubble.current) {
        // iOS × Android 17: ekranın altında yüzen sıvı cam kapsül. Seçili sekmenin baloncuğu bir sekmeden
        // diğerine akarak (önce ön kenarı, sonra arka kenarı yetişerek) kayar. Aşağı kaydırınca çubuk gizlenir.
        val chrome = LocalChrome.current
        val hide by androidx.compose.animation.core.animateFloatAsState(
            if (chrome?.navHidden == true && !menu) 1f else 0f,
            androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 260f), label = "çubuk")
        val sel = when {
            menu -> 4
            s == Screen.Index -> 0
            s is Screen.Latest -> 1
            s is Screen.PmList || s is Screen.PmRead -> 2
            s == Screen.Search -> 3
            else -> -1
        }
        val haptic = com.yerel.forum.ui.rememberHaptic()
        Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 10.dp)
            .graphicsLayer { translationY = hide * 130.dp.toPx(); alpha = 1f - hide * 0.6f }) {
            androidx.compose.foundation.layout.BoxWithConstraints(
                Modifier.fillMaxWidth().height(66.dp).liquidGlass(LocalBackdrop.current, CircleShape).padding(5.dp),
            ) {
                val step = maxWidth / 5
                var prev by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(sel) }
                val right = sel >= prev
                val fast = androidx.compose.animation.core.spring<androidx.compose.ui.unit.Dp>(dampingRatio = 0.9f, stiffness = 520f)
                val slow = androidx.compose.animation.core.spring<androidx.compose.ui.unit.Dp>(dampingRatio = 0.92f, stiffness = 230f)
                val target = if (sel >= 0) sel else prev.coerceAtLeast(0)
                val left by androidx.compose.animation.core.animateDpAsState(step * target, if (right) slow else fast, label = "sol")
                val rightEdge by androidx.compose.animation.core.animateDpAsState(step * (target + 1), if (right) fast else slow, label = "sağ")
                val shown by androidx.compose.animation.core.animateFloatAsState(if (sel >= 0) 1f else 0f, label = "görün")
                androidx.compose.runtime.SideEffect { if (sel >= 0) prev = sel }
                // akan baloncuk
                Box(Modifier.offset(x = left).width(rightEdge - left).fillMaxHeight()
                    .graphicsLayer { alpha = shown; scaleY = 0.85f + 0.15f * shown }
                    .clip(CircleShape)
                    .background(Brush.linearGradient(com.yerel.forum.ui.theme.LocalBrand.current.grad.map { it.copy(alpha = 0.36f) }))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape))
                Row(Modifier.fillMaxSize()) {
                    val tap: (() -> Unit) -> () -> Unit = { f -> { haptic(false); f() } }
                    BubbleNavItem("Ana Sayfa", Ic.Home, Ic.HomeOutlined, sel == 0, onClick = tap { vm.resetTo(Screen.Index) })
                    BubbleNavItem("Yeni", Ic.New, Ic.NewOutlined, sel == 1, onClick = tap { vm.go(Screen.Latest(if (me != null) "new" else "today")) })
                    BubbleNavItem("Mesajlar", Ic.Mail, Ic.MailOutlined, sel == 2, badge = vm.unreadPms, onClick = tap { vm.go(if (me != null) Screen.PmList() else Screen.Login()) })
                    BubbleNavItem("Ara", Ic.Search, Ic.SearchOutlined, sel == 3, onClick = tap { vm.go(Screen.Search) })
                    BubbleNavItem("Menü", Ic.Menu, Ic.MenuOutlined, sel == 4, onClick = tap { menu = true })
                }
            }
        }
    } else androidx.compose.material3.NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer, contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp) {
        NavItem("Ana Sayfa", Ic.Home, Ic.HomeOutlined, s == Screen.Index) { vm.resetTo(Screen.Index) }
        NavItem("Yeni", Ic.New, Ic.NewOutlined, s is Screen.Latest) { vm.go(Screen.Latest(if (me != null) "new" else "today")) }
        NavItem("Mesajlar", Ic.Mail, Ic.MailOutlined, s is Screen.PmList || s is Screen.PmRead, badge = vm.unreadPms) { vm.go(if (me != null) Screen.PmList() else Screen.Login()) }
        NavItem("Ara", Ic.Search, Ic.SearchOutlined, s == Screen.Search) { vm.go(Screen.Search) }
        NavItem("Menü", Ic.Menu, Ic.MenuOutlined, menu) { menu = true }
    }
    if (menu) androidx.compose.material3.ModalBottomSheet(onDismissRequest = { menu = false },
        containerColor = if (LocalBubble.current) MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.86f) else MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
        modifier = if (LocalBubble.current) Modifier.androidBorder(RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp)) else Modifier) {
        if (LocalBubble.current) GlassScrim()
        val go: (Screen) -> Unit = { menu = false; vm.go(it) }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp)) {
            if (me != null) {
                SheetGroup {
                    SheetLink(Ic.Person, "Profilim") { go(Screen.Profile(me.first)) }
                    SheetLink(Ic.Tune, "Kontrol Paneli (KP)") { go(Screen.UserCP) }
                    SheetLink(Ic.Bell, if (vm.unreadNotices > 0) "Bildirimler (${vm.unreadNotices})" else "Bildirimler") { go(Screen.Notices) }
                    SheetLink(Ic.Star, "Takip ettiğim konular") { go(Screen.Subscriptions) }
                    SheetLink(Ic.Bookmark, "Kaydedilen konular") { go(Screen.Bookmarks) }
                    SheetLink(Ic.Save, "Taslaklarım") { go(Screen.Drafts) }
                    if (vm.isMod) SheetLink(Ic.Shield, "Moderatör Paneli") { go(Screen.ModCP) }
                    if (vm.isAdmin) SheetLink(Ic.Wrench, "Yönetim Paneli") { go(Screen.Admin) }
                }
            }
            SheetGroup {
                SheetLink(Ic.News, "Portal") { go(Screen.Portal) }
                SheetLink(Ic.Group, "Üyeler") { go(Screen.Members) }
                SheetLink(Ic.Trophy, "Lider Tablosu") { go(Screen.Leaderboard) }
                SheetLink(Ic.Police, "Forum Ekibi") { go(Screen.Team) }
                SheetLink(Ic.Calendar, "Takvim") { go(Screen.Calendar()) }
                SheetLink(Ic.Online, "Kimler Çevrimiçi") { go(Screen.Online) }
                SheetLink(Ic.Ban, "Site Kuralları") { go(Screen.Rules()) }
                SheetLink(Ic.Today, "Bugünün Mesajları") { go(Screen.Latest("today")) }
            }
            SheetGroup {
                SheetLink(Ic.Settings, "Ayarlar") { go(Screen.Settings) }
                if (me == null) {
                    SheetLink(Ic.Login, "Giriş Yap") { go(Screen.Login()) }
                    SheetLink(Ic.Sparkle, "Ücretsiz Katıl") { go(Screen.Login(register = true)) }
                } else SheetLink(Ic.Logout, "Çıkış", danger = true) { menu = false; vm.logout() }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.NavItem(label: String, icon: ImageVector, iconOff: ImageVector, selected: Boolean, badge: Int = 0, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    NavigationBarItem(
        selected = selected, onClick = onClick,
        icon = { BadgedBox(badge = { if (badge > 0) Badge { Text("${badge.coerceAtMost(99)}") } }) { Icon(if (selected) icon else iconOff, label) } },
        label = { Text(label, fontSize = 11.sp, maxLines = 1, softWrap = false, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium) },
        colors = androidx.compose.material3.NavigationBarItemDefaults.colors(
            selectedIconColor = cs.onPrimary, selectedTextColor = cs.onSurface,
            unselectedIconColor = cs.onSurfaceVariant, unselectedTextColor = cs.onSurfaceVariant,
            indicatorColor = cs.primary),
    )
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.BubbleNavItem(label: String, icon: ImageVector, iconOff: ImageVector, selected: Boolean, badge: Int = 0, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val fg = animatedBubbleColor(selected, cs.primary, cs.onSurfaceVariant)
    Column(
        Modifier.weight(1f).fillMaxHeight().clip(CircleShape).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        BadgedBox(badge = { if (badge > 0) Badge { Text("${badge.coerceAtMost(99)}") } }) {
            Icon(if (selected) icon else iconOff, label, tint = fg, modifier = Modifier.size(24.dp))
        }
        Text(label, fontSize = 10.sp, maxLines = 1, softWrap = false, color = fg,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
    }
}

/** Menü sayfasında gruplanmış kart (M3 Expressive liste grubu) */
@Composable
private fun SheetGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(vertical = 4.dp),
        content = content,
    )
}

@Composable
private fun SheetLink(icon: ImageVector, text: String, danger: Boolean = false, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val fg = if (danger) cs.error else cs.primary
    Row(
        Modifier.fillMaxWidth().bubbleClick(pressedScale = 0.97f, onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(fg.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(14.dp))
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = if (danger) cs.error else cs.onSurface, modifier = Modifier.weight(1f))
        Icon(Ic.Forward, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
}

/** Misafirlere ana sayfada sitedeki "Welcome" kutusu */
@Composable
fun GuestWelcome(vm: ForumViewModel) {
    if (vm.me != null) return
    val cs = MaterialTheme.colorScheme
    androidx.compose.material3.Surface(color = cs.primaryContainer, shape = MaterialTheme.shapes.extraLarge, modifier = Modifier.fillMaxWidth()) {
        // sitedeki gibi hero görseli + gradyan kaplama
        Box {
        androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.yerel.forum.R.drawable.ff_hero_bg), null,
            contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(cs.background.copy(alpha = 0.92f), cs.background.copy(alpha = 0.45f)))))
        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(logoRes()), "Forum FENA", Modifier.size(52.dp))
            Text("${vm.info?.name ?: "Forum FENA"}'ya hoş geldin", color = cs.onPrimaryContainer, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
            Text(boardTagline(vm), color = cs.onSurfaceVariant, fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.go(Screen.Login(register = true)) }) { Text("Ücretsiz Katıl") }
                OutlinedButton(onClick = { vm.go(Screen.Login()) }) { Text("Giriş Yap") }
            }
        }
        }
    }
}

/** Temaya göre sitenin F logosu (koyu zeminde beyaz F, açıkta koyu F) */
@Composable
fun logoRes(): Int = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) com.yerel.forum.R.drawable.ff_logo_mark else com.yerel.forum.R.drawable.ff_logo_mark_light
