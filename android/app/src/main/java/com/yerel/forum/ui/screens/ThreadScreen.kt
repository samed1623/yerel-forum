package com.yerel.forum.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yerel.forum.data.Post
import com.yerel.forum.ui.ForumViewModel
import com.yerel.forum.ui.theme.LeafShape
import com.yerel.forum.ui.theme.LeafShapeFlip
import com.yerel.forum.ui.theme.Pill

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThreadScreen(vm: ForumViewModel, threadId: Int) {
    val s = vm.detail
    val d = s.detail?.takeIf { it.thread.id == threadId }
    val cat = vm.home.categories.find { it.id == d?.thread?.categoryId }
    val me = vm.settings.value?.author
    var text by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    // Yeni mesaj gelince en alta kay
    LaunchedEffect(d?.posts?.size) {
        val n = d?.posts?.size ?: 0
        if (n > 0) listState.animateScrollToItem(n)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("konu #$threadId", style = MaterialTheme.typography.labelLarge) },
                navigationIcon = { IconButton(onClick = vm::back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            ReplyBar(
                text = text, onText = { text = it }, sending = s.sending,
                onSend = { vm.reply(text.trim()) { text = "" } },
            )
        },
    ) { pad ->
        when {
            d == null && s.error != null -> Column(Modifier.padding(pad)) { ErrorBox(s.error) { vm.loadThread(threadId) } }
            d == null -> Text("yükleniyor…", Modifier.padding(pad).padding(24.dp), style = MaterialTheme.typography.labelLarge)
            else -> LazyColumn(
                state = listState,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding(), bottom = pad.calculateBottomPadding() + 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item {
                    Column(Modifier.padding(bottom = 12.dp)) {
                        CategoryTag(cat)
                        Spacer(Modifier.height(12.dp))
                        Text(d.thread.title, style = MaterialTheme.typography.headlineLarge)
                        Spacer(Modifier.height(8.dp))
                        MetaRow("${d.posts.size} mesaj", "açılış ${timeAgo(d.thread.createdAt)} önce")
                    }
                }
                itemsIndexed(d.posts, key = { _, p -> p.id }) { i, p ->
                    PostBubble(p, isOp = i == 0, mine = p.author == me)
                }
                if (s.error != null) item {
                    Text(s.error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun PostBubble(p: Post, isOp: Boolean, mine: Boolean) {
    val cs = MaterialTheme.colorScheme
    val container = when {
        isOp -> cs.primaryContainer
        mine -> cs.secondaryContainer
        else -> cs.surfaceContainer
    }
    // Kendi mesajların sağa yaslı ve ters "yaprak" şeklinde
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine && !isOp) Arrangement.End else Arrangement.Start) {
        Surface(
            shape = if (mine && !isOp) LeafShapeFlip else LeafShape,
            color = container,
            modifier = Modifier.fillMaxWidth(if (isOp) 1f else 0.88f),
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(p.author, color = if (isOp) cs.primary else cs.secondary, size = 28)
                    Spacer(Modifier.width(10.dp))
                    Text(p.author, style = MaterialTheme.typography.titleSmall)
                    if (isOp) {
                        Spacer(Modifier.width(8.dp))
                        Text("OP", style = MaterialTheme.typography.labelSmall, color = cs.onPrimary,
                            modifier = Modifier.background(cs.primary, Pill).padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                    Spacer(Modifier.weight(1f))
                    Text(timeAgo(p.createdAt), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                }
                Spacer(Modifier.height(10.dp))
                Text(p.body, style = if (isOp) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun ReplyBar(text: String, onText: (String) -> Unit, sending: Boolean, onSend: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 8.dp)) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = text, onValueChange = onText,
                placeholder = { Text("yanıt yaz…") },
                maxLines = 5,
                shape = Pill,
                colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = MaterialTheme.colorScheme.outline),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(10.dp))
            FilledIconButton(
                onClick = onSend,
                enabled = text.isNotBlank() && !sending,
                shape = LeafShapeFlip,
                modifier = Modifier.size(56.dp),
            ) {
                if (sending) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else Icon(Icons.AutoMirrored.Filled.Send, "Gönder")
            }
        }
    }
}
