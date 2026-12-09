package com.yerel.forum.ui.screens
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size

import com.yerel.forum.ui.Ic
import com.yerel.forum.ui.bubbleClick
import com.yerel.forum.ui.IcText

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yerel.forum.data.ForumThread
import com.yerel.forum.ui.ForumViewModel
import com.yerel.forum.ui.Screen
import com.yerel.forum.ui.theme.board

/** Forum görünümü (MyBB forumdisplay.php) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForumScreen(vm: ForumViewModel, fid: Int) {
    val s = vm.forum
    val d = s.data?.takeIf { it.fid == fid }
    Column(Modifier.fillMaxSize()) {
        BoardHeader(vm)
        RefreshBox(
            isRefreshing = s.loading && d != null,
            onRefresh = { vm.loadForum(fid, d?.page ?: 1) },
            modifier = Modifier.weight(1f),
        ) {
            LazyColumn(
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = LocalTopOverlay.current, bottom = 24.dp + LocalNavOverlay.current),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize().navigationBarsPadding(),
            ) {
                when {
                    d == null && s.error != null -> item { ErrorBox(s.error) { vm.loadForum(fid) } }
                    d == null -> item { LoadingBox() }
                    else -> {
                        item { Breadcrumb(vm, d.breadcrumb.dropLast(1), d.name) }
                        if (d.announcements.isNotEmpty()) item { AnnouncementsBox(vm, d.announcements) }
                        // MyBB forum kuralları
                        d.rules?.let { (title, text) -> item {
                            TableBox(title, icon = Ic.Info) { Text(text, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp), fontSize = 13.sp) }
                        } }
                        if (d.subforums.isNotEmpty()) item {
                            TableBox("Alt Forumlar") {
                                Tcat("Forum", "Son Mesaj")
                                d.subforums.forEachIndexed { i, f -> if (i > 0) RowDivider(); ForumRow(vm, f, i) }
                            }
                        }
                        item {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) { Pager(d.page, d.pages) { vm.loadForum(fid, it) } }
                                if (vm.me == null || d.canPostThreads) Button(onClick = { if (vm.me == null) vm.go(Screen.Login()) else vm.go(Screen.NewThread(fid)) },
                                    shape = MaterialTheme.shapes.small) {
                                    Icon(Icons.Default.Add, null); Spacer(Modifier.width(4.dp)); Text("Yeni Konu")
                                } else IcText(Ic.Lock, "Bu foruma konu açamazsın", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (d.prefixes.isNotEmpty()) item {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                FilterChip(selected = vm.forumPrefix == 0, onClick = { vm.loadForum(fid, 1, 0) }, label = { Text("Tümü") })
                                d.prefixes.forEach { px ->
                                    FilterChip(selected = vm.forumPrefix == px.id, onClick = { vm.loadForum(fid, 1, if (vm.forumPrefix == px.id) 0 else px.id) },
                                        label = { PrefixBadge(px) })
                                }
                                if (vm.me != null) TextButton(onClick = { vm.markRead(fid) }) { IcText(Ic.Check, "Okundu say", fontSize = 13.sp) }
                            }
                        }
                        item { ForumTools(vm, fid, d.subscribed, showMarkRead = d.prefixes.isEmpty()) }
                        if (vm.isMod) item { BulkBar(vm, fid) }
                        item {
                            TableBox(d.name, subtitle = d.description) {
                                Tcat("Konu / Başlatan", "Yanıt · Gösterim")
                                if (d.threads.isEmpty()) {
                                    Text("Bu forumda henüz konu yok. İlk konuyu sen aç!", Modifier.fillMaxWidth().padding(20.dp),
                                        textAlign = TextAlign.Center, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                val sticky = d.threads.filter { it.sticky }
                                val normal = d.threads.filterNot { it.sticky }
                                if (sticky.isNotEmpty()) {
                                    Tcat("Sabit Konular", icon = Ic.Pin)
                                    sticky.forEachIndexed { i, t -> if (i > 0) RowDivider(); ThreadRow(vm, t, i) }
                                    if (normal.isNotEmpty()) Tcat("Normal Konular")
                                }
                                normal.forEachIndexed { i, t -> if (i > 0) RowDivider(); ThreadRow(vm, t, i) }
                            }
                        }
                        if (d.pages > 1) item { Pager(d.page, d.pages) { vm.loadForum(fid, it) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThreadRow(vm: ForumViewModel, t: ForumThread, i: Int) {
    val b = board
    val fresh = System.currentTimeMillis() - t.lastpost.dateline < 24 * 3600_000L
    val sel = vm.bulkSel
    Row(
        Modifier.fillMaxWidth()
            .background(if (sel != null && t.tid in sel) b.sticky.copy(alpha = 0.7f) else if (t.sticky) b.sticky else rowColor(i))
            .bubbleClick(pressedScale = 0.97f) { if (sel != null) vm.toggleBulk(t.tid) else vm.go(Screen.Thread(t.tid, unread = t.unread)) }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        if (sel != null) androidx.compose.material3.Checkbox(checked = t.tid in sel, onCheckedChange = { vm.toggleBulk(t.tid) })
        StatusIcon(active = t.unread || (vm.me == null && fresh), locked = t.closed, sticky = t.sticky)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (t.solved) SolvedChip()
                if (t.icon > 0) PostIconView(vm.icons.find { it.id == t.icon }, 15)
                t.prefix?.let { PrefixBadge(it) }
            }
            Text(t.subject, color = b.link, fontWeight = if (t.sticky || t.unread) FontWeight.Bold else FontWeight.Normal, fontSize = 15.sp)
            if (t.unread) IcText(Ic.Forward, "ilk okunmamış mesaj", fontSize = 11.sp, color = b.link)
            if (t.numratings > 0) RatingStars(t.rating, t.numratings)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Başlatan: ", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                UserName(t.username, null, size = 12) { if (t.uid > 0) vm.go(Screen.Profile(t.uid)) }
            }
            Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Son: ${mybbDate(t.lastpost.dateline)} · ", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                UserName(t.lastpost.username, null, size = 11)
            }
        }
        Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 8.dp)) {
            Text("${t.replies}", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text("yanıt", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("${t.views}", fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
            Text("gösterim", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** [Soru] gibi renkli ön ek rozeti */
