package com.yerel.forum.ui.screens
import androidx.compose.material3.Icon

import com.yerel.forum.ui.Ic
import com.yerel.forum.ui.IcText

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yerel.forum.ui.ForumViewModel
import com.yerel.forum.ui.Screen
import com.yerel.forum.ui.theme.board

// ---------------- Üye Listesi (memberlist.php) ----------------
@Composable
fun MembersScreen(vm: ForumViewModel) {
    var q by rememberSaveable { mutableStateOf(vm.memberQuery) }
    val s = vm.members
    FormPage(vm) {
        TableBox("Üye Listesi", subtitle = s.data?.let { "${it.total} üye" }) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(q, { q = it.take(30) }, label = { Text("Kullanıcı adı ara") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { vm.loadMembers(1, vm.memberSort, q) }),
                    shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("regdate" to "Katılım", "username" to "Ad", "postnum" to "Mesaj", "reputation" to "İtibar").forEach { (k, label) ->
                        FilterChip(selected = vm.memberSort == k, onClick = { vm.loadMembers(1, k, q) }, label = { Text(label) })
                    }
                }
            }
            val d = s.data
            when {
                d == null && s.error != null -> ErrorBox(s.error) { vm.loadMembers() }
                d == null -> LoadingBox()
                else -> {
                    if (d.members.isEmpty()) Text("Üye bulunamadı.", Modifier.padding(12.dp), fontSize = 13.sp)
                    d.members.forEach { u -> MemberCard(vm, u) }
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
        s.data?.let { d -> Pager(d.page, d.pages) { vm.loadMembers(it) } }
    }
}

// ---------------- Özel Mesajlar (private.php) ----------------
@Composable
fun PmListScreen(vm: ForumViewModel, folder: Int) {
    val s = vm.pmList
    var manage by rememberSaveable { mutableStateOf(false) }
    var askEmpty by rememberSaveable { mutableStateOf(false) }
    FormPage(vm) {
        if (vm.me == null) {
            InfoBar("Özel mesajlar için giriş yapmalısın.", "Giriş Yap") { vm.go(Screen.Login()) }
        } else {
            val d = s.data?.takeIf { it.folder == folder }
            val folders = d?.folders ?: s.data?.folders.orEmpty()
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                folders.ifEmpty { listOf(com.yerel.forum.data.PmFolder(1, "Gelen Kutusu", false)) }.forEach { f ->
                    FilterChip(selected = f.id == folder, onClick = { if (f.id != folder) vm.replace(Screen.PmList(f.id)) },
                        label = { Text(f.name + if (f.unread > 0 && f.id != 2) " (${f.unread})" else "") },
                        leadingIcon = { Icon(pmFolderIcon(f.id), null, Modifier.size(18.dp)) })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = { vm.go(Screen.PmCompose()) }) { IcText(Ic.Mail, "Yeni Mesaj") }
                OutlinedButton(onClick = { manage = true }) { IcText(Ic.Folder, "Klasörler") }
                if (folder == 4 && d?.messages?.isNotEmpty() == true)
                    TextButton(onClick = { askEmpty = true }) { Text("Boşalt", color = MaterialTheme.colorScheme.error) }
            }
            val title = folders.find { it.id == folder }?.name ?: "Özel Mesajlar"
            TableBox(title, subtitle = when (folder) { 4 -> "Buradan silinen mesajlar kalıcı olarak gider"; 3 -> "Gönderilmemiş mesajların"; else -> null }) {
                Tcat(if (folder == 2 || folder == 3) "Konu / Alıcı" else "Konu / Gönderen", "Tarih")
                when {
                    d == null && s.error != null -> ErrorBox(s.error) { vm.loadPms(folder) }
                    d == null -> LoadingBox()
                    d.messages.isEmpty() -> Text("Bu klasörde mesaj yok.", Modifier.padding(16.dp), fontSize = 13.sp)
                    else -> d.messages.forEachIndexed { i, m ->
                        if (i > 0) RowDivider()
                        Row(
                            Modifier.fillMaxWidth().background(rowColor(i)).clickable {
                                if (m.folder == 3) vm.go(Screen.PmCompose(m.draftTo, m.subject.takeIf { it != "[Konusuz]" } ?: "", "", draftId = m.pmid, receipt = m.receipt))
                                else vm.go(Screen.PmRead(m.pmid))
                            }.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(when { m.folder == 3 -> Ic.Note; m.read -> Ic.MailRead; else -> Ic.MailUnread }, null, tint = if (m.read) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(m.subject, color = board.link, fontWeight = if (m.read) FontWeight.Normal else FontWeight.Bold,
                                    fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                when (m.folder) {
                                    2 -> Text("→ " + m.recipients.joinToString(", ") { it.username } +
                                        (if (m.receipt) "  ·  Okundu ${m.readBy.size}/${m.recipients.size}" else ""),
                                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    3 -> Text(if (m.draftTo.isBlank()) "(alıcı yok)" else "→ ${m.draftTo}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    else -> m.from?.let { UserName(it.username, it.groupColor, size = 12) }
                                }
                            }
                            Text(mybbDate(m.dateline), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            d?.let { Pager(it.page, it.pages) { p -> vm.loadPms(folder, p) } }
        }
    }
    if (manage) PmFoldersDialog(vm, s.data?.folders.orEmpty()) { manage = false }
    if (askEmpty) Confirm("Çöp Kutusu boşaltılsın mı?", "İçindeki tüm mesajlar kalıcı olarak silinecek.",
        onYes = { askEmpty = false; vm.emptyPmTrash() }, onNo = { askEmpty = false })
}

fun pmFolderIcon(id: Int) = when (id) { 1 -> Ic.Inbox; 2 -> Ic.Outbox; 3 -> Ic.Note; 4 -> Ic.Delete; else -> Ic.Folder }

/** Klasör ekle / yeniden adlandır / sil */
@Composable
private fun PmFoldersDialog(vm: ForumViewModel, folders: List<com.yerel.forum.data.PmFolder>, onClose: () -> Unit) {
    var newName by rememberSaveable { mutableStateOf("") }
    var renaming by remember { mutableStateOf<com.yerel.forum.data.PmFolder?>(null) }
    var renameTo by remember { mutableStateOf("") }
    var askDel by remember { mutableStateOf<com.yerel.forum.data.PmFolder?>(null) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("ÖM klasörleri") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                folders.forEach { f ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IcText(pmFolderIcon(f.id), "${f.name}  (${f.count})", Modifier.weight(1f), fontSize = 14.sp)
                        if (f.custom) {
                            TextButton(onClick = { renaming = f; renameTo = f.name }) { Text("Ad", fontSize = 12.sp) }
                            TextButton(onClick = { askDel = f }) { Text("Sil", fontSize = 12.sp, color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
                renaming?.let { f ->
                    OutlinedTextField(renameTo, { renameTo = it.take(30) }, label = { Text("Yeni ad: ${f.name}") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row {
                        TextButton(onClick = { vm.pmFolder("rename", f.id, renameTo) { renaming = null } }, enabled = renameTo.isNotBlank() && !vm.accBusy) { Text("Kaydet") }
                        TextButton(onClick = { renaming = null }) { Text("Vazgeç") }
                    }
                }
                HorizontalDivider()
                OutlinedTextField(newName, { newName = it.take(30) }, label = { Text("Yeni klasör adı") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(onClick = { vm.pmFolder("create", 0, newName) { newName = "" } }, enabled = newName.isNotBlank() && !vm.accBusy,
                    shape = MaterialTheme.shapes.small) { Text("+ Klasör ekle") }
                vm.accError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Kapat") } },
    )
    askDel?.let { f ->
        Confirm("\"${f.name}\" silinsin mi?", "Klasördeki ${f.count} mesaj Gelen Kutusu'na taşınacak.",
            onYes = { askDel = null; vm.pmFolder("delete", f.id) }, onNo = { askDel = null })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PmReadScreen(vm: ForumViewModel, pmid: Int) {
    val s = vm.pmRead
    val m = s.data?.takeIf { it.pmid == pmid }
    var askDelete by rememberSaveable { mutableStateOf(false) }
    var askMove by rememberSaveable { mutableStateOf(false) }
    FormPage(vm) {
        when {
            m == null && s.error != null -> ErrorBox(s.error) { vm.loadPm(pmid) }
            m == null -> LoadingBox()
            else -> {
                val from = m.from
                if (com.yerel.forum.ui.theme.LocalBubble.current) PmChat(vm, m, onDelete = { askDelete = true }, onMove = { askMove = true })
                else {
                TableBox(m.subject) {
                    Row(Modifier.fillMaxWidth().background(board.tcat).padding(horizontal = 12.dp, vertical = 5.dp)) {
                        Text(mybbDate(m.dateline), fontSize = 12.sp, color = board.onTcat, modifier = Modifier.weight(1f))
                        IcText(pmFolderIcon(m.folder), (vm.pmList.data?.folders?.find { it.id == m.folder }?.name ?: "Özel Mesaj"), fontSize = 12.sp, color = board.onTcat)
                    }
                    Row(Modifier.fillMaxWidth().background(board.trow2).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(from?.username ?: "?", from?.groupColor, size = 44, url = from?.avatar ?: "")
                        Spacer(Modifier.width(12.dp))
                        Column {
                            UserName(from?.username ?: "Bilinmeyen", from?.groupColor, size = 15) { from?.let { vm.go(Screen.Profile(it.uid)) } }
                            from?.let { Text(it.usertitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                    if (m.recipients.isNotEmpty()) Text("Alıcılar: " + m.recipients.joinToString(", ") { it.username },
                        fontSize = 12.sp, modifier = Modifier.fillMaxWidth().background(board.trow1).padding(horizontal = 12.dp, vertical = 6.dp))
                    if (m.folder == 2 && m.receipt) Column(Modifier.fillMaxWidth().background(board.trow1).padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Text("Okundu bilgisi", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        m.recipients.forEach { r ->
                            val rb = m.readBy.find { it.uid == r.uid }
                            IcText(if (rb != null) Ic.MailSeen else Ic.Clock, (if (rb != null) "${r.username} · ${mybbDate(rb.readAt)}" else "${r.username} · henüz okumadı"), fontSize = 12.sp,
                                color = if (rb != null) androidx.compose.ui.graphics.Color(0xFF2E9E4A) else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    RowDivider()
                    BBText(m.message, Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp))
                    FlowRow(Modifier.fillMaxWidth().background(board.trow1).padding(horizontal = 4.dp), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { askDelete = true }) { IcText(Ic.Delete, if (m.folder == 4) "Kalıcı sil" else "Sil", color = MaterialTheme.colorScheme.error) }
                        TextButton(onClick = { askMove = true }) { IcText(Ic.Folder, "Taşı") }
                        TextButton(onClick = {
                            val subj = if (m.subject.startsWith("Fw:", true)) m.subject else "Fw: ${m.subject}"
                            vm.go(Screen.PmCompose(subject = subj, body = quoteFor(from?.username ?: "", m.message)))
                        }) { IcText(Ic.Share, "İlet") }
                        if (m.folder != 2 && from != null) {
                            val subj = if (m.subject.startsWith("RE:", true)) m.subject else "RE: ${m.subject}"
                            val others = m.recipients.filter { it.uid != vm.me?.first && it.uid != from.uid }
                            if (others.isNotEmpty()) TextButton(onClick = {
                                vm.go(Screen.PmCompose(to = (listOf(from) + others).joinToString(", ") { it.username }, subject = subj, body = quoteFor(from.username, m.message)))
                            }) { Text("↩ Tümünü yanıtla") }
                            TextButton(onClick = { vm.go(Screen.PmCompose(to = from.username, subject = subj, body = quoteFor(from.username, m.message))) }) { Text("↩ Yanıtla") }
                        }
                    }
                }
                }
                if (askDelete) Confirm("Mesajı sil?", if (m.folder == 4) "Bu özel mesaj kalıcı olarak silinecek." else "Mesaj Çöp Kutusu'na taşınacak.",
                    onYes = { askDelete = false; vm.deletePm(pmid, m.folder) }, onNo = { askDelete = false })
                if (askMove) {
                    val targets = vm.pmList.data?.folders.orEmpty().filter { it.id != m.folder && it.id != 3 }
                        .ifEmpty { listOf(com.yerel.forum.data.PmFolder(1, "Gelen Kutusu", false), com.yerel.forum.data.PmFolder(4, "Çöp Kutusu", false)).filter { it.id != m.folder } }
                    AlertDialog(
                        onDismissRequest = { askMove = false },
                        title = { Text("Hangi klasöre?") },
                        text = {
                            Column {
                                targets.forEach { f ->
                                    IcText(pmFolderIcon(f.id), f.name, fontSize = 15.sp, modifier = Modifier.fillMaxWidth()
                                        .clickable { askMove = false; vm.movePm(pmid, f.id, f.name) }.padding(vertical = 10.dp))
                                }
                            }
                        },
                        confirmButton = { TextButton(onClick = { askMove = false }) { Text("Vazgeç") } },
                    )
                }
            }
        }
    }
}

@Composable
fun PmComposeScreen(vm: ForumViewModel, to0: String, subject0: String, body0: String, draftId0: Int = 0, receipt0: Boolean = false) {
    var to by rememberSaveable { mutableStateOf(to0) }
    var subject by rememberSaveable { mutableStateOf(subject0) }
    var body by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(body0)) }
    var receipt by rememberSaveable { mutableStateOf(receipt0) }
    var draftId by rememberSaveable { mutableStateOf(draftId0) }
    // Taslaktan açıldıysa metni sunucudan çek
    LaunchedEffect(draftId0) {
        vm.clearPmError()
        if (draftId0 > 0 && body0.isEmpty()) vm.loadPm(draftId0)
    }
    val loaded = vm.pmRead.data?.takeIf { it.pmid == draftId0 && draftId0 > 0 }
    LaunchedEffect(loaded) { if (loaded != null && body.text.isEmpty()) body = TextFieldValue(loaded.message) }
    FormPage(vm) {
        TableBox(if (draftId > 0) "Taslak — Özel Mesaj" else "Yeni Özel Mesaj") {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(to, { to = it.take(160) }, label = { Text("Alıcılar (virgülle ayır, en fazla 5)") }, singleLine = true,
                    shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(subject, { subject = it.take(120) }, label = { Text("Konu") }, singleLine = true,
                    shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
                BBEditor(body, { body = it }, "Mesajın…", minLines = 6)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { receipt = !receipt }) {
                    androidx.compose.material3.Checkbox(receipt, { receipt = it })
                    Text("Okundu bilgisi iste", fontSize = 14.sp)
                }
                vm.pmError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
                vm.accError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { vm.savePmDraft(draftId, to, subject, body.text, receipt) { draftId = it } },
                        enabled = !vm.accBusy && (body.text.isNotBlank() || subject.isNotBlank())) { IcText(Ic.Save, "Taslak") }
                    Spacer(Modifier.weight(1f))
                    Button(onClick = { vm.sendPm(to, subject, body.text, receipt, draftId) }, enabled = !vm.pmBusy && to.isNotBlank() && body.text.isNotBlank(),
                        shape = MaterialTheme.shapes.small) {
                        if (vm.pmBusy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        else Text("Mesajı Gönder")
                    }
                }
            }
        }
    }
}

// ---------------- Kullanıcı Kontrol Paneli (usercp.php) ----------------
@Composable
fun UserCPScreen(vm: ForumViewModel) {
    val p = vm.myProfile
    var tab by rememberSaveable { mutableStateOf(0) }
    FormPage(vm) {
        if (vm.me == null) {
            InfoBar("Kontrol paneli için giriş yapmalısın.", "Giriş Yap") { vm.go(Screen.Login()) }
        } else if (p == null) {
            LoadingBox()
        } else {
            TableBox("Kullanıcı Kontrol Paneli", subtitle = p.username) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(p.username, p.groupColor, size = 56, url = p.avatar)
                    Column(Modifier.padding(start = 12.dp)) {
                        UserName(p.username, p.groupColor, size = 17)
                        Text("${p.usertitle} · ${p.postnum} mesaj · İtibar ${p.reputation}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Profilimi gör", fontSize = 13.sp, color = board.link, modifier = Modifier.clickable { vm.go(Screen.Profile(p.uid)) })
                    }
                }
                ScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp) {
                    listOf("Profil", "Hesap", "Listeler", "Tercihler", "Abonelikler", "Not Defteri").forEachIndexed { i, t ->
                        Tab(selected = tab == i, onClick = { tab = i; vm.clearAccError() }, text = { Text(t) })
                    }
                }
                when (tab) {
                    0 -> UcpProfile(vm, p)
                    1 -> UcpAccount(vm, p)
                    2 -> UcpLists(vm)
                    3 -> UcpPrefs(vm)
                    4 -> UcpForumSubs(vm)
                    else -> UcpNotepad(vm)
                }
                vm.accError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp, modifier = Modifier.padding(12.dp)) }
            }
            TableBox("Hızlı Bağlantılar") {
                Column(Modifier.padding(4.dp)) {
                    TextButton(onClick = { vm.go(Screen.PmList()) }) { IcText(Ic.Mail, "Özel Mesajlar" + if (vm.unreadPms > 0) " (${vm.unreadPms} yeni)" else "") }
                    TextButton(onClick = { vm.go(Screen.Notices) }) { IcText(Ic.Bell, "Bildirimler") }
                    TextButton(onClick = { vm.go(Screen.Subscriptions) }) { IcText(Ic.Pin, "Takip ettiğim konular") }
                    TextButton(onClick = { vm.go(Screen.Bookmarks) }) { IcText(Ic.Bookmark, "Kaydedilen konular") }
                    TextButton(onClick = { vm.go(Screen.UserContent(p.uid, "posts", p.username)) }) { IcText(Ic.Note, "Mesajlarım") }
                    TextButton(onClick = { vm.go(Screen.Drafts) }) { IcText(Ic.Save, "Taslaklarım") }
                    TextButton(onClick = { vm.go(Screen.Profile(p.uid)) }) { IcText(Ic.Warning, "Uyarı durumum") }
                    if (p.isMod) TextButton(onClick = { vm.go(Screen.ModCP) }) { IcText(Ic.Shield, "Moderatör Paneli") }
                    if (p.isAdmin) TextButton(onClick = { vm.go(Screen.Admin) }) { IcText(Ic.Settings, "Yönetim Paneli") }
                    TextButton(onClick = { vm.go(Screen.Settings) }) { IcText(Ic.Settings, "Uygulama Ayarları") }
                    OutlinedButton(onClick = vm::logout, shape = MaterialTheme.shapes.small, modifier = Modifier.padding(8.dp)) { Text("Çıkış Yap") }
                }
            }
        }
    }
}

@Composable
private fun UcpProfile(vm: ForumViewModel, p: com.yerel.forum.data.User) {
    var sig by rememberSaveable(p.uid, stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(p.signature)) }
    var avatar by rememberSaveable(p.uid, p.avatar) { mutableStateOf(p.avatar) }
    var title by rememberSaveable(p.uid) { mutableStateOf(p.usertitle) }
    var location by rememberSaveable(p.uid) { mutableStateOf(p.profile.location) }
    var birthday by rememberSaveable(p.uid) { mutableStateOf(p.profile.birthday) }
    var website by rememberSaveable(p.uid) { mutableStateOf(p.profile.website) }
    var bio by rememberSaveable(p.uid) { mutableStateOf(p.profile.bio) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) vm.uploadAvatar(uri) }
    Tcat("Avatar")
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Avatar(p.username, p.groupColor, size = 64, url = avatar)
            Button(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, enabled = !vm.accBusy,
                shape = MaterialTheme.shapes.small) { IcText(Ic.Camera, if (vm.accBusy) "Yükleniyor…" else "Galeriden yükle") }
        }
        OutlinedTextField(avatar, { avatar = it.trim() }, label = { Text("veya resim adresi (URL)") }, singleLine = true,
            shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
    }
    Tcat("Profil Bilgileri")
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(title, { title = it.take(40) }, label = { Text("Özel unvan (50+ mesaj)") }, singleLine = true,
            shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(location, { location = it.take(60) }, label = { Text("Konum") }, singleLine = true,
            shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(birthday, { birthday = formatBirthday(it) }, label = { Text("Doğum tarihi (YYYY-AA-GG)") }, singleLine = true,
            placeholder = { Text("2000-05-17") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(website, { website = it.trim().take(200) }, label = { Text("Web sitesi") }, singleLine = true,
            placeholder = { Text("https://…") }, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(bio, { bio = it.take(1000) }, label = { Text("Hakkımda") }, minLines = 3,
            shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
    }
    Tcat("İmza")
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BBEditor(sig, { sig = it }, "Mesajlarının altında görünecek imza…", minLines = 3)
        if (sig.text.isNotBlank()) { Text("Önizleme:", fontSize = 12.sp, fontWeight = FontWeight.Bold); BBText(sig.text) }
        vm.ucpError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
        Button(onClick = {
            // Unvan değişmediyse gönderme (50 mesaj kuralına takılmasın)
            val t = title.trim().takeIf { it != p.usertitle }
            vm.saveProfile(sig.text, avatar, t, com.yerel.forum.data.ProfileFields(location.trim(), birthday.trim(), website.trim(), bio.trim()))
        }, enabled = !vm.ucpBusy, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
            if (vm.ucpBusy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
            else Text("Profili Kaydet")
        }
    }
}

/** Yazarken 20000517 → 2000-05-17 */
private fun formatBirthday(raw: String): String {
    val d = raw.filter(Char::isDigit).take(8)
    return buildString {
        d.forEachIndexed { i, c -> if (i == 4 || i == 6) append('-'); append(c) }
    }
}

@Composable
private fun UcpAccount(vm: ForumViewModel, p: com.yerel.forum.data.User) {
    val acc = vm.account
    // E-posta doğrulama
    if (acc != null && (!acc.emailVerified || vm.info?.email == true)) {
        var email by rememberSaveable { mutableStateOf(acc.email) }
        var code by rememberSaveable { mutableStateOf("") }
        Tcat(if (acc.emailVerified) "E-posta" else "E-posta doğrulaması gerekli", icon = if (acc.emailVerified) Ic.Mail else Ic.Warning)
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!acc.emailVerified) Text("Doğrulayana kadar konu açamaz, yanıt ve özel mesaj yazamazsın.", fontSize = 13.sp)
            OutlinedTextField(email, { email = it.trim() }, label = { Text("E-posta adresi") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
            OutlinedButton(onClick = { vm.sendVerify(email) }, enabled = !vm.accBusy && email.contains('@')) {
                Text(if (acc.emailVerified) "Değiştir ve doğrulama kodu gönder" else "Doğrulama kodu gönder")
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(code, { code = it.filter(Char::isDigit).take(6) }, label = { Text("Kod") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = MaterialTheme.shapes.medium, modifier = Modifier.weight(1f))
                Button(onClick = { vm.verify(code) }, enabled = code.length == 6 && !vm.accBusy) { Text("Doğrula") }
            }
        }
    }
    // Şifre değiştir
    var cur by rememberSaveable { mutableStateOf("") }
    var np by rememberSaveable { mutableStateOf("") }
    var np2 by rememberSaveable { mutableStateOf("") }
    Tcat("Şifre Değiştir")
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Triple("Mevcut şifre", cur) { v: String -> cur = v }, Triple("Yeni şifre (en az 6)", np) { v: String -> np = v },
            Triple("Yeni şifre (tekrar)", np2) { v: String -> np2 = v }).forEach { (label, value, set) ->
            OutlinedTextField(value, set, label = { Text(label) }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
                isError = label.endsWith("(tekrar)") && np2.isNotEmpty() && np2 != np,
                shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
        }
        Text("Şifre değişince diğer cihazlardaki oturumların kapanır.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = { vm.changePassword(cur, np) { cur = ""; np = ""; np2 = "" } },
            enabled = !vm.accBusy && cur.isNotEmpty() && np.length >= 6 && np == np2, shape = MaterialTheme.shapes.small) { Text("Şifreyi Değiştir") }
    }
    // Kullanıcı adı değiştir
    var newName by rememberSaveable { mutableStateOf("") }
    var namePass by rememberSaveable { mutableStateOf("") }
    Tcat("Kullanıcı Adını Değiştir")
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Şu anki: ${p.username}. Eski mesajların yeni adla görünür. 30 günde bir değiştirilebilir.", fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(newName, { newName = it.take(20) }, label = { Text("Yeni kullanıcı adı") }, singleLine = true,
            shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(namePass, { namePass = it }, label = { Text("Şifren (onay için)") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(), shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
        Button(onClick = { vm.changeUsername(newName, namePass); namePass = "" },
            enabled = !vm.accBusy && newName.trim().length >= 3 && namePass.isNotEmpty(), shape = MaterialTheme.shapes.small) { Text("Kullanıcı Adını Değiştir") }
    }
}

@Composable
private fun UcpLists(vm: ForumViewModel) {
    val acc = vm.account
    if (acc == null) { LoadingBox(); return }
    Tcat("Arkadaşlar (${acc.buddies.size})", icon = Ic.Group)
    if (acc.buddies.isEmpty()) Text("Arkadaş eklemek için bir üyenin profilinde \"Arkadaş ekle\"ye dokun.", Modifier.padding(12.dp), fontSize = 13.sp)
    acc.buddies.forEachIndexed { i, u -> ListUserRow(vm, u, i, "Çıkar") { vm.setBuddy(u.uid, false) } }
    Tcat("Engellenenler (${acc.ignored.size})", icon = Ic.Block)
    if (acc.ignored.isEmpty()) Text("Engellediğin üyelerin mesajları gizlenir ve sana özel mesaj gönderemezler.", Modifier.padding(12.dp), fontSize = 13.sp)
    acc.ignored.forEachIndexed { i, u -> ListUserRow(vm, u, i, "Engeli kaldır") { vm.setIgnore(u.uid, false) } }
}

@Composable
private fun ListUserRow(vm: ForumViewModel, u: com.yerel.forum.data.User, i: Int, action: String, onAction: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(rowColor(i)).clickable { vm.go(Screen.Profile(u.uid)) }.padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Avatar(u.username, u.groupColor, size = 32, url = u.avatar)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            UserName(u.username, u.groupColor, size = 14)
            Text(if (u.online) "● Çevrimiçi" else "○ Çevrimdışı", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TextButton(onClick = onAction, enabled = !vm.accBusy) { Text(action) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UcpPrefs(vm: ForumViewModel) {
    val acc = vm.account
    val s = vm.settings.value
    if (acc == null) { LoadingBox(); return }
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                IcText(Ic.Ghost, "Görünmez mod", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text("\"Kimler çevrimiçi\"de görünmezsin, son ziyaret tarihin gizlenir.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = acc.invisible, onCheckedChange = { vm.savePrefs(invisible = it) }, enabled = !vm.accBusy)
        }
        Text("Konu içinde sayfa başına mesaj", fontWeight = FontWeight.Bold, fontSize = 14.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(10, 15, 20, 25, 30, 50).forEach { n -> FilterChip(selected = acc.ppp == n, onClick = { vm.savePrefs(ppp = n) }, label = { Text("$n") }) }
        }
        Text("Forumda sayfa başına konu", fontWeight = FontWeight.Bold, fontSize = 14.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(10, 15, 20, 25, 30, 50).forEach { n -> FilterChip(selected = acc.tpp == n, onClick = { vm.savePrefs(tpp = n) }, label = { Text("$n") }) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                IcText(Ic.Clock, "Göreli tarihler", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text("\"5 dk önce\" (kapalıyken: \"Bugün, 14:05\")", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = s?.relativeDates == true, onCheckedChange = { vm.setRelativeDates(it) })
        }
    }
}

// ---------------- Bildirim Merkezi ----------------
@Composable
fun NoticesScreen(vm: ForumViewModel) {
    val s = vm.notices
    FormPage(vm) {
        if (vm.me == null) {
            InfoBar("Bildirimler için giriş yapmalısın.", "Giriş Yap") { vm.go(Screen.Login()) }
        } else {
            val d = s.data
            TableBox("Bildirimler", subtitle = "Son 7 gün · takip ettiğin konular, alıntılar, özel mesajlar, itibar", icon = Ic.Bell) {
                when {
                    d == null && s.error != null -> ErrorBox(s.error) { vm.loadNotices() }
                    d == null -> LoadingBox()
                    d.items.isEmpty() -> Text("Yeni bildirim yok. Konuları zil simgesiyle takip edersen yanıtlar burada görünür.",
                        Modifier.padding(16.dp), fontSize = 13.sp)
                    else -> d.items.forEachIndexed { i, n ->
                        if (i > 0) RowDivider()
                        val isNew = n.dateline > vm.noticeSeenAt
                        Row(
                            Modifier.fillMaxWidth().background(if (isNew) board.sticky else rowColor(i))
                                .clickable { vm.openNotice(n) }.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(when (n.type) { "pm" -> Ic.Mail; "quote" -> Ic.Quote; "rep" -> Ic.Star; else -> Ic.Chat }, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(n.text, fontSize = 14.sp, fontWeight = if (isNew) FontWeight.Bold else FontWeight.Normal)
                                Text(n.title, fontSize = 13.sp, color = board.link, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(mybbDate(n.dateline), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            OutlinedButton(onClick = { vm.go(Screen.Subscriptions) }) { Text("Takip ettiğim konular") }
        }
    }
}

// ---------------- Takip edilen konular (usercp.php?action=subscriptions) ----------------
@Composable
fun SubscriptionsScreen(vm: ForumViewModel) {
    val s = vm.subscriptions
    FormPage(vm) {
        val d = s.data
        TableBox("Takip Ettiğim Konular") {
            when {
                vm.me == null -> InfoBar("Giriş yapmalısın.", "Giriş Yap") { vm.go(Screen.Login()) }
                d == null && s.error != null -> ErrorBox(s.error) { vm.loadSubscriptions() }
                d == null -> LoadingBox()
                d.isEmpty() -> Text("Takip ettiğin konu yok. Bir konunun başındaki zil simgesiyle takip edebilirsin.", Modifier.padding(16.dp), fontSize = 13.sp)
                else -> d.forEachIndexed { i, lt ->
                    if (i > 0) RowDivider()
                    val t = lt.thread
                    Row(
                        Modifier.fillMaxWidth().background(rowColor(i)).clickable { vm.go(Screen.Thread(t.tid, lastPage = true)) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(t.subject, color = board.link, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("${lt.forumName} · ${t.replies} yanıt · son: ${t.lastpost.username}, ${mybbDate(t.lastpost.dateline)}",
                                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { vm.toggleSubscribe(t.tid, false); vm.loadSubscriptions() }) { IcText(Ic.BellOff, "", fontSize = 16.sp) }
                    }
                }
            }
        }
    }
}

// ---------------- Kaydedilen Konular (ForumFena M3 Zero yer imleri) ----------------
@Composable
fun BookmarksScreen(vm: ForumViewModel) {
    val s = vm.bookmarks
    FormPage(vm) {
        val d = s.data
        TableBox("Kaydedilen Konular", icon = Ic.Bookmark, subtitle = "Sitede ve uygulamada kaydettiğin konular") {
            when {
                vm.me == null -> InfoBar("Giriş yapmalısın.", "Giriş Yap") { vm.go(Screen.Login()) }
                d == null && s.error != null -> ErrorBox(s.error) { vm.loadBookmarks() }
                d == null -> LoadingBox()
                d.isEmpty() -> Text("Henüz kaydedilen konu yok. Bir konunun içindeki Kaydet düğmesiyle ekleyebilirsin.", Modifier.padding(16.dp), fontSize = 13.sp)
                else -> d.forEachIndexed { i, lt ->
                    if (i > 0) RowDivider()
                    val t = lt.thread
                    Row(
                        Modifier.fillMaxWidth().background(rowColor(i)).clickable { vm.go(Screen.Thread(t.tid)) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (t.solved) { SolvedChip(); Spacer(Modifier.width(6.dp)) }
                                Text(t.subject, color = board.link, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            }
                            Text("${lt.forumName} · ${t.replies} yanıt · son: ${t.lastpost.username}, ${mybbDate(t.lastpost.dateline)}",
                                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { vm.toggleBookmark(t.tid, false); vm.loadBookmarks() }) { IcText(Ic.BookmarkRemove, "", fontSize = 16.sp) }
                    }
                }
            }
        }
    }
}

// ---------------- Yeni mesajlar / Bugünkü mesajlar (search.php?action=getnew / getdaily) ----------------
@Composable
fun LatestScreen(vm: ForumViewModel, mode: String) {
    val s = vm.latest
    FormPage(vm) {
        val d = s.data
        TableBox(if (mode == "new") "Yeni Mesajlar" else "Bugünkü Mesajlar", icon = if (mode == "new") Ic.New else Ic.Today,
            subtitle = if (mode == "new") "Okumadığın yanıtları olan konular" else "Son 24 saatte yazılan konular") {
            when {
                d == null && s.error != null -> ErrorBox(s.error) { vm.loadLatest(mode, 1) }
                d == null -> LoadingBox()
                d.threads.isEmpty() -> Text(if (mode == "new") "Okunmamış mesaj yok, hepsini okudun." else "Bugün henüz mesaj yazılmadı.", Modifier.padding(16.dp), fontSize = 13.sp)
                else -> d.threads.forEachIndexed { i, lt ->
                    if (i > 0) RowDivider()
                    val t = lt.thread
                    Column(Modifier.fillMaxWidth().background(rowColor(i)).clickable { vm.go(Screen.Thread(t.tid, unread = t.unread, lastPage = !t.unread)) }
                        .padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            t.prefix?.let { PrefixBadge(it) }
                            Text(t.subject, color = board.link, fontWeight = if (t.unread) FontWeight.Bold else FontWeight.SemiBold, fontSize = 14.sp)
                        }
                        Text("${lt.forumName} · ${t.replies} yanıt · son: ${t.lastpost.username}, ${mybbDate(t.lastpost.dateline)}",
                            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        if (mode == "new" && (d?.threads?.isNotEmpty() == true)) OutlinedButton(onClick = { vm.markRead(0) }) { IcText(Ic.Check, "Tümünü okundu say") }
        d?.let { Pager(it.page, it.pages) { p -> vm.loadLatest(mode, p) } }
    }
}

// ---------------- Taslaklar (usercp.php?action=drafts) ----------------
@Composable
fun DraftsScreen(vm: ForumViewModel) {
    val s = vm.drafts
    FormPage(vm) {
        val d = s.data
        TableBox("Taslaklarım", icon = Ic.Save) {
            when {
                d == null && s.error != null -> ErrorBox(s.error) { vm.loadDrafts() }
                d == null -> LoadingBox()
                d.isEmpty() -> Text("Kayıtlı taslak yok. Konu açarken ya da yanıt yazarken \"Taslak\" ile kaydedebilirsin.", Modifier.padding(16.dp), fontSize = 13.sp)
                else -> d.forEachIndexed { i, dr ->
                    if (i > 0) RowDivider()
                    Row(Modifier.fillMaxWidth().background(rowColor(i)).clickable { vm.resumeDraft(dr) }.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(if (dr.type == "thread") (dr.subject.ifBlank { "(başlıksız konu)" }) else "Yanıt: ${dr.threadSubject}",
                                color = board.link, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(dr.message.take(100), fontSize = 12.sp, maxLines = 2)
                            Text("${if (dr.type == "thread") "Yeni konu · ${dr.forumName}" else "Yanıt"} · ${mybbDate(dr.dateline)}", fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { vm.deleteDraft(dr.did) }) { Text("Sil", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PmChat(vm: ForumViewModel, m: com.yerel.forum.data.PrivateMessage, onDelete: () -> Unit, onMove: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val from = m.from
    val mine = m.folder == 2 || (from != null && from.uid == vm.me?.first)
    var sent by rememberSaveable(m.pmid) { mutableStateOf(listOf<String>()) }
    var text by rememberSaveable(m.pmid) { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // konu baloncuğu
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            IcText(pmFolderIcon(m.folder), m.subject, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                modifier = Modifier.clip(androidx.compose.foundation.shape.CircleShape).background(cs.surfaceContainerHigh.copy(alpha = 0.7f))
                    .padding(horizontal = 14.dp, vertical = 7.dp))
        }
        ChatBubble(vm, from?.username ?: "Bilinmeyen", from?.groupColor, from?.avatar ?: "", from?.uid ?: 0, mine, mybbDate(m.dateline)) {
            BBText(m.message)
        }
        if (m.folder == 2 && m.receipt) m.recipients.forEach { r ->
            val rb = m.readBy.find { it.uid == r.uid }
            IcText(if (rb != null) Ic.MailSeen else Ic.Clock, if (rb != null) "${r.username} okudu · ${mybbDate(rb.readAt)}" else "${r.username} henüz okumadı",
                fontSize = 11.sp, color = cs.onSurfaceVariant, modifier = Modifier.align(Alignment.End))
        }
        sent.forEach { t -> ChatBubble(vm, vm.me?.second ?: "", null, vm.myProfile?.avatar.orEmpty(), vm.me?.first ?: 0, true, "şimdi") { BBText(t) } }
        // eylem çipleri (Android Material çipleri)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            androidx.compose.material3.AssistChip(onClick = onDelete, label = { Text(if (m.folder == 4) "Kalıcı sil" else "Sil") },
                leadingIcon = { Icon(Ic.Delete, null, Modifier.size(18.dp), tint = cs.error) }, shape = androidx.compose.foundation.shape.CircleShape)
            androidx.compose.material3.AssistChip(onClick = onMove, label = { Text("Taşı") },
                leadingIcon = { Icon(Ic.Folder, null, Modifier.size(18.dp)) }, shape = androidx.compose.foundation.shape.CircleShape)
            androidx.compose.material3.AssistChip(onClick = {
                val subj = if (m.subject.startsWith("Fw:", true)) m.subject else "Fw: ${m.subject}"
                vm.go(Screen.PmCompose(subject = subj, body = quoteFor(from?.username ?: "", m.message)))
            }, label = { Text("İlet") }, leadingIcon = { Icon(Ic.Share, null, Modifier.size(18.dp)) }, shape = androidx.compose.foundation.shape.CircleShape)
            if (m.folder != 2 && from != null) androidx.compose.material3.AssistChip(onClick = {
                val subj = if (m.subject.startsWith("RE:", true)) m.subject else "RE: ${m.subject}"
                vm.go(Screen.PmCompose(to = from.username, subject = subj, body = quoteFor(from.username, m.message)))
            }, label = { Text("Alıntıyla yanıtla") }, leadingIcon = { Icon(Ic.Quote, null, Modifier.size(18.dp)) }, shape = androidx.compose.foundation.shape.CircleShape)
        }
        // hızlı yanıt: sohbet giriş kutusu + gönder düğmesi
        if (m.folder != 2 && from != null) {
            vm.pmError?.let { Text(it, color = cs.error, fontSize = 13.sp) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.OutlinedTextField(
                    value = text, onValueChange = { text = it }, placeholder = { Text("${from.username} kişisine yanıt yaz…") },
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp), maxLines = 5,
                    modifier = Modifier.weight(1f),
                )
                androidx.compose.material3.FilledIconButton(
                    enabled = text.isNotBlank() && !vm.pmBusy, modifier = Modifier.size(52.dp),
                    onClick = {
                        val body = text.trim()
                        val subj = if (m.subject.startsWith("RE:", true)) m.subject else "RE: ${m.subject}"
                        vm.sendPm(from.username, subj, body) { sent = sent + body; text = "" }
                    },
                ) { if (vm.pmBusy) androidx.compose.material3.CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Icon(Ic.Send, "Gönder") }
            }
        }
    }
}

/** Sohbet balonu: karşı taraf solda gri cam, sen sağda vurgu renginde */
@Composable
private fun ChatBubble(vm: ForumViewModel, name: String, color: String?, avatar: String, uid: Int, mine: Boolean, time: String, content: @Composable () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = if (mine) androidx.compose.foundation.shape.RoundedCornerShape(26.dp, 6.dp, 26.dp, 26.dp)
    else androidx.compose.foundation.shape.RoundedCornerShape(6.dp, 26.dp, 26.dp, 26.dp)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.Top) {
        if (!mine) { Box(Modifier.clickable(enabled = uid > 0) { vm.go(Screen.Profile(uid)) }) { Avatar(name, color, size = 34, url = avatar) }; Spacer(Modifier.width(8.dp)) }
        Column(Modifier.fillMaxWidth(0.86f), horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
            if (!mine) UserName(name, color, size = 12)
            Column(Modifier.clip(shape)
                .background(if (mine) cs.primary.copy(alpha = 0.34f) else cs.surfaceContainerHigh.copy(alpha = 0.66f))
                .border(1.dp, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.18f), Color.White.copy(alpha = 0.02f))), shape)
                .padding(horizontal = 14.dp, vertical = 11.dp)) { content() }
            Text(time, fontSize = 10.sp, color = cs.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
        }
    }
}

/** MyBB usercp.php?action=forumsubscriptions — abone olunan forumlar */
@Composable
private fun UcpForumSubs(vm: ForumViewModel) {
    LaunchedEffect(Unit) { vm.loadForumSubs() }
    val s = vm.forumSubs
    val d = s.data
    Tcat("Abone olduğun forumlar", icon = Ic.Bell)
    when {
        d == null && s.error != null -> ErrorBox(s.error) { vm.loadForumSubs() }
        d == null -> LoadingBox()
        d.isEmpty() -> Text("Abone olduğun forum yok. Bir forumun üstündeki \"Foruma abone ol\" ile ekleyebilirsin.", Modifier.padding(16.dp), fontSize = 13.sp)
        else -> d.forEach { f ->
            Row(Modifier.fillMaxWidth().clickable { vm.go(Screen.Forum(f.fid)) }.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(f.name, color = board.link, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text("Konular: ${f.threads} · Mesajlar: ${f.posts}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = { vm.toggleForumSubscribe(f.fid, false) }) { IcText(Ic.BellOff, "Bırak", fontSize = 13.sp) }
            }
        }
    }
}

/** MyBB usercp.php?action=notepad — kişisel not defteri (sadece sen görürsün) */
@Composable
private fun UcpNotepad(vm: ForumViewModel) {
    LaunchedEffect(Unit) { vm.loadNotepad() }
    val loaded = vm.notepad.data
    var text by rememberSaveable(loaded != null) { mutableStateOf(loaded.orEmpty()) }
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Buraya yazdıkların sadece sana görünür; sitede de aynı not defterini görürsün.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (loaded == null && vm.notepad.error == null) LoadingBox()
        else OutlinedTextField(text, { text = it }, minLines = 8, maxLines = 20, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Notların…") })
        Button(onClick = { vm.saveNotepad(text) }, enabled = !vm.accBusy && loaded != null) { IcText(Ic.Save, "Kaydet") }
    }
}
