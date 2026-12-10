package com.yerel.forum.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yerel.forum.data.AppSettings
import com.yerel.forum.data.AppTheme
import com.yerel.forum.data.AuthRequiredException
import com.yerel.forum.data.BoardIndex
import com.yerel.forum.data.DemoBackend
import com.yerel.forum.data.ForumApi
import com.yerel.forum.data.ForumBackend
import com.yerel.forum.data.ForumPage
import com.yerel.forum.data.MemberPage
import com.yerel.forum.data.PmPage
import com.yerel.forum.data.PrivateMessage
import com.yerel.forum.data.RepInfo
import com.yerel.forum.data.Post
import com.yerel.forum.data.SearchResult
import com.yerel.forum.data.ServerInfo
import com.yerel.forum.data.Session
import com.yerel.forum.data.SettingsStore
import com.yerel.forum.data.ThreadPage
import com.yerel.forum.data.UpdateInfo
import com.yerel.forum.data.Updater
import com.yerel.forum.data.User
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface Screen {
    data object Index : Screen
    data class Forum(val fid: Int, val page: Int = 1) : Screen
    /** unread: "ilk okunmamış mesaja git" */
    data class Thread(val tid: Int, val page: Int = 1, val lastPage: Boolean = false, val unread: Boolean = false) : Screen
    /** mode: "new" (okunmamış) | "today" */
    data class Latest(val mode: String) : Screen
    data object Drafts : Screen
    data class NewThread(val fid: Int) : Screen
    data class Login(val register: Boolean = false) : Screen
    data class Profile(val uid: Int) : Screen
    data object Search : Screen
    data class EditPost(val pid: Int) : Screen
    data object Members : Screen
    /** folder: 1 Gelen, 2 Gönderilmiş, 3 Taslaklar, 4 Çöp Kutusu, 5+ özel klasör */
    data class PmList(val folder: Int = 1) : Screen
    data class PmRead(val pmid: Int) : Screen
    data class PmCompose(val to: String = "", val subject: String = "", val body: String = "", val draftId: Int = 0, val receipt: Boolean = false) : Screen
    data object ModCP : Screen
    data object Admin : Screen
    data object Portal : Screen
    /** year/month 0 = bu ay */
    data class Calendar(val year: Int = 0, val month: Int = 0) : Screen
    data class Event(val eid: Int) : Screen
    data object Team : Screen
    data object Leaderboard : Screen
    data object Online : Screen
    data class Announcement(val aid: Int) : Screen
    data object UserCP : Screen
    data object Notices : Screen
    data object Subscriptions : Screen
    data object Bookmarks : Screen
    /** Site kuralları sayfası; focus: atıfla gelinen kuralın kodu */
    data class Rules(val focus: String = "") : Screen
    data class UserContent(val uid: Int, val kind: String, val name: String) : Screen
    data object LostPassword : Screen
    data object Settings : Screen
}

/** Yüklenen her sayfa için ortak durum */
data class Load<T>(val data: T? = null, val loading: Boolean = false, val error: String? = null)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(val info: UpdateInfo, val progress: Float) : UpdateState
    /** İndirildi; kurulum için "bilinmeyen uygulamaları yükle" izni bekleniyor */
    data class NeedPermission(val info: UpdateInfo, val file: java.io.File) : UpdateState
    /** İndirildi, kurulum ekranı açıldı */
    data class Ready(val info: UpdateInfo, val file: java.io.File) : UpdateState
    data class Error(val message: String) : UpdateState
}

sealed interface TestResult {
    data object Running : TestResult
    data class Ok(val info: ServerInfo, val url: String) : TestResult
    data class Fail(val message: String, val url: String) : TestResult
}

class ForumViewModel(app: Application) : AndroidViewModel(app) {

    private val store = SettingsStore(app)
    val settings = store.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // ---------------- gezinme ----------------
    private val backStack = mutableStateListOf<Screen>()
    /** Site kuralları; yüklenince mesajlardaki [kural=…] atıfları da çözülür */
    var rules by mutableStateOf(Load<com.yerel.forum.data.RulesData>()); private set
    var screen by mutableStateOf<Screen>(Screen.Index); private set
    val canGoBack get() = backStack.isNotEmpty()

    /** Son gezinme geri yönde miydi (ekran geçiş animasyonu yönü için) */
    var navBack by mutableStateOf(false); private set

    fun go(to: Screen) { navBack = false; backStack.add(screen); screen = to; onEnter(to) }
    fun replace(to: Screen) { navBack = false; screen = to; onEnter(to) }
    fun back() { if (backStack.isNotEmpty()) { navBack = true; screen = backStack.removeAt(backStack.lastIndex); onEnter(screen, refresh = false) } }
    fun resetTo(to: Screen) { navBack = backStack.isNotEmpty(); backStack.clear(); screen = to; onEnter(to) }

    private fun onEnter(s: Screen, refresh: Boolean = true) {
        // kural atıfları ([kural=…]) her ekranda çözülebilsin diye kural listesi bir kez yüklenir
        if (rules.data == null && !rules.loading && rules.error == null) loadRules()
        when (s) {
            Screen.Index -> loadIndex()
            is Screen.Forum -> if (refresh || forum.data?.fid != s.fid) loadForum(s.fid, s.page)
            is Screen.Thread -> if (refresh || thread.data?.thread?.tid != s.tid) loadThread(s.tid, s.page, s.lastPage, s.unread)
            is Screen.Latest -> loadLatest(s.mode, 1)
            Screen.Drafts -> loadDrafts()
            is Screen.Profile -> { loadProfile(s.uid); if (me != null) { loadAccount(); loadWarnings(s.uid) } }
            Screen.Members -> loadMembers()
            is Screen.PmList -> loadPms(s.folder)
            is Screen.PmRead -> loadPm(s.pmid)
            Screen.UserCP -> { loadMyProfile(); loadAccount() }
            Screen.ModCP -> { loadModCp(); ensureForums() }
            Screen.Admin -> loadAdmin()
            Screen.Portal -> loadPortal()
            is Screen.Calendar -> loadCalendar(s.year, s.month)
            is Screen.Event -> loadEvent(s.eid)
            Screen.Team -> loadTeam()
            Screen.Leaderboard -> loadLeaderboard()
            Screen.Online -> loadOnline()
            is Screen.Announcement -> loadAnnouncement(s.aid)
            Screen.Notices -> loadNotices()
            Screen.Subscriptions -> loadSubscriptions()
            Screen.Bookmarks -> loadBookmarks()
            is Screen.Rules -> loadRules()
            is Screen.UserContent -> loadUserContent(s.uid, s.kind, 1)
            else -> Unit
        }
    }

    // ---------------- durumlar ----------------
    var info by mutableStateOf<ServerInfo?>(null); private set
    var index by mutableStateOf(Load<BoardIndex>()); private set
    var forum by mutableStateOf(Load<ForumPage>()); private set
    var thread by mutableStateOf(Load<ThreadPage>()); private set
    var profile by mutableStateOf(Load<User>()); private set
    var test by mutableStateOf<TestResult?>(null); private set
    var update by mutableStateOf<UpdateState>(UpdateState.Idle); private set

    /** Yanıt kutusundaki metin (alıntı butonu da buraya ekler) */
    var composer by mutableStateOf(TextFieldValue("")); private set
    var sending by mutableStateOf(false); private set
    var sendError by mutableStateOf<String?>(null); private set

    var authBusy by mutableStateOf(false); private set
    var authError by mutableStateOf<String?>(null); private set

    var creating by mutableStateOf(false); private set
    var createError by mutableStateOf<String?>(null); private set

    // ---------------- veri kaynağı ----------------
    private val demo = DemoBackend(app.cacheDir)
    private var demoMe by mutableStateOf<Pair<Int, String>?>(null)
    val isDemo get() = settings.value?.isConfigured != true

