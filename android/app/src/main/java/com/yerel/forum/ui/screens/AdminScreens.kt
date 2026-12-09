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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yerel.forum.data.AdminData
import com.yerel.forum.data.AdminForum
import com.yerel.forum.data.AdminGroup
import com.yerel.forum.data.Announcement
import com.yerel.forum.ui.ForumViewModel
import com.yerel.forum.ui.Screen
import com.yerel.forum.ui.theme.board

/** İzin adlarının Türkçesi */
val PERM_LABELS = mapOf(
    "canView" to "Forumu görebilir", "canPostThreads" to "Konu açabilir", "canPostReplies" to "Yanıt yazabilir",
    "canPm" to "Özel mesaj gönderebilir", "canSearch" to "Arama yapabilir", "canUpload" to "Dosya/resim yükleyebilir",
    "canRate" to "Konu puanlayabilir", "canGiveRep" to "İtibar verebilir", "canEditOwn" to "Kendi mesajını düzenleyebilir",
    "canDeleteOwn" to "Kendi mesajını silebilir",
)

// ---------------- Yönetim Paneli (admin/index.php) ----------------
@Composable
fun AdminScreen(vm: ForumViewModel) {
    val s = vm.admin
    val d = s.data
    var tab by rememberSaveable { mutableStateOf(0) }
    FormPage(vm) {
        TableBox("Yönetim Paneli", subtitle = "Forumlar, gruplar, izinler, duyurular ve genel ayarlar", icon = Ic.Settings) {
            ScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp) {
                listOf("Genel", "Forumlar", "Gruplar", "Duyurular", "Kelime Filtresi").forEachIndexed { i, t ->
                    Tab(selected = tab == i, onClick = { tab = i; vm.clearAccError() }, text = { Text(t) })
                }
            }
            vm.accError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp, modifier = Modifier.padding(12.dp)) }
            when {
                d == null && s.error != null -> ErrorBox(s.error) { vm.loadAdmin() }
                d == null -> LoadingBox()
                tab == 0 -> AdminGeneral(vm, d)
                tab == 1 -> AdminForums(vm, d)
                tab == 2 -> AdminGroups(vm, d)
                tab == 3 -> AdminAnnouncements(vm, d)
                else -> AdminBadwords(vm, d)
            }
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(enabled = enabled) { onChange(!checked) }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Switch(checked, onChange, enabled = enabled)
    }
}

