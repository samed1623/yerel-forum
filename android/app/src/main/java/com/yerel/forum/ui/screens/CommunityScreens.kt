package com.yerel.forum.ui.screens
import androidx.compose.material3.Icon
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip

import com.yerel.forum.ui.Ic
import com.yerel.forum.ui.IcText

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yerel.forum.data.CalEvent
import com.yerel.forum.ui.ForumViewModel
import com.yerel.forum.ui.Screen
import com.yerel.forum.ui.theme.board

private val MONTHS = listOf("Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran", "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık")

/** "2026-12-15" → "15 Aralık 2026" */
fun trDate(iso: String): String {
    val p = iso.split("-").mapNotNull { it.toIntOrNull() }
    return if (p.size == 3 && p[1] in 1..12) "${p[2]} ${MONTHS[p[1] - 1]} ${p[0]}" else iso
}

// ---------------- Portal (portal.php) ----------------
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PortalScreen(vm: ForumViewModel) {
    val s = vm.portal
    val d = s.data
    FormPage(vm) {
        when {
            d == null && s.error != null -> ErrorBox(s.error) { vm.loadPortal() }
            d == null -> LoadingBox()
            else -> {
                // Hoş geldin kutusu
                TableBox("Hoş geldin") {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val me = d.me
                        if (me == null) {
                            Text("Merhaba misafir! Konulara yazmak için giriş yap ya da üye ol.", fontSize = 13.sp)
                            Row { TextButton(onClick = { vm.go(Screen.Login()) }) { Text("Giriş Yap") }; TextButton(onClick = { vm.go(Screen.Login(register = true)) }) { Text("Kayıt Ol") } }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Avatar(me.username, me.groupColor, size = 40, url = me.avatar)
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    UserName(me.username, me.groupColor, size = 15) { vm.go(Screen.Profile(me.uid)) }
                                    Text("${me.postnum} mesaj · ${if (d.unreadPms > 0) "${d.unreadPms} yeni özel mesaj" else "yeni özel mesaj yok"}", fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.clickable { vm.go(Screen.PmList()) })
                                }
                            }
                            Row { TextButton(onClick = { vm.go(Screen.Latest("new")) }) { IcText(Ic.New, "Yeni mesajlar") }; TextButton(onClick = { vm.go(Screen.UserCP) }) { Text("KP") } }
                        }
                    }
                }
                // Duyurular (duyuru forumundaki son konular)
                if (d.news.isEmpty()) InfoBar("Duyuru forumunda henüz konu yok.")
                d.news.forEach { n ->
                    TableBox(n.thread.subject, subtitle = "${n.forumName} · ${mybbDate(n.thread.dateline)} · ${n.thread.replies} yanıt") {
                        n.author?.let { a ->
                            Row(Modifier.fillMaxWidth().background(board.trow2).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Avatar(a.username, a.groupColor, size = 28, url = a.avatar); Spacer(Modifier.width(8.dp))
                                UserName(a.username, a.groupColor, size = 13) { vm.go(Screen.Profile(a.uid)) }
                            }
                        }
                        BBText(n.message.let { if (it.length > 1200) it.take(1200) + "…" else it }, Modifier.fillMaxWidth().padding(12.dp))
                        Row(Modifier.fillMaxWidth().background(board.trow1), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { vm.go(Screen.Thread(n.thread.tid)) }) { Text("Devamı ve yorumlar ›") }
                        }
                    }
                }
                if (d.upcoming.isNotEmpty()) TableBox("Yaklaşan Etkinlikler", icon = Ic.Calendar) {
                    d.upcoming.forEachIndexed { i, e -> EventRow(vm, e, i) }
                }
                if (d.birthdays.isNotEmpty()) TableBox("Bugün Doğanlar", icon = Ic.Cake) {
                    FlowRow(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        d.birthdays.forEach { b -> b.user?.let { u -> UserName(u.username + if (b.age > 0) " (${b.age})" else "", u.groupColor, size = 13) { vm.go(Screen.Profile(u.uid)) } } }
                    }
                }
                TableBox("Son Konular") {
                    d.latest.forEachIndexed { i, lt ->
                        if (i > 0) RowDivider()
                        Column(Modifier.fillMaxWidth().background(rowColor(i)).clickable { vm.go(Screen.Thread(lt.thread.tid, lastPage = true)) }
                            .padding(horizontal = 12.dp, vertical = 7.dp)) {
                            Text(lt.thread.subject, color = board.link, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${lt.forumName} · ${lt.thread.lastpost.username} · ${mybbDate(lt.thread.lastpost.dateline)}", fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                TableBox("İstatistikler") {
                    val st = d.stats
                    Text("${st["members"] ?: 0} üye · ${st["threads"] ?: 0} konu · ${st["posts"] ?: 0} mesaj\nŞu an ${st["online"] ?: 0} üye, ${st["guests"] ?: 0} misafir çevrimiçi",
                        fontSize = 13.sp, modifier = Modifier.padding(12.dp).clickable { vm.go(Screen.Online) })
                }
            }
        }
    }
}