    /** Giriş yapmış üye (uid, ad) ya da null */
    val me: Pair<Int, String>?
        get() = settings.value?.let { s -> if (!s.isConfigured) demoMe else s.session?.let { it.second to s.myName } }

    private fun api(): ForumBackend? {
        val s = settings.value ?: return null
        return if (s.isConfigured) ForumApi(s.baseUrl, s.session?.first) else demo
    }


    private fun <T> load(set: (Load<T>) -> Unit, current: Load<T>, block: suspend (ForumBackend) -> T) {
        val api = api() ?: return
        set(current.copy(loading = true, error = null))
        viewModelScope.launch {
            try {
                set(Load(block(api)))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                set(current.copy(loading = false, error = e.niceMessage()))
            }
        }
    }

    private fun loadInfo() {
        val api = api() ?: return
        viewModelScope.launch {
            info = try { api.info() } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
        }
    }

    fun loadIndex() {
        load({ index = it; it.data?.let { d -> refreshNoticeCount(); loadAccount(); if (myProfile == null) loadMyProfile(); if (d.icons.isNotEmpty()) icons = d.icons } }, index) { it.index() }
    }

    /** Forumda ön eke göre süzme (0 = hepsi) */
    var forumPrefix by mutableStateOf(0); private set
    /** MyBB forumdisplay sıralama seçenekleri (forum değişince sıfırlanır) */
    var forumSort by mutableStateOf("lastpost"); private set
    var forumOrder by mutableStateOf("desc"); private set
    var forumDatecut by mutableStateOf(0); private set
    private var sortFid = 0

    fun loadForum(fid: Int, page: Int = 1, prefix: Int = if (forum.data?.fid == fid) forumPrefix else 0) {
        forumPrefix = prefix
        if (sortFid != fid) { sortFid = fid; forumSort = "lastpost"; forumOrder = "desc"; forumDatecut = 0 }
        val (so, or, dc) = Triple(forumSort, forumOrder, forumDatecut)
        load({ forum = it }, if (forum.data?.fid == fid) forum else Load()) { it.forum(fid, page, prefix, so, or, dc) }
    }

    fun setForumSort(fid: Int, sort: String = forumSort, order: String = forumOrder, datecut: Int = forumDatecut) {
        forumSort = sort; forumOrder = order; forumDatecut = datecut
        loadForum(fid, 1)
    }

    // ---------------- MyBB: forum aboneliği, önceki/sonraki konu, kimler yazdı, not defteri ----------------
    fun toggleForumSubscribe(fid: Int, on: Boolean) = accAction(if (on) "Foruma abone oldun" else "Forum aboneliği bırakıldı") { api ->
        val now = api.subscribeForum(fid, on)
        forum.data?.let { d -> if (d.fid == fid) forum = forum.copy(data = d.copy(subscribed = now)) }
        forumSubs = forumSubs.copy(data = forumSubs.data?.filter { now || it.fid != fid })
    }
    var forumSubs by mutableStateOf(Load<List<com.yerel.forum.data.Forum>>()); private set
    fun loadForumSubs() = load({ forumSubs = it }, Load(forumSubs.data)) { it.forumSubscriptions() }

