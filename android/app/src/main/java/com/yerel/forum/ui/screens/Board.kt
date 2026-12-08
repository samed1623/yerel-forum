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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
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
    if (n > 0) Text("★".repeat(n.coerceAtMost(10)), color = board.star, fontSize = 12.sp, letterSpacing = 1.sp)
}

@Composable
fun Avatar(name: String, color: String?, size: Int = 40, url: String = "") {
    val bg = groupColor(color) ?: MaterialTheme.colorScheme.primary
    Box(Modifier.size(size.dp).clip(MaterialTheme.shapes.small).background(bg), contentAlignment = Alignment.Center) {
        Text(name.firstOrNull()?.uppercase() ?: "?", color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size / 2.2).sp)
        // Resim varsa harfin üstüne çizilir; yüklenemezse harf görünür kalır
        if (url.isNotBlank()) AsyncImage(
            model = url, contentDescription = name, contentScale = ContentScale.Crop,
            modifier = Modifier.size(size.dp).clip(MaterialTheme.shapes.small),
        )
    }
}

/** Forum durum ikonu: son 24 saatte mesaj varsa dolu ("yeni mesaj var") */
@Composable
fun StatusIcon(active: Boolean, locked: Boolean = false, sticky: Boolean = false) {
    val b = board
    Box(
        Modifier.size(30.dp).clip(CircleShape)
            .background(if (active) b.link else Color.Transparent)
            .border(2.dp, if (active) b.link else b.border, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            when { locked -> "🔒"; sticky -> "📌"; active -> "✦"; else -> "" },
            fontSize = if (locked || sticky) 13.sp else 12.sp,
            color = if (active) Color.White else b.link,
        )
    }
}

/** MyBB "tborder" tablosu: mavi başlık (thead) + satırlar */
@Composable
fun TableBox(title: String?, modifier: Modifier = Modifier, subtitle: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val b = board
    Column(
        modifier.fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .border(1.dp, b.border, MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surface),
    ) {
        if (title != null) Column(Modifier.fillMaxWidth().background(b.thead).padding(horizontal = 12.dp, vertical = 9.dp)) {
            Text(title, color = b.onThead, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            if (!subtitle.isNullOrBlank()) Text(subtitle, color = b.onThead.copy(alpha = 0.8f), fontSize = 12.sp)
        }
        content()
    }
}

/** Gri sütun başlığı satırı (tcat) */
@Composable
fun Tcat(text: String, right: String? = null) {
    val b = board
    Row(Modifier.fillMaxWidth().background(b.tcat).padding(horizontal = 12.dp, vertical = 5.dp)) {
        Text(text, color = b.onTcat, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1f))
        if (right != null) Text(right, color = b.onTcat, fontWeight = FontWeight.Bold, fontSize = 12.sp)
    }
}

@Composable
fun rowColor(i: Int) = if (i % 2 == 0) board.trow1 else board.trow2

@Composable
fun RowDivider() = Box(Modifier.fillMaxWidth().height(1.dp).background(board.border))

/** Üst şerit: forum adı, kullanıcı bağlantıları, ayarlar */
@Composable
fun BoardHeader(vm: ForumViewModel) {
    val b = board
    val me = vm.me
    Column(Modifier.fillMaxWidth().background(b.header).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (vm.canGoBack) IconButton(onClick = vm::back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri", tint = b.onHeader) }
            else Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).clickable { vm.resetTo(Screen.Index) }) {
                Text(vm.info?.name ?: if (vm.isDemo) "Demo Forum" else "Forum FENA", color = b.onHeader,
                    fontWeight = FontWeight.Bold, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (vm.isDemo) "demo modu · sahte veriler" else boardTagline(vm),
                    color = b.onHeader.copy(alpha = 0.75f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            if (me != null) IconButton(onClick = { vm.go(Screen.Notices) }) {
                BadgedBox(badge = { if (vm.unreadNotices > 0) Badge { Text("${vm.unreadNotices.coerceAtMost(99)}") } }) {
                    Icon(Icons.Default.Notifications, "Bildirimler", tint = b.onHeader)
                }
            }
            IconButton(onClick = { vm.go(Screen.Settings) }) { Icon(Icons.Default.Settings, "Ayarlar", tint = b.onHeader) }
        }
        // MyBB üst menüsü
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Sitedeki (forumfena.com) üst menüyle aynı sıra
            MenuLink("🏠 Ana Sayfa") { vm.resetTo(Screen.Index) }
            MenuLink("📰 Portal") { vm.go(Screen.Portal) }
            MenuLink("🆕 Yeni Mesajlar") { vm.go(Screen.Latest(if (me != null) "new" else "today")) }
            MenuLink("👥 Üyeler") { vm.go(Screen.Members) }
            MenuLink("🏆 Lider Tablosu") { vm.go(Screen.Leaderboard) }
            MenuLink("👮 Forum Ekibi") { vm.go(Screen.Team) }
            MenuLink("📆 Takvim") { vm.go(Screen.Calendar()) }
            MenuLink("🟢 Kimler Çevrimiçi") { vm.go(Screen.Online) }
            MenuLink("🔍 Ara") { vm.go(Screen.Search) }
            MenuLink("📅 Bugünün Mesajları") { vm.go(Screen.Latest("today")) }
            if (me != null) MenuLink("✉ Özel Mesajlar") { vm.go(Screen.PmList()) }
            if (me != null) MenuLink(if (vm.unreadNotices > 0) "🔔 Bildirimler (${vm.unreadNotices})" else "🔔 Bildirimler") { vm.go(Screen.Notices) }
            if (vm.isMod) MenuLink("🛡 Mod Paneli") { vm.go(Screen.ModCP) }
            if (vm.isAdmin) MenuLink("⚙ Yönetim") { vm.go(Screen.Admin) }
        }
        // kullanıcı paneli (MyBB "panel")
        Row(
            Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.15f)).padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (me == null) {
                Text("Hoş geldin, Misafir", color = b.onHeader.copy(alpha = 0.85f), fontSize = 13.sp, modifier = Modifier.weight(1f))
                HeaderLink("Giriş Yap") { vm.go(Screen.Login()) }
                HeaderLink("Kayıt Ol") { vm.go(Screen.Login(register = true)) }
            } else {
                Text("Hoş geldin, ", color = b.onHeader.copy(alpha = 0.85f), fontSize = 13.sp)
                Text(me.second, color = b.onHeader, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                    modifier = Modifier.weight(1f).clickable { vm.go(Screen.Profile(me.first)) }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val unread = vm.unreadPms
                HeaderLink("KP") { vm.go(Screen.UserCP) }
                HeaderLink(if (unread > 0) "ÖM ($unread)" else "ÖM") { vm.go(Screen.PmList()) }
                HeaderLink("Çıkış") { vm.logout() }
            }
        }
    }
}

