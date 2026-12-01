package com.yerel.forum.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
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
                    Tcat("Üye", "Mesaj · İtibar")
                    if (d.members.isEmpty()) Text("Üye bulunamadı.", Modifier.padding(12.dp), fontSize = 13.sp)
                    d.members.forEachIndexed { i, u ->
                        if (i > 0) RowDivider()
                        Row(
                            Modifier.fillMaxWidth().background(rowColor(i)).clickable { vm.go(Screen.Profile(u.uid)) }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Avatar(u.username, u.groupColor, size = 38, url = u.avatar)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                UserName(u.username, u.groupColor, size = 14)
                                Text("${u.usertitle} · Katılım: ${monthYear(u.regdate)}", fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("${u.postnum}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text("İtibar ${u.reputation}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
        s.data?.let { d -> Pager(d.page, d.pages) { vm.loadMembers(it) } }
    }
}

// ---------------- Özel Mesajlar (private.php) ----------------
@Composable
fun PmListScreen(vm: ForumViewModel, folder: String) {
    val s = vm.pmList
    FormPage(vm) {
        if (vm.me == null) {
            InfoBar("Özel mesajlar için giriş yapmalısın.", "Giriş Yap") { vm.go(Screen.Login()) }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TabRow(selectedTabIndex = if (folder == "sent") 1 else 0, modifier = Modifier.weight(1f)) {
                    Tab(selected = folder != "sent", onClick = { vm.replace(Screen.PmList("inbox")) },
                        text = { Text(if (vm.unreadPms > 0) "Gelen (${vm.unreadPms})" else "Gelen Kutusu") })
                    Tab(selected = folder == "sent", onClick = { vm.replace(Screen.PmList("sent")) }, text = { Text("Gönderilenler") })
                }
            }
            Button(onClick = { vm.go(Screen.PmCompose()) }, shape = MaterialTheme.shapes.small) { Text("✉ Yeni Mesaj Yaz") }
            val d = s.data
            TableBox(if (folder == "sent") "Gönderilenler" else "Gelen Kutusu") {
                Tcat(if (folder == "sent") "Konu / Alıcı" else "Konu / Gönderen", "Tarih")
                when {
                    d == null && s.error != null -> ErrorBox(s.error) { vm.loadPms(folder) }
                    d == null -> LoadingBox()
                    d.messages.isEmpty() -> Text("Bu klasörde mesaj yok.", Modifier.padding(16.dp), fontSize = 13.sp)
                    else -> d.messages.forEachIndexed { i, m ->
                        if (i > 0) RowDivider()
                        val other = if (folder == "sent") m.to else m.from
                        Row(
                            Modifier.fillMaxWidth().background(rowColor(i)).clickable { vm.go(Screen.PmRead(m.pmid)) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(if (m.read) "✉" else "📩", fontSize = 18.sp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(m.subject, color = board.link, fontWeight = if (m.read) FontWeight.Normal else FontWeight.Bold,
                                    fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                other?.let { UserName(it.username, it.groupColor, size = 12) }
                            }
                            Text(mybbDate(m.dateline), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PmReadScreen(vm: ForumViewModel, pmid: Int) {
    val s = vm.pmRead
    val m = s.data?.takeIf { it.pmid == pmid }
    var askDelete by rememberSaveable { mutableStateOf(false) }
    FormPage(vm) {
        when {
            m == null && s.error != null -> ErrorBox(s.error) { vm.loadPm(pmid) }
            m == null -> LoadingBox()
            else -> {
                val from = m.from
                TableBox(m.subject) {
                    Row(Modifier.fillMaxWidth().background(board.tcat).padding(horizontal = 12.dp, vertical = 5.dp)) {
                        Text(mybbDate(m.dateline), fontSize = 12.sp, color = board.onTcat, modifier = Modifier.weight(1f))
                        Text(if (m.folder == 2) "Gönderildi → ${m.to?.username ?: ""}" else "Özel Mesaj", fontSize = 12.sp, color = board.onTcat)
                    }
                    Row(Modifier.fillMaxWidth().background(board.trow2).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(from?.username ?: "?", from?.groupColor, size = 44, url = from?.avatar ?: "")
                        Spacer(Modifier.width(12.dp))
                        Column {
                            UserName(from?.username ?: "Bilinmeyen", from?.groupColor, size = 15) { from?.let { vm.go(Screen.Profile(it.uid)) } }
                            from?.let { Text(it.usertitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                    RowDivider()
                    BBText(m.message, Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(14.dp))
                    Row(Modifier.fillMaxWidth().background(board.trow1).padding(horizontal = 4.dp), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { askDelete = true }) { Text("Sil", color = MaterialTheme.colorScheme.error) }
                        if (m.folder == 1 && from != null) TextButton(onClick = {
                            val subj = if (m.subject.startsWith("RE:", true)) m.subject else "RE: ${m.subject}"
                            vm.go(Screen.PmCompose(to = from.username, subject = subj, body = quoteFor(from.username, m.message)))
                        }) { Text("↩ Yanıtla") }
                    }
                }
                if (askDelete) Confirm("Mesajı sil?", "Bu özel mesaj kalıcı olarak silinecek.",
                    onYes = { askDelete = false; vm.deletePm(pmid, if (m.folder == 2) "sent" else "inbox") }, onNo = { askDelete = false })
            }
        }
    }
}

@Composable
fun PmComposeScreen(vm: ForumViewModel, to0: String, subject0: String, body0: String) {
    var to by rememberSaveable { mutableStateOf(to0) }
    var subject by rememberSaveable { mutableStateOf(subject0) }
    var body by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(body0)) }
    LaunchedEffect(Unit) { vm.clearPmError() }
    FormPage(vm) {
        TableBox("Yeni Özel Mesaj") {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(to, { to = it.take(30) }, label = { Text("Alıcı (kullanıcı adı)") }, singleLine = true,
                    shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(subject, { subject = it.take(120) }, label = { Text("Konu") }, singleLine = true,
                    shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
                BBEditor(body, { body = it }, "Mesajın…", minLines = 6)
                vm.pmError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
                Button(onClick = { vm.sendPm(to, subject, body.text) }, enabled = !vm.pmBusy && to.isNotBlank() && body.text.isNotBlank(),
                    shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
                    if (vm.pmBusy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    else Text("Mesajı Gönder")
                }
            }
        }
    }
}

// ---------------- Kullanıcı Kontrol Paneli (usercp.php) ----------------
@Composable
fun UserCPScreen(vm: ForumViewModel) {
    val p = vm.myProfile
    var sig by rememberSaveable(p?.uid, stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(p?.signature ?: "")) }
    var avatar by rememberSaveable(p?.uid) { mutableStateOf(p?.avatar ?: "") }
    FormPage(vm) {
        if (vm.me == null) {
            InfoBar("Kontrol paneli için giriş yapmalısın.", "Giriş Yap") { vm.go(Screen.Login()) }
        } else if (p == null) {
            LoadingBox()
        } else {
            TableBox("Kullanıcı Kontrol Paneli", subtitle = p.username) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(p.username, p.groupColor, size = 64, url = avatar)
                    Column(Modifier.padding(start = 12.dp)) {
                        UserName(p.username, p.groupColor, size = 17)
                        Text("${p.usertitle} · ${p.postnum} mesaj · İtibar ${p.reputation}", fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Profilimi gör", fontSize = 13.sp, color = board.link, modifier = Modifier.clickable { vm.go(Screen.Profile(p.uid)) })
                    }
                }
                Tcat("Avatar")
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(avatar, { avatar = it.trim() }, label = { Text("Avatar resim adresi (URL)") },
                        placeholder = { Text("https://…/resim.png") }, singleLine = true,
                        shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
                    Text("Boş bırakırsan baş harfin gösterilir.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Tcat("İmza")
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    BBEditor(sig, { sig = it }, "Mesajlarının altında görünecek imza…", minLines = 3)
                    if (sig.text.isNotBlank()) {
                        Text("Önizleme:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        BBText(sig.text)
                    }
                }
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    vm.ucpError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
                    Button(onClick = { vm.saveProfile(sig.text, avatar) }, enabled = !vm.ucpBusy,
                        shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
                        if (vm.ucpBusy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        else Text("Değişiklikleri Kaydet")
                    }
                }
            }
            TableBox("Hızlı Bağlantılar") {
                Column(Modifier.padding(4.dp)) {
                    TextButton(onClick = { vm.go(Screen.PmList()) }) { Text("✉ Özel Mesajlar" + if (vm.unreadPms > 0) " (${vm.unreadPms} yeni)" else "") }
                    TextButton(onClick = { vm.go(Screen.Notices) }) { Text("🔔 Bildirimler") }
                    TextButton(onClick = { vm.go(Screen.Subscriptions) }) { Text("📌 Takip ettiğim konular") }
                    TextButton(onClick = { vm.go(Screen.Settings) }) { Text("⚙ Uygulama Ayarları") }
                    OutlinedButton(onClick = vm::logout, shape = MaterialTheme.shapes.small, modifier = Modifier.padding(8.dp)) { Text("Çıkış Yap") }
                }
            }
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
            TableBox("🔔 Bildirimler", subtitle = "Son 7 gün · takip ettiğin konular, alıntılar, özel mesajlar, itibar") {
                when {
                    d == null && s.error != null -> ErrorBox(s.error) { vm.loadNotices() }
                    d == null -> LoadingBox()
                    d.items.isEmpty() -> Text("Yeni bildirim yok. Konuları 🔔 ile takip edersen yanıtlar burada görünür.",
                        Modifier.padding(16.dp), fontSize = 13.sp)
                    else -> d.items.forEachIndexed { i, n ->
                        if (i > 0) RowDivider()
                        val isNew = n.dateline > vm.noticeSeenAt
                        Row(
                            Modifier.fillMaxWidth().background(if (isNew) board.sticky else rowColor(i))
                                .clickable { vm.openNotice(n) }.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(when (n.type) { "pm" -> "✉"; "quote" -> "❝"; "rep" -> "⭐"; else -> "💬" }, fontSize = 20.sp)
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
            OutlinedButton(onClick = { vm.go(Screen.Subscriptions) }, shape = MaterialTheme.shapes.small) { Text("Takip ettiğim konular") }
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
                d.isEmpty() -> Text("Takip ettiğin konu yok. Bir konunun başındaki 🔔 ile takip edebilirsin.", Modifier.padding(16.dp), fontSize = 13.sp)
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
                        TextButton(onClick = { vm.toggleSubscribe(t.tid, false); vm.loadSubscriptions() }) { Text("🔕", fontSize = 16.sp) }
                    }
                }
            }
        }
    }
}
