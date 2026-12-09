package com.yerel.forum.ui.screens

import kotlinx.coroutines.launch
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip

import com.yerel.forum.ui.Ic
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import com.yerel.forum.ui.IcText

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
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
    // "İlk okunmamış mesaja git": odak mesajına kaydır (başlık, anket vb. öğelerden sonra)
    LaunchedEffect(d?.focusPid, d?.page) {
        val dd = d ?: return@LaunchedEffect
        if (dd.focusPid > 0 && !vm.jumpToEnd) {
            val i = dd.posts.indexOfFirst { it.pid == dd.focusPid }
            if (i >= 0) {
                val before = 2 + (if (dd.poll != null) 1 else 0) + (if (dd.thread.canModerate) 1 else 0) + (if (dd.pages > 1) 1 else 0)
                listState.animateScrollToItem(before + i)
            }
        }
    }
    LaunchedEffect(d, vm.jumpToEnd) {
        if (d != null && vm.jumpToEnd && !s.loading) {
            listState.animateScrollToItem((listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0))
            vm.consumeJump()
        }
    }

    HistoryDialog(vm)
    Column(Modifier.fillMaxSize()) {
        BoardHeader(vm)
        RefreshBox(
            isRefreshing = s.loading && d != null,
            onRefresh = { vm.loadThread(tid, d?.page ?: 1) },
            modifier = Modifier.weight(1f),
        ) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = LocalTopOverlay.current, bottom = 24.dp + LocalNavOverlay.current),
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
                                subtitle = "${d.thread.replies} yanıt · ${d.thread.views} gösterim" +
                                    (if (d.page == 1) d.posts.firstOrNull()?.let { " · ~${readMinutes(it.message)} dk okuma" } ?: "" else "") +
                                    if (d.thread.closed) " · Kilitli" else "") {
                                ThreadHeaderExtras(vm, d.thread)
                                if (vm.me != null) Row(Modifier.fillMaxWidth().background(board.trow1).padding(horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.End) {
                                    // sitedeki "Kaydet" (ffm3 yer imleri)
                                    TextButton(onClick = { vm.toggleBookmark(tid, !d.thread.bookmarked) }) {
                                        IcText(if (d.thread.bookmarked) Ic.Bookmark else Ic.BookmarkAdd, if (d.thread.bookmarked) "Kaydedildi" else "Kaydet", fontSize = 13.sp)
                                    }
                                    TextButton(onClick = { vm.toggleSubscribe(tid, !d.thread.subscribed) }) {
                                        IcText(if (d.thread.subscribed) Ic.BellOff else Ic.Bell, if (d.thread.subscribed) "Takibi bırak" else "Takip et", fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                        if (d.thread.solvedPid > 0) item {
                            val scope = androidx.compose.runtime.rememberCoroutineScope()
                            SolutionBanner {
                                // çözüm bu sayfadaysa oraya kaydır
                                val idx = d.posts.indexOfFirst { it.pid == d.thread.solvedPid }
                                val before = 3 + (if (d.poll != null) 1 else 0) + (if (d.thread.canModerate) 1 else 0) +
                                    (if (vm.splitSel != null) 1 else 0) + (if (d.pages > 1) 1 else 0)
                                if (idx >= 0) scope.launch { listState.animateScrollToItem(before + idx) }
                                else vm.showNotice("En iyi cevap başka bir sayfada")
                            }
                        }
                        d.poll?.let { poll -> item { PollBox(vm, tid, poll) } }
                        if (d.thread.canModerate) item { ModBar(vm, d.thread) }
                        if (vm.splitSel != null) item { SplitBar(vm, d.thread) }
                        if (d.pages > 1) item { Pager(d.page, d.pages) { vm.loadThread(tid, it) } }
                        itemsIndexed(d.posts, key = { _, p -> p.pid }) { i, p ->
                            PostBit(vm, p, number = (d.page - 1) * 20 + i + 1, opUid = d.thread.uid, solvedPid = d.thread.solvedPid, canSolve = d.thread.canSolve)
                        }
                        if (d.pages > 1) item { Pager(d.page, d.pages) { vm.loadThread(tid, it) } }
                        item { QuickReply(vm, canReply = d.thread.canReply, closed = d.thread.closed) }
                        // MyBB showthread altı: önceki/sonraki konu, kimler yazdı, benzer konular, görüntüleyenler
                        item { ThreadNav(vm, tid) }
                        if (d.similar.isNotEmpty()) item { SimilarThreads(vm, d.similar) }
                        item { ThreadViewers(vm, d.viewers, d.guestViewers) }
                    }
                }
            }
        }
    }
}

