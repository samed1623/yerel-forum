package com.yerel.forum.ui.screens

import com.yerel.forum.ui.Ic
import com.yerel.forum.ui.IcText

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.TextButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yerel.forum.ui.ForumViewModel
import com.yerel.forum.ui.Screen
import com.yerel.forum.ui.newPostHash
import com.yerel.forum.data.PollDraft
import com.yerel.forum.ui.theme.board

@Composable
fun FormPage(vm: ForumViewModel, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        BoardHeader(vm)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding().imePadding().padding(12.dp).padding(top = LocalTopOverlay.current, bottom = LocalNavOverlay.current),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) { content() }
    }
}

// ---------------- Yeni konu (newthread.php) ----------------
@Composable
fun NewThreadScreen(vm: ForumViewModel, fid: Int) {
    val draft = vm.openDraft?.takeIf { it.fid == fid }
    var subject by rememberSaveable { mutableStateOf(draft?.subject ?: "") }
    var message by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(draft?.message ?: "")) }
    var prefix by rememberSaveable { mutableStateOf(draft?.prefix ?: 0) }
    var icon by rememberSaveable { mutableStateOf(draft?.icon ?: 0) }
    var draftId by rememberSaveable { mutableStateOf(draft?.did ?: 0) }
    LaunchedEffect(fid) { vm.consumeDraft(); vm.loadPrefixes(fid) }
    val posthash = rememberSaveable { newPostHash() }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.uploadFile(uri, posthash) { bb -> message = message.insertAtCursor(bb) }
    }
    // Anket (MyBB: "Anket gönder" seçeneği)
    var withPoll by rememberSaveable { mutableStateOf(false) }
    var question by rememberSaveable { mutableStateOf("") }
    var options by rememberSaveable { mutableStateOf(listOf("", "")) }
    var multiple by rememberSaveable { mutableStateOf(false) }
    val forumName = vm.forum.data?.takeIf { it.fid == fid }?.name ?: "Forum"
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.upload(uri, posthash) { bb -> message = message.insertAtCursor(bb) }
    }
    val pollOk = !withPoll || (question.trim().length >= 3 && options.count { it.isNotBlank() } >= 2)
    FormPage(vm) {
        vm.forum.data?.takeIf { it.fid == fid }?.let { Breadcrumb(vm, it.breadcrumb, "Yeni Konu") }
        TableBox("Yeni Konu Aç", subtitle = forumName) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (vm.newThreadPrefixes.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Ön ek:", fontSize = 13.sp)
                    FilterChip(selected = prefix == 0, onClick = { prefix = 0 }, label = { Text("yok") })
                    vm.newThreadPrefixes.forEach { px -> FilterChip(selected = prefix == px.id, onClick = { prefix = px.id }, label = { PrefixBadge(px) }) }
                }
                OutlinedTextField(
                    value = subject, onValueChange = { subject = it.take(120) },
                    label = { Text("Konu başlığı") }, singleLine = true,
                    shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth(),
                )
                if (draftId > 0) IcText(Ic.Save, "Taslaktan devam ediyorsun", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                BBEditor(message, { message = it }, "Mesajın…", minLines = 8,
                    onImage = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    uploading = vm.uploading,
                    onFile = { filePicker.launch(arrayOf("application/pdf", "application/zip", "text/plain", "application/*", "audio/*", "video/*")) },
                    icons = vm.icons, icon = icon, onIcon = { icon = it })
            }
            Tcat("Ek Seçenekler")
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { withPoll = !withPoll }) {
                    Checkbox(checked = withPoll, onCheckedChange = { withPoll = it })
                    IcText(Ic.Poll, "Bu konuya anket ekle", fontSize = 14.sp)
                }
                if (withPoll) {
                    OutlinedTextField(question, { question = it.take(200) }, label = { Text("Anket sorusu") }, singleLine = true,
                        shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
                    options.forEachIndexed { i, o ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(o, { v -> options = options.toMutableList().also { it[i] = v.take(100) } },
                                label = { Text("Seçenek ${i + 1}") }, singleLine = true,
                                shape = MaterialTheme.shapes.medium, modifier = Modifier.weight(1f))
                            if (options.size > 2) TextButton(onClick = { options = options.filterIndexed { j, _ -> j != i } }) { IcText(Ic.Close, "") }
                        }
                    }
                    if (options.size < 10) TextButton(onClick = { options = options + "" }) { Text("+ Seçenek ekle") }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { multiple = !multiple }) {
                        Checkbox(checked = multiple, onCheckedChange = { multiple = it })
                        Text("Birden fazla seçime izin ver", fontSize = 14.sp)
                    }
                }
                vm.createError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
                Button(
                    onClick = {
                        val poll = if (withPoll) PollDraft(question.trim(), options.map { it.trim() }.filter { it.isNotEmpty() }, multiple) else null
                        vm.newThread(fid, subject, message.text, poll, posthash, prefix, icon, draftId)
                    },
                    enabled = !vm.creating && !vm.uploading && subject.trim().length >= 3 && message.text.isNotBlank() && pollOk,
                    shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth(),
                ) {
                    if (vm.creating) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    else Text("Konuyu Gönder")
                }
                OutlinedButton(
                    onClick = { vm.saveThreadDraft(com.yerel.forum.data.Draft(draftId, "thread", fid, 0, subject, message.text, icon, prefix, 0, "", "")) { draftId = it } },
                    enabled = !vm.accBusy && (subject.isNotBlank() || message.text.isNotBlank()),
                    shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth(),
                ) { IcText(Ic.Save, "Taslak olarak kaydet") }
            }
        }
    }
}