@Composable
private fun MenuLink(text: String, onClick: () -> Unit) {
    Text(text, color = board.onHeader.copy(alpha = 0.92f), fontSize = 13.sp, modifier = Modifier.clickable(onClick = onClick).padding(vertical = 4.dp))
}

@Composable
private fun HeaderLink(text: String, onClick: () -> Unit) {
    Text(text, color = board.onHeader, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.clickable(onClick = onClick))
}

/** Gezinti yolu: Forum › Kategori › Forum */
@Composable
fun Breadcrumb(vm: ForumViewModel, items: List<ForumRef>, current: String? = null) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val link = board.link
        Text(vm.info?.name ?: "Forum", color = link, fontSize = 13.sp, modifier = Modifier.clickable { vm.resetTo(Screen.Index) })
        items.forEachIndexed { i, r ->
            Text("  ›  ", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            val isCategory = i == 0 // en üstteki öğe kategoridir (tıklanmaz)
            Text(r.name, color = if (isCategory) MaterialTheme.colorScheme.onSurfaceVariant else link, fontSize = 13.sp,
                modifier = if (isCategory) Modifier else Modifier.clickable { vm.go(Screen.Forum(r.fid)) })
        }
        if (current != null) {
            Text("  ›  ", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            Text(current, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
        }
    }
}

/** Sayfalama: « 1 2 [3] 4 » */
@Composable
fun Pager(page: Int, pages: Int, onPage: (Int) -> Unit) {
    if (pages <= 1) return
    val b = board
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Sayfa $page / $pages", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 6.dp))
        val shown = (1..pages).filter { it == 1 || it == pages || kotlin.math.abs(it - page) <= 2 }
        var prev = 0
        for (p in shown) {
            if (p - prev > 1) Text("…", fontSize = 12.sp)
            val cur = p == page
            Text(
                "$p",
                fontSize = 13.sp, fontWeight = if (cur) FontWeight.Bold else FontWeight.Normal,
                color = if (cur) Color.White else b.link,
                modifier = Modifier.clip(MaterialTheme.shapes.extraSmall)
                    .background(if (cur) b.link else MaterialTheme.colorScheme.surface)
                    .border(1.dp, b.border, MaterialTheme.shapes.extraSmall)
                    .clickable(enabled = !cur) { onPage(p) }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            )
            prev = p
        }
    }
}

@Composable
fun LoadingBox() {
    Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
fun ErrorBox(message: String, onRetry: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("⚠", fontSize = 40.sp, color = MaterialTheme.colorScheme.error)
        Text(message, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (onRetry != null) Button(onClick = onRetry) { Text("Tekrar dene") }
    }
}

/** Uyarı / bilgi kutusu (MyBB "pm_alert" gibi) */
@Composable
fun InfoBar(text: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .border(1.dp, board.border, MaterialTheme.shapes.medium)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) OutlinedButton(onClick = onAction, modifier = Modifier.padding(start = 8.dp)) { Text(action) }
    }
}


