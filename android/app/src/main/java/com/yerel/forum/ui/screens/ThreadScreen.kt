package com.yerel.forum.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.RadioButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yerel.forum.data.Post
import com.yerel.forum.ui.ForumViewModel
import com.yerel.forum.ui.Screen
import com.yerel.forum.ui.theme.board

/** Konu görünümü (MyBB showthread.php) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThreadScreen(vm: ForumViewModel, tid: Int) {
    val s = vm.thread
    val d = s.data?.takeIf { it.thread.tid == tid }
    val listState = rememberLazyListState()

    // Son sayfaya / yeni mesaja gidildiğinde aşağı kaydır
    LaunchedEffect(d, vm.jumpToEnd) {
        if (d != null && vm.jumpToEnd && !s.loading) {
            listState.animateScrollToItem((listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0))
            vm.consumeJump()
        }
    }

    Column(Modifier.fillMaxSize()) {
        BoardHeader(vm)
        PullToRefreshBox(
            isRefreshing = s.loading && d != null,
            onRefresh = { vm.loadThread(tid, d?.page ?: 1) },
            modifier = Modifier.weight(1f),
        ) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize().navigationBarsPadding().imePadding(),
            ) {
                when {
                    d == null && s.error != null -> item { ErrorBox(s.error) { vm.loadThread(tid) } }
                    d == null -> item { LoadingBox() }
                    else -> {
                        item { Breadcrumb(vm, d.breadcrumb, d.thread.subject) }
                        item {
                            TableBox(d.thread.subject,
                                subtitle = "${d.thread.replies} yanıt · ${d.thread.views} gösterim" + if (d.thread.closed) " · 🔒 Kilitli" else "") {
                                if (vm.me != null) Row(Modifier.fillMaxWidth().background(board.trow1).padding(horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.End) {
                                    TextButton(onClick = { vm.toggleSubscribe(tid, !d.thread.subscribed) }) {
                                        Text(if (d.thread.subscribed) "🔕 Takibi bırak" else "🔔 Konuyu takip et", fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                        d.poll?.let { poll -> item { PollBox(vm, tid, poll) } }
                        if (d.thread.canModerate) item { ModBar(vm, d.thread) }
                        if (d.pages > 1) item { Pager(d.page, d.pages) { vm.loadThread(tid, it) } }
                        itemsIndexed(d.posts, key = { _, p -> p.pid }) { i, p ->
                            PostBit(vm, p, number = (d.page - 1) * 20 + i + 1)
                        }
                        if (d.pages > 1) item { Pager(d.page, d.pages) { vm.loadThread(tid, it) } }
                        item { QuickReply(vm, canReply = d.thread.canReply, closed = d.thread.closed) }
                    }
                }
            }
        }
    }
}

/** MyBB "postbit": yazar bilgisi + mesaj + düğmeler */
@Composable
private fun PostBit(vm: ForumViewModel, p: Post, number: Int) {
    val b = board
    val a = p.author
    // Engellenen üyenin mesajı: MyBB'deki gibi gizli, istenirse açılır
    var reveal by remember(p.pid) { mutableStateOf(false) }
    if (p.ignored && !reveal) {
        Row(Modifier.fillMaxWidth().background(b.trow2, MaterialTheme.shapes.medium).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("🚫 #$number · ${p.username} engel listende olduğu için bu mesaj gizlendi.", fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            TextButton(onClick = { reveal = true }) { Text("Göster", fontSize = 12.sp) }
        }
        return
    }
    TableBox(null) {
        // tcat: tarih ve mesaj numarası
        Row(Modifier.fillMaxWidth().background(b.tcat).padding(horizontal = 12.dp, vertical = 5.dp)) {
            Text(mybbDate(p.dateline), fontSize = 12.sp, color = b.onTcat, modifier = Modifier.weight(1f))
            Text("#$number", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = b.link)
        }
        // yazar
        Row(Modifier.fillMaxWidth().background(b.trow2).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(p.username, a?.groupColor, size = 46, url = a?.avatar ?: "")
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                UserName(p.username, a?.groupColor, size = 15) { if (p.uid > 0) vm.go(Screen.Profile(p.uid)) }
                if (a != null) {
                    Text(a.usertitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Stars(a.stars)
                } else Text("Misafir", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (a != null) Column(horizontalAlignment = Alignment.End) {
                Text("Mesaj: ${a.postnum}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Katılım: ${monthYear(a.regdate)}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("İtibar: ${a.reputation}", fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    color = when { a.reputation > 0 -> androidx.compose.ui.graphics.Color(0xFF2E9E4A); a.reputation < 0 -> MaterialTheme.colorScheme.error; else -> MaterialTheme.colorScheme.onSurfaceVariant })
            }
        }
        RowDivider()
        // mesaj
        Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(14.dp)) {
            BBText(p.message, attachments = p.attachments)
            // Mesajda kullanılmayan ekler: MyBB'deki "Ekli Dosyalar"
            val used = referencedAttachments(p.message)
            val rest = p.attachments.filter { it.aid !in used }
            if (rest.isNotEmpty()) {
                Text("Ekli Dosyalar", fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                rest.forEach { a -> if (a.isImage) InlineImage(a.url, maxHeight = 220) else AttachmentLink(a) }
            }
            val sig = a?.signature.orEmpty()
            if (sig.isNotBlank()) {
                androidx.compose.material3.HorizontalDivider(Modifier.padding(top = 12.dp, bottom = 8.dp).fillMaxWidth(0.4f), color = b.border)
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant,
                ) { BBText(sig) }
            }
            if (p.editdateline > 0) Text(
                "Son düzenleme: ${mybbDate(p.editdateline)}" + (p.edituser?.let { " · $it" } ?: ""),
                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp),
            )
        }
        // düğmeler
        var askDelete by remember { mutableStateOf(false) }
        Row(Modifier.fillMaxWidth().background(b.trow1).padding(horizontal = 4.dp), horizontalArrangement = Arrangement.End) {
            if (p.canEdit) {
                TextButton(onClick = { askDelete = true }) { Text("Sil", fontSize = 13.sp, color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = { vm.startEdit(p) }) { Text("✎ Düzenle", fontSize = 13.sp) }
            }
            if (p.uid > 0 && vm.me != null && vm.me?.first != p.uid)
                TextButton(onClick = { vm.go(Screen.PmCompose(to = p.username)) }) { Text("✉ ÖM", fontSize = 13.sp) }
            if (p.uid > 0) TextButton(onClick = { vm.go(Screen.Profile(p.uid)) }) { Text("Profil", fontSize = 13.sp) }
            TextButton(onClick = { vm.quote(p.username, p.message) }) { Text("❝ Alıntı", fontSize = 13.sp) }
        }
        if (askDelete) Confirm(
            title = if (number == 1) "Konuyu sil?" else "Mesajı sil?",
            text = if (number == 1) "Bu ilk mesaj; silinirse konunun tamamı silinir." else "Bu mesaj kalıcı olarak silinecek.",
            onYes = { askDelete = false; vm.deletePost(p) }, onNo = { askDelete = false },
        )
    }
}

@Composable
private fun QuickReply(vm: ForumViewModel, canReply: Boolean, closed: Boolean) {
    TableBox("Hızlı Yanıt") {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when {
                vm.me == null -> {
                    Text("Yanıt yazmak için giriş yapmalısın.", fontSize = 13.sp)
                    Button(onClick = { vm.go(Screen.Login()) }, shape = MaterialTheme.shapes.small) { Text("Giriş Yap") }
                }
                !canReply -> Text(if (closed) "🔒 Bu konu kilitli, yeni yanıt yazılamaz." else "Bu konuya yanıt yazma iznin yok.", fontSize = 13.sp)
                else -> {
                    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
                        if (uri != null) vm.upload(uri, vm.composerHash) { bb -> vm.updateComposer(vm.composer.insertAtCursor(bb)) }
                    }
                    BBEditor(vm.composer, vm::updateComposer, "Mesajını yaz… (MyCode / BBCode kullanabilirsin)",
                        onImage = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        uploading = vm.uploading)
                    vm.sendError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${vm.me?.second} olarak yazıyorsun", fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                        Button(onClick = vm::reply, enabled = !vm.sending && vm.composer.text.isNotBlank(), shape = MaterialTheme.shapes.small) {
                            if (vm.sending) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            else Text("Yanıtı Gönder")
                        }
                    }
                }
            }
        }
    }
}

