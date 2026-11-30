package com.yerel.forum.ui.screens

import androidx.compose.foundation.background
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
                                subtitle = "${d.thread.replies} yanıt · ${d.thread.views} gösterim" + if (d.thread.closed) " · 🔒 Kilitli" else "") {}
                        }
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
            BBText(p.message)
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
                    BBEditor(vm.composer, vm::updateComposer, "Mesajını yaz… (MyCode / BBCode kullanabilirsin)")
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