/** MyBB "postbit": yazar bilgisi + mesaj + düğmeler */
@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun PostBit(vm: ForumViewModel, p: Post, number: Int, opUid: Int = 0, solvedPid: Int = 0, canSolve: Boolean = false) {
    val best = solvedPid > 0 && p.pid == solvedPid
    val b = board
    val a = p.author
    // Engellenen üyenin mesajı: MyBB'deki gibi gizli, istenirse açılır
    var reveal by remember(p.pid) { mutableStateOf(false) }
    if (p.ignored && !reveal) {
        Row(Modifier.fillMaxWidth().background(b.trow2, MaterialTheme.shapes.medium).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IcText(Ic.Block, "#$number · ${p.username} engel listende olduğu için bu mesaj gizlendi.", fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            TextButton(onClick = { reveal = true }) { Text("Göster", fontSize = 12.sp) }
        }
        return
    }
    var warnOpen by remember { mutableStateOf(false) }
    if (warnOpen) WarnDialog(vm, p.uid, p.username, p.pid) { warnOpen = false }
    val bubble = com.yerel.forum.ui.theme.LocalBubble.current
    val mine = p.uid > 0 && vm.me?.first == p.uid
    PostShell(bubble) {
        vm.splitSel?.let { sel ->
            Row(Modifier.fillMaxWidth().background(if (p.pid in sel) b.sticky else b.trow1).clickable { vm.toggleSplit(p.pid) }.padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = p.pid in sel, onCheckedChange = { vm.toggleSplit(p.pid) })
                Text(if (p.pid in sel) "Yeni konuya taşınacak" else "Bölmek için seç", fontSize = 13.sp)
            }
        }
        if (bubble) BubbleAuthor(vm, p, number, isOp = opUid > 0 && p.uid == opUid && number > 1) else {
        // tcat: tarih ve mesaj numarası
        Row(Modifier.fillMaxWidth().background(b.tcat).padding(horizontal = 12.dp, vertical = 5.dp)) {
            if (p.icon > 0) { PostIconView(vm.icons.find { it.id == p.icon }, 14); Spacer(Modifier.width(6.dp)) }
            Text(mybbDate(p.dateline), fontSize = 12.sp, color = b.onTcat, modifier = Modifier.weight(1f))
            Text("#$number", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = b.link)
        }
        // yazar
        Row(Modifier.fillMaxWidth().background(b.trow2).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(p.username, a?.groupColor, size = 46, url = a?.avatar ?: "")
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    UserName(p.username, a?.groupColor, size = 15) { if (p.uid > 0) vm.go(Screen.Profile(p.uid)) }
                    if (a != null) { Spacer(Modifier.width(6.dp)); LevelChip(a) }
                    if (opUid > 0 && p.uid == opUid && number > 1) { Spacer(Modifier.width(6.dp)); OpBadge() }
                }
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
        }
        // mesaj
        var askDelete by remember { mutableStateOf(false) }
        var askReport by remember { mutableStateOf(false) }
        var longMenu by remember { mutableStateOf(false) }
        val haptic = com.yerel.forum.ui.rememberHaptic()
        val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
        val msgMod = if (bubble) Modifier
            .padding(start = if (mine) 48.dp else 20.dp, end = if (mine) 0.dp else 28.dp).fillMaxWidth()
            .clip(bubbleShape(mine))
            .background(if (mine) MaterialTheme.colorScheme.primary.copy(alpha = 0.32f) else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.62f))
            .then(if (best) Modifier.border(2.dp, com.yerel.forum.ui.theme.LocalBrand.current.success, bubbleShape(mine))
                else Modifier.border(1.dp, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.18f), androidx.compose.ui.graphics.Color.White.copy(alpha = 0.02f))), bubbleShape(mine)))
            // Uzun basınca cam menü (Android'deki gibi titreşim + dalga efekti)
            .combinedClickable(onClick = {}, onLongClick = { haptic(true); longMenu = true })
            .padding(horizontal = 16.dp, vertical = 14.dp)
        else Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp)
        if (best) Row(Modifier.fillMaxWidth().padding(start = if (bubble && !mine) 20.dp else 0.dp),
            horizontalArrangement = if (bubble && mine) Arrangement.End else Arrangement.Start) { BestAnswerChip() }
        Column(msgMod) {
            if (longMenu) PostGlassMenu(
                onDismiss = { longMenu = false },
                items = buildList {
                    add(Triple(Ic.Quote, "Alıntıla") { vm.quote(p.username, p.message) })
                    add(Triple(if (p.pid in vm.multiQuote) Ic.Check else Ic.Quote, if (p.pid in vm.multiQuote) "Çoklu alıntıdan çıkar" else "Çoklu alıntıya ekle") { vm.toggleMultiQuote(p) })
                    add(Triple(Ic.Doc, "Metni kopyala") { clipboard.setText(androidx.compose.ui.text.AnnotatedString(p.message)) })
                    if (p.uid > 0 && vm.me != null && vm.me?.first != p.uid) add(Triple(Ic.Mail, "Özel mesaj gönder") { vm.go(Screen.PmCompose(to = p.username)) })
                    if (p.uid > 0) add(Triple(Ic.Person, "Profili aç") { vm.go(Screen.Profile(p.uid)) })
                    if (canSolve && number > 1) add(Triple(Ic.Solved, if (best) "En iyi cevabı kaldır" else "En iyi cevap seç") { vm.solve(p.tid, if (best) 0 else p.pid) })
                    if (p.canEdit) add(Triple(Ic.Edit, "Düzenle") { vm.startEdit(p) })
                    if (vm.me != null && vm.me?.first != p.uid && !p.reported) add(Triple(Ic.Flag, "Bildir") { askReport = true })
                    if (p.canEdit) add(Triple(Ic.Delete, "Sil") { askDelete = true })
                },
            )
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
            if (p.editdateline > 0) Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Son düzenleme: ${mybbDate(p.editdateline)}" + (p.edituser?.let { " · $it" } ?: "") +
                    (if (p.editreason.isNotBlank()) " · Neden: ${p.editreason}" else ""),
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f, fill = false))
                if (p.hasHistory) Text("  Geçmiş", fontSize = 11.sp, color = b.link, modifier = Modifier.clickable { vm.loadHistory(p.pid) })
            }
        }
        // ForumFena M3 Zero tepki çubuğu (sitedekiyle aynı tablo: verilen tepki iki yerde de görünür)
        Row(Modifier.fillMaxWidth().padding(start = if (bubble && !mine) 20.dp else 10.dp, end = 10.dp, top = if (bubble) 0.dp else 8.dp),
            horizontalArrangement = if (bubble && mine) Arrangement.End else Arrangement.Start) {
            ReactionBar(p.reactions, p.myReaction, enabled = !p.pending) { vm.react(p.pid, it) }
        }
        // düğmeler
        Row(Modifier.fillMaxWidth().background(if (bubble) androidx.compose.ui.graphics.Color.Transparent else b.trow1).horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp), horizontalArrangement = Arrangement.End) {
            if (vm.me != null && vm.me?.first != p.uid) TextButton(onClick = { if (!p.reported) askReport = true }) {
                IcText(Ic.Flag, if (p.reported) "Bildirildi" else "Bildir", fontSize = 13.sp,
                    color = if (p.reported) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
            }
            if (vm.isMod && p.uid > 0 && p.uid != vm.me?.first && a?.isMod != true)
                TextButton(onClick = { vm.clearAccError(); warnOpen = true }) { IcText(Ic.Warning, "Uyar", fontSize = 13.sp, color = MaterialTheme.colorScheme.error) }
            if (p.canEdit) {
                TextButton(onClick = { askDelete = true }) { Text("Sil", fontSize = 13.sp, color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = { vm.startEdit(p) }) { IcText(Ic.Edit, "Düzenle", fontSize = 13.sp) }
            }
            if (p.uid > 0 && vm.me != null && vm.me?.first != p.uid)
                TextButton(onClick = { vm.go(Screen.PmCompose(to = p.username)) }) { IcText(Ic.Mail, "ÖM", fontSize = 13.sp) }
            if (p.uid > 0) TextButton(onClick = { vm.go(Screen.Profile(p.uid)) }) { Text("Profil", fontSize = 13.sp) }
            if (canSolve && number > 1) TextButton(onClick = { vm.solve(p.tid, if (best) 0 else p.pid) }) {
                IcText(Ic.Solved, if (best) "Çözümü kaldır" else "Çözüm", fontSize = 13.sp, color = com.yerel.forum.ui.theme.LocalBrand.current.success)
            }
            val inMq = p.pid in vm.multiQuote
            TextButton(onClick = { vm.toggleMultiQuote(p) }) { IcText(if (inMq) Ic.Check else Ic.Quote, if (inMq) "Çoklu" else "+ Çoklu", fontSize = 13.sp) }
            TextButton(onClick = { vm.quote(p.username, p.message) }) { IcText(Ic.Quote, "Alıntı", fontSize = 13.sp) }
        }
        if (askReport) ReportDialog(onSend = { reason -> vm.reportPost(p.pid, reason) { askReport = false } }, onClose = { askReport = false }, busy = vm.accBusy, error = vm.accError)
        if (askDelete) Confirm(
            title = if (number == 1) "Konuyu sil?" else "Mesajı sil?",
            text = (if (number == 1) "Bu ilk mesaj; silinirse konunun tamamı silinir." else "Bu mesaj silinecek.") +
                if (vm.isMod) " Moderatör Paneli → Silinenler'den geri alınabilir." else "",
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
                    Button(onClick = { vm.go(Screen.Login()) }) { Text("Giriş Yap") }
                }
                !canReply -> IcText(Ic.Lock, if (closed) "Bu konu kilitli, yeni yanıt yazılamaz." else "Bu konuya yanıt yazma iznin yok.", fontSize = 13.sp)
                else -> {
                    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
                        if (uri != null) vm.upload(uri, vm.composerHash) { bb -> vm.updateComposer(vm.composer.insertAtCursor(bb)) }
                    }
                    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                        if (uri != null) vm.uploadFile(uri, vm.composerHash) { bb -> vm.updateComposer(vm.composer.insertAtCursor(bb)) }
                    }
                    if (vm.multiQuote.isNotEmpty()) OutlinedButton(onClick = vm::insertMultiQuote) {
                        IcText(Ic.Quote, "Seçilen ${vm.multiQuote.size} mesajı alıntıla")
                    }
                    if (vm.replyDraftId > 0) IcText(Ic.Save, "Taslaktan devam ediyorsun", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    BBEditor(vm.composer, vm::updateComposer, "Mesajını yaz… (MyCode / BBCode kullanabilirsin)",
                        onImage = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        uploading = vm.uploading,
                        onFile = { filePicker.launch(arrayOf("application/pdf", "application/zip", "text/plain", "application/*", "audio/*", "video/*")) },
                        icons = vm.icons, icon = vm.replyIcon, onIcon = { vm.replyIcon = it })
                    vm.sendError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = vm::saveReplyDraft, enabled = vm.composer.text.isNotBlank() && !vm.accBusy) { IcText(Ic.Save, "Taslak") }
                        Spacer(Modifier.weight(1f))
                        Button(onClick = vm::reply, enabled = !vm.sending && vm.composer.text.isNotBlank()) {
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
    var askMove by remember { mutableStateOf(false) }
    var askMerge by remember { mutableStateOf(false) }
    TableBox(null) {
        Tcat("Moderasyon", icon = Ic.Shield)
        FlowRow(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val busy = vm.modBusy
            OutlinedButton(enabled = !busy, onClick = { vm.moderate(t.tid, if (t.sticky) "unstick" else "stick") }) {
                IcText(Ic.Pin, if (t.sticky) "Sabitlemeyi kaldır" else "Sabitle", fontSize = 13.sp)
            }
            OutlinedButton(enabled = !busy, onClick = { vm.moderate(t.tid, if (t.closed) "open" else "close") }) {
                IcText(if (t.closed) Ic.Unlock else Ic.Lock, if (t.closed) "Kilidi aç" else "Kilitle", fontSize = 13.sp)
            }
            OutlinedButton(enabled = !busy, onClick = { askMove = true }) { IcText(Ic.Move, "Taşı", fontSize = 13.sp) }
            OutlinedButton(enabled = !busy, onClick = { askMerge = true }) { Text("⧉ Birleştir", fontSize = 13.sp) }
            OutlinedButton(enabled = !busy && vm.splitSel == null, onClick = { vm.startSplit() }) { IcText(Ic.Cut, "Böl", fontSize = 13.sp) }
            OutlinedButton(enabled = !busy, onClick = { askDelete = true }) {
                IcText(Ic.Delete, "Konuyu sil", fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
            }
        }
    }
    if (askDelete) Confirm("Konuyu sil?", "\"${t.subject}\" ve tüm yanıtları silinecek. Moderatör Paneli → Silinenler'den geri alınabilir.",
        onYes = { askDelete = false; vm.moderate(t.tid, "delete") }, onNo = { askDelete = false })
    if (askMove) ForumPickerDialog(vm, "Konuyu hangi foruma taşıyalım?", exclude = t.fid,
        onPick = { fid, _ -> askMove = false; vm.moderate(t.tid, "move", fid = fid) }, onClose = { askMove = false })
    if (askMerge) MergeDialog(onMerge = { askMerge = false; vm.moderate(t.tid, "merge", into = it) }, onClose = { askMerge = false })
}

/** Konu bölme: seçilen mesajlar yeni konuya */
@Composable
private fun SplitBar(vm: ForumViewModel, t: com.yerel.forum.data.ForumThread) {
    val sel = vm.splitSel ?: return
    var subject by remember { mutableStateOf("") }
    var target by remember { mutableStateOf(t.fid to "Aynı forum") }
    var pick by remember { mutableStateOf(false) }
    TableBox("Konuyu böl", subtitle = "${sel.size} mesaj seçildi · mesajların üstündeki kutuları işaretle", icon = Ic.Cut) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            androidx.compose.material3.OutlinedTextField(subject, { subject = it.take(120) }, label = { Text("Yeni konunun başlığı") }, singleLine = true,
                modifier = Modifier.fillMaxWidth())
            Text("Hedef forum: ${target.second}", fontSize = 13.sp, color = board.link, modifier = Modifier.clickable { pick = true })
            vm.accError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            Row {
                TextButton(onClick = vm::cancelSplit) { Text("Vazgeç") }
                Spacer(Modifier.weight(1f))
                Button(onClick = { vm.split(subject, target.first) }, enabled = sel.isNotEmpty() && subject.trim().length >= 3 && !vm.accBusy,
                    shape = MaterialTheme.shapes.small) { Text("Böl") }
            }
        }
    }
    if (pick) ForumPickerDialog(vm, "Yeni konu hangi forumda olsun?", onPick = { fid, name -> target = fid to name; pick = false }, onClose = { pick = false })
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
    TableBox("Anket: ${poll.question}", subtitle = buildString {
        append(if (poll.multiple) "Birden fazla seçilebilir" else "Tek seçim")
        append(" · ${poll.numvoters} kişi oy verdi")
        if (poll.closed) append(" · Kapalı")
    }, icon = Ic.Poll) {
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
                            IcText(if (i in poll.myVotes) Ic.CheckCircle else Ic.Poll, opt, fontSize = 14.sp,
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

/** Başlık altı: ön ek (değiştirilebilir) + puanlama */
@Composable
private fun ThreadHeaderExtras(vm: ForumViewModel, t: com.yerel.forum.data.ForumThread) {
    var pickPrefix by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            t.prefix?.let { PrefixBadge(it) }
            if (t.canEditPrefix && t.prefixes.isNotEmpty())
                Text(if (t.prefix == null) "+ Ön ek ekle" else "değiştir", fontSize = 12.sp, color = board.link, modifier = Modifier.clickable { pickPrefix = true })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (t.numratings > 0) RatingStars(t.rating, t.numratings, 13) else Text("Henüz puanlanmadı", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            val me = vm.me
            if (me != null && me.first != t.uid) {
                if (t.myRating > 0) Row(verticalAlignment = Alignment.CenterVertically) { Text("Puanın: ", fontSize = 12.sp); repeat(t.myRating) { Icon(Ic.Star, null, tint = board.star, modifier = Modifier.size(16.dp)) } }
                else Row { (1..5).forEach { r -> Icon(Ic.StarEmpty, "$r yıldız", tint = board.star, modifier = Modifier.clip(androidx.compose.foundation.shape.CircleShape).clickable { vm.rateThread(t.tid, r) }.padding(4.dp).size(26.dp)) } }
            }
        }
    }
    if (pickPrefix) AlertDialog(
        onDismissRequest = { pickPrefix = false },
        title = { Text("Konu ön eki") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Yok", modifier = Modifier.fillMaxWidth().clickable { vm.setThreadPrefix(t.tid, 0); pickPrefix = false }.padding(6.dp))
                t.prefixes.forEach { p -> Row(Modifier.fillMaxWidth().clickable { vm.setThreadPrefix(t.tid, p.id); pickPrefix = false }.padding(6.dp)) { PrefixBadge(p) } }
            }
        },
        confirmButton = { TextButton(onClick = { pickPrefix = false }) { Text("Kapat") } },
    )
}

@Composable
private fun ReportDialog(onSend: (String) -> Unit, onClose: () -> Unit, busy: Boolean, error: String?) {
    var reason by remember { mutableStateOf("") }
    val presets = listOf("Spam / reklam", "Hakaret veya taciz", "Yanlış foruma açılmış", "Uygunsuz içerik")
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Mesajı moderatöre bildir") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                presets.forEach { pr -> Text("• $pr", fontSize = 14.sp, modifier = Modifier.fillMaxWidth().clickable { reason = pr }.padding(4.dp),
                    fontWeight = if (reason == pr) FontWeight.Bold else FontWeight.Normal) }
                androidx.compose.material3.OutlinedTextField(reason, { reason = it.take(300) }, label = { Text("Neden") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            }
        },
        confirmButton = { TextButton(onClick = { onSend(reason) }, enabled = reason.trim().length >= 3 && !busy) { Text("Bildir") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Vazgeç") } },
    )
}