@Composable
private fun AdminGeneral(vm: ForumViewModel, d: AdminData) {
    val st = d.settings
    var name by rememberSaveable(st) { mutableStateOf(st.boardName) }
    var closed by rememberSaveable(st) { mutableStateOf(st.closed) }
    var closedMsg by rememberSaveable(st) { mutableStateOf(st.closedMessage) }
    var reg by rememberSaveable(st) { mutableStateOf(st.registration) }
    var flood by rememberSaveable(st) { mutableStateOf(st.floodSeconds?.toString() ?: "") }
    var nameDays by rememberSaveable(st) { mutableStateOf(st.nameChangeDays?.toString() ?: "") }
    var minLen by rememberSaveable(st) { mutableStateOf(st.minMessageLength.toString()) }
    val labels = mapOf("users" to "Üye", "threads" to "Konu", "posts" to "Mesaj", "online" to "Çevrimiçi", "queue" to "Onay bekleyen",
        "reports" to "Açık rapor", "banned" to "Yasaklı", "pms" to "Özel mesaj")
    Tcat("İstatistikler")
    labels.filterKeys { it in d.stats }.entries.forEachIndexed { i, (k, l) ->
        Row(Modifier.fillMaxWidth().background(rowColor(i)).padding(horizontal = 12.dp, vertical = 6.dp)) {
            Text(l, fontSize = 13.sp, modifier = Modifier.weight(1f)); Text("${d.stats[k]}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
    }
    Tcat("Genel Ayarlar")
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(name, { name = it.take(60) }, label = { Text("Forum adı") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        SwitchRow("Yeni üye kaydı açık", reg) { reg = it }
        SwitchRow("Forumu kapat (bakım modu)", closed) { closed = it }
        if (closed) OutlinedTextField(closedMsg, { closedMsg = it.take(300) }, label = { Text("Ziyaretçilere gösterilecek mesaj") }, minLines = 2, modifier = Modifier.fillMaxWidth())
        if (closed) Text("Forum kapalıyken sadece yöneticiler girebilir.", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
        val numKb = KeyboardOptions(keyboardType = KeyboardType.Number)
        OutlinedTextField(flood, { flood = it.filter(Char::isDigit).take(3) }, label = { Text("İki mesaj arası en az süre (sn)") },
            placeholder = { Text("boş = varsayılan") }, singleLine = true, keyboardOptions = numKb, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(minLen, { minLen = it.filter(Char::isDigit).take(4) }, label = { Text("En kısa mesaj (karakter)") }, singleLine = true,
            keyboardOptions = numKb, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(nameDays, { nameDays = it.filter(Char::isDigit).take(3) }, label = { Text("Kullanıcı adı değiştirme aralığı (gün)") },
            placeholder = { Text("boş = varsayılan") }, singleLine = true, keyboardOptions = numKb, modifier = Modifier.fillMaxWidth())
        Button(onClick = {
            vm.saveSettings(mapOf("boardName" to name.trim(), "closed" to closed, "closedMessage" to closedMsg, "registration" to reg,
                "floodSeconds" to flood.toIntOrNull(), "minMessageLength" to (minLen.toIntOrNull() ?: 2), "nameChangeDays" to nameDays.toIntOrNull()))
        }, enabled = !vm.accBusy, shape = MaterialTheme.shapes.small) { Text("Ayarları Kaydet") }
    }
}

// ---- Forumlar ----
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminForums(vm: ForumViewModel, d: AdminData) {
    var add by remember { mutableStateOf<String?>(null) }
    var edit by remember { mutableStateOf<AdminForum?>(null) }
    var perms by remember { mutableStateOf<AdminForum?>(null) }
    var del by remember { mutableStateOf<AdminForum?>(null) }
    Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { add = "c" }) { Text("+ Kategori") }
        OutlinedButton(onClick = { add = "f" }) { Text("+ Forum") }
    }
    Tcat("Forum", "Konu")
    d.forums.forEachIndexed { i, f ->
        if (i > 0) RowDivider()
        Column(Modifier.fillMaxWidth().background(if (f.type == "c") board.tcat else rowColor(i)).padding(start = (12 + f.depth * 16).dp, end = 8.dp, top = 6.dp, bottom = 2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IcText(if (f.type == "c") Ic.FolderOpen else Ic.Chat, f.name, fontWeight = if (f.type == "c") FontWeight.Bold else FontWeight.Normal,
                    fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (f.type == "f") Text("${f.threads}", fontSize = 12.sp)
            }
            val tags = buildList {
                if (f.modthreads) add("konular onaylı"); if (f.modposts) add("mesajlar onaylı"); if (f.perms.isNotEmpty()) add("özel izin")
            }
            if (tags.isNotEmpty()) Text(tags.joinToString(" · "), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow {
                TextButton(onClick = { vm.forumAction(f.fid, "up") }, enabled = !vm.accBusy) { Text("↑", fontSize = 14.sp) }
                TextButton(onClick = { vm.forumAction(f.fid, "down") }, enabled = !vm.accBusy) { Text("↓", fontSize = 14.sp) }
                TextButton(onClick = { vm.clearAccError(); edit = f }) { IcText(Ic.Edit, "Düzenle", fontSize = 12.sp) }
                TextButton(onClick = { vm.clearAccError(); perms = f }) { IcText(Ic.Key, "İzinler", fontSize = 12.sp) }
                TextButton(onClick = { del = f }) { Text("Sil", fontSize = 12.sp, color = MaterialTheme.colorScheme.error) }
            }
        }
    }
    add?.let { type -> ForumEditDialog(vm, d, null, type) { add = null } }
    edit?.let { f -> ForumEditDialog(vm, d, f, f.type) { edit = null } }
    perms?.let { f -> ForumPermsDialog(vm, d, f) { perms = null } }
    del?.let { f -> Confirm("\"${f.name}\" silinsin mi?", "Sadece boş forumlar silinebilir (konusu ya da alt forumu olmayan).",
        onYes = { del = null; vm.forumAction(f.fid, "delete") }, onNo = { del = null }) }
}

@Composable
private fun ForumEditDialog(vm: ForumViewModel, d: AdminData, f: AdminForum?, type: String, onClose: () -> Unit) {
    var name by remember { mutableStateOf(f?.name ?: "") }
    var desc by remember { mutableStateOf(f?.description ?: "") }
    var pid by remember { mutableStateOf(f?.pid ?: d.forums.firstOrNull { it.type == "c" }?.fid ?: 0) }
    var modposts by remember { mutableStateOf(f?.modposts ?: false) }
    var modthreads by remember { mutableStateOf(f?.modthreads ?: false) }
    var pick by remember { mutableStateOf(false) }
    val parents = d.forums.filter { it.fid != f?.fid }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(when { f != null -> "Düzenle: ${f.name}"; type == "c" -> "Yeni kategori"; else -> "Yeni forum" }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it.take(80) }, label = { Text("Ad") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(desc, { desc = it.take(300) }, label = { Text("Açıklama") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                if (type == "f") {
                    Text("Üst: " + (parents.find { it.fid == pid }?.name ?: "seç"), fontSize = 14.sp, color = board.link,
                        modifier = Modifier.clickable { pick = !pick }.padding(vertical = 4.dp))
                    if (pick) Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                        parents.forEach { p ->
                            IcText(if (p.type == "c") Ic.FolderOpen else Ic.Chat, "  ".repeat(p.depth) + p.name, fontSize = 13.sp,
                                fontWeight = if (p.fid == pid) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.fillMaxWidth().clickable { pid = p.fid; pick = false }.padding(vertical = 6.dp))
                        }
                    }
                    SwitchRow("Yeni konular moderatör onayına düşsün", modthreads) { modthreads = it }
                    SwitchRow("Tüm mesajlar moderatör onayına düşsün", modposts) { modposts = it }
                }
                vm.accError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (f == null) vm.addForum(type, name, desc, pid) { onClose() }
                else vm.forumAction(f.fid, "edit", buildMap {
                    put("name", name.trim()); put("description", desc)
                    if (type == "f") { put("pid", pid); put("modposts", modposts); put("modthreads", modthreads) }
                }) { onClose() }
            }, enabled = name.trim().length >= 2 && !vm.accBusy) { Text("Kaydet") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Vazgeç") } },
    )
}

/** Forum bazlı izinler: her grup için görme / konu açma / yanıt yazma */
@Composable
private fun ForumPermsDialog(vm: ForumViewModel, d: AdminData, f: AdminForum, onClose: () -> Unit) {
    val live = d.forums.find { it.fid == f.fid } ?: f
    AlertDialog(
        onDismissRequest = onClose,
        title = { IcText(Ic.Key, "İzinler: ${f.name}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Özel izin verilmeyen gruplar kendi grup izinlerini kullanır. Üst forumun özel izni alt forumlara da geçer.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                d.groups.filter { !it.isAdmin }.forEach { g ->
                    val custom = live.perms[g.gid]
                    val state = remember(custom) { mutableStateMapOf<String, Boolean>().apply { d.forumPermKeys.forEach { k -> put(k, custom?.get(k) ?: (g.perms[k] == true)) } } }
                    RowDivider()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        UserName(g.name, g.color.ifBlank { null }, size = 14)
                        Spacer(Modifier.width(6.dp))
                        Text(if (custom != null) "özel" else "grup varsayılanı", fontSize = 11.sp,
                            color = if (custom != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    d.forumPermKeys.forEach { k ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { state[k] = !(state[k] ?: false) }) {
                            Checkbox(state[k] == true, { state[k] = it })
                            Text(PERM_LABELS[k] ?: k, fontSize = 13.sp)
                        }
                    }
                    Row {
                        TextButton(onClick = { vm.forumAction(f.fid, "perms", mapOf("gid" to g.gid) + state.toMap()) }, enabled = !vm.accBusy) { Text("Kaydet", fontSize = 12.sp) }
                        if (custom != null) TextButton(onClick = { vm.forumAction(f.fid, "perms", mapOf("gid" to g.gid, "reset" to true)) }, enabled = !vm.accBusy) {
                            Text("Varsayılana dön", fontSize = 12.sp) }
                    }
                }
                vm.accError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Kapat") } },
    )
}

// ---- Gruplar ----
@Composable
private fun AdminGroups(vm: ForumViewModel, d: AdminData) {
    var edit by remember { mutableStateOf<AdminGroup?>(null) }
    var add by remember { mutableStateOf(false) }
    var del by remember { mutableStateOf<AdminGroup?>(null) }
    OutlinedButton(onClick = { vm.clearAccError(); add = true }, shape = MaterialTheme.shapes.small, modifier = Modifier.padding(8.dp)) { Text("+ Yeni grup") }
    Text("Bir üyeyi moderatör/yönetici yapmak için profilini aç → \"Grubu değiştir\".", fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 12.dp))
    Tcat("Grup", "Üye")
    d.groups.forEachIndexed { i, g ->
        if (i > 0) RowDivider()
        Row(Modifier.fillMaxWidth().background(rowColor(i)).clickable { vm.clearAccError(); edit = g }.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                UserName(g.name, g.color.ifBlank { null }, size = 15)
                Text(listOfNotNull(if (g.isAdmin) "yönetici" else null, if (g.isMod && !g.isAdmin) "moderatör" else null,
                    if (g.builtin) "hazır grup" else "özel grup", "${g.perms.count { it.value }}/${g.perms.size} izin").joinToString(" · "),
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("${g.members}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            if (!g.builtin) TextButton(onClick = { del = g }) { Text("Sil", fontSize = 12.sp, color = MaterialTheme.colorScheme.error) }
        }
    }
    edit?.let { g -> GroupEditDialog(vm, d, g) { edit = null } }
    if (add) GroupEditDialog(vm, d, null) { add = false }
    del?.let { g -> Confirm("\"${g.name}\" silinsin mi?", "Gruptaki ${g.members} üye \"Üye\" grubuna alınır.",
        onYes = { del = null; vm.groupAction(g.gid, "delete") }, onNo = { del = null }) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupEditDialog(vm: ForumViewModel, d: AdminData, g: AdminGroup?, onClose: () -> Unit) {
    var name by remember { mutableStateOf(g?.name ?: "") }
    var color by remember { mutableStateOf(g?.color ?: "") }
    var isMod by remember { mutableStateOf(g?.isMod ?: false) }
    var copyFrom by remember { mutableStateOf(2) }
    val perms = remember { mutableStateMapOf<String, Boolean>().apply { d.permKeys.forEach { put(it, g?.perms?.get(it) ?: true) } } }
    val locked = g?.isAdmin == true
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (g == null) "Yeni grup" else "Grup: ${g.name}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(name, { name = it.take(40) }, label = { Text("Grup adı") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(color, { color = it.take(7) }, label = { Text("Ad rengi (#RRGGBB, boş = varsayılan)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("#CC0000", "#1E9E4A", "#1E88E5", "#8E24AA", "#E6A100", "#777777").forEach { c ->
                        Text("●", fontSize = 24.sp, color = groupColor(c) ?: board.link, modifier = Modifier.clickable { color = c }.padding(4.dp))
                    }
                }
                if (g == null) {
                    Text("İzinleri şu gruptan kopyala:", fontSize = 12.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        d.groups.filter { !it.isAdmin }.forEach { x -> FilterChip(copyFrom == x.gid, { copyFrom = x.gid }, label = { Text(x.name) }) }
                    }
                } else {
                    if (locked) Text("Yönetici grubunun izinleri kısıtlanamaz.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (g.gid != 1 && !locked) SwitchRow("Moderatör yetkisi (ModCP, uyarı, yasak)", isMod) { isMod = it }
                    d.permKeys.forEach { k ->
                        SwitchRow(PERM_LABELS[k] ?: k, perms[k] == true, enabled = !locked && (g.gid != 1 || k in listOf("canView", "canSearch"))) { perms[k] = it }
                    }
                }
                vm.accError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (g == null) vm.groupAction(0, "create", mapOf("name" to name.trim(), "color" to color.trim(), "copyFrom" to copyFrom)) { onClose() }
                else vm.groupAction(g.gid, "edit", buildMap {
                    put("name", name.trim()); put("color", color.trim())
                    if (!locked) { if (g.gid != 1) put("isMod", isMod); putAll(perms.filterKeys { g.gid != 1 || it in listOf("canView", "canSearch") }) }
                }) { onClose() }
            }, enabled = name.trim().length >= 2 && !vm.accBusy) { Text("Kaydet") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Vazgeç") } },
    )
}

/** Profilde: yöneticinin üyenin grubunu değiştirmesi */
@Composable
fun UserGroupDialog(vm: ForumViewModel, uid: Int, username: String, current: Int, onClose: () -> Unit) {
    androidx.compose.runtime.LaunchedEffect(Unit) { if (vm.admin.data == null) vm.loadAdmin() }
    val groups = vm.admin.data?.groups.orEmpty().filter { it.gid != 1 }
    AlertDialog(
        onDismissRequest = onClose,
        title = { IcText(Ic.Crown, "$username — grup") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (groups.isEmpty()) LoadingBox()
                groups.forEach { g ->
                    Row(Modifier.fillMaxWidth().clickable(enabled = g.gid != current && !vm.accBusy) { vm.setUserGroup(uid, g.gid, g.name); onClose() }
                        .padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        UserName(g.name, g.color.ifBlank { null }, size = 15)
                        if (g.gid == current) Text("  (şu anki)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                vm.accError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Kapat") } },
    )
}

// ---- Duyurular ----
@Composable
private fun AdminAnnouncements(vm: ForumViewModel, d: AdminData) {
    var edit by remember { mutableStateOf<Announcement?>(null) }
    var add by remember { mutableStateOf(false) }
    var del by remember { mutableStateOf<Announcement?>(null) }
    OutlinedButton(onClick = { vm.clearAccError(); add = true }, shape = MaterialTheme.shapes.small, modifier = Modifier.padding(8.dp)) { IcText(Ic.Megaphone, "Yeni duyuru") }
    if (d.announcements.isEmpty()) Text("Henüz duyuru yok.", Modifier.padding(12.dp), fontSize = 13.sp)
    d.announcements.forEachIndexed { i, a ->
        if (i > 0) RowDivider()
        Column(Modifier.fillMaxWidth().background(rowColor(i)).padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(a.subject, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = board.link)
            val expired = a.end > 0 && a.end < System.currentTimeMillis()
            Text((if (a.fid == 0) "Tüm forumlar" else a.forumName) + " · " + mybbDate(a.dateline) + " · " +
                when { expired -> "süresi doldu"; a.end > 0 -> "bitiş ${mybbDate(a.end)}"; else -> "süresiz" },
                fontSize = 11.sp, color = if (expired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
            Row {
                TextButton(onClick = { vm.clearAccError(); edit = a }) { IcText(Ic.Edit, "Düzenle", fontSize = 12.sp) }
                TextButton(onClick = { del = a }) { Text("Sil", fontSize = 12.sp, color = MaterialTheme.colorScheme.error) }
            }
        }
    }
    if (add) AnnouncementDialog(vm, d, null) { add = false }
    edit?.let { a -> AnnouncementDialog(vm, d, a) { edit = null } }
    del?.let { a -> Confirm("Duyuru silinsin mi?", a.subject, onYes = { del = null; vm.deleteAnnouncement(a.aid) }, onNo = { del = null }) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnnouncementDialog(vm: ForumViewModel, d: AdminData, a: Announcement?, onClose: () -> Unit) {
    var subject by remember { mutableStateOf(a?.subject ?: "") }
    var message by remember { mutableStateOf(a?.message ?: "") }
    var fid by remember { mutableStateOf(a?.fid ?: 0) }
    var days by remember { mutableStateOf(0) }
    var pick by remember { mutableStateOf(false) }
    val forums = d.forums.filter { it.type == "f" }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (a == null) "Yeni duyuru" else "Duyuruyu düzenle") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(subject, { subject = it.take(120) }, label = { Text("Başlık") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(message, { message = it.take(20000) }, label = { Text("Metin (BBCode kullanılabilir)") }, minLines = 4, modifier = Modifier.fillMaxWidth())
                Text("Nerede: " + (if (fid == 0) "Tüm forumlar" else forums.find { it.fid == fid }?.name ?: "?"), fontSize = 14.sp, color = board.link,
                    modifier = Modifier.clickable { pick = !pick }.padding(vertical = 4.dp))
                if (pick) Column(Modifier.heightIn(max = 200.dp).verticalScroll(rememberScrollState())) {
                    Text("Tüm forumlar", fontSize = 13.sp, modifier = Modifier.fillMaxWidth().clickable { fid = 0; pick = false }.padding(vertical = 6.dp))
                    forums.forEach { f -> Text("  ".repeat(f.depth) + f.name, fontSize = 13.sp, modifier = Modifier.fillMaxWidth().clickable { fid = f.fid; pick = false }.padding(vertical = 6.dp)) }
                }
                Text("Süre", fontSize = 12.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(0 to "Süresiz", 1 to "1 gün", 7 to "7 gün", 30 to "30 gün").forEach { (v, l) -> FilterChip(days == v, { days = v }, label = { Text(l) }) }
                }
                vm.accError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            }
        },
        confirmButton = { TextButton(onClick = { vm.saveAnnouncement(a?.aid ?: 0, fid, subject, message, days) { onClose() } },
            enabled = subject.trim().length >= 3 && message.isNotBlank() && !vm.accBusy) { Text("Yayınla") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Vazgeç") } },
    )
}

// ---- Kelime filtresi ----
@Composable
private fun AdminBadwords(vm: ForumViewModel, d: AdminData) {
    var find by rememberSaveable { mutableStateOf("") }
    var replace by rememberSaveable { mutableStateOf("") }
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Mesaj ve başlıklarda geçen kelimeler değiştirilir. * joker karakterdir (aptal* → aptallık, aptalca…).", fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(find, { find = it.take(50) }, label = { Text("Kelime") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(replace, { replace = it.take(50) }, label = { Text("Yerine (boş = ****)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Button(onClick = { vm.badword(0, find, replace) { find = ""; replace = "" } }, enabled = find.replace("*", "").trim().length >= 2 && !vm.accBusy,
            shape = MaterialTheme.shapes.small) { Text("+ Ekle") }
    }
    Tcat("Kelime", "Yerine")
    if (d.badwords.isEmpty()) Text("Filtre boş.", Modifier.padding(12.dp), fontSize = 13.sp)
    d.badwords.forEachIndexed { i, w ->
        Row(Modifier.fillMaxWidth().background(rowColor(i)).padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(w.find, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Text(w.replace, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = { vm.badword(w.id, "", "") }, enabled = !vm.accBusy) { Text("Sil", fontSize = 12.sp, color = MaterialTheme.colorScheme.error) }
        }
    }
}

// ---------------- Duyuru (announcements.php) ----------------
@Composable
fun AnnouncementScreen(vm: ForumViewModel, aid: Int) {
    val s = vm.announcement
    val a = s.data?.takeIf { it.aid == aid }
    FormPage(vm) {
        when {
            a == null && s.error != null -> ErrorBox(s.error) { vm.loadAnnouncement(aid) }
            a == null -> LoadingBox()
            else -> TableBox("${a.subject}", subtitle = (if (a.fid == 0) "Tüm forumlar" else a.forumName) + " · " + mybbDate(a.dateline), icon = Ic.Megaphone) {
                a.author?.let { u ->
                    Row(Modifier.fillMaxWidth().background(board.trow2).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(u.username, u.groupColor, size = 40, url = u.avatar)
                        Spacer(Modifier.width(10.dp))
                        UserName(u.username, u.groupColor, size = 15) { vm.go(Screen.Profile(u.uid)) }
                    }
                }
                BBText(a.message, Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp))
            }
        }
    }
}

/** Forum ve ana sayfanın üstündeki duyuru kutusu */
@Composable
fun AnnouncementsBox(vm: ForumViewModel, list: List<Announcement>) {
    if (list.isEmpty()) return
    TableBox("Duyurular", icon = Ic.Megaphone) {
        list.forEachIndexed { i, a ->
            if (i > 0) RowDivider()
            Row(Modifier.fillMaxWidth().background(rowColor(i)).clickable { vm.go(Screen.Announcement(a.aid)) }.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(a.subject, color = board.link, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text(mybbDate(a.dateline), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
