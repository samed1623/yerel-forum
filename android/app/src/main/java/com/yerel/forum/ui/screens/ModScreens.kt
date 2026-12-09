package com.yerel.forum.ui.screens

import com.yerel.forum.ui.Ic
import com.yerel.forum.ui.IcText

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yerel.forum.data.ModEntry
import com.yerel.forum.ui.ForumViewModel
import com.yerel.forum.ui.Screen
import com.yerel.forum.ui.theme.board

// ---------------- Moderatör Paneli (modcp.php) ----------------
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ModCPScreen(vm: ForumViewModel) {
    val s = vm.modcp
    val d = s.data
    var tab by rememberSaveable { mutableStateOf(0) }
    var askPurge by remember { mutableStateOf<ModEntry?>(null) }
    FormPage(vm) {
        TableBox("Moderatör Paneli", subtitle = "Raporlar, onay kuyruğu, silinenler, yasaklılar ve işlem kayıtları", icon = Ic.Shield) {
            val c = d?.counts
            ScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp) {
                listOf("Raporlar" to c?.reports, "Onay Kuyruğu" to c?.queue, "Silinenler" to c?.trash, "Yasaklılar" to c?.banned, "Kayıtlar" to null)
                    .forEachIndexed { i, (t, n) -> Tab(selected = tab == i, onClick = { tab = i; vm.clearAccError() }, text = { Text(if (n != null && n > 0) "$t ($n)" else t) }) }
            }
            vm.accError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp, modifier = Modifier.padding(12.dp)) }
            when {
                d == null && s.error != null -> ErrorBox(s.error) { vm.loadModCp() }
                d == null -> LoadingBox()
                tab == 0 -> {
                    if (d.reports.isEmpty()) Empty("Açık rapor yok.")
                    d.reports.forEachIndexed { i, r ->
                        if (i > 0) RowDivider()
                        Column(Modifier.fillMaxWidth().background(rowColor(i)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(r.subject, color = board.link, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                                modifier = Modifier.clickable(enabled = r.exists) { vm.go(Screen.Thread(r.tid)) })
                            IcText(Ic.Flag, "${r.reason}", fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
                            Text("Bildiren: ${r.reporter?.username ?: "?"} · Yazan: ${r.author?.username ?: "?"} · ${mybbDate(r.dateline)}",
                                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(r.snippet, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (r.exists) TextButton(onClick = { vm.go(Screen.Thread(r.tid)) }) { Text("Mesaja git") }
                                r.author?.let { a -> TextButton(onClick = { vm.go(Screen.Profile(a.uid)) }) { IcText(Ic.Warning, "Yazarı uyar") } }
                                OutlinedButton(onClick = { vm.closeReport(r.rid) }, enabled = !vm.accBusy) { IcText(Ic.Check, "Kapat") }
                            }
                        }
                    }
                }
                tab == 1 -> {
                    if (d.queue.isEmpty()) Empty("Onay bekleyen konu ya da mesaj yok.")
                    d.queue.forEachIndexed { i, e ->
                        if (i > 0) RowDivider()
                        EntryRow(e, i) {
                            OutlinedButton(onClick = { vm.modEntry("queue", e.id, "approve") }, enabled = !vm.accBusy) { IcText(Ic.Check, "Onayla") }
                            TextButton(onClick = { vm.modEntry("queue", e.id, "delete") }, enabled = !vm.accBusy) { IcText(Ic.Close, "Reddet", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
                tab == 2 -> {
                    if (d.trash.isEmpty()) Empty("Silinmiş içerik yok.")
                    d.trash.forEachIndexed { i, e ->
                        if (i > 0) RowDivider()
                        EntryRow(e, i) {
                            OutlinedButton(onClick = { vm.modEntry("trash", e.id, "restore") }, enabled = !vm.accBusy) { IcText(Ic.Undo, "Geri al") }
                            TextButton(onClick = { askPurge = e }, enabled = !vm.accBusy) { Text("Kalıcı sil", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
                tab == 3 -> {
                    if (d.banned.isEmpty()) Empty("Yasaklı üye yok.")
                    d.banned.forEachIndexed { i, b ->
                        if (i > 0) RowDivider()
                        Column(Modifier.fillMaxWidth().background(rowColor(i)).padding(12.dp)) {
                            b.user?.let { u -> UserName(u.username, u.groupColor, size = 15) { vm.go(Screen.Profile(u.uid)) } }
                            Text("Neden: ${b.reason}", fontSize = 13.sp)
                            Text("Yasaklayan: ${b.by} · ${mybbDate(b.dateline)} · " + if (b.until > 0) "Bitiş: ${mybbDate(b.until)}" else "Süresiz",
                                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            b.user?.let { u -> TextButton(onClick = { vm.setBan(u.uid, false) }, enabled = !vm.accBusy) { Text("Yasağı kaldır") } }
                        }
                    }
                }
                else -> {
                    if (d.log.isEmpty()) Empty("Henüz kayıt yok.")
                    d.log.forEachIndexed { i, l ->
                        if (i > 0) RowDivider()
                        Column(Modifier.fillMaxWidth().background(rowColor(i)).clickable(enabled = l.tid > 0) { vm.go(Screen.Thread(l.tid)) }
                            .padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Row {
                                Text(l.action, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                Text(mybbDate(l.dateline), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("${l.username}" + (if (l.info.isNotBlank()) " · ${l.info}" else "") + (if (l.tid > 0) " · konu #${l.tid}" else ""),
                                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (d.logPages > 1) Pager(d.logPage, d.logPages) { vm.loadModCp(it) }
                }
            }
        }
    }
    askPurge?.let { e ->
        Confirm("Kalıcı olarak silinsin mi?", "\"${e.subject}\" (${e.posts} mesaj) geri alınamayacak şekilde silinecek.",
            onYes = { askPurge = null; vm.modEntry("trash", e.id, "purge") }, onNo = { askPurge = null })
    }
}

@Composable
private fun Empty(text: String) = Text(text, Modifier.padding(16.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EntryRow(e: ModEntry, i: Int, actions: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().background(rowColor(i)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        IcText(if (e.kind == "thread") Ic.Doc else Ic.Chat, (if (e.kind == "thread") "Konu: " else "Mesaj · ") + e.subject, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = board.link)
        Text("${e.author?.username ?: "?"} · ${e.forumName}" + (if (e.kind == "thread") " · ${e.posts} mesaj" else "") + " · ${mybbDate(e.dateline)}",
            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (e.by.isNotBlank() || e.reason.isNotBlank()) Text("Silen: ${e.by.ifBlank { "?" }}" + if (e.reason.isNotBlank()) " · Neden: ${e.reason}" else "",
            fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
        Text(e.snippet, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { actions() }
    }
}

// ---------------- Ortak moderasyon pencereleri ----------------

/** Taşıma / bölme hedefi seçimi */
@Composable
fun ForumPickerDialog(vm: ForumViewModel, title: String, exclude: Int = 0, onPick: (Int, String) -> Unit, onClose: () -> Unit) {
    androidx.compose.runtime.LaunchedEffect(Unit) { vm.ensureForums() }
    val list = vm.forumChoices.filter { it.first != exclude }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                if (list.isEmpty()) LoadingBox()
                list.forEach { (fid, name) ->
                    Text(name, fontSize = 14.sp, modifier = Modifier.fillMaxWidth().clickable { onPick(fid, name) }.padding(vertical = 10.dp))
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Vazgeç") } },
    )
}

/** Konuları birleştir: bu konu, numarası/bağlantısı girilen konuya eklenir */
@Composable
fun MergeDialog(onMerge: (String) -> Unit, onClose: () -> Unit) {
    var into by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Konuları birleştir") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Bu konunun bütün mesajları aşağıdaki konuya taşınır ve bu konu kaldırılır. Mesajlar tarih sırasına göre dizilir.", fontSize = 13.sp)
                OutlinedTextField(into, { into = it.take(300) }, label = { Text("Hedef konu numarası ya da bağlantısı") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(onClick = { onMerge(into) }, enabled = into.any { it.isDigit() }) { Text("Birleştir") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Vazgeç") } },
    )
}

/** Uyarı ver (warnings.php?action=warn) */
@Composable
fun WarnDialog(vm: ForumViewModel, uid: Int, username: String, pid: Int = 0, onClose: () -> Unit) {
    var points by remember { mutableStateOf(1) }
    var reason by remember { mutableStateOf("") }
    var days by remember { mutableStateOf(30) }
    val presets = listOf("Spam / reklam" to 2, "Hakaret" to 3, "Kural ihlali" to 1, "Uygunsuz içerik" to 4)
    AlertDialog(
        onDismissRequest = onClose,
        title = { IcText(Ic.Warning, "$username adlı üyeyi uyar") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                presets.forEach { (r, p) ->
                    Text("• $r ($p puan)", fontSize = 14.sp, fontWeight = if (reason == r) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.fillMaxWidth().clickable { reason = r; points = p }.padding(4.dp))
                }
                OutlinedTextField(reason, { reason = it.take(300) }, label = { Text("Neden") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                Text("Puan: $points  (10 puan = %100 → 7 gün yasak; %50'de mesajları onaya düşer)", fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(1, 2, 3, 5, 10).forEach { p -> FilterChip(points == p, { points = p }, label = { Text("$p") }) }
                }
                Text("Süre", fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(7 to "7 gün", 30 to "30 gün", 0 to "Kalıcı").forEach { (dd, l) -> FilterChip(days == dd, { days = dd }, label = { Text(l) }) }
                }
                Text("Üyeye özel mesajla bildirilir.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                vm.accError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            }
        },
        confirmButton = { TextButton(onClick = { vm.warn(uid, points, reason, days, pid) { onClose() } }, enabled = reason.trim().length >= 3 && !vm.accBusy) { Text("Uyar") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Vazgeç") } },
    )
}

/** Yasakla (modcp.php?action=banuser) */
@Composable
fun BanDialog(vm: ForumViewModel, uid: Int, username: String, onClose: () -> Unit) {
    var reason by remember { mutableStateOf("") }
    var days by remember { mutableStateOf(7) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { IcText(Ic.Ban, "$username yasaklansın") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(reason, { reason = it.take(200) }, label = { Text("Neden") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Süre", fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(1 to "1 gün", 7 to "7 gün", 30 to "30 gün", 0 to "Süresiz").forEach { (dd, l) -> FilterChip(days == dd, { days = dd }, label = { Text(l) }) }
                }
                Text("Yasaklanan üyenin oturumu kapanır, süre bitene kadar giriş yapamaz.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                vm.accError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            }
        },
        confirmButton = { TextButton(onClick = { vm.setBan(uid, true, days, reason) { onClose() } }, enabled = reason.trim().length >= 3 && !vm.accBusy) {
            Text("Yasakla", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = onClose) { Text("Vazgeç") } },
    )
}

/** Profilde: uyarı seviyesi, uyarı geçmişi, yasak bilgisi + moderatör düğmeleri */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WarningsBox(vm: ForumViewModel, uid: Int, username: String) {
    val w = vm.warnInfo.data?.takeIf { it.uid == uid } ?: return
    var warnOpen by remember { mutableStateOf(false) }
    var banOpen by remember { mutableStateOf(false) }
    TableBox("Uyarı Seviyesi", subtitle = "%${w.percent.toInt()} · ${w.points}/${w.max} puan") {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val pct = (w.percent / 100.0).toFloat().coerceIn(0f, 1f)
            LinearProgressIndicator(progress = { pct }, modifier = Modifier.fillMaxWidth().height(10.dp),
                color = when { pct >= 1f -> MaterialTheme.colorScheme.error; pct >= 0.5f -> Color(0xFFE6A100); else -> Color(0xFF2E9E4A) }, trackColor = board.trow2)
            if (pct >= 0.5f && pct < 1f) Text("Bu üyenin mesajları moderatör onayına düşer.", fontSize = 12.sp, color = Color(0xFFB07A00))
            w.banned?.let { b ->
                IcText(Ic.Ban, "Yasaklı · ${b.reason} · " + if (b.until > 0) "bitiş ${mybbDate(b.until)}" else "süresiz", fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
            }
            if (w.canWarn) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { vm.clearAccError(); warnOpen = true }) { IcText(Ic.Warning, "Uyar") }
                if (w.banned == null) OutlinedButton(onClick = { vm.clearAccError(); banOpen = true }) {
                    IcText(Ic.Ban, "Yasakla", color = MaterialTheme.colorScheme.error) }
                else OutlinedButton(onClick = { vm.setBan(uid, false) }, enabled = !vm.accBusy) { Text("Yasağı kaldır") }
            }
        }
        if (w.warnings.isEmpty()) Text("Hiç uyarı almamış.", Modifier.padding(start = 12.dp, bottom = 12.dp), fontSize = 13.sp)
        w.warnings.forEachIndexed { i, x ->
            Column(Modifier.fillMaxWidth().background(rowColor(i)).padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("+${x.points} ", fontWeight = FontWeight.Bold, color = if (x.active) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(x.reason, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    if (w.canWarn && !x.revoked) TextButton(onClick = { vm.revokeWarning(uid, x.wid, "") }, enabled = !vm.accBusy) { Text("Geri al", fontSize = 12.sp) }
                }
                Text("${x.byName} · ${mybbDate(x.dateline)} · " + when {
                    x.revoked -> "geri alındı" + if (x.revokeReason.isNotBlank()) " (${x.revokeReason})" else ""
                    !x.active -> "süresi doldu"
                    x.expires > 0 -> "düşeceği tarih ${mybbDate(x.expires)}"
                    else -> "kalıcı"
                }, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (warnOpen) WarnDialog(vm, uid, username) { warnOpen = false }
    if (banOpen) BanDialog(vm, uid, username) { banOpen = false }
}