@Composable
private fun EventRow(vm: ForumViewModel, e: CalEvent, i: Int) {
    if (i > 0) RowDivider()
    Row(Modifier.fillMaxWidth().background(rowColor(i)).clickable { vm.go(Screen.Event(e.eid)) }.padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            IcText(if (e.isPrivate) Ic.Lock else Ic.Event, e.name, color = board.link, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(trDate(e.date) + (if (e.time.isNotBlank()) " · ${e.time}" else "") + (if (e.endDate.isNotBlank() && e.endDate != e.date) " → ${trDate(e.endDate)}" else "") +
                (e.author?.let { " · ${it.username}" } ?: ""), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---------------- Takvim (calendar.php) ----------------
@Composable
fun CalendarScreen(vm: ForumViewModel) {
    val s = vm.calendar
    val d = s.data
    var picked by rememberSaveable { mutableStateOf(0) }
    var add by remember { mutableStateOf(false) }
    FormPage(vm) {
        when {
            d == null && s.error != null -> ErrorBox(s.error) { vm.loadCalendar() }
            d == null -> LoadingBox()
            else -> {
                TableBox("Takvim", icon = Ic.Calendar) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { picked = 0; vm.shiftMonth(-1) }) { Text("‹ Önceki") }
                        Text("${MONTHS[d.month - 1]} ${d.year}", fontWeight = FontWeight.Bold, fontSize = 16.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                        TextButton(onClick = { picked = 0; vm.shiftMonth(1) }) { Text("Sonraki ›") }
                    }
                    MonthGrid(d, picked) { picked = if (picked == it) 0 else it }
                    Text("● etkinlik  ◆ doğum günü · bir güne dokun", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                    if (d.canAdd) Button(onClick = { vm.clearAccError(); add = true }, shape = MaterialTheme.shapes.small, modifier = Modifier.padding(12.dp)) { Text("+ Etkinlik ekle") }
                }
                val prefix = "%04d-%02d-".format(d.year, d.month)
                val evs = if (picked > 0) d.events.filter { it.date == prefix + "%02d".format(picked) } else d.events
                val bds = if (picked > 0) d.birthdays.filter { it.day == picked } else d.birthdays
                TableBox(if (picked > 0) "$picked ${MONTHS[d.month - 1]}" else "Bu ayın etkinlikleri") {
                    if (evs.isEmpty()) Text("Etkinlik yok.", Modifier.padding(12.dp), fontSize = 13.sp)
                    evs.forEachIndexed { i, e -> EventRow(vm, e, i) }
                    if (bds.isNotEmpty()) {
                        Tcat("Doğum günleri", icon = Ic.Cake)
                        bds.forEachIndexed { i, b ->
                            Row(Modifier.fillMaxWidth().background(rowColor(i)).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("${b.day} ${MONTHS[d.month - 1]}  ", fontSize = 12.sp)
                                b.user?.let { u -> UserName(u.username, u.groupColor, size = 13) { vm.go(Screen.Profile(u.uid)) } }
                                if (b.age > 0) Text("  ${b.age} yaşında", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                if (add) EventDialog(vm, null, if (picked > 0) prefix + "%02d".format(picked) else d.today.takeIf { it.startsWith(prefix) } ?: (prefix + "01")) { add = false }
            }
        }
    }
}

@Composable
private fun MonthGrid(d: com.yerel.forum.data.CalendarMonth, picked: Int, onPick: (Int) -> Unit) {
    val c = java.util.Calendar.getInstance().apply { clear(); set(d.year, d.month - 1, 1) }
    val firstDow = (c.get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7   // Pazartesi = 0
    val days = c.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
    val prefix = "%04d-%02d-".format(d.year, d.month)
    Column(Modifier.padding(horizontal = 6.dp)) {
        Row { listOf("Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz").forEach { Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 11.sp, fontWeight = FontWeight.Bold) } }
        val cells = List(firstDow) { 0 } + (1..days).toList()
        cells.chunked(7).forEach { week ->
            Row {
                (0 until 7).forEach { i ->
                    val day = week.getOrNull(i) ?: 0
                    Box(Modifier.weight(1f).aspectRatio(1f).padding(1.dp)) {
                        if (day > 0) {
                            val iso = prefix + "%02d".format(day)
                            val hasEv = d.events.any { it.date == iso }
                            val hasBd = d.birthdays.any { it.day == day }
                            val today = iso == d.today
                            Column(Modifier.fillMaxWidth().aspectRatio(1f)
                                .background(if (day == picked) board.sticky else if (today) board.tcat else board.trow1, MaterialTheme.shapes.extraSmall)
                                .border(if (today) 1.dp else 0.dp, if (today) board.link else Color.Transparent, MaterialTheme.shapes.extraSmall)
                                .clickable { onPick(day) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Text("$day", fontSize = 13.sp, fontWeight = if (today) FontWeight.Bold else FontWeight.Normal)
                                Text((if (hasEv) "●" else "") + (if (hasBd) "◆" else ""), fontSize = 9.sp, color = board.link)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EventDialog(vm: ForumViewModel, e: CalEvent?, date0: String, onClose: () -> Unit) {
    var name by remember { mutableStateOf(e?.name ?: "") }
    var desc by remember { mutableStateOf(e?.description ?: "") }
    var date by remember { mutableStateOf(e?.date ?: date0) }
    var end by remember { mutableStateOf(e?.endDate ?: "") }
    var time by remember { mutableStateOf(e?.time ?: "") }
    var priv by remember { mutableStateOf(e?.isPrivate ?: false) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (e == null) "Yeni etkinlik" else "Etkinliği düzenle") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it.take(120) }, label = { Text("Etkinlik adı") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(date, { date = it.take(10) }, label = { Text("Tarih (YYYY-AA-GG)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(time, { time = it.take(5) }, label = { Text("Saat (SS:DD, isteğe bağlı)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(end, { end = it.take(10) }, label = { Text("Bitiş tarihi (isteğe bağlı)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(desc, { desc = it.take(5000) }, label = { Text("Açıklama") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { priv = !priv }) {
                    Checkbox(priv, { priv = it }); IcText(Ic.Lock, "Özel (sadece ben göreyim)", fontSize = 14.sp)
                }
                vm.accError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            }
        },
        confirmButton = { TextButton(onClick = { vm.saveEvent(e?.eid ?: 0, name, desc, date, end, time, priv) { onClose() } },
            enabled = name.trim().length >= 3 && date.length == 10 && !vm.accBusy) { Text("Kaydet") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Vazgeç") } },
    )
}

@Composable
fun EventScreen(vm: ForumViewModel, eid: Int) {
    val s = vm.event
    val e = s.data?.takeIf { it.eid == eid }
    var edit by remember { mutableStateOf(false) }
    var del by remember { mutableStateOf(false) }
    FormPage(vm) {
        when {
            e == null && s.error != null -> ErrorBox(s.error) { vm.loadEvent(eid) }
            e == null -> LoadingBox()
            else -> {
                TableBox(e.name, icon = if (e.isPrivate) Ic.Lock else Ic.Event,
                    subtitle = trDate(e.date) + (if (e.time.isNotBlank()) " · ${e.time}" else "") + (if (e.endDate.isNotBlank() && e.endDate != e.date) " → ${trDate(e.endDate)}" else "")) {
                    e.author?.let { a ->
                        Row(Modifier.fillMaxWidth().background(board.trow2).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Avatar(a.username, a.groupColor, size = 36, url = a.avatar); Spacer(Modifier.width(10.dp))
                            Column { Text("Ekleyen", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant); UserName(a.username, a.groupColor, size = 14) { vm.go(Screen.Profile(a.uid)) } }
                        }
                    }
                    if (e.description.isNotBlank()) BBText(e.description, Modifier.fillMaxWidth().padding(14.dp))
                    if (e.canEdit) Row(Modifier.fillMaxWidth().background(board.trow1), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { del = true }) { Text("Sil", color = MaterialTheme.colorScheme.error) }
                        TextButton(onClick = { vm.clearAccError(); edit = true }) { IcText(Ic.Edit, "Düzenle") }
                    }
                }
                OutlinedButton(onClick = { vm.go(Screen.Calendar()) }) { IcText(Ic.Calendar, "Takvime git") }
                if (edit) EventDialog(vm, e, e.date) { edit = false }
                if (del) Confirm("Etkinlik silinsin mi?", e.name, onYes = { del = false; vm.deleteEvent(e.eid) }, onNo = { del = false })
            }
        }
    }
}

// ---------------- Forum Ekibi (showteam.php) ----------------
@Composable
fun TeamScreen(vm: ForumViewModel) {
    val s = vm.team
    FormPage(vm) {
        val d = s.data
        when {
            d == null && s.error != null -> ErrorBox(s.error) { vm.loadTeam() }
            d == null -> LoadingBox()
            d.isEmpty() -> InfoBar("Forum ekibinde kimse yok.")
            else -> d.forEach { g ->
                TableBox(g.name, subtitle = "${g.members.size} kişi") {
                    Tcat("Üye", "Son ziyaret")
                    g.members.forEachIndexed { i, u ->
                        if (i > 0) RowDivider()
                        Row(Modifier.fillMaxWidth().background(rowColor(i)).clickable { vm.go(Screen.Profile(u.uid)) }.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Avatar(u.username, u.groupColor, size = 38, url = u.avatar)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                UserName(u.username, u.groupColor, size = 15)
                                Text(u.usertitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(if (u.online) "● Çevrimiçi" else if (u.lastactive > 0) mybbDate(u.lastactive) else "-", fontSize = 11.sp,
                                    color = if (u.online) Color(0xFF2E9E4A) else MaterialTheme.colorScheme.onSurfaceVariant)
                                if (vm.me != null && vm.me?.first != u.uid) IcText(Ic.Mail, "ÖM", fontSize = 12.sp, color = board.link,
                                    modifier = Modifier.clickable { vm.go(Screen.PmCompose(to = u.username)) }.padding(top = 2.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------- Kimler Çevrimiçi (online.php) ----------------
@Composable
fun OnlineScreen(vm: ForumViewModel) {
    val s = vm.online
    val d = s.data
    FormPage(vm) {
        when {
            d == null && s.error != null -> ErrorBox(s.error) { vm.loadOnline() }
            d == null -> LoadingBox()
            else -> {
                TableBox("Kimler Çevrimiçi", subtitle = "Son ${d.minutes} dakika: ${d.members.size + d.hidden} üye" +
                    (if (d.hidden > 0) " (${d.hidden} gizli)" else "") + ", ${d.guests} misafir", icon = Ic.Online) {
                    Tcat("Üye / Ne yapıyor", "Zaman")
                    if (d.members.isEmpty()) Text("Çevrimiçi üye yok.", Modifier.padding(12.dp), fontSize = 13.sp)
                    d.members.forEachIndexed { i, o ->
                        if (i > 0) RowDivider()
                        OnlineRow(vm, o, i)
                    }
                    if (d.guestList.isNotEmpty()) {
                        Tcat("Misafirler")
                        d.guestList.forEachIndexed { i, o -> if (i > 0) RowDivider(); OnlineRow(vm, o, i) }
                    }
                    Text("Rekor: aynı anda ${d.mostCount} kişi" + if (d.mostAt > 0) " (${mybbDate(d.mostAt)})" else "", fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(12.dp))
                }
                OutlinedButton(onClick = { vm.loadOnline() }) { Text("↻ Yenile") }
            }
        }
    }
}

@Composable
private fun OnlineRow(vm: ForumViewModel, o: com.yerel.forum.data.OnlineEntry, i: Int) {
    Row(Modifier.fillMaxWidth().background(rowColor(i)).clickable(enabled = o.whereType in listOf("thread", "forum", "user", "index")) {
        when (o.whereType) { "thread" -> vm.go(Screen.Thread(o.whereId)); "forum" -> vm.go(Screen.Forum(o.whereId)); "user" -> vm.go(Screen.Profile(o.whereId)); else -> vm.resetTo(Screen.Index) }
    }.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            val u = o.user
            if (u != null) Row(verticalAlignment = Alignment.CenterVertically) {
                UserName(u.username, u.groupColor, size = 14) { vm.go(Screen.Profile(u.uid)) }
                if (o.invisible) IcText(Ic.Ghost, "görünmez", Modifier.padding(start = 8.dp), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else Text("Misafir", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(o.where, fontSize = 12.sp, color = if (o.whereType.isNotBlank()) board.link else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Text(mybbDate(o.at), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}


// ---------------- Lider Tablosu (sitedeki "Leaderboard") ----------------
@Composable
fun LeaderboardScreen(vm: ForumViewModel) {
    val s = vm.leaderboard
    var tab by rememberSaveable { mutableStateOf(0) }
    FormPage(vm) {
        val d = s.data
        when {
            d == null && s.error != null -> ErrorBox(s.error) { vm.loadLeaderboard() }
            d == null -> LoadingBox()
            else -> TableBox("Lider Tablosu", icon = Ic.Trophy) {
                androidx.compose.material3.TabRow(selectedTabIndex = tab) {
                    androidx.compose.material3.Tab(tab == 0, { tab = 0 }, text = { Text("En çok mesaj") })
                    androidx.compose.material3.Tab(tab == 1, { tab = 1 }, text = { Text("En yüksek itibar") })
                }
                val list = if (tab == 0) d.first else d.second
                if (list.isEmpty()) Text("Henüz kimse yok.", Modifier.padding(12.dp), fontSize = 13.sp)
                list.forEachIndexed { i, u ->
                    if (i > 0) RowDivider()
                    Row(Modifier.fillMaxWidth().background(rowColor(i)).clickable { vm.go(Screen.Profile(u.uid)) }.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        RankBadge(i)
                        Avatar(u.username, u.groupColor, size = 36, url = u.avatar)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            UserName(u.username, u.groupColor, size = 15)
                            Text(u.usertitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(if (tab == 0) "${u.postnum} mesaj" else "${u.reputation} itibar", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

/** Lider tablosu sırası: ilk üç altın/gümüş/bronz kupa rozeti, diğerleri numara */
@Composable
private fun RankBadge(i: Int) {
    val medal = when (i) { 0 -> Color(0xFFFFC145); 1 -> Color(0xFFC9D1E0); 2 -> Color(0xFFE39B62); else -> null }
    Box(Modifier.width(36.dp), contentAlignment = Alignment.Center) {
        if (medal != null) Box(Modifier.size(32.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(11.dp)).background(medal.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center) { Icon(Ic.Trophy, "${i + 1}.", tint = medal, modifier = Modifier.size(20.dp)) }
        else Text("${i + 1}.", fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

/** Site Kuralları (sitedeki "Kurallar" sayfası): kategoriler, önem dereceleri, arama; atıfla gelinen kural vurgulanır */
@Composable
fun RulesScreen(vm: ForumViewModel, focus: String = "") {
    val s = vm.rules
    var q by rememberSaveable { mutableStateOf("") }
    var sev by rememberSaveable { mutableStateOf("") }
    FormPage(vm) {
        val d = s.data
        when {
            d == null && s.error != null -> ErrorBox(s.error) { vm.loadRules() }
            d == null -> LoadingBox()
            !d.available || d.categories.isEmpty() -> TableBox("Site Kuralları", icon = Ic.Ban) {
                Text("Bu forumda kurallar sayfası henüz hazırlanmamış.", Modifier.padding(16.dp), fontSize = 13.sp)
            }
            else -> {
                val all = d.categories.flatMap { it.second }
                val target = com.yerel.forum.data.RuleBook.find(focus)
                // özet + arama + önem süzgeci
                TableBox("Site Kuralları", icon = Ic.Ban, subtitle = "${all.size} kural · ${d.categories.size} bölüm") {
                    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Foruma katılan herkes bu kuralları kabul etmiş sayılır. Moderatörler mesajlarda kurallara kod ile atıf yapar (ör. Kural 1.2).",
                            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedTextField(q, { q = it }, placeholder = { Text("Kurallarda ara…") }, singleLine = true,
                            leadingIcon = { Icon(Ic.Search, null) }, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("" to "Tümü", "critical" to "Kritik / Yasak", "important" to "Önemli", "info" to "Bilgi").forEach { (k, l) ->
                                FilterChip(selected = sev == k, onClick = { sev = k }, label = { Text("$l (${if (k.isEmpty()) all.size else all.count { it.severity == k }})") })
                            }
                        }
                    }
                }
                if (target != null) {
                    Text("Atıf yapılan kural", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    RuleStrip(target) {}
                }
                val ql = q.trim().lowercase(java.util.Locale("tr"))
                d.categories.forEach { (cat, items) ->
                    val shown = items.filter { (sev.isEmpty() || it.severity == sev) &&
                        (ql.isEmpty() || "${it.code} ${it.title} ${it.body}".lowercase(java.util.Locale("tr")).contains(ql)) }
                    if (shown.isNotEmpty()) TableBox(cat, icon = Ic.Article, subtitle = "${shown.size} kural") {
                        Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            shown.forEach { r -> RuleStrip(r) {} }
                        }
                    }
                }
            }
        }
    }
}