    /** Önceki / sonraki konuya git (MyBB nextoldest / nextnewest) */
    fun openNearThread(tid: Int, next: Boolean) {
        val api = api() ?: return
        viewModelScope.launch {
            try {
                val t = api.nearThread(tid, next)
                if (t > 0) replace(Screen.Thread(t)) else notice = if (next) "Bu forumda daha yeni konu yok" else "Bu forumda daha eski konu yok"
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { notice = e.niceMessage() }
        }
    }

    var whoPosted by mutableStateOf<com.yerel.forum.data.WhoPosted?>(null); private set
    fun loadWhoPosted(tid: Int) {
        val api = api() ?: return
        viewModelScope.launch {
            try { whoPosted = api.whoPosted(tid) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { notice = e.niceMessage() }
        }
    }
    fun closeWhoPosted() { whoPosted = null }

    var notepad by mutableStateOf(Load<String>()); private set
    fun loadNotepad() = load({ notepad = it }, Load(notepad.data)) { it.notepad() }
    fun saveNotepad(text: String) = accAction("Not defteri kaydedildi") { api -> notepad = Load(api.saveNotepad(text)) }

    /** Konu yüklenince en alta kaydırılsın mı (son sayfaya gidince / yanıt gönderince) */
    var jumpToEnd by mutableStateOf(false); private set
    fun consumeJump() { jumpToEnd = false }

    fun loadThread(tid: Int, page: Int = 1, lastPage: Boolean = false, unread: Boolean = false) {
        if (lastPage) jumpToEnd = true
        if (thread.data?.thread?.tid != tid) { composer = TextFieldValue(""); sendError = null; multiQuote = emptyMap(); replyDraftId = 0; splitSel = null }
        load({ thread = it }, if (thread.data?.thread?.tid == tid) thread else Load()) { api ->
            api.thread(tid, page, when { unread -> "unread"; lastPage -> "last"; else -> null })
        }
    }

    fun loadProfile(uid: Int) {
        load({ profile = it }, Load()) { it.user(uid) }
        load({ rep = it }, Load()) { it.reputation(uid) }
    }

    // ---------------- yazma ----------------
    fun updateComposer(v: TextFieldValue) { composer = v }

    fun quote(username: String, message: String) {
        val add = com.yerel.forum.ui.screens.quoteFor(username, message)
        val t = composer.text.let { if (it.isNotBlank() && !it.endsWith("\n")) "$it\n" else it } + add
        composer = TextFieldValue(t, TextRange(t.length))
    }

    fun reply() {
        val api = api() ?: return
        val tp = thread.data ?: return
        val text = composer.text.trim()
        if (text.isEmpty()) return
        sending = true; sendError = null
        viewModelScope.launch {
            try {
                val p = api.reply(tp.thread.tid, text, composerHash, replyIcon, replyDraftId)
                composer = TextFieldValue(""); composerHash = newPostHash(); replyIcon = 0; replyDraftId = 0; multiQuote = emptyMap()
                sending = false
                if (p.pending) notice = "Mesajın moderatör onayına gönderildi; onaylanınca görünecek"
                else loadThread(tp.thread.tid, tp.pages, lastPage = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: AuthRequiredException) {
                sending = false; go(Screen.Login())
            } catch (e: Exception) {
                sending = false; sendError = e.niceMessage()
            }
        }
    }

    fun newThread(fid: Int, subject: String, message: String, poll: com.yerel.forum.data.PollDraft? = null, posthash: String = "",
                  prefix: Int = 0, icon: Int = 0, draftId: Int = 0) {
        val api = api() ?: return
        creating = true; createError = null
        viewModelScope.launch {
            try {
                val t = api.newThread(fid, subject.trim(), message.trim(), poll, posthash, prefix, icon, draftId)
                creating = false
                if (t.pending) { back(); notice = "Konun moderatör onayına gönderildi; onaylanınca görünecek" }
                else replace(Screen.Thread(t.tid))
            } catch (e: CancellationException) {
                throw e
            } catch (e: AuthRequiredException) {
                creating = false; go(Screen.Login())
            } catch (e: Exception) {
                creating = false; createError = e.niceMessage()
            }
        }
    }

    // ================= Parti 2: konu ve mesaj =================
    /** Mesaj ikonları (sunucudan; Node'da emoji, MyBB'de resim) */
    var icons by mutableStateOf<List<com.yerel.forum.data.PostIcon>>(emptyList()); private set
    var newThreadPrefixes by mutableStateOf<List<com.yerel.forum.data.Prefix>>(emptyList()); private set
    fun loadPrefixes(fid: Int) {
        val api = api() ?: return
        viewModelScope.launch {
            try { val (p, i) = api.prefixes(fid); newThreadPrefixes = p; if (i.isNotEmpty()) icons = i }
            catch (e: CancellationException) { throw e } catch (_: Exception) { }
        }
    }

    var replyIcon by mutableStateOf(0)
    var replyDraftId by mutableStateOf(0); private set

    /** Çoklu alıntı: pid → (yazar, mesaj) */
    var multiQuote by mutableStateOf<Map<Int, Pair<String, String>>>(emptyMap()); private set
    fun toggleMultiQuote(p: Post) {
        multiQuote = if (p.pid in multiQuote) multiQuote - p.pid else multiQuote + (p.pid to (p.username to p.message))
    }
    fun insertMultiQuote() {
        val add = multiQuote.toSortedMap().values.joinToString("") { (u, m) -> com.yerel.forum.ui.screens.quoteFor(u, m) }
        val t = composer.text.let { if (it.isNotBlank() && !it.endsWith("\n")) "$it\n" else it } + add
        composer = TextFieldValue(t, TextRange(t.length))
        multiQuote = emptyMap()
    }

    fun rateThread(tid: Int, rating: Int) = accAction("Puanın kaydedildi") { api ->
        val r = api.rate(tid, rating)
        thread.data?.let { d -> if (d.thread.tid == tid) thread = thread.copy(data = d.copy(thread = d.thread.copy(rating = r.rating, numratings = r.numratings, myRating = r.myRating))) }
    }

    fun setThreadPrefix(tid: Int, prefix: Int) = accAction("Ön ek güncellendi") { api ->
        val t = api.setPrefix(tid, prefix)
        thread.data?.let { d -> if (d.thread.tid == tid) thread = thread.copy(data = d.copy(thread = d.thread.copy(prefix = t.prefix))) }
    }

    fun markRead(fid: Int) = accAction(if (fid == 0) "Tüm forum okundu sayıldı" else "Forum okundu sayıldı") { api ->
        api.markRead(fid)
        if (fid == 0) loadIndex() else forum.data?.let { loadForum(it.fid, it.page) }
        latest = Load()
    }

    var latest by mutableStateOf(Load<com.yerel.forum.data.LatestPage>()); private set
    fun loadLatest(mode: String, page: Int) = load({ latest = it }, Load(latest.data)) { it.latest(mode, page) }

    var drafts by mutableStateOf(Load<List<com.yerel.forum.data.Draft>>()); private set
    fun loadDrafts() = load({ drafts = it }, Load(drafts.data)) { it.drafts() }

    /** Konu taslağı ekrana yüklenirken kullanılır */
    var openDraft by mutableStateOf<com.yerel.forum.data.Draft?>(null); private set
    fun consumeDraft() { openDraft = null }

    fun saveThreadDraft(d: com.yerel.forum.data.Draft, onSaved: (Int) -> Unit) = accAction("Taslak kaydedildi") { api ->
        onSaved(api.saveDraft(d).did)
    }
    fun saveReplyDraft() {
        val tp = thread.data ?: return
        if (composer.text.isBlank()) return
        accAction("Yanıt taslağı kaydedildi") { api ->
            replyDraftId = api.saveDraft(com.yerel.forum.data.Draft(replyDraftId, "reply", tp.thread.fid, tp.thread.tid, "", composer.text, replyIcon, 0, 0, "", "")).did
        }
    }
    fun deleteDraft(did: Int) = accAction("Taslak silindi") { api -> api.deleteDraft(did); drafts = Load(api.drafts()) }
    fun resumeDraft(d: com.yerel.forum.data.Draft) {
        if (d.type == "reply") {
            go(Screen.Thread(d.tid, lastPage = true))
            composer = TextFieldValue(d.message, TextRange(d.message.length)); replyIcon = d.icon; replyDraftId = d.did
        } else {
            openDraft = d
            go(Screen.NewThread(d.fid))
        }
    }

    var history by mutableStateOf(Load<com.yerel.forum.data.EditHistory>()); private set
    fun loadHistory(pid: Int) = load({ history = it }, Load()) { it.history(pid) }
    fun clearHistory() { history = Load() }

    fun reportPost(pid: Int, reason: String, onDone: () -> Unit) = accAction("Mesaj moderatörlere bildirildi") { api ->
        api.report(pid, reason.trim())
        thread.data?.let { d -> thread = thread.copy(data = d.copy(posts = d.posts.map { if (it.pid == pid) it.copy(reported = true) else it })) }
        onDone()
    }

    // ---------------- arama ----------------
    var search by mutableStateOf(Load<com.yerel.forum.data.ResultPage>()); private set
    var searchFilter by mutableStateOf(com.yerel.forum.data.SearchFilter()); private set
    val searchQuery get() = searchFilter.q

    fun doSearch(f: com.yerel.forum.data.SearchFilter) {
        searchFilter = f
        if (f.q.trim().length < 3 && f.author.isBlank()) { search = Load(error = "En az 3 karakter yaz ya da yazar seç"); return }
        load({ search = it }, Load()) { it.search(f.copy(q = f.q.trim(), author = f.author.trim())) }
    }
    fun doSearch(q: String) = doSearch(searchFilter.copy(q = q, page = 1))

    // ---------------- düzenle / sil / moderasyon ----------------
    var editing by mutableStateOf<Post?>(null); private set
    var editBusy by mutableStateOf(false); private set
    var editError by mutableStateOf<String?>(null); private set
    /** Konu ekranında kısa bilgi/hata mesajı */
    var notice by mutableStateOf<String?>(null); private set
    fun showNotice(s: String) { notice = s }
    /** Sitedeki bir resim bağlantısına dokunulunca uygulama içi görüntüleyici */
    var imageViewer by mutableStateOf<String?>(null); private set
    fun openImage(url: String) { imageViewer = url }
    fun closeImage() { imageViewer = null }
    var modBusy by mutableStateOf(false); private set

    fun clearNotice() { notice = null }

    fun startEdit(p: Post) { editing = p; editError = null; go(Screen.EditPost(p.pid)) }

    fun saveEdit(message: String, reason: String = "") {
        val api = api() ?: return
        val p = editing ?: return
        editBusy = true; editError = null
        viewModelScope.launch {
            try {
                api.editPost(p.pid, message.trim(), reason.trim())
                editBusy = false; editing = null
                back()
                loadThread(p.tid, thread.data?.page ?: 1)
                notice = "Mesaj güncellendi"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                editBusy = false; editError = e.niceMessage()
            }
        }
    }

    fun deletePost(p: Post, reason: String = "") {
        val api = api() ?: return
        modBusy = true
        viewModelScope.launch {
            try {
                val r = api.deletePost(p.pid, reason.trim())
                modBusy = false
                if (r.deletedThread) { replace(Screen.Forum(r.fid)); notice = "Konu silindi" }
                else { loadThread(p.tid, thread.data?.page ?: 1); notice = "Mesaj silindi" }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                modBusy = false; notice = e.niceMessage()
            }
        }
    }

    fun moderate(tid: Int, action: String, fid: Int = 0, into: String = "") {
        val api = api() ?: return
        modBusy = true
        viewModelScope.launch {
            try {
                val r = api.moderate(tid, action, fid, into.trim())
                modBusy = false
                when {
                    r.mergedInto > 0 -> { replace(Screen.Thread(r.mergedInto)); notice = "Konular birleştirildi" }
                    r.deletedThread -> { replace(Screen.Forum(r.fid)); notice = "Konu silindi (Moderatör Paneli → Silinenler'den geri alınabilir)" }
                    else -> {
                        loadThread(tid, thread.data?.page ?: 1)
                        notice = when (action) {
                            "stick" -> "Konu sabitlendi"; "unstick" -> "Sabitleme kaldırıldı"
                            "close" -> "Konu kilitlendi"; "open" -> "Konunun kilidi açıldı"; "move" -> "Konu taşındı"; else -> null
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                modBusy = false; notice = e.niceMessage()
            }
        }
    }

    // ---------------- anket / abonelik ----------------
    var voting by mutableStateOf(false); private set

    fun vote(tid: Int, options: List<Int>) {
        val api = api() ?: return
        voting = true
        viewModelScope.launch {
            try {
                val p = api.vote(tid, options)
                thread.data?.let { d -> if (d.thread.tid == tid) thread = thread.copy(data = d.copy(poll = p)) }
                notice = "Oyun kaydedildi"
            } catch (e: CancellationException) {
                throw e
            } catch (e: AuthRequiredException) {
                go(Screen.Login())
            } catch (e: Exception) {
                notice = e.niceMessage()
            } finally {
                voting = false
            }
        }
    }

    fun toggleSubscribe(tid: Int, on: Boolean) {
        val api = api() ?: return
        viewModelScope.launch {
            try {
                val now = api.subscribe(tid, on)
                thread.data?.let { d -> if (d.thread.tid == tid) thread = thread.copy(data = d.copy(thread = d.thread.copy(subscribed = now))) }
                notice = if (now) "Konuyu takip ediyorsun" else "Konu takibi bırakıldı"
            } catch (e: CancellationException) {
                throw e
            } catch (e: AuthRequiredException) {
                go(Screen.Login())
            } catch (e: Exception) {
                notice = e.niceMessage()
            }
        }
    }

    // ---------------- ForumFena M3 Zero: tepkiler, çözüldü, kaydedilenler ----------------
    /** Tepki ver; aynı tepkiye tekrar basınca kalkar. Ekranda hemen güncellenir, sunucu cevabıyla düzeltilir. */
    fun react(pid: Int, reaction: String) {
        val api = api() ?: run { go(Screen.Login()); return }
        if (me == null) { go(Screen.Login()); return }
        fun patch(r: Map<String, Int>, mine: String) {
            thread.data?.let { d -> thread = thread.copy(data = d.copy(posts = d.posts.map { p -> if (p.pid == pid) p.copy(reactions = r, myReaction = mine) else p })) }
        }
        val old = thread.data?.posts?.find { it.pid == pid } ?: return
        val r = old.reactions.toMutableMap()
        if (old.myReaction.isNotEmpty()) r[old.myReaction] = ((r[old.myReaction] ?: 1) - 1).coerceAtLeast(0)
        val mine = if (old.myReaction == reaction) "" else reaction
        if (mine.isNotEmpty()) r[mine] = (r[mine] ?: 0) + 1
        patch(r, mine)
        viewModelScope.launch {
            try { val (rr, mm) = api.react(pid, reaction); patch(rr, mm) }
            catch (e: CancellationException) { throw e }
            catch (e: AuthRequiredException) { patch(old.reactions, old.myReaction); go(Screen.Login()) }
            catch (e: Exception) { patch(old.reactions, old.myReaction); notice = e.niceMessage() }
        }
    }

    /** En iyi cevap olarak işaretle (pid=0 kaldırır) */
    fun solve(tid: Int, pid: Int) {
        val api = api() ?: return
        viewModelScope.launch {
            try {
                val now = api.solve(tid, pid)
                thread.data?.let { d -> if (d.thread.tid == tid) thread = thread.copy(data = d.copy(thread = d.thread.copy(solvedPid = now, solved = now > 0))) }
                notice = if (now > 0) "En iyi cevap seçildi, konu çözüldü" else "Çözüm işareti kaldırıldı"
            } catch (e: CancellationException) { throw e }
            catch (e: AuthRequiredException) { go(Screen.Login()) }
            catch (e: Exception) { notice = e.niceMessage() }
        }
    }

    fun toggleBookmark(tid: Int, on: Boolean) {
        val api = api() ?: return
        if (me == null) { go(Screen.Login()); return }
        viewModelScope.launch {
            try {
                val now = api.bookmark(tid, on)
                thread.data?.let { d -> if (d.thread.tid == tid) thread = thread.copy(data = d.copy(thread = d.thread.copy(bookmarked = now))) }
                notice = if (now) "Konu kaydedildi" else "Konu kaydedilenlerden çıkarıldı"
            } catch (e: CancellationException) { throw e }
            catch (e: AuthRequiredException) { go(Screen.Login()) }
            catch (e: Exception) { notice = e.niceMessage() }
        }
    }
    fun loadRules() = load({ rules = it; it.data?.let { d -> com.yerel.forum.data.RuleBook.rules = d.categories.flatMap { c -> c.second } } }, Load(rules.data)) { it.rules() }

    var bookmarks by mutableStateOf(Load<List<com.yerel.forum.data.LatestThread>>()); private set
    fun loadBookmarks() = load({ bookmarks = it }, Load(bookmarks.data)) { it.bookmarks() }

    var subscriptions by mutableStateOf(Load<List<com.yerel.forum.data.LatestThread>>()); private set
    fun loadSubscriptions() = load({ subscriptions = it }, Load(subscriptions.data)) { it.subscriptions() }

    // ---------------- bildirim merkezi ----------------
    var notices by mutableStateOf(Load<com.yerel.forum.data.NoticePage>()); private set
    var unreadNotices by mutableStateOf(0); private set

    /** Ana sayfa yüklenince rozet sayısını güncelle (giriş yapılmışsa) */
    fun refreshNoticeCount() {
        if (me == null) { unreadNotices = 0; return }
        val api = api() ?: return
        val since = settings.value?.noticeSeen?.takeIf { it > 0 } ?: (System.currentTimeMillis() - 3 * 86_400_000L)
        viewModelScope.launch {
            unreadNotices = try { api.notifications(since).items.size } catch (e: CancellationException) { throw e } catch (e: Exception) { unreadNotices }
        }
    }

    /** Bildirim merkezi: son 7 günü gösterir, açılınca "görüldü" sayılır */
    fun loadNotices() {
        val seenBefore = settings.value?.noticeSeen ?: 0L
        noticeSeenAt = seenBefore
        load({ l ->
            notices = l
            l.data?.let { d -> unreadNotices = 0; viewModelScope.launch { store.markNoticesSeen(d.now) } }
        }, Load(notices.data)) { it.notifications(System.currentTimeMillis() - 7 * 86_400_000L) }
    }

    /** Açılıştan önceki "son görülme" — yeni olanları vurgulamak için */
    var noticeSeenAt by mutableStateOf(0L); private set

    fun openNotice(n: com.yerel.forum.data.Notice) {
        when (n.type) {
            "pm" -> go(Screen.PmRead(n.pmid))
            "rep" -> me?.let { go(Screen.Profile(it.first)) }
            else -> go(Screen.Thread(n.tid, lastPage = true))
        }
    }

    /** Telefon bildirimine dokununca */
    fun openFromSystem(tid: Int, pmid: Int) {
        when {
            pmid > 0 -> go(Screen.PmRead(pmid))
            tid > 0 -> go(Screen.Thread(tid, lastPage = true))
        }
    }

    fun setPush(on: Boolean) { viewModelScope.launch { store.setPush(on) } }

    // ---------------- resim yükleme ----------------
    /** Yanıt kutusunun ek dosya anahtarı (MyBB posthash) — gönderilince yenilenir */
    var composerHash by mutableStateOf(newPostHash()); private set
    var uploading by mutableStateOf(false); private set

    fun upload(uri: android.net.Uri, posthash: String, onDone: (String) -> Unit) {
        val api = api() ?: return
        val ctx = getApplication<Application>()
        uploading = true
        viewModelScope.launch {
            try {
                val (bytes, mime, name) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { ImageShrinker.prepare(ctx, uri) }
                val r = api.upload(bytes, mime, name, posthash)
                onDone(r.bbcode)
                notice = "Resim eklendi"
            } catch (e: CancellationException) {
                throw e
            } catch (e: AuthRequiredException) {
                go(Screen.Login())
            } catch (e: Exception) {
                notice = e.niceMessage()
            } finally {
                uploading = false
            }
        }
    }

    // ================= Parti 1: hesap ve güvenlik =================
    /** Kayıt güvenlik sorusu */
    var captcha by mutableStateOf<com.yerel.forum.data.Captcha?>(null); private set
    fun loadCaptcha() {
        val api = api() ?: return
        viewModelScope.launch { captcha = try { api.captcha() } catch (e: CancellationException) { throw e } catch (e: Exception) { null } }
    }

    /** KP: arkadaş/engel listeleri, tercihler, e-posta durumu */
    var account by mutableStateOf<com.yerel.forum.data.AccountInfo?>(null); private set
    fun loadAccount() {
        if (me == null) { account = null; return }
        val api = api() ?: return
        viewModelScope.launch { account = try { api.account() } catch (e: CancellationException) { throw e } catch (e: Exception) { account } }
    }

    /** Hesap işlemleri için ortak çalıştırıcı: meşgul/hata durumu + başarı mesajı */
    var accBusy by mutableStateOf(false); private set
    var accError by mutableStateOf<String?>(null); private set
    fun clearAccError() { accError = null }
    private fun accAction(success: String?, block: suspend (ForumBackend) -> Unit) {
        val api = api() ?: return
        accBusy = true; accError = null
        viewModelScope.launch {
            try {
                block(api)
                if (success != null) notice = success
            } catch (e: CancellationException) {
                throw e
            } catch (e: AuthRequiredException) {
                go(Screen.Login())
            } catch (e: Exception) {
                accError = e.niceMessage()
            } finally {
                accBusy = false
            }
        }
    }

    fun changePassword(current: String, password: String, onDone: () -> Unit) = accAction("Şifren değiştirildi") { api ->
        val newToken = api.changePassword(current, password)
        if (newToken != null) store.replaceToken(newToken)
        onDone()
    }

    fun changeUsername(name: String, password: String) = accAction("Kullanıcı adın değiştirildi") { api ->
        val u = api.changeUsername(name, password)
        myProfile = u
        val s = settings.value
        if (s != null && s.isConfigured) s.session?.let { (tok, _) -> store.saveSession(s.baseUrl, com.yerel.forum.data.Session(tok, u)) }
        else demoMe = u.uid to u.username
    }

    fun uploadAvatar(uri: android.net.Uri) {
        val ctx = getApplication<Application>()
        accAction("Avatar güncellendi") { api ->
            val (bytes, mime, name) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { ImageShrinker.prepare(ctx, uri) }
            myProfile = api.uploadAvatar(bytes, mime, name)
        }
    }

    fun savePrefs(ppp: Int? = null, tpp: Int? = null, invisible: Boolean? = null) = accAction("Tercihler kaydedildi") { api ->
        api.savePrefs(ppp, tpp, invisible)
        account = api.account()
    }

    fun setBuddy(uid: Int, on: Boolean) = accAction(if (on) "Arkadaş listene eklendi" else "Arkadaş listenden çıkarıldı") { api ->
        api.setBuddy(uid, on); account = api.account()
    }

    fun setIgnore(uid: Int, on: Boolean) = accAction(if (on) "Engellendi: mesajları gizlenecek, sana ÖM gönderemeyecek" else "Engel kaldırıldı") { api ->
        api.setIgnore(uid, on); account = api.account()
        thread.data?.let { loadThread(it.thread.tid, it.page) }
    }

    fun sendVerify(email: String?) = accAction("Doğrulama kodu e-postana gönderildi") { api -> api.sendVerify(email?.trim()?.ifBlank { null }) }
    fun verify(code: String) = accAction("E-posta adresin doğrulandı") { api -> api.verify(code.trim()); account = api.account() }

    fun setRelativeDates(on: Boolean) { viewModelScope.launch { store.setRelativeDates(on) } }

    // ---- üyenin mesajları / konuları ----
    var userContent by mutableStateOf(Load<com.yerel.forum.data.ResultPage>()); private set
    fun loadUserContent(uid: Int, kind: String, page: Int) = load({ userContent = it }, Load()) { it.userContent(uid, kind, page) }

    // ---- şifremi unuttum ----
    var lostStep by mutableStateOf(0); private set          // 0: kullanıcı adı, 1: kod + yeni şifre
    var lostMessage by mutableStateOf<String?>(null); private set
    fun lostPassword(username: String) = accAction(null) { api ->
        lostMessage = api.lostPassword(username.trim()); lostStep = 1
    }
    fun resetPassword(username: String, code: String, password: String) {
        val s = settings.value ?: return
        accAction("Şifren sıfırlandı, giriş yapıldı") { api ->
            val session = api.resetPassword(username.trim(), code.trim(), password)
            if (s.isConfigured) store.saveSession(s.baseUrl, session)
            lostStep = 0; lostMessage = null
            resetTo(Screen.Index)
        }
    }
    fun resetLost() { lostStep = 0; lostMessage = null; accError = null }

    /** Resim dışı dosya yükle (pdf, zip, txt…): içerik olduğu gibi gönderilir */
    fun uploadFile(uri: android.net.Uri, posthash: String, onDone: (String) -> Unit) {
        val api = api() ?: return
        val ctx = getApplication<Application>()
        uploading = true
        viewModelScope.launch {
            try {
                val (bytes, mime, name) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val cr = ctx.contentResolver
                    var name = "dosya"; var size = -1L
                    cr.query(uri, null, null, null, null)?.use { c ->
                        if (c.moveToFirst()) {
                            val ni = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME); if (ni >= 0) name = c.getString(ni) ?: name
                            val si = c.getColumnIndex(android.provider.OpenableColumns.SIZE); if (si >= 0) size = c.getLong(si)
                        }
                    }
                    if (size > 10L * 1024 * 1024) throw java.io.IOException("Dosya en fazla 10 MB olabilir")
                    val b = cr.openInputStream(uri)?.use { it.readBytes() } ?: throw java.io.IOException("Dosya okunamadı")
                    if (b.size > 10 * 1024 * 1024) throw java.io.IOException("Dosya en fazla 10 MB olabilir")
                    Triple(b, cr.getType(uri) ?: "application/octet-stream", name)
                }
                val r = api.upload(bytes, mime, name, posthash)
                onDone(r.bbcode)
                notice = "$name eklendi"
            } catch (e: CancellationException) {
                throw e
            } catch (e: AuthRequiredException) {
                go(Screen.Login())
            } catch (e: Exception) {
                notice = e.niceMessage()
            } finally {
                uploading = false
            }
        }
    }

    // ---------------- üye listesi ----------------
    var members by mutableStateOf(Load<MemberPage>()); private set
    var memberSort by mutableStateOf("regdate"); private set
    var memberQuery by mutableStateOf(""); private set

    fun loadMembers(page: Int = 1, sort: String = memberSort, query: String = memberQuery) {
        memberSort = sort; memberQuery = query
        load({ members = it }, members) { it.members(page, sort, query.trim()) }
    }

    // ---------------- itibar ----------------
    var rep by mutableStateOf(Load<RepInfo>()); private set
    var repBusy by mutableStateOf(false); private set

    fun giveRep(uid: Int, value: Int, comment: String) {
        val api = api() ?: return
        repBusy = true
        viewModelScope.launch {
            try {
                api.giveRep(uid, value, comment.trim())
                repBusy = false
                notice = when { value > 0 -> "Olumlu itibar verildi"; value < 0 -> "Olumsuz itibar verildi"; else -> "İtibar geri alındı" }
                loadProfile(uid)
            } catch (e: CancellationException) {
                throw e
            } catch (e: AuthRequiredException) {
                repBusy = false; go(Screen.Login())
            } catch (e: Exception) {
                repBusy = false; notice = e.niceMessage()
            }
        }
    }

    // ---------------- özel mesajlar ----------------
    var pmList by mutableStateOf(Load<PmPage>()); private set
    var pmRead by mutableStateOf(Load<PrivateMessage>()); private set
    var pmBusy by mutableStateOf(false); private set
    var pmError by mutableStateOf<String?>(null); private set
    val unreadPms: Int get() = pmList.data?.unread ?: index.data?.unreadPms ?: 0

    fun loadPms(folder: Int, page: Int = 1) = load({ pmList = it }, Load(pmList.data?.takeIf { it.folder == folder })) { it.pms(folder, page) }
    fun loadPm(pmid: Int) = load({ pmRead = it }, Load()) { it.pm(pmid) }
    fun clearPmError() { pmError = null }

    fun sendPm(to: String, subject: String, message: String, receipt: Boolean = false, draftId: Int = 0, onSent: (() -> Unit)? = null) {
        val api = api() ?: return
        pmBusy = true; pmError = null
        viewModelScope.launch {
            try {
                api.sendPm(to.trim(), subject.trim(), message.trim(), receipt, draftId)
                pmBusy = false
                notice = "Mesaj gönderildi"
                if (onSent != null) onSent() else replace(Screen.PmList(2))
            } catch (e: CancellationException) {
                throw e
            } catch (e: AuthRequiredException) {
                pmBusy = false; go(Screen.Login())
            } catch (e: Exception) {
                pmBusy = false; pmError = e.niceMessage()
            }
        }
    }

    fun deletePm(pmid: Int, folder: Int) {
        val api = api() ?: return
        viewModelScope.launch {
            try {
                notice = if (api.deletePm(pmid)) "Mesaj Çöp Kutusu'na taşındı" else "Mesaj kalıcı olarak silindi"
                if (screen is Screen.PmRead) back()
                loadPms(folder)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                notice = e.niceMessage()
            }
        }
    }

    // ================= Parti 5: topluluk sayfaları =================
    var portal by mutableStateOf(Load<com.yerel.forum.data.PortalData>()); private set
    fun loadPortal() = load({ portal = it }, Load(portal.data)) { it.portal() }
    var calendar by mutableStateOf(Load<com.yerel.forum.data.CalendarMonth>()); private set
    fun loadCalendar(year: Int = 0, month: Int = 0) {
        val now = java.util.Calendar.getInstance()
        val y = if (year > 0) year else now.get(java.util.Calendar.YEAR)
        val m = if (month > 0) month else now.get(java.util.Calendar.MONTH) + 1
        load({ calendar = it }, Load(calendar.data)) { it.calendar(y, m) }
    }
    fun shiftMonth(delta: Int) {
        val c = calendar.data ?: return
        var y = c.year; var m = c.month + delta
        if (m < 1) { m = 12; y-- } else if (m > 12) { m = 1; y++ }
        loadCalendar(y, m)
    }
    var event by mutableStateOf(Load<com.yerel.forum.data.CalEvent>()); private set
    fun loadEvent(eid: Int) = load({ event = it }, Load()) { it.event(eid) }
    fun saveEvent(eid: Int, name: String, description: String, date: String, endDate: String, time: String, isPrivate: Boolean, onDone: () -> Unit) =
        accAction(if (eid > 0) "Etkinlik güncellendi" else "Etkinlik takvime eklendi") { api ->
            val e = api.saveEvent(eid, name.trim(), description.trim(), date.trim(), endDate.trim(), time.trim(), isPrivate)
            onDone()
            val parts = e.date.split("-").mapNotNull { it.toIntOrNull() }
            if (screen is Screen.Event) event = Load(api.event(e.eid))
            if (parts.size == 3) calendar = Load(api.calendar(parts[0], parts[1]))
        }
    fun deleteEvent(eid: Int) = accAction("Etkinlik silindi") { api ->
        api.deleteEvent(eid)
        if (screen is Screen.Event) back()
        calendar.data?.let { calendar = Load(api.calendar(it.year, it.month)) }
    }
    var team by mutableStateOf(Load<List<com.yerel.forum.data.TeamGroup>>()); private set
    fun loadTeam() = load({ team = it }, Load(team.data)) { it.team() }
    /** Lider tablosu: en çok mesaj yazanlar ve en yüksek itibarlılar */
    var leaderboard by mutableStateOf(Load<Pair<List<com.yerel.forum.data.User>, List<com.yerel.forum.data.User>>>()); private set
    fun loadLeaderboard() = load({ leaderboard = it }, Load(leaderboard.data)) { api ->
        api.members(1, "postnum", "").members.take(20) to api.members(1, "reputation", "").members.take(20)
    }
    var online by mutableStateOf(Load<com.yerel.forum.data.OnlineData>()); private set
    fun loadOnline() = load({ online = it }, Load(online.data)) { it.online() }

    // ================= Parti 4: yönetim paneli =================
    val isAdmin: Boolean get() = me != null && myProfile?.isAdmin == true
    var admin by mutableStateOf(Load<com.yerel.forum.data.AdminData>()); private set
    fun loadAdmin() = load({ admin = it }, Load(admin.data)) { it.admin() }
    private fun patchAdmin(f: (com.yerel.forum.data.AdminData) -> com.yerel.forum.data.AdminData) { admin.data?.let { admin = Load(f(it)) } }

    fun saveSettings(values: Map<String, Any?>) = accAction("Ayarlar kaydedildi") { api ->
        api.saveSettings(values); admin = Load(api.admin()); loadInfo()
    }
    fun addForum(type: String, name: String, description: String, pid: Int, onDone: () -> Unit = {}) =
        accAction(if (type == "c") "Kategori eklendi" else "Forum eklendi") { api ->
            val fs = api.addForum(type, name.trim(), description.trim(), pid); patchAdmin { it.copy(forums = fs) }; onDone(); index = Load()
        }
    fun forumAction(fid: Int, action: String, body: Map<String, Any?> = emptyMap(), onDone: () -> Unit = {}) =
        accAction(when (action) { "delete" -> "Forum silindi"; "perms" -> "Forum izinleri kaydedildi"; "edit" -> "Forum güncellendi"; else -> null }) { api ->
            val fs = api.forumAction(fid, action, body); patchAdmin { it.copy(forums = fs) }; onDone(); index = Load()
        }
    fun groupAction(gid: Int, action: String, body: Map<String, Any?> = emptyMap(), onDone: () -> Unit = {}) =
        accAction(when (action) { "create" -> "Grup eklendi"; "delete" -> "Grup silindi; üyeleri \"Üye\" grubuna alındı"; else -> "Grup kaydedildi" }) { api ->
            val gs = api.groupAction(gid, action, body); patchAdmin { it.copy(groups = gs) }; onDone()
        }
    fun setUserGroup(uid: Int, gid: Int, name: String) = accAction("Grubu değişti: $name") { api ->
        profile = Load(api.setUserGroup(uid, gid))
    }
    fun saveAnnouncement(aid: Int, fid: Int, subject: String, message: String, days: Int, onDone: () -> Unit) =
        accAction(if (aid > 0) "Duyuru güncellendi" else "Duyuru yayınlandı") { api ->
            val l = api.saveAnnouncement(aid, fid, subject.trim(), message.trim(), days); patchAdmin { it.copy(announcements = l) }; onDone()
        }
    fun deleteAnnouncement(aid: Int) = accAction("Duyuru silindi") { api ->
        val l = api.deleteAnnouncement(aid); patchAdmin { it.copy(announcements = l) }
    }
    fun badword(id: Int, find: String, replace: String, onDone: () -> Unit = {}) =
        accAction(if (find.isBlank()) "Kelime filtreden çıkarıldı" else "Kelime filtreye eklendi") { api ->
            val l = api.badword(id, find, replace); patchAdmin { it.copy(badwords = l) }; onDone()
        }
    var announcement by mutableStateOf(Load<com.yerel.forum.data.Announcement>()); private set
    fun loadAnnouncement(aid: Int) = load({ announcement = it }, Load()) { it.announcement(aid) }

    // ================= Parti 3: özel mesajlar ve moderasyon =================
    /** Giriş yapan üye moderatör mü (menüde Moderatör Paneli, forumda toplu seçim) */
    val isMod: Boolean get() = me != null && myProfile?.isMod == true

    fun movePm(pmid: Int, folder: Int, folderName: String) = accAction("Mesaj \"$folderName\" klasörüne taşındı") { api ->
        api.movePm(pmid, folder)
        if (screen is Screen.PmRead) back()
        (screen as? Screen.PmList)?.let { loadPms(it.folder) }
    }

    fun pmFolder(op: String, id: Int = 0, name: String = "", onDone: () -> Unit = {}) =
        accAction(when (op) { "create" -> "Klasör oluşturuldu"; "rename" -> "Klasör adı değiştirildi"; else -> "Klasör silindi; içindekiler Gelen Kutusu'na taşındı" }) { api ->
            api.pmFolder(op, id, name.trim())
            val cur = (screen as? Screen.PmList)?.folder ?: 1
            if (op == "delete" && cur == id) replace(Screen.PmList(1)) else loadPms(cur)
            onDone()
        }

    fun emptyPmTrash() = accAction("Çöp Kutusu boşaltıldı") { api -> api.emptyPmTrash(); loadPms(4) }

    fun savePmDraft(pmid: Int, to: String, subject: String, message: String, receipt: Boolean, onSaved: (Int) -> Unit) =
        accAction("Taslak kaydedildi") { api -> onSaved(api.savePmDraft(pmid, to.trim(), subject.trim(), message, receipt).pmid) }

    // ---- konu moderasyonu: böl ----
    /** Bölme modunda seçilen mesajlar (null = kapalı) */
    var splitSel by mutableStateOf<Set<Int>?>(null); private set
    fun startSplit() { splitSel = emptySet() }
    fun cancelSplit() { splitSel = null }
    fun toggleSplit(pid: Int) { splitSel = splitSel?.let { if (pid in it) it - pid else it + pid } }
    fun split(subject: String, fid: Int) {
        val tp = thread.data ?: return
        val pids = splitSel?.toList().orEmpty()
        accAction(null) { api ->
            val nt = api.splitThread(tp.thread.tid, pids, subject.trim(), fid)
            splitSel = null
            notice = "${pids.size} mesaj yeni konuya taşındı"
            replace(Screen.Thread(nt.tid))
        }
    }

    /** Taşıma/bölme için forum listesi (kategori hariç) */
    val forumChoices: List<Pair<Int, String>>
        get() = index.data?.categories.orEmpty().flatMap { c ->
            c.forums.flatMap { f -> listOf(f.fid to "${c.name} › ${f.name}") + f.subforums.map { s -> s.fid to "${c.name} › ${f.name} › ${s.name}" } }
        }
    fun ensureForums() { if (index.data == null && !index.loading) loadIndex() }

    // ---- forumda toplu moderasyon ----
    var bulkSel by mutableStateOf<Set<Int>?>(null); private set
    fun startBulk() { bulkSel = emptySet() }
    fun cancelBulk() { bulkSel = null }
    fun toggleBulk(tid: Int) { bulkSel = bulkSel?.let { if (tid in it) it - tid else it + tid } }
    fun bulk(action: String, fid: Int = 0) {
        val tids = bulkSel?.toList().orEmpty()
        if (tids.isEmpty()) return
        val f = forum.data ?: return
        accAction(null) { api ->
            val n = api.bulkModerate(tids, action, fid)
            bulkSel = null
            notice = "$n konu: " + when (action) {
                "stick" -> "sabitlendi"; "unstick" -> "sabitleme kaldırıldı"; "close" -> "kilitlendi"; "open" -> "kilidi açıldı"
                "move" -> "taşındı"; else -> "silindi (Moderatör Paneli → Silinenler'den geri alınabilir)"
            }
            loadForum(f.fid, f.page)
        }
    }

    // ---- moderatör paneli ----
    var modcp by mutableStateOf(Load<com.yerel.forum.data.ModCp>()); private set
    fun loadModCp(logPage: Int = 1) = load({ modcp = it }, Load(modcp.data)) { it.modcp(logPage) }
    fun closeReport(rid: Int) = accAction("Rapor kapatıldı") { api -> api.closeReport(rid); modcp = Load(api.modcp()) }
    fun modEntry(where: String, id: Int, action: String) = accAction(when (action) {
        "approve" -> "Onaylandı"; "delete" -> "Reddedildi (Silinenler'e taşındı)"; "restore" -> "Geri alındı"; else -> "Kalıcı olarak silindi"
    }) { api -> api.modEntry(where, id, action); modcp = Load(api.modcp()) }

    // ---- uyarı ve yasak ----
    var warnInfo by mutableStateOf(Load<com.yerel.forum.data.WarnInfo>()); private set
    fun loadWarnings(uid: Int) {
        if (me == null) { warnInfo = Load(); return }
        load({ warnInfo = it }, Load()) { it.warnings(uid) }
    }
    fun warn(uid: Int, points: Int, reason: String, days: Int, pid: Int = 0, onDone: () -> Unit) = accAction(null) { api ->
        val r = api.warn(uid, points, reason.trim(), days, pid)
        notice = "Uyarı verildi · seviye %${r.percent.toInt()}" + if (r.autoBanned) " · üye 7 gün yasaklandı" else ""
        onDone()
        if (screen is Screen.Profile) { loadProfile(uid); loadWarnings(uid) }
    }
    fun revokeWarning(uid: Int, wid: Int, reason: String) = accAction("Uyarı geri alındı") { api ->
        api.revokeWarning(wid, reason.trim()); warnInfo = Load(api.warnings(uid))
    }
    fun setBan(uid: Int, on: Boolean, days: Int = 0, reason: String = "", onDone: () -> Unit = {}) =
        accAction(if (on) "Üye yasaklandı" else "Yasak kaldırıldı") { api ->
            profile = Load(api.setBan(uid, on, days, reason.trim()))
            onDone()
            if (screen is Screen.Profile) loadWarnings(uid)
            if (screen == Screen.ModCP) modcp = Load(api.modcp())
        }

    // ---------------- kullanıcı kontrol paneli ----------------
    var ucpBusy by mutableStateOf(false); private set
    var ucpError by mutableStateOf<String?>(null); private set
    var myProfile by mutableStateOf<User?>(null); private set

    fun loadMyProfile() {
        val uid = me?.first ?: return
        val api = api() ?: return
        viewModelScope.launch {
            myProfile = try { api.user(uid) } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
        }
    }

    fun saveProfile(signature: String, avatar: String, customTitle: String? = null, profile: com.yerel.forum.data.ProfileFields? = null) {
        val api = api() ?: return
        ucpBusy = true; ucpError = null
        viewModelScope.launch {
            try {
                myProfile = api.updateProfile(signature, avatar.trim(), customTitle?.trim(), profile)
                ucpBusy = false
                notice = "Profil güncellendi"
            } catch (e: CancellationException) {
                throw e
            } catch (e: AuthRequiredException) {
                ucpBusy = false; go(Screen.Login())
            } catch (e: Exception) {
                ucpBusy = false; ucpError = e.niceMessage()
            }
        }
    }

    // ---------------- üyelik ----------------
    fun login(username: String, password: String) = auth { it.login(username.trim(), password) }
    fun register(username: String, password: String, email: String, captchaId: String = "", captchaAnswer: String = "") =
        auth { it.register(username.trim(), password, email.trim(), captchaId, captchaAnswer) }

    private fun auth(block: suspend (ForumBackend) -> Session) {
        val api = api() ?: return
        val s = settings.value ?: return
        authBusy = true; authError = null
        viewModelScope.launch {
            try {
                val session = block(api)
                if (s.isConfigured) store.saveSession(s.baseUrl, session)
                else demoMe = session.user.uid to session.user.username
                authBusy = false
                myProfile = null; modcp = Load(); bulkSel = null; splitSel = null
                back()
                when (val cur = screen) {
                    Screen.Index -> loadIndex()
                    is Screen.Thread -> loadThread(cur.tid, thread.data?.page ?: 1)
                    else -> Unit
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                authBusy = false; authError = e.niceMessage()
            }
        }
    }

    fun clearAuthError() { authError = null }

    fun logout() {
        val s = settings.value ?: return
        if (s.isConfigured) viewModelScope.launch { store.saveSession(s.baseUrl, null) }
        else { demo.logout(); demoMe = null }
        myProfile = null; modcp = Load(); warnInfo = Load(); bulkSel = null; splitSel = null; admin = Load()
        resetTo(Screen.Index)
    }

    // ---------------- ayarlar ----------------
    fun saveAndTest(address: String, https: Boolean) {
        test = TestResult.Running
        val probe = AppSettings(address = address, https = https)
        viewModelScope.launch {
            store.saveServer(address, https)
            test = try {
                TestResult.Ok(ForumApi(probe.baseUrl, null).info(), probe.baseUrl)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Sadece alan adı yazıldıysa (forumfena.com) MyBB köprüsünü de dene: forumfena.com/yerelforum-api.php
                val clean = address.trim().trimEnd('/')
                val alt = if (!clean.endsWith(".php", true)) AppSettings(address = "$clean/yerelforum-api.php", https = https) else null
                val altOk = alt?.let { a ->
                    try { ForumApi(a.baseUrl, null).info() } catch (c: CancellationException) { throw c } catch (_: Exception) { null }
                }
                if (alt != null && altOk != null) {
                    store.saveServer(alt.address, https)
                    TestResult.Ok(altOk, alt.baseUrl)
                } else TestResult.Fail(e.niceMessage(), probe.baseUrl)
            }
        }
    }

    fun clearTest() { test = null }

    /** Gelişmiş ayarlar (sunucu adresi, demo) — Ayarlar'da sürüm satırına 7 kez dokununca açılır */
    var devMode by mutableStateOf(false); private set
    private var devTaps = 0
    fun tapVersion() { if (++devTaps >= 7 && !devMode) { devMode = true; notice = "Gelişmiş ayarlar açıldı" } }

    fun useDemo() {
        test = null
        viewModelScope.launch { store.saveServer("", settings.value?.https ?: false) }
    }

    fun setLook(theme: AppTheme, dynamic: Boolean) { viewModelScope.launch { store.saveLook(theme, dynamic) } }
    fun setBubble(on: Boolean) { viewModelScope.launch { store.saveBubble(on) } }
    fun setHaptics(on: Boolean) { viewModelScope.launch { store.saveHaptics(on) } }
    fun setSitePalette(on: Boolean) { viewModelScope.launch { store.saveSitePalette(on) } }
    fun setBackground(mode: String, bump: Boolean = false) { viewModelScope.launch { store.saveBackground(mode, bump) } }
    fun setFena(accent: com.yerel.forum.data.Accent, dark: Boolean) { viewModelScope.launch { store.saveFena(accent, dark) } }

    // ---------------- uygulama içi güncelleme ----------------
    fun checkUpdate(silent: Boolean = false) {
        if (update is UpdateState.Checking) return
        if (!silent) update = UpdateState.Checking
        viewModelScope.launch {
            update = try {
                Updater.check()?.let { UpdateState.Available(it) } ?: if (silent) UpdateState.Idle else UpdateState.UpToDate
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (silent) UpdateState.Idle else UpdateState.Error(e.niceMessage())
            }
        }
    }

    /** Uygulama içinde indir → izin gerekiyorsa izin ekranı → sistemin kurulum ekranı. Uygulamayı silmeye gerek yok. */
    fun installUpdate() {
        val info = when (val u = update) {
            is UpdateState.Available -> u.info
            is UpdateState.Error -> return checkUpdate()
            is UpdateState.NeedPermission -> { Updater.openInstallPermission(getApplication()); return }
            else -> return
        }
        val ctx = getApplication<android.app.Application>()
        update = UpdateState.Downloading(info, 0f)
        viewModelScope.launch {
            try {
                val f = Updater.download(ctx, info) { p -> update = UpdateState.Downloading(info, p) }
                if (Updater.canInstall(ctx)) { update = UpdateState.Ready(info, f); Updater.launchInstaller(ctx, f) }
                else { update = UpdateState.NeedPermission(info, f); Updater.openInstallPermission(ctx) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                update = UpdateState.Error("Güncelleme indirilemedi: ${e.niceMessage()}")
            }
        }
    }

    /** İzin ekranından dönünce (ya da "Kur" düğmesiyle) kurulumu başlat */
    fun continueInstall() {
        val ctx = getApplication<android.app.Application>()
        when (val u = update) {
            is UpdateState.NeedPermission -> if (Updater.canInstall(ctx)) { update = UpdateState.Ready(u.info, u.file); Updater.launchInstaller(ctx, u.file) }
            is UpdateState.Ready -> if (u.file.exists()) Updater.launchInstaller(ctx, u.file) else update = UpdateState.Available(u.info)
            else -> Unit
        }
    }

    // init en sonda: tüm durum alanları önce oluşturulsun
    init {
        checkUpdate(silent = true)
        // Sunucu değişince her şeyi sıfırla ve ana sayfaya dön
        viewModelScope.launch {
            settings.filterNotNull().map { it.baseUrl }.distinctUntilChanged().collect {
                info = null; index = Load(); forum = Load(); thread = Load(); profile = Load()
                members = Load(); pmList = Load(); pmRead = Load(); rep = Load(); myProfile = null
                notices = Load(); subscriptions = Load(); unreadNotices = 0
                account = null; captcha = null; userContent = Load()
                latest = Load(); drafts = Load(); icons = emptyList(); multiQuote = emptyMap()
                modcp = Load(); warnInfo = Load(); splitSel = null; bulkSel = null; admin = Load(); announcement = Load()
                portal = Load(); calendar = Load(); event = Load(); team = Load(); online = Load()
                composer = TextFieldValue("")
                if (screen != Screen.Settings) resetTo(Screen.Index) else loadIndex()
                loadInfo()
            }
        }
    }
}

/** MyBB posthash biçiminde 32 haneli rastgele anahtar */
fun newPostHash(): String = java.util.UUID.randomUUID().toString().replace("-", "")

fun Exception.niceMessage(): String = when (this) {
    is java.net.UnknownHostException -> "Domain bulunamadı. Adresi kontrol et."
    is java.net.ConnectException -> "Sunucuya bağlanılamadı. Sunucu açık mı, aynı ağda mısın?"
    is java.net.SocketTimeoutException -> "Sunucu yanıt vermedi (zaman aşımı)."
    is javax.net.ssl.SSLException -> "HTTPS hatası. Sunucu HTTPS desteklemiyorsa ayarlardan kapat."
    is java.net.MalformedURLException -> "Adres geçersiz."
    is org.json.JSONException -> "Bu adres bir Yerel Forum / MyBB köprüsü gibi görünmüyor."
    is java.io.IOException -> if (message?.contains("(404)") == true)
        "Bu adreste forum bulunamadı (404). Adresi ve portu kontrol et." else message ?: "Bağlantı hatası"
    else -> message ?: "Bilinmeyen hata"
}