/** Düzenleme geçmişi penceresi */
@Composable
fun HistoryDialog(vm: ForumViewModel) {
    val h = vm.history
    if (!h.loading && h.data == null && h.error == null) return
    AlertDialog(
        onDismissRequest = vm::clearHistory,
        title = { Text("Düzenleme geçmişi") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    h.loading -> LoadingBox()
                    h.error != null -> Text(h.error, color = MaterialTheme.colorScheme.error)
                    else -> {
                        val d = h.data!!
                        Text("Şimdiki hali · ${mybbDate(d.current.dateline)} · ${d.current.username}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        BBText(d.current.message)
                        d.history.forEach { e ->
                            RowDivider()
                            Text("${mybbDate(e.dateline)} · ${e.username}" + (if (e.reason.isNotBlank()) " · ${e.reason}" else ""), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            BBText(e.message)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = vm::clearHistory) { Text("Kapat") } },
    )
}

/** Balon stilinde mesaj kabuğu: kart yerine serbest akış (sohbet gibi) */
@Composable
private fun PostShell(bubble: Boolean, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    if (bubble) Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    else TableBox(null, content = content)
}

/** Konuşma balonu şekli: yazara bakan üst köşe sivri (kuyruk), diğerleri yuvarlak */
private fun bubbleShape(mine: Boolean) = if (mine)
    androidx.compose.foundation.shape.RoundedCornerShape(topStart = 26.dp, topEnd = 6.dp, bottomEnd = 26.dp, bottomStart = 26.dp)
else androidx.compose.foundation.shape.RoundedCornerShape(topStart = 6.dp, topEnd = 26.dp, bottomEnd = 26.dp, bottomStart = 26.dp)

/** Balon stilinde yazar satırı: avatar, ad, unvan · tarih ve mesaj numarası baloncuğu */
@Composable
private fun BubbleAuthor(vm: ForumViewModel, p: Post, number: Int, isOp: Boolean = false) {
    val a = p.author
    val cs = MaterialTheme.colorScheme
    val mine = p.uid > 0 && vm.me?.first == p.uid
    Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        if (!mine) { ToneAvatar(p.username, a, 38); Spacer(Modifier.width(10.dp)) }
        Column(Modifier.weight(1f, fill = false), horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                UserName(p.username, a?.groupColor, size = 15) { if (p.uid > 0) vm.go(Screen.Profile(p.uid)) }
                if (a != null && a.stars > 0) { Spacer(Modifier.width(6.dp)); Stars(a.stars.coerceAtMost(5)) }
                if (a != null) { Spacer(Modifier.width(6.dp)); LevelChip(a) }
                if (isOp) { Spacer(Modifier.width(6.dp)); OpBadge() }
            }
            Text((a?.usertitle ?: "Misafir") + " · " + mybbDate(p.dateline), fontSize = 11.sp, color = cs.onSurfaceVariant, maxLines = 1)
        }
        Spacer(Modifier.width(8.dp))
        if (p.icon > 0) { PostIconView(vm.icons.find { it.id == p.icon }, 14); Spacer(Modifier.width(6.dp)) }
        Text("#$number", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = cs.primary,
            modifier = Modifier.clip(androidx.compose.foundation.shape.CircleShape).background(cs.primary.copy(alpha = 0.14f)).padding(horizontal = 9.dp, vertical = 3.dp))
        if (mine) { Spacer(Modifier.width(10.dp)); ToneAvatar(p.username, a, 38) }
    }
}

/** Uzun basınca açılan cam menü: Material 3 açılır menü (Android), sıvı cam zemin ve arkada bulanık ekran */
@Composable
private fun PostGlassMenu(onDismiss: () -> Unit, items: List<Triple<androidx.compose.ui.graphics.vector.ImageVector, String, () -> Unit>>) {
    GlassScrim()
    val cs = MaterialTheme.colorScheme
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp)
    androidx.compose.material3.DropdownMenu(
        expanded = true, onDismissRequest = onDismiss, shape = shape,
        containerColor = cs.surfaceContainerHigh.copy(alpha = 0.9f),
        border = androidx.compose.foundation.BorderStroke(1.dp, androidx.compose.ui.graphics.Brush.verticalGradient(
            listOf(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.3f), androidx.compose.ui.graphics.Color.White.copy(alpha = 0.04f)))),
        shadowElevation = 18.dp,
    ) {
        items.forEach { (icon, label, action) ->
            androidx.compose.material3.DropdownMenuItem(
                text = { Text(label, fontWeight = FontWeight.SemiBold, color = if (icon == Ic.Delete || icon == Ic.Flag) cs.error else cs.onSurface) },
                leadingIcon = { Icon(icon, null, tint = if (icon == Ic.Delete || icon == Ic.Flag) cs.error else cs.primary) },
                onClick = { onDismiss(); action() },
            )
        }
    }
}

