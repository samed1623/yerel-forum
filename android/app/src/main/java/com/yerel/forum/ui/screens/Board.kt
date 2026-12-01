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
                Text(vm.info?.name ?: if (vm.isDemo) "Demo Forum" else "Forum", color = b.onHeader,
                    fontWeight = FontWeight.Bold, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    when {
                        vm.isDemo -> "demo modu · sahte veriler"
                        vm.info?.software == "mybb" -> "MyBB forumu"
                        else -> vm.settings.value?.address.orEmpty()
                    },
                    color = b.onHeader.copy(alpha = 0.75f), fontSize = 11.sp, maxLines = 1,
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
            MenuLink("🏠 Ana Sayfa") { vm.resetTo(Screen.Index) }
            MenuLink("📰 Portal") { vm.go(Screen.Portal) }
            MenuLink("📆 Takvim") { vm.go(Screen.Calendar()) }
            MenuLink("🔍 Ara") { vm.go(Screen.Search) }
            if (me != null) MenuLink("🆕 Yeni") { vm.go(Screen.Latest("new")) }
            MenuLink("📅 Bugün") { vm.go(Screen.Latest("today")) }
            MenuLink("👥 Üye Listesi") { vm.go(Screen.Members) }
            MenuLink("👮 Forum Ekibi") { vm.go(Screen.Team) }
            MenuLink("🟢 Çevrimiçi") { vm.go(Screen.Online) }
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
