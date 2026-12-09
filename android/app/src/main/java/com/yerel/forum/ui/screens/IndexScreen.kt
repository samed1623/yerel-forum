package com.yerel.forum.ui.screens

import com.yerel.forum.ui.Ic
import com.yerel.forum.ui.bubbleClick
import com.yerel.forum.ui.IcText

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yerel.forum.data.Forum
import com.yerel.forum.ui.ForumViewModel
import com.yerel.forum.ui.Screen
import com.yerel.forum.ui.theme.board

/** Forum ana sayfası (MyBB index.php) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IndexScreen(vm: ForumViewModel) {
    val s = vm.index
    Column(Modifier.fillMaxSize()) {
        BoardHeader(vm)
        RefreshBox(isRefreshing = s.loading && s.data != null, onRefresh = vm::loadIndex, modifier = Modifier.weight(1f)) {
            LazyColumn(
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp + LocalTopOverlay.current, bottom = 12.dp + LocalNavOverlay.current),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize().navigationBarsPadding(),
            ) {
                item { UpdateBanner(vm) }
                if (vm.me == null) item { GuestWelcome(vm) }
                if (vm.account?.emailVerified == false) item {
                    InfoBar("E-posta adresini doğrulaman gerekiyor; doğrulayana kadar yazamazsın.", "Doğrula", icon = Ic.Mail) { vm.go(Screen.UserCP) }
                }
                if (vm.isDemo) item {
                    InfoBar("Demo modundasın. Veriler sahte ve sadece bu cihazda.", "Sunucu bağla", icon = Ic.Lab) { vm.go(Screen.Settings) }
                }
                val d = s.data
                when {
                    d == null && s.error != null -> item { ErrorBox(s.error, vm::loadIndex) }
                    d == null -> item { LoadingBox() }
                    else -> {
                        if (vm.info?.closed == true) item { InfoBar("Forum kapalı (bakım modu). Sadece yöneticiler görebiliyor.", "Ayarlar", icon = Ic.Wrench) { vm.go(Screen.Admin) } }
                        if (d.announcements.isNotEmpty()) item { AnnouncementsBox(vm, d.announcements) }
                        items(d.categories, key = { it.fid }) { cat ->
                            TableBox(cat.name, icon = Ic.Forum, cover = com.yerel.forum.R.drawable.ff_cat_bg) {
                                Tcat("Forum", "Son Mesaj")
                                if (cat.forums.isEmpty()) Text("Bu kategoride forum yok.", Modifier.padding(12.dp), fontSize = 13.sp)
                                cat.forums.forEachIndexed { i, f ->
                                    if (i > 0) RowDivider()
                                    ForumRow(vm, f, i)
                                }
                            }
                        }
                        if (d.latest.isNotEmpty()) item { LatestBox(vm) }
                        if (vm.me != null) item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                androidx.compose.material3.OutlinedButton(onClick = { vm.go(Screen.Latest("new")) }) { IcText(Ic.New, "Yeni mesajlar") }
                                androidx.compose.material3.TextButton(onClick = { vm.markRead(0) }) { IcText(Ic.Check, "Tümünü okundu say") }
                            }
                        }
                        item { StatsBox(vm) }
                    }
                }
            }
        }
    }
}

/** Forum satırı: durum ikonu, ad + açıklama + alt forumlar, sayılar, son mesaj */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ForumRow(vm: ForumViewModel, f: Forum, i: Int) {
    val b = board
    val fresh = if (vm.me != null) f.unread else f.lastpost != null && System.currentTimeMillis() - f.lastpost.dateline < 24 * 3600_000L
    Row(
        Modifier.fillMaxWidth().background(rowColor(i)).bubbleClick(pressedScale = 0.97f) { vm.go(Screen.Forum(f.fid)) }.padding(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        StatusIcon(active = fresh)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(f.name, color = b.link, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            if (f.description.isNotBlank()) Text(f.description, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (f.subforums.isNotEmpty()) FlowRow(Modifier.padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Alt Forumlar:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                f.subforums.forEach { sf ->
                    Text("▸ ${sf.name}", fontSize = 12.sp, color = b.link, modifier = Modifier.clickable { vm.go(Screen.Forum(sf.fid)) })
                }
            }
            Text("Konular: ${f.threads}  ·  Mesajlar: ${f.posts}", fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            val lp = f.lastpost
            if (lp == null) Text("Hiç mesaj yok", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else Column(
                Modifier.padding(top = 6.dp).fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.small)
                    .clickable { vm.go(Screen.Thread(lp.tid, lastPage = true)) }
                    .padding(horizontal = 8.dp, vertical = 5.dp),
            ) {
                Text(lp.subject, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = b.link, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${mybbDate(lp.dateline)} · ", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    UserName(lp.username, null, size = 11) { if (lp.uid > 0) vm.go(Screen.Profile(lp.uid)) }
                }
            }
        }
    }
}

/** MyBB portalındaki "Son Konular" kutusu */
@Composable
private fun LatestBox(vm: ForumViewModel) {
    val d = vm.index.data ?: return
    TableBox("Son Konular", icon = Ic.Bolt) {
        d.latest.forEachIndexed { i, lt ->
            if (i > 0) RowDivider()
            val t = lt.thread
            Column(
                Modifier.fillMaxWidth().background(rowColor(i))
                    .clickable { vm.go(Screen.Thread(t.tid, lastPage = true)) }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
            ) {
                IcText(if (t.sticky) Ic.Pin else Ic.Article, t.subject, color = board.link, fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${lt.forumName} · ${t.replies} yanıt · ${mybbDate(t.lastpost.dateline)} · ", fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    UserName(t.lastpost.username, null, size = 11)
                }
            }
        }
    }
}

/** "Forum İstatistikleri" + "Kimler Çevrimiçi" kutusu */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatsBox(vm: ForumViewModel) {
    val d = vm.index.data ?: return
    TableBox("Forum Bilgileri", icon = Ic.Leaderboard, cover = com.yerel.forum.R.drawable.ff_stats_bg) {
        Row(Modifier.fillMaxWidth().background(board.tcat).clickable { vm.go(Screen.Online) }.padding(horizontal = 12.dp, vertical = 6.dp)) {
            Text("Kimler Çevrimiçi ›", color = board.onTcat, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text("${d.online.size} üye, ${d.guests} misafir", color = board.onTcat, fontSize = 12.sp)
        }
        Column(Modifier.padding(12.dp)) {
            if (d.online.isEmpty()) Text("Şu an çevrimiçi üye yok.", fontSize = 13.sp)
            else FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                d.online.forEachIndexed { i, u ->
                    UserName(u.username, u.groupColor, size = 13) { vm.go(Screen.Profile(u.uid)) }
                    if (i < d.online.lastIndex) Text(",", fontSize = 13.sp)
                }
            }
            if (d.onlineBuddies.isNotEmpty()) Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IcText(Ic.Group, "Çevrimiçi arkadaşların: ", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(d.onlineBuddies.joinToString(", ") { it.username }, fontSize = 13.sp, color = board.link)
            }
            Text("Son 15 dakikadaki aktif üyeler." + if (d.mostOnline > 0) " Rekor: aynı anda ${d.mostOnline} kişi." else "",
                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        }
        if (d.birthdays.isNotEmpty()) {
            Tcat("Bugün Doğanlar", "${d.birthdays.size}", icon = Ic.Cake)
            FlowRow(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                d.birthdays.forEachIndexed { i, b ->
                    b.user?.let { u -> UserName(u.username, u.groupColor, size = 13) { vm.go(Screen.Profile(u.uid)) } }
                    Text((if (b.age > 0) "(${b.age})" else "") + if (i < d.birthdays.lastIndex) "," else "", fontSize = 13.sp)
                }
            }
        }
        Tcat("Forum İstatistikleri")
        Column(Modifier.padding(12.dp)) {
            Text("Toplam ${d.stats.posts} mesaj, ${d.stats.threads} konu, ${d.stats.members} üye.", fontSize = 13.sp)
            Row {
                IcText(Ic.Police, "Forum Ekibi", fontSize = 13.sp, color = board.link, modifier = Modifier.clickable { vm.go(Screen.Team) }.padding(end = 16.dp, top = 4.dp, bottom = 4.dp))
                IcText(Ic.Calendar, "Takvim", fontSize = 13.sp, color = board.link, modifier = Modifier.clickable { vm.go(Screen.Calendar()) }.padding(end = 16.dp, top = 4.dp, bottom = 4.dp))
                IcText(Ic.News, "Portal", fontSize = 13.sp, color = board.link, modifier = Modifier.clickable { vm.go(Screen.Portal) }.padding(top = 4.dp, bottom = 4.dp))
            }
            d.stats.newestMember?.let { n ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("En yeni üyemiz: ", fontSize = 13.sp)
                    UserName(n.name, null, size = 13) { vm.go(Screen.Profile(n.fid)) }
                }
            }
        }
    }
}