/** Sitedeki "Konu Sahibi" rozeti (ffm3: ffm3_post_op_badge): konuyu açan üyenin yanıtlarında */
@Composable
private fun OpBadge() {
    val cs = MaterialTheme.colorScheme
    Text("Konu Sahibi", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = cs.onPrimary, maxLines = 1,
        modifier = Modifier.clip(androidx.compose.foundation.shape.CircleShape)
            .background(androidx.compose.ui.graphics.Brush.linearGradient(com.yerel.forum.ui.theme.LocalBrand.current.grad))
            .padding(horizontal = 8.dp, vertical = 2.dp))
}

/** Sitedeki "tahmini okuma süresi" (ffm3_post_read_time): dakikada ~200 kelime, BBCode etiketleri hariç */
private fun readMinutes(message: String): Int {
    val words = message.replace(Regex("\\[[^\\]]*\\]"), " ").split(Regex("\\s+")).count { it.isNotBlank() }
    return (words / 200).coerceAtLeast(1)
}

/** Sitedeki gibi kullanıcının ton gradyanında halkalı avatar */
@Composable
private fun ToneAvatar(name: String, a: com.yerel.forum.data.User?, size: Int) {
    Box(Modifier.clip(androidx.compose.foundation.shape.CircleShape)
        .border(2.dp, androidx.compose.ui.graphics.Brush.linearGradient(toneOf(a)), androidx.compose.foundation.shape.CircleShape).padding(2.dp)) {
        Avatar(name, a?.groupColor, size = size - 4, url = a?.avatar ?: "")
    }
}

