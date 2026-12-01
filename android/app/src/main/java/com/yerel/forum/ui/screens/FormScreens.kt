package com.yerel.forum.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
            Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding().imePadding().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) { content() }
    }
}

// ---------------- Yeni konu (newthread.php) ----------------
@Composable
fun NewThreadScreen(vm: ForumViewModel, fid: Int) {
    var subject by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue("")) }
    val posthash = rememberSaveable { newPostHash() }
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
                OutlinedTextField(
                    value = subject, onValueChange = { subject = it.take(120) },
                    label = { Text("Konu başlığı") }, singleLine = true,
                    shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth(),
                )
                BBEditor(message, { message = it }, "Mesajın…", minLines = 8,
                    onImage = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    uploading = vm.uploading)
            }
            Tcat("Ek Seçenekler")
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { withPoll = !withPoll }) {
                    Checkbox(checked = withPoll, onCheckedChange = { withPoll = it })
                    Text("📊 Bu konuya anket ekle", fontSize = 14.sp)
                }
                if (withPoll) {
                    OutlinedTextField(question, { question = it.take(200) }, label = { Text("Anket sorusu") }, singleLine = true,
                        shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
                    options.forEachIndexed { i, o ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(o, { v -> options = options.toMutableList().also { it[i] = v.take(100) } },
                                label = { Text("Seçenek ${i + 1}") }, singleLine = true,
                                shape = MaterialTheme.shapes.medium, modifier = Modifier.weight(1f))
                            if (options.size > 2) TextButton(onClick = { options = options.filterIndexed { j, _ -> j != i } }) { Text("✕") }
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
                        vm.newThread(fid, subject, message.text, poll, posthash)
                    },
                    enabled = !vm.creating && !vm.uploading && subject.trim().length >= 3 && message.text.isNotBlank() && pollOk,
                    shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth(),
                ) {
                    if (vm.creating) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    else Text("Konuyu Gönder")
                }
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
    LaunchedEffect(tab) { vm.clearAuthError() }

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
                        Button(onClick = { uri.openUri(url) }, shape = MaterialTheme.shapes.small) { Text("Kayıt sayfasını aç") }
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
                    OutlinedTextField(email, { email = it.trim() }, label = { Text("E-posta (isteğe bağlı)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
                }
                vm.authError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
                val ok = user.isNotBlank() && pass.isNotEmpty() && (tab == 0 || pass == pass2)
                Button(
                    onClick = { if (tab == 0) vm.login(user, pass) else vm.register(user, pass, email) },
                    enabled = ok && !vm.authBusy, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth(),
                ) {
                    if (vm.authBusy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    else Text(if (tab == 0) "Giriş Yap" else "Kayıt Ol")
                }
                }
            }
        }
    }
}

// ---------------- Profil (member.php?action=profile) ----------------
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
                    if (me != null && me.first != uid) Row(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                        Button(onClick = { vm.go(Screen.PmCompose(to = u.username)) }, shape = MaterialTheme.shapes.small) { Text("✉ Özel Mesaj Gönder") }
                    }
                    Tcat("Forum Bilgileri")
                    InfoRow("Grup", u.groupName, 0)
                    InfoRow("Katılım tarihi", mybbDate(u.regdate), 1)
                    InfoRow("Son ziyaret", if (u.lastactive > 0) mybbDate(u.lastactive) else "-", 2)
                    InfoRow("Toplam mesaj", "${u.postnum}", 3)
                    InfoRow("Toplam konu", "${u.threadnum}", 4)
                    InfoRow("İtibar", "${vm.rep.data?.reputation ?: u.reputation}", 5)
                    if (u.signature.isNotBlank()) {
                        Tcat("İmza")
                        BBText(u.signature, Modifier.padding(14.dp))
                    }
                }
                // İtibar (reputation.php)
                TableBox("İtibar", subtitle = "Toplam: ${vm.rep.data?.reputation ?: u.reputation}") {
                    if (me != null && me.first != uid) Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val mine = vm.rep.data?.mine ?: 0
                        OutlinedTextField(repComment, { repComment = it.take(200) }, label = { Text("Yorum (isteğe bağlı)") }, singleLine = true,
                            shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { vm.giveRep(uid, 1, repComment); repComment = "" }, enabled = !vm.repBusy,
                                shape = MaterialTheme.shapes.small) { Text(if (mine > 0) "👍 Olumlu (verildi)" else "👍 Olumlu") }
                            OutlinedButton(onClick = { vm.giveRep(uid, -1, repComment); repComment = "" }, enabled = !vm.repBusy,
                                shape = MaterialTheme.shapes.small) { Text(if (mine < 0) "👎 Olumsuz (verildi)" else "👎 Olumsuz") }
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
                    Button(onClick = { vm.go(Screen.UserCP) }, shape = MaterialTheme.shapes.small) { Text("Kontrol Paneli") }
                    OutlinedButton(onClick = vm::logout, shape = MaterialTheme.shapes.small) { Text("Çıkış Yap") }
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

// ---------------- Arama (search.php) ----------------
@Composable
fun SearchScreen(vm: ForumViewModel) {
    var q by rememberSaveable { mutableStateOf(vm.searchQuery) }
    val s = vm.search
    FormPage(vm) {
        TableBox("Forumda Ara") {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    q, { q = it.take(100) }, label = { Text("Aranacak kelime") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { vm.doSearch(q) }),
                    shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth(),
                )
                Button(onClick = { vm.doSearch(q) }, enabled = q.trim().length >= 3 && !s.loading,
                    shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) { Text("Ara") }
                Text("Konu başlıklarında ve mesajlarda arar.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        val list = s.data
        when {
            s.loading -> LoadingBox()
            s.error != null -> Text(s.error, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
            list == null -> Unit
            list.isEmpty() -> Text("\"${vm.searchQuery}\" için sonuç bulunamadı.", fontSize = 14.sp)
            else -> TableBox("Sonuçlar", subtitle = "${list.size} konu") {
                list.forEachIndexed { i, r ->
                    if (i > 0) RowDivider()
                    Column(
                        Modifier.fillMaxWidth().background(rowColor(i))
                            .clickable { vm.go(Screen.Thread(r.tid)) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Text(r.subject, color = board.link, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(r.snippet, fontSize = 13.sp, maxLines = 3)
                        Text("${r.forumName} · ${r.username} · ${mybbDate(r.dateline)}", fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 3.dp))
                    }
                }
            }
        }
    }
}

// ---------------- Mesaj düzenle (editpost.php) ----------------
@Composable
fun EditPostScreen(vm: ForumViewModel) {
    val p = vm.editing
    var message by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(p?.message ?: "")) }
    FormPage(vm) {
        if (p == null) ErrorBox("Düzenlenecek mesaj bulunamadı.") { vm.back() }
        else TableBox("Mesajı Düzenle", subtitle = "${p.username} · ${mybbDate(p.dateline)}") {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                BBEditor(message, { message = it }, "Mesaj…", minLines = 8)
                vm.editError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = vm::back, shape = MaterialTheme.shapes.small) { Text("Vazgeç") }
                    Button(onClick = { vm.saveEdit(message.text) }, enabled = !vm.editBusy && message.text.isNotBlank(),
                        shape = MaterialTheme.shapes.small, modifier = Modifier.weight(1f)) {
                        if (vm.editBusy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        else Text("Kaydet")
                    }
                }
            }
        }
    }
}