/** Moderatör araçları (MyBB "Moderasyon Seçenekleri") */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModBar(vm: ForumViewModel, t: com.yerel.forum.data.ForumThread) {
    var askDelete by remember { mutableStateOf(false) }
    TableBox(null) {
        Tcat("🛡 Moderasyon")
        FlowRow(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val busy = vm.modBusy
            OutlinedButton(enabled = !busy, onClick = { vm.moderate(t.tid, if (t.sticky) "unstick" else "stick") }, shape = MaterialTheme.shapes.small) {
                Text(if (t.sticky) "📌 Sabitlemeyi kaldır" else "📌 Sabitle", fontSize = 13.sp)
            }
            OutlinedButton(enabled = !busy, onClick = { vm.moderate(t.tid, if (t.closed) "open" else "close") }, shape = MaterialTheme.shapes.small) {
                Text(if (t.closed) "🔓 Kilidi aç" else "🔒 Kilitle", fontSize = 13.sp)
            }
            OutlinedButton(enabled = !busy, onClick = { askDelete = true }, shape = MaterialTheme.shapes.small) {
                Text("🗑 Konuyu sil", fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
            }
        }
    }
    if (askDelete) Confirm("Konuyu sil?", "\"${t.subject}\" ve tüm yanıtları kalıcı olarak silinecek.",
        onYes = { askDelete = false; vm.moderate(t.tid, "delete") }, onNo = { askDelete = false })
}

@Composable
fun Confirm(title: String, text: String, onYes: () -> Unit, onNo: () -> Unit) {
    AlertDialog(
        onDismissRequest = onNo,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onYes) { Text("Sil", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = onNo) { Text("Vazgeç") } },
    )
}