// ---------------- Giriş / Kayıt (member.php) ----------------
@Composable
fun LoginScreen(vm: ForumViewModel, registerFirst: Boolean) {
    var tab by rememberSaveable { mutableStateOf(if (registerFirst) 1 else 0) }
    var user by rememberSaveable { mutableStateOf("") }
    var pass by rememberSaveable { mutableStateOf("") }
    var pass2 by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    val uri = LocalUriHandler.current
    val info = vm.info
    var answer by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(tab) { vm.clearAuthError(); if (tab == 1) { answer = ""; vm.loadCaptcha() } }
    // Hatalı denemeden sonra yeni soru al (sorular tek kullanımlık)
    LaunchedEffect(vm.authError) { if (tab == 1 && vm.authError != null) { answer = ""; vm.loadCaptcha() } }
    val needEmail = info?.requireEmail == true

    FormPage(vm) {
        TableBox(null) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Giriş Yap") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Kayıt Ol") })
            }
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (vm.isDemo) Text("Demo modu: istediğin kullanıcı adı ve herhangi bir şifreyle girebilirsin.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

                if (tab == 1 && info != null && !info.canRegister) {
                    Text("Bu forumda üyelik sitenin kendi kayıt sayfasından yapılır (doğrulama ve onay için).", fontSize = 14.sp)
                    info.registerUrl?.let { url ->
                        Button(onClick = { uri.openUri(url) }) { Text("Kayıt sayfasını aç") }
                    }
                    Text("Kaydolduktan sonra buradan giriş yapabilirsin.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {

                OutlinedTextField(user, { user = it.take(30) }, label = { Text("Kullanıcı adı") }, singleLine = true,
                    shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(pass, { pass = it }, label = { Text("Şifre") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
                if (tab == 1) {
                    OutlinedTextField(pass2, { pass2 = it }, label = { Text("Şifre (tekrar)") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        isError = pass2.isNotEmpty() && pass2 != pass,
                        shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(email, { email = it.trim() }, label = { Text(if (needEmail) "E-posta (doğrulama kodu gönderilir)" else "E-posta (şifre sıfırlamak için önerilir)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
                    // Bot koruması
                    val c = vm.captcha
                    if (info?.captcha == true || vm.isDemo) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IcText(Ic.Robot, "Güvenlik sorusu: ${c?.question ?: "yükleniyor…"}", fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            TextButton(onClick = { answer = ""; vm.loadCaptcha() }) { Text("Yenile") }
                        }
                        OutlinedTextField(answer, { answer = it.filter(Char::isDigit).take(3) }, label = { Text("Cevap") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
                    }
                }
                vm.authError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
                val captchaOk = !(info?.captcha == true || vm.isDemo) || (vm.captcha != null && answer.isNotEmpty())
                val ok = user.isNotBlank() && pass.isNotEmpty() &&
                    (tab == 0 || (pass == pass2 && pass.length >= 6 && captchaOk && (!needEmail || email.contains('@'))))
                if (tab == 1 && pass.isNotEmpty() && pass.length < 6) Text("Şifre en az 6 karakter olmalı", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                Button(
                    onClick = { if (tab == 0) vm.login(user, pass) else vm.register(user, pass, email, vm.captcha?.id ?: "", answer) },
                    enabled = ok && !vm.authBusy, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth(),
                ) {
                    if (vm.authBusy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    else Text(if (tab == 0) "Giriş Yap" else "Kayıt Ol")
                }
                if (tab == 0) TextButton(onClick = {
                    val url = info?.lostpwUrl
                    if (url != null) uri.openUri(url) else { vm.resetLost(); vm.go(Screen.LostPassword) }
                }) { Text("Şifremi unuttum") }
                }
            }
        }
    }
}

// ---------------- Profil (member.php?action=profile) ----------------
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(vm: ForumViewModel, uid: Int) {
    val s = vm.profile
    val u = s.data?.takeIf { it.uid == uid }
    val me = vm.me
    var repComment by rememberSaveable { mutableStateOf("") }
    FormPage(vm) {
        when {
            u == null && s.error != null -> ErrorBox(s.error) { vm.loadProfile(uid) }
            u == null -> LoadingBox()
            else -> {
                TableBox("${u.username} adlı üyenin profili") {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(u.username, u.groupColor, size = 80, url = u.avatar)
                        Column(Modifier.padding(start = 14.dp)) {
                            UserName(u.username, u.groupColor, size = 20)
                            Text(u.usertitle, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Stars(u.stars)
                            Text(if (u.online) "● Çevrimiçi" else "○ Çevrimdışı", fontSize = 12.sp,
                                color = if (u.online) Color(0xFF2E9E4A) else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (me != null && me.first != uid) {
                        val acc = vm.account
                        val isBuddy = acc?.buddies?.any { it.uid == uid } == true
                        val isIgnored = acc?.ignored?.any { it.uid == uid } == true
                        FlowRow(Modifier.padding(horizontal = 14.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { vm.go(Screen.PmCompose(to = u.username)) }) { IcText(Ic.Mail, "Özel Mesaj") }
                            OutlinedButton(onClick = { vm.setBuddy(uid, !isBuddy) }, enabled = !vm.accBusy) {
                                IcText(Ic.Group, if (isBuddy) "Arkadaşlıktan çıkar" else "Arkadaş ekle")
                            }
                            OutlinedButton(onClick = { vm.setIgnore(uid, !isIgnored) }, enabled = !vm.accBusy) {
                                IcText(Ic.Block, if (isIgnored) "Engeli kaldır" else "Engelle", color = if (isIgnored) Color.Unspecified else MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                    if (vm.isAdmin && me?.first != uid) {
                        var groupOpen by remember { mutableStateOf(false) }
                        OutlinedButton(onClick = { vm.clearAccError(); groupOpen = true }, shape = MaterialTheme.shapes.small,
                            modifier = Modifier.padding(horizontal = 14.dp)) { IcText(Ic.Crown, "Grubu değiştir (${u.groupName})") }
                        if (groupOpen) UserGroupDialog(vm, uid, u.username, u.gid) { groupOpen = false }
                    }
                    Row(Modifier.padding(horizontal = 6.dp)) {
                        TextButton(onClick = { vm.go(Screen.UserContent(uid, "posts", u.username)) }) { Text("Tüm mesajları") }
                        TextButton(onClick = { vm.go(Screen.UserContent(uid, "threads", u.username)) }) { Text("Tüm konuları") }
                    }
                    Tcat("Forum Bilgileri")
                    InfoRow("Grup", u.groupName, 0)
                    InfoRow("Katılım tarihi", mybbDate(u.regdate), 1)
                    InfoRow("Son ziyaret", if (u.lastactive > 0) mybbDate(u.lastactive) else "-", 2)
                    InfoRow("Toplam mesaj", "${u.postnum}", 3)
                    InfoRow("Toplam konu", "${u.threadnum}", 4)
                    InfoRow("İtibar", "${vm.rep.data?.reputation ?: u.reputation}", 5)
                    val pf = u.profile
                    if (pf.location.isNotBlank() || pf.birthday.isNotBlank() || pf.website.isNotBlank() || pf.bio.isNotBlank()) {
                        Tcat("Hakkında")
                        var row = 0
                        if (pf.location.isNotBlank()) InfoRow("Konum", pf.location, row++)
                        if (pf.birthday.isNotBlank()) InfoRow("Doğum günü", birthdayText(pf.birthday), row++)
                        if (pf.website.isNotBlank()) {
                            val uri = LocalUriHandler.current
                            Row(Modifier.fillMaxWidth().background(rowColor(row++)).clickable { runCatching { uri.openUri(pf.website) } }
                                .padding(horizontal = 14.dp, vertical = 9.dp)) {
                                Text("Web sitesi", fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                Text(pf.website, fontSize = 13.sp, color = board.link, maxLines = 1)
                            }
                        }
                        if (pf.bio.isNotBlank()) Text(pf.bio, Modifier.fillMaxWidth().background(rowColor(row)).padding(14.dp), fontSize = 13.sp)
                    }
                    if (u.signature.isNotBlank()) {
                        Tcat("İmza")
                        BBText(u.signature, Modifier.padding(14.dp))
                    }
                }
                if (u.banned) InfoBar("Bu üye yasaklı" + if (u.bannedUntil > 0) " (bitiş: ${mybbDate(u.bannedUntil)})" else " (süresiz)", icon = Ic.Ban)
                WarningsBox(vm, uid, u.username)
                // İtibar (reputation.php)
                TableBox("İtibar", subtitle = "Toplam: ${vm.rep.data?.reputation ?: u.reputation}") {
                    if (me != null && me.first != uid) Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val mine = vm.rep.data?.mine ?: 0
                        OutlinedTextField(repComment, { repComment = it.take(200) }, label = { Text("Yorum (isteğe bağlı)") }, singleLine = true,
                            shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { vm.giveRep(uid, 1, repComment); repComment = "" }, enabled = !vm.repBusy,
                                shape = MaterialTheme.shapes.small) { IcText(Ic.ThumbUp, if (mine > 0) "Olumlu (verildi)" else "Olumlu") }
                            OutlinedButton(onClick = { vm.giveRep(uid, -1, repComment); repComment = "" }, enabled = !vm.repBusy,
                                shape = MaterialTheme.shapes.small) { IcText(Ic.ThumbDown, if (mine < 0) "Olumsuz (verildi)" else "Olumsuz") }
                        }
                        if (mine != 0) Text("Geri al", fontSize = 13.sp, color = board.link,
                            modifier = Modifier.clickable { vm.giveRep(uid, 0, "") })
                    }
                    val list = vm.rep.data?.list.orEmpty()
                    if (list.isEmpty()) Text("Henüz itibar yorumu yok.", Modifier.padding(12.dp), fontSize = 13.sp)
                    list.forEachIndexed { i, r ->
                        Column(Modifier.fillMaxWidth().background(rowColor(i)).padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(if (r.value > 0) "＋${r.value} " else "${r.value} ", fontWeight = FontWeight.Bold,
                                    color = if (r.value > 0) Color(0xFF2E9E4A) else MaterialTheme.colorScheme.error, fontSize = 13.sp)
                                r.from?.let { f -> UserName(f.username, f.groupColor, size = 13) { vm.go(Screen.Profile(f.uid)) } }
                                Text("  ·  ${mybbDate(r.dateline)}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (r.comment.isNotBlank()) Text(r.comment, fontSize = 13.sp)
                        }
                    }
                }
                if (me?.first == uid) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.go(Screen.UserCP) }) { Text("Kontrol Paneli") }
                    OutlinedButton(onClick = vm::logout) { Text("Çıkış Yap") }
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String, i: Int) {
    Row(Modifier.fillMaxWidth().background(rowColor(i)).padding(horizontal = 14.dp, vertical = 9.dp)) {
        Text(label, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text(value, fontSize = 13.sp)
    }
}

// ---------------- Arama (search.php) — gelişmiş ----------------
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(vm: ForumViewModel) {
    val f0 = vm.searchFilter
    var q by rememberSaveable { mutableStateOf(f0.q) }
    var author by rememberSaveable { mutableStateOf(f0.author) }
    var fid by rememberSaveable { mutableStateOf(f0.fid) }
    var days by rememberSaveable { mutableStateOf(f0.days) }
    var titles by rememberSaveable { mutableStateOf(f0.titlesOnly) }
    var sort by rememberSaveable { mutableStateOf(f0.sort) }
    var advanced by rememberSaveable { mutableStateOf(f0.author.isNotBlank() || f0.fid > 0 || f0.days > 0 || f0.titlesOnly) }
    val s = vm.search
    fun run(page: Int = 1) = vm.doSearch(com.yerel.forum.data.SearchFilter(q, author, fid, days, titles, sort, page))
    val forums = vm.index.data?.categories?.flatMap { c -> c.forums.map { it.fid to "${c.name} › ${it.name}" } }.orEmpty()
    FormPage(vm) {
        TableBox("Forumda Ara") {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    q, { q = it.take(100) }, label = { Text("Aranacak kelime") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { run() }),
                    shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth(),
                )
                Text(if (advanced) "▲ Gelişmiş aramayı gizle" else "▼ Gelişmiş arama", fontSize = 13.sp, color = board.link,
                    modifier = Modifier.clickable { advanced = !advanced })
                if (advanced) {
                    OutlinedTextField(author, { author = it.take(30) }, label = { Text("Yazar (kullanıcı adı)") }, singleLine = true,
                        shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
                    Text("Forum", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = fid == 0, onClick = { fid = 0 }, label = { Text("Tüm forumlar") })
                        forums.forEach { (id, name) -> FilterChip(selected = fid == id, onClick = { fid = id }, label = { Text(name, fontSize = 12.sp) }) }
                    }
                    Text("Tarih", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0 to "Her zaman", 1 to "Son 24 saat", 7 to "Son 1 hafta", 30 to "Son 1 ay", 365 to "Son 1 yıl").forEach { (d, label) ->
                            FilterChip(selected = days == d, onClick = { days = d }, label = { Text(label) })
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { titles = !titles }) {
                        Checkbox(checked = titles, onCheckedChange = { titles = it }); Text("Sadece konu başlıklarında ara", fontSize = 14.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Sırala:", fontSize = 13.sp)
                        FilterChip(selected = sort == "date", onClick = { sort = "date" }, label = { Text("En yeni") })
                        FilterChip(selected = sort == "replies", onClick = { sort = "replies" }, label = { Text("En çok yanıt") })
                    }
                }
                Button(onClick = { run() }, enabled = (q.trim().length >= 3 || author.isNotBlank()) && !s.loading,
                    shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) { Text("Ara") }
            }
        }
        val d = s.data
        when {
            s.loading -> LoadingBox()
            s.error != null -> Text(s.error, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
            d == null -> Unit
            d.results.isEmpty() -> Text("Sonuç bulunamadı.", fontSize = 14.sp)
            else -> {
                TableBox("Sonuçlar", subtitle = "${d.total} konu") {
                    d.results.forEachIndexed { i, r ->
                        if (i > 0) RowDivider()
                        Column(
                            Modifier.fillMaxWidth().background(rowColor(i))
                                .clickable { vm.go(Screen.Thread(r.tid)) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                r.prefix?.let { PrefixBadge(it) }
                                Text(r.subject, color = board.link, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            }
                            Text(r.snippet, fontSize = 13.sp, maxLines = 3)
                            Text("${r.forumName} · ${r.username} · ${mybbDate(r.dateline)} · ${r.replies} yanıt", fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 3.dp))
                        }
                    }
                }
                Pager(d.page, d.pages) { run(it) }
            }
        }
    }
}

// ---------------- Mesaj düzenle (editpost.php) ----------------
@Composable
fun EditPostScreen(vm: ForumViewModel) {
    val p = vm.editing
    var message by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(p?.message ?: "")) }
    var reason by rememberSaveable { mutableStateOf("") }
    FormPage(vm) {
        if (p == null) ErrorBox("Düzenlenecek mesaj bulunamadı.") { vm.back() }
        else TableBox("Mesajı Düzenle", subtitle = "${p.username} · ${mybbDate(p.dateline)}") {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                BBEditor(message, { message = it }, "Mesaj…", minLines = 8)
                OutlinedTextField(reason, { reason = it.take(150) }, label = { Text("Düzenleme nedeni (isteğe bağlı)") }, singleLine = true,
                    shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
                vm.editError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = vm::back) { Text("Vazgeç") }
                    Button(onClick = { vm.saveEdit(message.text, reason) }, enabled = !vm.editBusy && message.text.isNotBlank(),
                        shape = MaterialTheme.shapes.small, modifier = Modifier.weight(1f)) {
                        if (vm.editBusy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        else Text("Kaydet")
                    }
                }
            }
        }
    }
}


// ---------------- Şifremi unuttum (member.php?action=lostpw) ----------------
@Composable
fun LostPasswordScreen(vm: ForumViewModel) {
    var user by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    var pass by rememberSaveable { mutableStateOf("") }
    var pass2 by rememberSaveable { mutableStateOf("") }
    FormPage(vm) {
        TableBox("Şifremi Unuttum", subtitle = if (vm.lostStep == 0) "1/2 · Kullanıcı adını gir" else "2/2 · E-postana gelen kod") {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (vm.info?.email == false && !vm.isDemo) InfoBar("Bu sunucuda e-posta ayarlı değil. Şifreni sıfırlamak için forum yöneticisine başvur.")
                OutlinedTextField(user, { user = it.take(60) }, label = { Text("Kullanıcı adı veya e-posta") }, singleLine = true,
                    enabled = vm.lostStep == 0, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
                if (vm.lostStep == 0) {
                    Button(onClick = { vm.lostPassword(user) }, enabled = user.isNotBlank() && !vm.accBusy,
                        shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) { Text("Sıfırlama kodu gönder") }
                } else {
                    vm.lostMessage?.let { Text(it, fontSize = 13.sp) }
                    OutlinedTextField(code, { code = it.filter(Char::isDigit).take(6) }, label = { Text("6 haneli kod") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(pass, { pass = it }, label = { Text("Yeni şifre (en az 6)") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(), shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(pass2, { pass2 = it }, label = { Text("Yeni şifre (tekrar)") }, singleLine = true, isError = pass2.isNotEmpty() && pass2 != pass,
                        visualTransformation = PasswordVisualTransformation(), shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
                    Button(onClick = { vm.resetPassword(user, code, pass) }, enabled = code.length == 6 && pass.length >= 6 && pass == pass2 && !vm.accBusy,
                        shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) { Text("Şifreyi değiştir ve giriş yap") }
                    TextButton(onClick = { vm.resetLost() }) { Text("Baştan başla") }
                }
                vm.accError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
            }
        }
    }
}

// ---------------- Üyenin mesajları / konuları ----------------
@Composable
fun UserContentScreen(vm: ForumViewModel, uid: Int, kind: String, name: String) {
    val s = vm.userContent
    FormPage(vm) {
        val d = s.data
        TableBox(if (kind == "threads") "$name adlı üyenin konuları" else "$name adlı üyenin mesajları", subtitle = d?.let { "${it.total} sonuç" }) {
            when {
                d == null && s.error != null -> ErrorBox(s.error) { vm.loadUserContent(uid, kind, 1) }
                d == null -> LoadingBox()
                d.results.isEmpty() -> Text("Hiç yok.", Modifier.padding(16.dp), fontSize = 13.sp)
                else -> d.results.forEachIndexed { i, r ->
                    if (i > 0) RowDivider()
                    Column(Modifier.fillMaxWidth().background(rowColor(i)).clickable { vm.go(Screen.Thread(r.tid)) }.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text(r.subject, color = board.link, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        if (r.snippet.isNotBlank()) Text(r.snippet, fontSize = 13.sp, maxLines = 2)
                        Text("${r.forumName} · ${mybbDate(r.dateline)}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        s.data?.let { d -> Pager(d.page, d.pages) { vm.loadUserContent(uid, kind, it) } }
    }
}

/** "2000-05-17" → "17 Mayıs 2000 (26 yaşında)" */
fun birthdayText(iso: String): String = runCatching {
    val (y, m, d) = iso.split("-").map { it.toInt() }
    val months = listOf("Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran", "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık")
    val now = java.util.Calendar.getInstance()
    var age = now.get(java.util.Calendar.YEAR) - y
    val nm = now.get(java.util.Calendar.MONTH) + 1; val nd = now.get(java.util.Calendar.DAY_OF_MONTH)
    if (nm < m || (nm == m && nd < d)) age--
    "$d ${months[m - 1]} $y ($age yaşında)"
}.getOrDefault(iso)