/** Sitenin üst yazısı (MyBB'de ayar yok; forumfena.com temasındaki slogan) */
const val FENA_TAGLINE = "Sorularını paylaş, toplulukla tartış ve en güncel konuları keşfet."
fun boardTagline(vm: ForumViewModel): String = vm.info?.description?.takeIf { it.isNotBlank() } ?: FENA_TAGLINE

/** forumfena.com mobil temasındaki gibi alt gezinme çubuğu: Ana Sayfa · Yeni · Mesajlar · Ara · Menü */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun BottomNav(vm: ForumViewModel) {
    val me = vm.me
    var menu by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    val s = vm.screen
    androidx.compose.material3.NavigationBar(containerColor = Color(0xFF0B4A72), contentColor = board.onHeader) {
        NavItem("Ana Sayfa", "🏠", s == Screen.Index) { vm.resetTo(Screen.Index) }
        NavItem("Yeni", "🆕", s is Screen.Latest) { vm.go(Screen.Latest(if (me != null) "new" else "today")) }
        NavItem("Mesajlar", "✉", s is Screen.PmList || s is Screen.PmRead, badge = vm.unreadPms) { vm.go(if (me != null) Screen.PmList() else Screen.Login()) }
        NavItem("Ara", "🔍", s == Screen.Search) { vm.go(Screen.Search) }
        NavItem("Menü", "☰", menu) { menu = true }
    }
    if (menu) androidx.compose.material3.ModalBottomSheet(onDismissRequest = { menu = false }) {
        val go: (Screen) -> Unit = { menu = false; vm.go(it) }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp)) {
            if (me != null) {
                SheetLink("👤 Profilim") { go(Screen.Profile(me.first)) }
                SheetLink("⚙ Kontrol Paneli (KP)") { go(Screen.UserCP) }
                SheetLink(if (vm.unreadNotices > 0) "🔔 Bildirimler (${vm.unreadNotices})" else "🔔 Bildirimler") { go(Screen.Notices) }
                SheetLink("⭐ Takip ettiğim konular") { go(Screen.Subscriptions) }
                SheetLink("💾 Taslaklarım") { go(Screen.Drafts) }
                if (vm.isMod) SheetLink("🛡 Moderatör Paneli") { go(Screen.ModCP) }
                if (vm.isAdmin) SheetLink("🔧 Yönetim Paneli") { go(Screen.Admin) }
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
            }
            SheetLink("📰 Portal") { go(Screen.Portal) }
            SheetLink("👥 Üyeler") { go(Screen.Members) }
            SheetLink("🏆 Lider Tablosu") { go(Screen.Leaderboard) }
            SheetLink("👮 Forum Ekibi") { go(Screen.Team) }
            SheetLink("📆 Takvim") { go(Screen.Calendar()) }
            SheetLink("🟢 Kimler Çevrimiçi") { go(Screen.Online) }
            SheetLink("📅 Bugünün Mesajları") { go(Screen.Latest("today")) }
            HorizontalDivider(Modifier.padding(vertical = 6.dp))
            SheetLink("🛠 Ayarlar") { go(Screen.Settings) }
            if (me == null) {
                SheetLink("🔑 Giriş Yap") { go(Screen.Login()) }
                SheetLink("✨ Ücretsiz Katıl") { go(Screen.Login(register = true)) }
            } else SheetLink("🚪 Çıkış") { menu = false; vm.logout() }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.NavItem(label: String, icon: String, selected: Boolean, badge: Int = 0, onClick: () -> Unit) {
    NavigationBarItem(
        selected = selected, onClick = onClick,
        icon = { BadgedBox(badge = { if (badge > 0) Badge { Text("${badge.coerceAtMost(99)}") } }) { Text(icon, fontSize = 20.sp) } },
        label = { Text(label, fontSize = 11.sp, maxLines = 1) },
        colors = androidx.compose.material3.NavigationBarItemDefaults.colors(
            selectedTextColor = board.onHeader, unselectedTextColor = board.onHeader.copy(alpha = 0.75f),
            indicatorColor = Color.White.copy(alpha = 0.18f)),
    )
}

@Composable
private fun SheetLink(text: String, onClick: () -> Unit) {
    Text(text, fontSize = 16.sp, modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp))
}

/** Misafirlere ana sayfada sitedeki "Welcome" kutusu */
@Composable
fun GuestWelcome(vm: ForumViewModel) {
    if (vm.me != null) return
    androidx.compose.material3.Surface(color = Color.Transparent, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.background(board.header).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${vm.info?.name ?: "Forum FENA"}'ya hoş geldin 👋", color = board.onHeader, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text(boardTagline(vm), color = board.onHeader.copy(alpha = 0.85f), fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.Button(onClick = { vm.go(Screen.Login(register = true)) }, shape = MaterialTheme.shapes.small,
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF0B4A72))) { Text("Ücretsiz Katıl") }
                androidx.compose.material3.OutlinedButton(onClick = { vm.go(Screen.Login()) }, shape = MaterialTheme.shapes.small) {
                    Text("Giriş Yap", color = board.onHeader) }
            }
        }
    }
}