/** Anket kutusu (MyBB "showthread_poll") */
@Composable
private fun PollBox(vm: ForumViewModel, tid: Int, poll: com.yerel.forum.data.Poll) {
    val b = board
    val canVote = vm.me != null && !poll.voted && !poll.closed
    var picked by remember(poll.pollid, poll.voted) { mutableStateOf(setOf<Int>()) }
    TableBox("📊 Anket: ${poll.question}", subtitle = buildString {
        append(if (poll.multiple) "Birden fazla seçilebilir" else "Tek seçim")
        append(" · ${poll.numvoters} kişi oy verdi")
        if (poll.closed) append(" · Kapalı")
    }) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            poll.options.forEachIndexed { i, opt ->
                if (canVote) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()
                        .clickable { picked = if (poll.multiple) (if (i in picked) picked - i else picked + i) else setOf(i) }) {
                        if (poll.multiple) Checkbox(checked = i in picked, onCheckedChange = { picked = if (it) picked + i else picked - i })
                        else RadioButton(selected = i in picked, onClick = { picked = setOf(i) })
                        Text(opt, fontSize = 14.sp)
                    }
                } else {
                    val n = poll.votes.getOrElse(i) { 0 }
                    val pct = if (poll.total > 0) n * 100f / poll.total else 0f
                    Column {
                        Row {
                            Text((if (i in poll.myVotes) "✓ " else "") + opt, fontSize = 14.sp,
                                fontWeight = if (i in poll.myVotes) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
                            Text("$n oy · %${"%.0f".format(pct)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        LinearProgressIndicator(progress = { pct / 100f }, color = b.link, trackColor = b.trow2,
                            modifier = Modifier.fillMaxWidth().height(8.dp).padding(top = 2.dp))
                    }
                }
            }
            when {
                canVote -> Button(onClick = { vm.vote(tid, picked.sorted()) }, enabled = picked.isNotEmpty() && !vm.voting,
                    shape = MaterialTheme.shapes.small) { Text(if (vm.voting) "Gönderiliyor…" else "Oy Ver") }
                vm.me == null && !poll.closed -> Text("Oy vermek için giriş yap.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                poll.voted -> Text("Bu ankette oy kullandın.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