@Composable
fun PrefixBadge(p: com.yerel.forum.data.Prefix) {
    val c = groupColor(p.color) ?: board.link
    Text(p.name, color = androidx.compose.ui.graphics.Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.background(c, MaterialTheme.shapes.extraSmall).padding(horizontal = 6.dp, vertical = 1.dp))
}

/** Puan: yıldız ikonları + "4.2 (5)" */
@Composable
fun RatingStars(rating: Double, count: Int, size: Int = 12) {
    val full = rating.toInt(); val half = rating - full >= 0.5
    Row(verticalAlignment = Alignment.CenterVertically) {
        repeat(5) { i ->
            val ic = when { i < full -> Ic.Star; i == full && half -> Ic.StarHalf; else -> Ic.StarEmpty }
            Icon(ic, null, tint = board.star, modifier = Modifier.size((size + 3).dp))
        }
        Text("  ${"%.1f".format(rating)} ($count)", fontSize = size.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Forum listesinde toplu moderasyon (MyBB "Satır içi moderasyon") */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun BulkBar(vm: ForumViewModel, fid: Int) {
    val sel = vm.bulkSel
    var askDelete by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var askMove by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    if (sel == null) {
        TextButton(onClick = vm::startBulk) { IcText(Ic.Checkbox, "Toplu moderasyon", fontSize = 13.sp) }
        return
    }
    TableBox("Toplu moderasyon", subtitle = "${sel.size} konu seçildi", icon = Ic.Shield) {
        androidx.compose.foundation.layout.FlowRow(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val ok = sel.isNotEmpty() && !vm.accBusy
            listOf("stick" to "Sabitle", "unstick" to "Sabitlemeyi kaldır", "close" to "Kilitle", "open" to "Aç").forEach { (a, l) ->
                androidx.compose.material3.OutlinedButton(onClick = { vm.bulk(a) }, enabled = ok) { Text(l, fontSize = 12.sp) }
            }
            androidx.compose.material3.OutlinedButton(onClick = { askMove = true }, enabled = ok) { IcText(Ic.Move, "Taşı", fontSize = 12.sp) }
            androidx.compose.material3.OutlinedButton(onClick = { askDelete = true }, enabled = ok) {
                IcText(Ic.Delete, "Sil", fontSize = 12.sp, color = MaterialTheme.colorScheme.error) }
            TextButton(onClick = vm::cancelBulk) { Text("Vazgeç", fontSize = 12.sp) }
        }
        vm.accError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, modifier = Modifier.padding(8.dp)) }
    }
    if (askDelete) Confirm("${sel.size} konu silinsin mi?", "Moderatör Paneli → Silinenler'den geri alınabilir.",
        onYes = { askDelete = false; vm.bulk("delete") }, onNo = { askDelete = false })
    if (askMove) ForumPickerDialog(vm, "${sel.size} konu hangi foruma?", exclude = fid,
        onPick = { to, _ -> askMove = false; vm.bulk("move", to) }, onClose = { askMove = false })
}

/** MyBB forumdisplay alt seçenekleri: sıralama, yön, "son X gün", foruma abone ol, okundu say */
@Composable
private fun ForumTools(vm: ForumViewModel, fid: Int, subscribed: Boolean, showMarkRead: Boolean) {
    val sorts = listOf("lastpost" to "Son mesaj", "subject" to "Başlık", "replies" to "Yanıt sayısı", "views" to "Gösterim",
        "started" to "Açılış tarihi", "starter" to "Başlatan", "rating" to "Puan")
    val cuts = listOf(0 to "Tüm zamanlar", 1 to "Bugün", 5 to "Son 5 gün", 10 to "Son 10 gün", 20 to "Son 20 gün",
        50 to "Son 50 gün", 75 to "Son 75 gün", 100 to "Son 100 gün", 365 to "Son 1 yıl")
    var sortOpen by remember { mutableStateOf(false) }
    var cutOpen by remember { mutableStateOf(false) }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box {
            androidx.compose.material3.AssistChip(onClick = { sortOpen = true },
                label = { Text("Sırala: " + (sorts.find { it.first == vm.forumSort }?.second ?: "Son mesaj")) },
                leadingIcon = { Icon(Ic.Tune, null, Modifier.size(18.dp)) })
            androidx.compose.material3.DropdownMenu(sortOpen, { sortOpen = false }) {
                sorts.forEach { (k, l) ->
                    androidx.compose.material3.DropdownMenuItem(text = { Text(l) }, onClick = { sortOpen = false; vm.setForumSort(fid, sort = k) },
                        trailingIcon = if (vm.forumSort == k) ({ Icon(Ic.Check, null) }) else null)
                }
            }
        }
        androidx.compose.material3.AssistChip(onClick = { vm.setForumSort(fid, order = if (vm.forumOrder == "asc") "desc" else "asc") },
            label = { Text(if (vm.forumOrder == "asc") "Artan" else "Azalan") },
            leadingIcon = { Icon(if (vm.forumOrder == "asc") Ic.ArrowUp else Ic.ArrowDown, null, Modifier.size(18.dp)) })
        Box {
            androidx.compose.material3.AssistChip(onClick = { cutOpen = true },
                label = { Text(cuts.find { it.first == vm.forumDatecut }?.second ?: "Tüm zamanlar") },
                leadingIcon = { Icon(Ic.Calendar, null, Modifier.size(18.dp)) })
            androidx.compose.material3.DropdownMenu(cutOpen, { cutOpen = false }) {
                cuts.forEach { (k, l) ->
                    androidx.compose.material3.DropdownMenuItem(text = { Text(l) }, onClick = { cutOpen = false; vm.setForumSort(fid, datecut = k) },
                        trailingIcon = if (vm.forumDatecut == k) ({ Icon(Ic.Check, null) }) else null)
                }
            }
        }
        if (vm.me != null) {
            FilterChip(selected = subscribed, onClick = { vm.toggleForumSubscribe(fid, !subscribed) },
                label = { Text(if (subscribed) "Abonesin" else "Foruma abone ol") },
                leadingIcon = { Icon(if (subscribed) Ic.BellOn else Ic.Bell, null, Modifier.size(18.dp)) })
            if (showMarkRead) TextButton(onClick = { vm.markRead(fid) }) { IcText(Ic.Check, "Okundu say", fontSize = 13.sp) }
        }
    }
}
