package com.yerel.forum.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
                        if (d.pages > 1) item { Pager(d.page, d.pages) { vm.loadThread(tid, it) } }
                        itemsIndexed(d.posts, key = { _, p -> p.pid }) { i, p ->
                            PostBit(vm, p, number = (d.page - 1) * 20 + i + 1)
                        }
                        if (d.pages > 1) item { Pager(d.page, d.pages) { vm.loadThread(tid, it) } }
                        item { QuickReply(vm, closed = d.thread.closed) }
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
            Avatar(p.username, a?.groupColor, size = 46)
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
            }
        }
        RowDivider()
        // mesaj
        BBText(p.message, Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(14.dp))
        // düğmeler
        Row(Modifier.fillMaxWidth().background(b.trow1).padding(horizontal = 4.dp), horizontalArrangement = Arrangement.End) {
            if (p.uid > 0) TextButton(onClick = { vm.go(Screen.Profile(p.uid)) }) { Text("Profil", fontSize = 13.sp) }
            TextButton(onClick = { vm.quote(p.username, p.message) }) { Text("❝ Alıntı", fontSize = 13.sp) }
        }
    }
}

@Composable
private fun QuickReply(vm: ForumViewModel, closed: Boolean) {
    TableBox("Hızlı Yanıt") {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when {
                vm.me == null -> {
                    Text("Yanıt yazmak için giriş yapmalısın.", fontSize = 13.sp)
                    Button(onClick = { vm.go(Screen.Login()) }, shape = MaterialTheme.shapes.small) { Text("Giriş Yap") }
                }
                closed -> Text("🔒 Bu konu kilitli, yeni yanıt yazılamaz.", fontSize = 13.sp)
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