/** « Önceki Konu · Kimler yazdı? · Sonraki Konu » */
@Composable
private fun ThreadNav(vm: ForumViewModel, tid: Int) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.AssistChip(onClick = { vm.openNearThread(tid, next = false) }, label = { Text("Önceki Konu") },
            leadingIcon = { Icon(Ic.Prev, null, Modifier.size(18.dp)) })
        androidx.compose.material3.AssistChip(onClick = { vm.loadWhoPosted(tid) }, label = { Text("Kimler yazdı?") },
            leadingIcon = { Icon(Ic.Group, null, Modifier.size(18.dp)) })
        androidx.compose.material3.AssistChip(onClick = { vm.openNearThread(tid, next = true) }, label = { Text("Sonraki Konu") },
            trailingIcon = { Icon(Ic.Next, null, Modifier.size(18.dp)) })
    }
    vm.whoPosted?.let { w ->
        AlertDialog(
            onDismissRequest = vm::closeWhoPosted,
            title = { Text("Kimler yazdı? (${w.total} mesaj)") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    w.users.forEach { (u, n) ->
                        Row(Modifier.fillMaxWidth().clickable { vm.closeWhoPosted(); if (u.uid > 0) vm.go(Screen.Profile(u.uid)) },
                            verticalAlignment = Alignment.CenterVertically) {
                            Avatar(u.username, u.groupColor, size = 32, url = u.avatar)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) { UserName(u.username, u.groupColor, size = 14); Text(u.usertitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            Text("$n", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = vm::closeWhoPosted) { Text("Kapat") } },
        )
    }
}

/** MyBB "Benzer Konular" */
@Composable
private fun SimilarThreads(vm: ForumViewModel, list: List<com.yerel.forum.data.LatestThread>) {
    TableBox("Benzer Konular", icon = Ic.Article) {
        Tcat("Konu", "Yanıt")
        list.forEachIndexed { i, lt ->
            if (i > 0) RowDivider()
            val t = lt.thread
            Row(Modifier.fillMaxWidth().clickable { vm.go(Screen.Thread(t.tid)) }.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (t.solved) { SolvedChip(); Spacer(Modifier.width(6.dp)) }
                        Text(t.subject, color = board.link, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 2)
                    }
                    Text("${lt.forumName} · ${t.username} · ${mybbDate(t.lastpost.dateline)}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("${t.replies}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
    }
}

/** MyBB "Bu konuyu görüntüleyen kullanıcılar: X üye ve Y misafir" */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThreadViewers(vm: ForumViewModel, users: List<com.yerel.forum.data.User>, guests: Int) {
    if (users.isEmpty() && guests == 0) return
    TableBox("Bu konuyu görüntüleyenler", icon = Ic.Eye, subtitle = "${users.size} üye ve $guests misafir") {
        if (users.isNotEmpty()) FlowRow(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            users.forEach { u -> UserName(u.username, u.groupColor, size = 13) { vm.go(Screen.Profile(u.uid)) } }
        }
    }
}
