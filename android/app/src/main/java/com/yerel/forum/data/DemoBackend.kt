package com.yerel.forum.data

import kotlinx.coroutines.delay
import java.io.IOException

/**
 * Sahte MyBB forumu: sunucu adresi girilmemişken uygulama bununla çalışır.
 * Her şey bellekte; uygulama kapanınca sıfırlanır. Giriş: herhangi bir ad + en az 1 karakter şifre.
 */
class DemoBackend(private val cacheDir: java.io.File? = null) : ForumBackend {

    private val min = 60_000L
    private val hour = 60 * min
    private val day = 24 * hour
    private fun ago(ms: Long) = System.currentTimeMillis() - ms

    // ---- üyeler ----
    private data class U(val uid: Int, var name: String, var group: Int, val reg: Long, var last: Long,
                         var sig: String = "", var avatar: String = "",
                         var title: String = "", var profile: ProfileFields = ProfileFields(),
                         val buddies: MutableSet<Int> = mutableSetOf(), val ignored: MutableSet<Int> = mutableSetOf(),
                         var invisible: Boolean = false, var ppp: Int = 20, var tpp: Int = 20,
                         var pw: String? = null, var nameChanged: Long = 0)

    private val users = mutableListOf(
        U(1, "admin", 4, ago(400 * day), ago(5 * min), sig = "[b]Forum Yönetimi[/b] · Kurallar için [i]Duyurular[/i] forumuna bakın."),
        U(2, "deniz", 3, ago(300 * day), ago(2 * hour), sig = "Linux, Kotlin ve kahve ☕"),
        U(3, "mert", 2, ago(120 * day), ago(8 * min), sig = "[color=#1E88E5]Bir gün herkes Android kullanacak[/color] :)"),
        U(4, "ayse", 2, ago(90 * day), ago(1 * day)),
        U(5, "kaan", 2, ago(30 * day), ago(3 * hour)),
        U(6, "ece", 2, ago(6 * day), ago(12 * min)),
    )

    private data class F(val fid: Int, var pid: Int, val cat: Boolean, var name: String, var desc: String, var order: Int = fid,
                         var modposts: Boolean = false, var modthreads: Boolean = false,
                         val perms: MutableMap<Int, MutableMap<String, Boolean>> = mutableMapOf())

    private val forums = mutableListOf(
        F(1, 0, true, "Genel", ""),
        F(2, 1, false, "Duyurular", "Forumla ilgili duyurular ve kurallar."),
        F(3, 1, false, "Sohbet", "Her konudan serbest sohbet."),
        F(4, 0, true, "Teknoloji", ""),
        F(5, 4, false, "Donanım & Yazılım", "Bilgisayar, telefon, uygulamalar."),
        F(6, 5, false, "Android", "Android cihazlar, ROM'lar ve uygulamalar."),
        F(7, 4, false, "Web & Programlama", "PHP, MyBB, JavaScript, Kotlin…"),
        F(8, 0, true, "Eğlence", ""),
        F(9, 8, false, "Oyunlar", "Turnuvalar, takım arama, oyun sohbeti."),
        F(10, 8, false, "Pazar Yeri", "Al-sat-takas ilanları."),
    )

    private data class T(val tid: Int, var fid: Int, var subject: String, val uid: Int,
                         var views: Int, var sticky: Boolean = false, var closed: Boolean = false, var prefix: Int = 0)

    private data class P(val pid: Int, var tid: Int, val uid: Int, var message: String, val date: Long,
                         var editDate: Long = 0, var editUser: String? = null, var icon: Int = 0, var reason: String = "",
                         val history: MutableList<HistEntry> = mutableListOf())

    // ---- Parti 2 verileri ----
    private val prefixList = listOf(Prefix(1, "Soru", "#1E88E5"), Prefix(2, "Çözüldü", "#2E9E4A"), Prefix(3, "Rehber", "#8E24AA"), Prefix(4, "Duyuru", "#CC0000"))
    private fun prefixesFor(fid: Int) = prefixList.filter { it.id != 4 || fid == 2 }
    private val iconList = listOf("💡", "❓", "❗", "😀", "😢", "😡", "👍", "👎", "❤️", "🔥").mapIndexed { i, e -> PostIcon(i + 1, e, null) }
    private val ratings = mutableMapOf<Int, MutableMap<Int, Int>>(6 to mutableMapOf(2 to 5, 4 to 4, 6 to 5), 10 to mutableMapOf(4 to 4))
    private val drafts = mutableListOf<Draft>()
    private var nextDraft = 1
    private val reads = mutableMapOf<Int, MutableMap<Int, Long>>()      // uid → (tid → zaman)
    private var readAllAt = 0L
    private val reported = mutableSetOf<Pair<Int, Int>>()                // (uid, pid)
    private fun readTime(tid: Int): Long = me?.let { m -> maxOf(reads[m.uid]?.get(tid) ?: 0L, readAllAt, m.reg) } ?: Long.MAX_VALUE

    private val threads = mutableListOf(
        T(1, 2, "Forum kuralları — okumadan konu açmayın", 1, 812, sticky = true, closed = true),
        T(2, 2, "Mobil uygulamamız yayında! 📱", 1, 455, sticky = true),
        T(3, 3, "Kendinizi tanıtın", 1, 320),
        T(4, 3, "Bu akşam ne izliyorsunuz?", 4, 87),
        T(5, 6, "Android 16'ya geçen var mı?", 3, 140),
        T(6, 6, "Xiaomi'de bildirimler gecikiyor (çözüm)", 5, 210),
        T(7, 7, "MyBB'ye eklenti yazmak için kaynak önerisi", 2, 66),
        T(8, 9, "Cuma akşamı LAN turnuvası 🎮", 6, 98),
        T(9, 10, "Satılık: mekanik klavye (az kullanılmış)", 5, 54),
        T(10, 5, "Eski laptopu sunucu yaptım, tavsiye?", 2, 175),
    )

    private var nextPid = 1
    private fun p(tid: Int, uid: Int, msg: String, ms: Long) = P(nextPid++, tid, uid, msg, ago(ms))

    private val posts = mutableListOf(
        p(1, 1, "[b]Forum kuralları[/b]\n\n[list]\n[*]Saygılı olun, hakaret yok.\n[*]Konuyu doğru foruma açın.\n[*]Reklam ve spam yasak.\n[*]Kişisel bilgilerinizi paylaşmayın.\n[/list]\n\nKurallara uymayanlar [color=#CC0000][b]uyarı[/b][/color] alır.", 60 * day),
        p(2, 1, "Forumumuzun Android uygulaması hazır! 🎉\n\nKonuları okuyabilir, yanıt yazabilir, [i]BBCode[/i] kullanabilirsiniz.\n\nŞu an [b]demo modundasınız[/b]: buradaki her şey sahte ve sadece bu cihazda. Gerçek foruma bağlanmak için [u]Ayarlar[/u]'dan sunucu adresini girin.", 2 * day),
        p(2, 3, "Eline sağlık, tema çok iyi olmuş 👍", 1 * day),
        p(2, 6, "Bildirim gelecek mi ileride?", 20 * hour),
        p(2, 1, "[quote=\"ece\"]Bildirim gelecek mi ileride?[/quote]\nPlanlarda var 🙂", 18 * hour),
        p(3, 1, "Yeni üyeler buraya kendini tanıtabilir. 👋", 50 * day),
        p(3, 6, "Merhaba ben Ece, oyun ve Android meraklısıyım.", 5 * day),
        p(3, 5, "Selam! Kaan, İstanbul. Yazılımla uğraşıyorum.", 25 * day),
        p(4, 4, "Film önerisi olan? Bilim kurgu olursa süper.", 9 * hour),
        p(4, 3, "Interstellar'ı tekrar izlemeyi düşünüyorum.", 7 * hour),
        p(5, 3, "Güncelleme geldi, kuran var mı? Pil ömrü nasıl?", 6 * hour),
        p(5, 5, "Ben kurdum, şu ana kadar sorun yok. Animasyonlar daha akıcı.", 4 * hour),
        p(5, 6, "[quote=\"kaan\"]Animasyonlar daha akıcı.[/quote]\nBende de öyle, ama bir iki uygulama çöktü 😅", 30 * min),
        p(6, 5, "MIUI/HyperOS pil tasarrufu bildirimleri geciktiriyor.\n\n[b]Çözüm:[/b]\n[list]\n[*]Ayarlar → Uygulamalar → uygulamayı seç\n[*]Pil tasarrufu → [i]Kısıtlama yok[/i]\n[*]Otomatik başlatmayı aç\n[/list]", 3 * day),
        p(6, 2, "Teşekkürler, sabitlenmeye değer bir konu. 👍", 2 * day),
        p(7, 2, "MyBB 1.8 için eklenti yazmak istiyorum. Hook sistemi için iyi bir kaynak var mı?\n\n[code]\$plugins->add_hook('index_start', 'benim_fonksiyonum');[/code]", 10 * day),
        p(7, 1, "Resmi dökümantasyon iyi bir başlangıç: [url=https://docs.mybb.com]docs.mybb.com[/url]", 9 * day),
        p(8, 6, "8 kişi olursak iki takım kurarız. Saat 21:00'de başlayalım mı?", 2 * hour),
        p(8, 3, "Ben varım!", 90 * min),
        p(8, 5, "Kulaklığımı getiririm, ben de varım.", 15 * min),
        p(9, 5, "Kırmızı switch, Türkçe Q dizilim. Kutusu duruyor. Fiyatta anlaşırız.", 26 * hour),
        p(10, 2, "Eski bir laptopu 7/24 açık bırakıp forum sunucusu yaptım. Güç tüketimi için ne önerirsiniz?", 4 * day),
        p(10, 4, "BIOS'ta şarj sınırı varsa %60'a çek, pil şişmesin.", 4 * day - 2 * hour),
        p(10, 5, "Ekranı kapattır, güç planını [i]tasarruf[/i] yap. Ciddi fark ediyor.", 3 * day),
    )

    private data class R(val uid: Int, val from: Int, val value: Int, val comment: String, val date: Long)
    private val reps = mutableListOf(
        R(2, 1, 1, "Sunucu konusunda çok yardımcı oldu", ago(20 * day)),
        R(2, 3, 1, "Teşekkürler!", ago(10 * day)),
        R(5, 4, 1, "Xiaomi çözümü işe yaradı", ago(2 * day)),
        R(3, 6, 1, "", ago(1 * day)),
    )

    private data class M(val pmid: Int, val owner: Int, var folder: Int, val from: Int, val to: Int,
                         val subject: String, val message: String, val date: Long, var read: Boolean,
                         val toids: List<Int> = listOf(to), val receipt: Boolean = false, val readBy: MutableMap<Int, Long> = mutableMapOf(),
                         val draftTo: String = "", val sentId: Int = 0)
    private var nextPm = 1
    private val pmsList = mutableListOf<M>()

    // ---- anketler ve abonelikler ----
    private data class PollD(val tid: Int, val question: String, val options: List<String>, val multiple: Boolean,
                             val votes: MutableList<Pair<Int, Int>> = mutableListOf())   // (uid, seçenek)
    private val polls = mutableMapOf(
        8 to PollD(8, "Turnuva hangi gün olsun?", listOf("Cuma 21:00", "Cumartesi 20:00", "Pazar 15:00"), false,
            mutableListOf(6 to 0, 3 to 0, 5 to 1, 4 to 0)),
        4 to PollD(4, "En sevdiğin tür?", listOf("Bilim kurgu", "Komedi", "Korku", "Belgesel"), true,
            mutableListOf(4 to 0, 4 to 3, 3 to 0, 6 to 1)),
    )
    private val subs = mutableSetOf<Pair<Int, Int>>()   // (uid, tid)
    // ForumFena M3 Zero: tepkiler (pid → uid → tür), çözümler (tid → pid), kaydedilenler (uid, tid)
    private val reacts = mutableMapOf<Int, MutableMap<Int, String>>(
        1 to mutableMapOf(2 to "like", 3 to "love", 4 to "fire"),
        2 to mutableMapOf(1 to "idea", 3 to "like"),
        3 to mutableMapOf(2 to "haha"),
    )
    private val solutions = mutableMapOf<Int, Int>()
    private val bookmarks = mutableListOf<Pair<Int, Int>>()
    private fun reactOut(pid: Int): Pair<Map<String, Int>, String> {
        val m = reacts[pid].orEmpty()
        return listOf("like", "fire", "love", "idea", "haha").associateWith { k -> m.values.count { it == k } } to (me?.let { m[it.uid] } ?: "")
    }

    private var me: U? = null
    private val perPage = 20

    // ---- yardımcılar ----
    private suspend fun lag() = delay(200)

    private fun userOut(u: U, full: Boolean = false): User {
        val postnum = posts.count { it.uid == u.uid }
        val g = groupOf(u)
        val (title, stars) = when {
            g.isAdmin -> g.name to 5
            g.isMod -> g.name to 4
            g.gid != 2 -> g.name to 2
            else -> when {
                postnum >= 100 -> "Kıdemli Üye" to 4
                postnum >= 50 -> "Aktif Üye" to 3
                postnum >= 3 -> "Üye" to 2
                else -> "Yeni Üye" to 1
            }
        }
        val (gname, gcolor) = (g.name to g.color.ifBlank { null }).let { if (isBanned(u.uid)) "Yasaklı" to "#777777" else it }
        return User(u.uid, u.name, u.title.ifBlank { title }, stars, postnum, u.reg, gname, gcolor,
            threadnum = if (full) threads.count { it.uid == u.uid } else 0,
            lastactive = if (u.invisible) 0 else u.last,
            online = !u.invisible && System.currentTimeMillis() - u.last < 15 * min, isMod = u.isModU,
            avatar = u.avatar, signature = u.sig, reputation = reps.filter { it.uid == u.uid }.sumOf { it.value },
            profile = u.profile, banned = isBanned(u.uid), bannedUntil = bans[u.uid]?.until ?: 0, isAdmin = u.isAdminU, gid = u.group)
    }

    private fun userBy(uid: Int) = users.first { it.uid == uid }

    private fun T.out(): ForumThread {
        val ps = posts.filter { it.tid == tid }
        val last = ps.maxByOrNull { it.date }
        val rs = ratings[tid].orEmpty()
        val first = ps.minByOrNull { it.date }
        return ForumThread(tid, fid, filt(subject), uid, userBy(uid).name, ps.minOf { it.date }, ps.size - 1, views, sticky, closed,
            ThreadLast(last?.uid ?: uid, last?.let { userBy(it.uid).name } ?: "", last?.date ?: 0),
            prefix = prefixList.find { it.id == prefix }, icon = first?.icon ?: 0,
            rating = if (rs.isEmpty()) 0.0 else Math.round(rs.values.average() * 10) / 10.0, numratings = rs.size,
            unread = me != null && last != null && last.uid != me?.uid && last.date > readTime(tid),
            solved = solutions.containsKey(tid))
    }

    private fun descendants(fid: Int): List<Int> = forums.filter { it.pid == fid }.flatMap { listOf(it.fid) + descendants(it.fid) }

    private fun F.out(): Forum {
        val fids = listOf(fid) + descendants(fid)
        val ts = threads.filter { it.fid in fids }
        val tids = ts.map { it.tid }.toSet()
        val ps = posts.filter { it.tid in tids }
        val last = ps.maxByOrNull { it.date }
        val lt = last?.let { l -> threads.first { it.tid == l.tid } }
        return Forum(fid, name, desc, ts.size, ps.size,
            last?.let { LastPost(lt!!.tid, lt.subject, it.uid, userBy(it.uid).name, it.date) },
            kids(fid).map { ForumRef(it.fid, it.name) },
            unread = ts.any { it.out().unread })
    }

    private fun crumb(fid: Int): List<ForumRef> {
        val out = mutableListOf<ForumRef>()
        var f = forums.find { it.fid == fid }
        while (f != null) { out.add(0, ForumRef(f.fid, f.name)); f = forums.find { it.fid == f!!.pid } }
        return out
    }

    private fun requireMe(): U {
        val m = me ?: throw AuthRequiredException("Bu işlem için giriş yapmalısın")
        if (isBanned(m.uid)) { me = null; throw AuthRequiredException("Hesabın yasaklandı") }
        return m
    }

    // ---- API ----
    override suspend fun info(): ServerInfo { lag(); return ServerInfo(boardName, "demo", registration, null, closed = boardClosed,
        closedMessage = if (boardClosed) closedMessage else "") }

    override suspend fun index(): BoardIndex {
        lag()
        checkOpen()
        me?.let { it.last = System.currentTimeMillis() }
        val now = System.currentTimeMillis()
        return BoardIndex(
            categories = kids(0).filter { it.cat }.map { c -> Category(c.fid, c.name, kids(c.fid).map { it.out() }) },
            announcements = annsFor(0),
            birthdays = birthdaysToday(), guests = 3, mostOnline = mostOnline.first,
            stats = Stats(users.size, threads.size, posts.size, users.maxByOrNull { it.reg }?.let { ForumRef(it.uid, it.name) }),
            online = users.filter { now - it.last < 15 * min && (!it.invisible || it == me) }.map { userOut(it) },
            onlineBuddies = me?.let { m -> users.filter { it.uid in m.buddies && !it.invisible && now - it.last < 15 * min }.map { userOut(it) } } ?: emptyList(),
            unreadPms = me?.let { m -> pmsList.count { it.owner == m.uid && it.folder !in 2..4 && !it.read } } ?: 0,
            icons = iconList,
            latest = threads.filter { canSee(me, it.fid) }.map { it.out() }.sortedByDescending { it.lastpost.dateline }.take(5)
                .map { t -> LatestThread(t, forums.first { it.fid == t.fid }.name) },
        )
    }

    override suspend fun forum(fid: Int, page: Int, prefix: Int, sort: String, order: String, datecut: Int): ForumPage {
        lag()
        checkOpen()
        val f = forums.find { it.fid == fid && !it.cat } ?: throw IOException("Forum bulunamadı")
        here("Forumu görüntülüyor: ${f.name}", "forum", fid)
        if (!canSee(me, fid)) throw if (me == null) AuthRequiredException("Bu forumu görmek için giriş yapmalısın") else IOException("Bu forumu görme iznin yok")
        // MyBB forumdisplay sıralaması: önce sabitler, sonra seçilen ölçüte göre
        val key: (ForumThread) -> Comparable<*> = when (sort) {
            "subject" -> { t -> t.subject.lowercase(java.util.Locale("tr")) }
            "replies" -> { t -> t.replies }; "views" -> { t -> t.views }
            "starter" -> { t -> t.username.lowercase(java.util.Locale("tr")) }; "started" -> { t -> t.dateline }
            "rating" -> { t -> t.rating }; else -> { t -> t.lastpost.dateline }
        }
        val cmp = compareBy<ForumThread>(key)
        val cutAt = if (datecut > 0) System.currentTimeMillis() - datecut * 86_400_000L else 0L
        val list = threads.filter { it.fid == fid && (prefix == 0 || it.prefix == prefix) }.map { it.out() }
            .filter { it.lastpost.dateline >= cutAt }
            .sortedWith(compareByDescending<ForumThread> { it.sticky }.then(if (order == "asc") cmp else cmp.reversed()))
        val size = me?.tpp ?: perPage
        val pages = maxOf(1, (list.size + size - 1) / size)
        val p = page.coerceIn(1, pages)
        return ForumPage(fid, f.name, f.desc, crumb(fid), kids(fid).map { it.out() },
            list.drop((p - 1) * size).take(size), p, pages, prefixesFor(fid), annsFor(fid), me == null || canDo(me, "canPostThreads", fid),
            rules = if (fid == forums.firstOrNull { !it.cat }?.fid) "Forum Kuralları" to
                "1. Konu açmadan önce arama yap.\n2. Başlıklar konuyu anlatsın.\n3. Saygılı ol, kişisel saldırı yok.\n4. Reklam ve spam yasaktır." else null,
            subscribed = me?.let { (it.uid to fid) in forumSubs } ?: false)
    }

    // ---------- MyBB: forum aboneliği, önceki/sonraki konu, kimler yazdı, not defteri ----------
    private val forumSubs = mutableSetOf<Pair<Int, Int>>()
    private val notepads = mutableMapOf<Int, String>()

    override suspend fun subscribeForum(fid: Int, on: Boolean): Boolean {
        lag(); val u = requireMe()
        if (on) forumSubs.add(u.uid to fid) else forumSubs.remove(u.uid to fid)
        return on
    }
    override suspend fun forumSubscriptions(): List<Forum> {
        lag(); val u = requireMe()
        return forums.filter { (u.uid to it.fid) in forumSubs }.map { it.out() }
    }
    override suspend fun nearThread(tid: Int, next: Boolean): Int {
        lag()
        val t = threads.find { it.tid == tid } ?: throw IOException("Konu bulunamadı")
        val lp = { x: T -> posts.filter { it.tid == x.tid }.maxOfOrNull { it.date } ?: 0L }
        val cur = lp(t)
        val same = threads.filter { it.fid == t.fid && it.tid != t.tid }
        val r = if (next) same.filter { lp(it) > cur }.minByOrNull { lp(it) } else same.filter { lp(it) < cur }.maxByOrNull { lp(it) }
        return r?.tid ?: 0
    }
    override suspend fun whoPosted(tid: Int): WhoPosted {
        lag()
        val ps = posts.filter { it.tid == tid }
        val users = ps.groupingBy { it.uid }.eachCount().entries.sortedByDescending { it.value }.map { userOut(userBy(it.key)) to it.value }
        return WhoPosted(users, ps.size)
    }
    override suspend fun notepad(): String { lag(); return notepads[requireMe().uid].orEmpty() }
    override suspend fun saveNotepad(text: String): String { lag(); val u = requireMe(); notepads[u.uid] = text.take(10000); return notepads[u.uid]!! }

    override suspend fun thread(tid: Int, page: Int, goto: String?): ThreadPage {
        lag()
        checkOpen()
        val t = threads.find { it.tid == tid } ?: throw IOException("Konu bulunamadı")
        if (!canSee(me, t.fid)) throw if (me == null) AuthRequiredException("Bu konuyu görmek için giriş yapmalısın") else IOException("Bu konuyu görme iznin yok")
        t.views++
        here("Konuyu okuyor: ${t.subject}", "thread", tid)
        val all = posts.filter { it.tid == tid }.sortedBy { it.date }
        val size = me?.ppp ?: perPage
        val pages = maxOf(1, (all.size + size - 1) / size)
        var focus = 0
        var pg = page
        if (goto == "unread" && me != null) {
            val rt = readTime(tid)
            val i = all.indexOfFirst { it.date > rt }.let { if (it < 0) all.lastIndex else it }
            pg = i / size + 1; focus = all.getOrNull(i)?.pid ?: 0
        } else if (goto == "last") { pg = pages; focus = all.lastOrNull()?.pid ?: 0 }
        val p = pg.coerceIn(1, pages)
        val mod = me?.isModU == true
        val out = all.drop((p - 1) * size).take(size).map {
            val u = userBy(it.uid)
            Post(it.pid, it.tid, u.uid, u.name, filt(it.message), it.date, userOut(u),
                canEdit = me != null && (me?.uid == it.uid || mod), editdateline = it.editDate, edituser = it.editUser,
                ignored = me?.ignored?.contains(it.uid) == true, icon = it.icon, editreason = it.reason,
                hasHistory = it.history.isNotEmpty() && me != null && (me?.uid == it.uid || mod),
                reported = me?.let { m -> (m.uid to it.pid) in reported } == true,
                reactions = reactOut(it.pid).first, myReaction = reactOut(it.pid).second)
        }
        val shown = all.drop((p - 1) * size).take(size)
        val before = t.out()
        me?.let { m -> shown.lastOrNull()?.let { reads.getOrPut(m.uid) { mutableMapOf() }[tid] = maxOf(reads[m.uid]?.get(tid) ?: 0L, it.date) } }
        return ThreadPage(
            before.copy(canModerate = mod, canReply = me != null && (!t.closed || mod) && canDo(me, "canPostReplies", t.fid), subscribed = me?.let { (it.uid to tid) in subs } ?: false,
                myRating = me?.let { m -> ratings[tid]?.get(m.uid) } ?: 0, canEditPrefix = me != null && (me?.uid == t.uid || mod),
                prefixes = prefixesFor(t.fid), solvedPid = solutions[tid] ?: 0, canSolve = me != null && (me?.uid == t.uid || mod),
                bookmarked = me?.let { (it.uid to tid) in bookmarks } ?: false),
            crumb(t.fid), out, p, pages, pollOut(t), focus,
            viewers = listOfNotNull(me?.let { userOut(it) }) + users.filter { it.uid != me?.uid && it.uid % 3 == tid % 3 }.take(2).map { userOut(it) },
            guestViewers = (tid % 3),
            similar = if (p == 1) similarTo(t) else emptyList(),
        )
    }

    /** MyBB "Benzer Konular": başlıktaki 4+ harfli kelimeler */
    private fun similarTo(t: T): List<LatestThread> {
        val tr = java.util.Locale("tr")
        val words = t.subject.lowercase(tr).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 4 }
        if (words.isEmpty()) return emptyList()
        return threads.filter { it.tid != t.tid && canSee(me, it.fid) }
            .map { x -> x to words.count { x.subject.lowercase(tr).contains(it) } }.filter { it.second > 0 }
            .sortedByDescending { it.second }.take(5).map { (x, _) -> LatestThread(x.out(), forums.first { it.fid == x.fid }.name) }
    }

    override suspend fun newThread(fid: Int, subject: String, message: String, poll: PollDraft?, posthash: String,
                                   prefix: Int, icon: Int, draftId: Int): ForumThread {
        lag()
        val u = requireMe()
        if (!canSee(u, fid) || !canDo(u, "canPostThreads", fid)) throw IOException("Bu foruma konu açma iznin yok")
        if (subject.trim().length < 3) throw IOException("Konu başlığı en az 3 karakter olmalı")
        if (message.trim().length < minMsg) throw IOException("Mesaj en az $minMsg karakter olmalı")
        val opts = poll?.options?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
        if (poll != null && poll.question.isNotBlank()) {
            if (poll.question.trim().length < 3) throw IOException("Anket sorusu en az 3 karakter olmalı")
            if (opts.size < 2) throw IOException("Ankette en az 2 seçenek olmalı")
        }
        if (prefix != 0 && prefixesFor(fid).none { it.id == prefix }) throw IOException("Bu forumda bu ön ek kullanılamaz")
        val t = T((threads.maxOf { it.tid }) + 1, fid, subject.trim(), u.uid, 0, prefix = prefix)
        val first = P(nextPid++, t.tid, u.uid, message.trim(), System.currentTimeMillis(), icon = icon)
        if (draftId > 0) drafts.removeAll { it.did == draftId }
        if (!u.isModU && (warnPoints(u.uid) >= 5 || forumF(fid)?.let { it.modposts || it.modthreads } == true)) {
            queue.add(Entry(nextEntry++, "thread", t, listOf(first), t.tid, "", "", first.date))
            return ForumThread(t.tid, fid, t.subject, u.uid, u.name, first.date, 0, 0, false, false, ThreadLast(u.uid, u.name, first.date), pending = true)
        }
        threads.add(t)
        posts.add(first)
        if (poll != null && poll.question.isNotBlank()) polls[t.tid] = PollD(t.tid, poll.question.trim(), opts.take(20), poll.multiple)
        subs.add(u.uid to t.tid)
        return t.out()
    }

    private fun pollOut(t: T): Poll? {
        val pl = polls[t.tid] ?: return null
        val counts = pl.options.indices.map { i -> pl.votes.count { it.second == i } }
        return Poll(t.tid, pl.question, pl.options, counts, pl.votes.map { it.first }.toSet().size, pl.multiple, t.closed,
            me?.let { m -> pl.votes.filter { it.first == m.uid }.map { it.second } } ?: emptyList())
    }

    override suspend fun vote(tid: Int, options: List<Int>): Poll {
        lag()
        val u = requireMe()
        val t = threads.find { it.tid == tid } ?: throw IOException("Konu bulunamadı")
        val pl = polls[tid] ?: throw IOException("Bu konuda anket yok")
        if (t.closed) throw IOException("Anket kapalı")
        if (pl.votes.any { it.first == u.uid }) throw IOException("Bu ankette zaten oy kullandın")
        var sel = options.distinct().filter { it in pl.options.indices }
        if (sel.isEmpty()) throw IOException("Bir seçenek seç")
        if (!pl.multiple) sel = sel.take(1)
        sel.forEach { pl.votes.add(u.uid to it) }
        return pollOut(t)!!
    }

    override suspend fun subscribe(tid: Int, on: Boolean): Boolean {
        lag()
        val u = requireMe()
        if (on) subs.add(u.uid to tid) else subs.remove(u.uid to tid)
        return on
    }

    override suspend fun react(pid: Int, reaction: String): Pair<Map<String, Int>, String> {
        lag()
        val u = requireMe()
        if (reaction !in listOf("like", "fire", "love", "idea", "haha")) throw IOException("Geçersiz tepki")
        if (posts.none { it.pid == pid }) throw IOException("Mesaj bulunamadı")
        val m = reacts.getOrPut(pid) { mutableMapOf() }
        if (m[u.uid] == reaction) m.remove(u.uid) else m[u.uid] = reaction
        return reactOut(pid)
    }

    override suspend fun solve(tid: Int, pid: Int): Int {
        lag()
        val u = requireMe()
        val t = threads.find { it.tid == tid } ?: throw IOException("Konu bulunamadı")
        if (u.uid != t.uid && !u.isModU) throw IOException("Sadece konu sahibi ve moderatörler çözüm seçebilir")
        if (pid > 0 && posts.none { it.pid == pid && it.tid == tid }) throw IOException("Bu mesaj bu konuya ait değil")
        if (pid > 0) solutions[tid] = pid else solutions.remove(tid)
        return pid
    }

    override suspend fun bookmark(tid: Int, on: Boolean): Boolean {
        lag()
        val u = requireMe()
        bookmarks.remove(u.uid to tid)
        if (on) bookmarks.add(0, u.uid to tid)
        return on
    }

    override suspend fun rules(): RulesData {
        lag()
        fun r(rid: Int, code: String, t: String, b: String, sev: String, cat: String) = SiteRule(rid, rid, code, t, b, sev, cat)
        return RulesData(true, listOf(
            "Genel Kurallar" to listOf(
                r(1, "1.1", "Saygılı ol", "Hakaret, küfür ve kişisel saldırı yasaktır.", "critical", "Genel Kurallar"),
                r(2, "1.2", "Doğru bölüme yaz", "Konunu ilgili foruma aç, gerekirse önce **ara**.", "important", "Genel Kurallar"),
                r(3, "1.3", "Açıklayıcı başlık", "Başlık konuyu anlatsın; \"yardım!!!\" gibi başlıklar kapatılır.", "info", "Genel Kurallar")),
            "Paylaşım Kuralları" to listOf(
                r(4, "2.1", "Reklam ve spam", "İzinsiz reklam, tekrar eden mesaj ve yönlendirme bağlantıları yasaktır.", "critical", "Paylaşım Kuralları"),
                r(5, "2.2", "Kaynak göster", "Alıntı yaptığın içeriğin kaynağını belirt.", "info", "Paylaşım Kuralları")),
        ))
    }

    override suspend fun bookmarks(): List<LatestThread> {
        lag()
        val u = requireMe()
        return bookmarks.filter { it.first == u.uid }.mapNotNull { b -> threads.find { it.tid == b.second } }
            .map { it.out() }.map { t -> LatestThread(t, forums.first { it.fid == t.fid }.name) }
    }

    override suspend fun subscriptions(): List<LatestThread> {
        lag()
        val u = requireMe()
        return threads.filter { (u.uid to it.tid) in subs }.map { it.out() }.sortedByDescending { it.lastpost.dateline }
            .map { t -> LatestThread(t, forums.first { it.fid == t.fid }.name) }
    }

    override suspend fun notifications(since: Long): NoticePage {
        lag()
        val u = requireMe()
        val items = mutableListOf<Notice>()
        val fresh = posts.filter { it.date > since && it.uid != u.uid }
        fresh.filter { (u.uid to it.tid) in subs }.groupBy { it.tid }.forEach { (tid, ps) ->
            val x = ps.maxBy { it.date }; val t = threads.first { it.tid == tid }
            val who = userBy(x.uid).name
            items += Notice("reply", "r${x.pid}", tid, x.pid, 0, x.uid, x.date, t.subject,
                if (ps.size > 1) "$who ve ${ps.size - 1} kişi daha yanıt yazdı" else "$who yanıt yazdı")
        }
        val q = Regex("""\[quote=["']?${Regex.escape(u.name)}["' \]]""", RegexOption.IGNORE_CASE)
        fresh.filter { q.containsMatchIn(it.message) }.forEach { x ->
            val t = threads.first { it.tid == x.tid }
            items += Notice("quote", "q${x.pid}", x.tid, x.pid, 0, x.uid, x.date, t.subject, "${userBy(x.uid).name} seni alıntıladı")
        }
        pmsList.filter { it.owner == u.uid && it.folder == 1 && !it.read && it.date > since }.forEach {
            items += Notice("pm", "p${it.pmid}", 0, 0, it.pmid, it.from, it.date, it.subject, "${userBy(it.from).name} sana özel mesaj gönderdi")
        }
        reps.filter { it.uid == u.uid && it.date > since }.forEach {
            items += Notice("rep", "e${it.from}_${it.date}", 0, 0, 0, it.from, it.date, if (it.value > 0) "Olumlu itibar" else "Olumsuz itibar",
                "${userBy(it.from).name}: ${it.comment.ifBlank { if (it.value > 0) "+1" else "-1" }}")
        }
        return NoticePage(System.currentTimeMillis(), items.sortedByDescending { it.dateline }.take(50))
    }

    /** Demo: resim cihazın önbelleğine yazılır, file:// adresiyle gösterilir */
    override suspend fun upload(bytes: ByteArray, mime: String, filename: String, posthash: String): UploadResult {
        lag()
        requireMe()
        val dir = java.io.File(cacheDir ?: throw IOException("Demo modunda yükleme yapılamadı"), "demo-uploads").apply { mkdirs() }
        if (!mime.startsWith("image/")) {
            val safe = filename.replace(Regex("[^\\p{L}\\p{N}._ -]"), "_").takeLast(80)
            val f = java.io.File(dir, "${System.currentTimeMillis()}_$safe").apply { writeBytes(bytes) }
            val kb = maxOf(1, bytes.size / 1024)
            return UploadResult(f.toURI().toString(), "[url=${f.toURI()}]📎 $safe ($kb KB)[/url]", false)
        }
        val ext = when (mime) { "image/png" -> "png"; "image/gif" -> "gif"; "image/webp" -> "webp"; else -> "jpg" }
        val f = java.io.File(dir, "img_${System.currentTimeMillis()}.$ext").apply { writeBytes(bytes) }
        val url = f.toURI().toString()
        return UploadResult(url, "[img]$url[/img]")
    }

    override suspend fun reply(tid: Int, message: String, posthash: String, icon: Int, draftId: Int): Post {
        lag()
        val u = requireMe()
        val t = threads.find { it.tid == tid } ?: throw IOException("Konu bulunamadı")
        if (t.closed && !u.isModU) throw IOException("Bu konu kilitli")
        if (!canSee(u, t.fid) || !canDo(u, "canPostReplies", t.fid)) throw IOException("Bu konuya yanıt verme iznin yok")
        if (message.trim().length < minMsg) throw IOException("Mesaj en az $minMsg karakter olmalı")
        val p = P(nextPid++, tid, u.uid, message.trim(), System.currentTimeMillis(), icon = icon)
        if (draftId > 0) drafts.removeAll { it.did == draftId }
        if (!u.isModU && (warnPoints(u.uid) >= 5 || forumF(t.fid)?.modposts == true)) {
            queue.add(Entry(nextEntry++, "post", null, listOf(p), tid, "", "", p.date))
            return Post(p.pid, tid, u.uid, u.name, p.message, p.date, userOut(u), pending = true)
        }
        posts.add(p)
        subs.add(u.uid to tid)
        // Demo: abone olduğun konuya biri yanıt yazmış gibi yap (bildirim denemesi için)
        if (u.uid != 3) posts.add(P(nextPid++, tid, 3, "[quote=\"${u.name}\"]${message.trim().take(120)}[/quote]\nKatılıyorum! (demo otomatik yanıt) :)", System.currentTimeMillis() + 2000))
        return Post(p.pid, tid, u.uid, u.name, p.message, p.date, userOut(u))
    }

    override suspend fun login(username: String, password: String): Session {
        lag()
        if (username.isBlank() || password.isEmpty()) throw IOException("Kullanıcı adı ve şifre gir")
        val u = users.find { it.name.equals(username.trim(), true) }
            ?: U(users.maxOf { it.uid } + 1, username.trim(), 2, System.currentTimeMillis(), System.currentTimeMillis()).also { users.add(it) }
        if (u.pw != null && u.pw != password) throw IOException("Kullanıcı adı veya şifre hatalı")
        if (isBanned(u.uid)) bans[u.uid]!!.let { b ->
            throw IOException("Bu hesap yasaklandı: ${b.reason}" + if (b.until > 0) " (bitiş: ${java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale("tr")).format(java.util.Date(b.until))})" else " (süresiz)")
        }
        u.last = System.currentTimeMillis()
        me = u
        if (u.uid != 1 && pmsList.none { it.owner == u.uid }) {
            pmsList.add(M(nextPm++, u.uid, 1, 1, u.uid, "Hoş geldin ${u.name}! 👋",
                "Merhaba [b]${u.name}[/b],\n\nForumumuza hoş geldin. Kuralları okumayı unutma :)\n\nBu bir [i]özel mesaj[/i]; yanıtlayabilirsin.", System.currentTimeMillis(), false))
        }
        return Session("demo-${u.uid}", userOut(u, true))
    }

    override suspend fun register(username: String, password: String, email: String, captchaId: String, captchaAnswer: String): Session {
        lag()
        if (captchaId.isNotEmpty() && (captchaId != lastCaptcha.first || captchaAnswer.trim() != lastCaptcha.second.toString()))
            throw IOException("Güvenlik sorusunun cevabı yanlış")
        if (!registration) throw IOException("Şu an yeni üye alınmıyor")
        if (users.any { it.name.equals(username.trim(), true) }) throw IOException("Bu kullanıcı adı alınmış")
        if (password.length < 6) throw IOException("Şifre en az 6 karakter olmalı")
        val s = login(username, password)
        me?.pw = password
        return s
    }

    // ---- Parti 1: hesap ve güvenlik (demo) ----
    private var lastCaptcha = "" to 0
    override suspend fun captcha(): Captcha {
        val a = (2..9).random(); val b = (2..9).random()
        lastCaptcha = java.util.UUID.randomUUID().toString() to a + b
        return Captcha(lastCaptcha.first, "$a + $b = ?")
    }

    override suspend fun changePassword(current: String, password: String): String? {
        lag()
        val u = requireMe()
        if (u.pw != null && u.pw != current) throw IOException("Mevcut şifre yanlış")
        if (password.length < 6) throw IOException("Yeni şifre en az 6 karakter olmalı")
        u.pw = password
        return null
    }

    override suspend fun changeUsername(username: String, password: String): User {
        lag()
        val u = requireMe()
        if (u.pw != null && u.pw != password) throw IOException("Şifre yanlış")
        val n = username.trim()
        if (!Regex("^[\\p{L}\\p{N}_.-]{3,20}$").matches(n)) throw IOException("Kullanıcı adı 3-20 karakter; harf, rakam, _ . - olabilir")
        if (users.any { it !== u && it.name.equals(n, true) }) throw IOException("Bu kullanıcı adı alınmış")
        if (!u.isModU && System.currentTimeMillis() - u.nameChanged < (nameDays ?: 30) * day) throw IOException("Kullanıcı adını ${nameDays ?: 30} günde bir değiştirebilirsin")
        u.name = n; u.nameChanged = System.currentTimeMillis()
        return userOut(u, true)
    }

    override suspend fun uploadAvatar(bytes: ByteArray, mime: String, filename: String): User {
        val r = upload(bytes, mime, filename, "")
        val u = requireMe()
        u.avatar = r.url
        return userOut(u, true)
    }

    override suspend fun savePrefs(ppp: Int?, tpp: Int?, invisible: Boolean?) {
        lag()
        val u = requireMe()
        val ok = setOf(10, 15, 20, 25, 30, 50)
        if (ppp != null) { if (ppp !in ok) throw IOException("Geçersiz sayfa boyutu"); u.ppp = ppp }
        if (tpp != null) { if (tpp !in ok) throw IOException("Geçersiz sayfa boyutu"); u.tpp = tpp }
        if (invisible != null) u.invisible = invisible
    }

    override suspend fun account(): AccountInfo {
        lag()
        val u = requireMe()
        return AccountInfo(users.filter { it.uid in u.buddies }.map { userOut(it, true) }, users.filter { it.uid in u.ignored }.map { userOut(it, true) },
            u.ppp, u.tpp, u.invisible, true, "")
    }

    override suspend fun setBuddy(uid: Int, on: Boolean) {
        lag(); val u = requireMe()
        if (uid == u.uid) throw IOException("Kendini ekleyemezsin")
        if (on) { u.buddies += uid; u.ignored -= uid } else u.buddies -= uid
    }

    override suspend fun setIgnore(uid: Int, on: Boolean) {
        lag(); val u = requireMe()
        if (uid == u.uid) throw IOException("Kendini engelleyemezsin")
        if (on) { u.ignored += uid; u.buddies -= uid } else u.ignored -= uid
    }

    override suspend fun userContent(uid: Int, kind: String, page: Int): ResultPage {
        lag()
        val u = users.find { it.uid == uid } ?: throw IOException("Üye bulunamadı")
        fun plain(s: String) = s.replace(Regex("""\[[^\]]*\]"""), "").take(160)
        val list = if (kind == "threads") threads.filter { it.uid == uid }.map { t ->
            val first = posts.filter { it.tid == t.tid }.minBy { it.date }
            SearchResult(t.tid, first.pid, t.subject, t.fid, forums.first { it.fid == t.fid }.name, uid, u.name, first.date, plain(first.message))
        } else posts.filter { it.uid == uid }.map { x ->
            val t = threads.first { it.tid == x.tid }
            SearchResult(t.tid, x.pid, t.subject, t.fid, forums.first { it.fid == t.fid }.name, uid, u.name, x.date, plain(x.message))
        }
        return ResultPage(list.sortedByDescending { it.dateline }, 1, 1, list.size)
    }

    override suspend fun sendVerify(email: String?): String = throw IOException("Demo modunda e-posta yok")
    override suspend fun verify(code: String) = throw IOException("Demo modunda e-posta yok")
    override suspend fun lostPassword(username: String): String = throw IOException("Demo modunda e-posta yok; herhangi bir şifreyle giriş yapabilirsin")
    override suspend fun resetPassword(username: String, code: String, password: String): Session = throw IOException("Demo modunda e-posta yok")

    override suspend fun user(uid: Int): User { lag(); return userOut(users.find { it.uid == uid } ?: throw IOException("Üye bulunamadı"), true) }

    override suspend fun search(filter: SearchFilter): ResultPage {
        lag()
        val q = filter.q.trim().lowercase()
        if (q.length < 3 && filter.author.isBlank()) throw IOException("Arama en az 3 karakter olmalı (ya da yazar seç)")
        val author = if (filter.author.isBlank()) null else users.find { it.name.equals(filter.author.trim(), true) }
            ?: throw IOException("Bu kullanıcı adında üye yok")
        val fids = if (filter.fid > 0) (listOf(filter.fid) + descendants(filter.fid)).toSet() else null
        val since = if (filter.days > 0) System.currentTimeMillis() - filter.days * day else 0L
        val list = threads.sortedByDescending { it.tid }.mapNotNull { t ->
            if (fids != null && t.fid !in fids) return@mapNotNull null
            if (!canSee(me, t.fid)) return@mapNotNull null
            val ps = posts.filter { it.tid == t.tid && it.date >= since && (author == null || it.uid == author.uid) }.sortedBy { it.date }
            if (ps.isEmpty()) return@mapNotNull null
            val hit = when {
                q.isEmpty() -> ps.first()
                t.subject.lowercase().contains(q) -> ps.first()
                filter.titlesOnly -> null
                else -> ps.firstOrNull { it.message.lowercase().contains(q) }
            } ?: return@mapNotNull null
            val plain = hit.message.replace(Regex("""\[[^\]]*\]"""), "")
            val i = if (q.isEmpty()) 0 else plain.lowercase().indexOf(q).coerceAtLeast(0)
            val start = (i - 40).coerceAtLeast(0)
            SearchResult(t.tid, hit.pid, t.subject, t.fid, forums.first { it.fid == t.fid }.name, hit.uid, userBy(hit.uid).name,
                hit.date, (if (start > 0) "…" else "") + plain.drop(start).take(160), posts.count { it.tid == t.tid } - 1,
                prefixList.find { it.id == t.prefix })
        }.let { if (filter.sort == "replies") it.sortedByDescending { r -> r.replies } else it }
        return ResultPage(list, 1, 1, list.size)
    }

    private fun canTouch(p: P): U {
        val u = requireMe()
        if (p.uid != u.uid && !u.isModU) throw IOException("Bu mesajı değiştirme iznin yok")
        return u
    }

    override suspend fun editPost(pid: Int, message: String, reason: String): Post {
        lag()
        val p = posts.find { it.pid == pid } ?: throw IOException("Mesaj bulunamadı")
        val u = canTouch(p)
        if (message.trim().length < 2) throw IOException("Mesaj çok kısa")
        if (message.trim() != p.message) p.history.add(0, HistEntry(p.message, if (p.editDate > 0) p.editDate else p.date,
            p.editUser ?: userBy(p.uid).name, p.reason))
        p.message = message.trim(); p.editDate = System.currentTimeMillis(); p.editUser = u.name; p.reason = reason.trim().take(150)
        val a = userBy(p.uid)
        return Post(p.pid, p.tid, a.uid, a.name, p.message, p.date, userOut(a), true, p.editDate, p.editUser, editreason = p.reason)
    }

    // ---- Parti 2 (demo) ----
    override suspend fun prefixes(fid: Int) = prefixesFor(fid) to iconList

    override suspend fun setPrefix(tid: Int, prefix: Int): ForumThread {
        lag()
        val u = requireMe()
        val t = threads.find { it.tid == tid } ?: throw IOException("Konu bulunamadı")
        if (t.uid != u.uid && !u.isModU) throw IOException("Bu konunun ön ekini değiştiremezsin")
        if (prefix != 0 && prefixesFor(t.fid).none { it.id == prefix }) throw IOException("Bu forumda bu ön ek kullanılamaz")
        t.prefix = prefix
        return t.out()
    }

    override suspend fun rate(tid: Int, rating: Int): RatingResult {
        lag()
        val u = requireMe()
        val t = threads.find { it.tid == tid } ?: throw IOException("Konu bulunamadı")
        if (rating !in 1..5) throw IOException("Puan 1 ile 5 arasında olmalı")
        if (t.uid == u.uid) throw IOException("Kendi konunu puanlayamazsın")
        val rs = ratings.getOrPut(tid) { mutableMapOf() }
        if (u.uid in rs) throw IOException("Bu konuyu zaten puanladın")
        rs[u.uid] = rating
        return RatingResult(Math.round(rs.values.average() * 10) / 10.0, rs.size, rating)
    }

    override suspend fun markRead(fid: Int) {
        lag()
        val u = requireMe()
        val now = System.currentTimeMillis() + 5000
        if (fid == 0) readAllAt = now
        else { val fids = (listOf(fid) + descendants(fid)).toSet(); threads.filter { it.fid in fids }.forEach { reads.getOrPut(u.uid) { mutableMapOf() }[it.tid] = now } }
    }

    override suspend fun latest(mode: String, page: Int): LatestPage {
        lag()
        if (mode == "new") requireMe()
        val list = threads.filter { canSee(me, it.fid) }.map { it.out() }.filter { if (mode == "new") it.unread else it.lastpost.dateline > System.currentTimeMillis() - day }
            .sortedByDescending { it.lastpost.dateline }.map { t -> LatestThread(t, forums.first { it.fid == t.fid }.name) }
        return LatestPage(list, 1, 1, list.size)
    }

    override suspend fun drafts(): List<Draft> { lag(); val u = requireMe(); return drafts.filter { it.did > 0 && draftOwner[it.did] == u.uid }.sortedByDescending { it.dateline } }
    private val draftOwner = mutableMapOf<Int, Int>()

    override suspend fun saveDraft(d: Draft): Draft {
        lag()
        val u = requireMe()
        if (d.message.isBlank() && d.subject.isBlank()) throw IOException("Boş taslak kaydedilemez")
        val did = if (d.did > 0 && draftOwner[d.did] == u.uid) d.did else nextDraft++
        drafts.removeAll { it.did == did }
        val saved = d.copy(did = did, dateline = System.currentTimeMillis(),
            forumName = forums.find { it.fid == d.fid }?.name ?: "", threadSubject = threads.find { it.tid == d.tid }?.subject ?: "")
        drafts.add(saved); draftOwner[did] = u.uid
        return saved
    }

    override suspend fun deleteDraft(did: Int) { lag(); val u = requireMe(); if (draftOwner[did] == u.uid) drafts.removeAll { it.did == did } }

    override suspend fun history(pid: Int): EditHistory {
        lag()
        val p = posts.find { it.pid == pid } ?: throw IOException("Mesaj bulunamadı")
        canTouch(p)
        return EditHistory(HistEntry(p.message, if (p.editDate > 0) p.editDate else p.date, p.editUser ?: userBy(p.uid).name, p.reason), p.history)
    }

    override suspend fun report(pid: Int, reason: String) {
        lag()
        val u = requireMe()
        val p = posts.find { it.pid == pid } ?: throw IOException("Mesaj bulunamadı")
        if (p.uid == u.uid) throw IOException("Kendi mesajını bildiremezsin")
        if (reason.trim().length < 3) throw IOException("Bildirme nedenini yaz")
        if (!reported.add(u.uid to pid)) throw IOException("Bu mesajı zaten bildirdin")
        reportList.add(Rep(reportList.size + 1, pid, p.tid, u.uid, reason.trim().take(300), System.currentTimeMillis()))
    }

    override suspend fun deletePost(pid: Int, reason: String): DeleteResult {
        lag()
        val p = posts.find { it.pid == pid } ?: throw IOException("Mesaj bulunamadı")
        val u = canTouch(p)
        val t = threads.first { it.tid == p.tid }
        val first = posts.filter { it.tid == t.tid }.minBy { it.date }
        return if (first.pid == p.pid) {
            if (p.uid != u.uid) log(u, "Konu silindi", t.tid, t.subject)
            trashThread(t, u, reason)
            DeleteResult(true, t.tid, t.fid)
        } else {
            if (p.uid != u.uid) log(u, "Mesaj silindi", t.tid, "${userBy(p.uid).name}: ${plain(p.message).take(60)}")
            posts.remove(p)
            trash.add(0, Entry(nextEntry++, "post", null, listOf(p), t.tid, u.name, reason, System.currentTimeMillis()))
            DeleteResult(false, t.tid, t.fid)
        }
    }

    override suspend fun moderate(tid: Int, action: String, fid: Int, into: String): DeleteResult {
        lag()
        val u = requireMod()
        val t = threads.find { it.tid == tid } ?: throw IOException("Konu bulunamadı")
        if (action == "merge") {
            val id = Regex("""(?:tid=|thread[/-])(\d+)|^\s*(\d+)\s*$""").find(into)?.groupValues?.let { g -> g[1].ifEmpty { g[2] }.toIntOrNull() } ?: 0
            val target = threads.find { it.tid == id } ?: throw IOException("Birleştirilecek konu bulunamadı (konu numarası ya da bağlantısı gir)")
            if (target.tid == tid) throw IOException("Bir konu kendisiyle birleştirilemez")
            posts.filter { it.tid == tid }.forEach { it.tid = target.tid }
            val pl = polls.remove(tid)
            if (pl != null && target.tid !in polls) polls[target.tid] = pl.copy(tid = target.tid)
            threads.remove(t)
            log(u, "Konular birleştirildi", target.tid, "#$tid \"${t.subject}\" → #${target.tid}")
            return DeleteResult(true, tid, t.fid, target.tid)
        }
        applyAction(u, t, action, fid)
        return DeleteResult(action == "delete", tid, t.fid)
    }

    override suspend fun members(page: Int, sort: String, query: String): MemberPage {
        lag()
        val q = query.trim().lowercase()
        val list = users.filter { q.isEmpty() || it.name.lowercase().contains(q) }.map { userOut(it, true) }.let { l ->
            when (sort) {
                "username" -> l.sortedBy { it.username.lowercase() }
                "postnum" -> l.sortedByDescending { it.postnum }
                "reputation" -> l.sortedByDescending { it.reputation }
                else -> l.sortedBy { it.regdate }
            }
        }
        return MemberPage(list, 1, 1, list.size)
    }

    override suspend fun updateProfile(signature: String?, avatar: String?, customTitle: String?, profile: ProfileFields?): User {
        lag()
        val u = requireMe()
        if (customTitle != null) {
            if (customTitle.isNotBlank() && !u.isModU && posts.count { it.uid == u.uid } < 50) throw IOException("Özel unvan için en az 50 mesaj gerekir")
            u.title = customTitle.trim().take(40)
        }
        if (profile != null) {
            if (profile.website.isNotBlank() && !Regex("^https?://\\S+$").matches(profile.website.trim())) throw IOException("Web sitesi http:// veya https:// ile başlamalı")
            if (profile.birthday.isNotBlank() && !Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(profile.birthday)) throw IOException("Doğum tarihi YYYY-AA-GG biçiminde olmalı")
            u.profile = profile.copy(location = profile.location.take(60), bio = profile.bio.take(1000))
        }
        if (signature != null) u.sig = signature.take(500)
        if (avatar != null) {
            if (avatar.isNotBlank() && !Regex("^https?://\\S+$").matches(avatar.trim())) throw IOException("Avatar adresi http:// veya https:// ile başlamalı")
            u.avatar = avatar.trim()
        }
        return userOut(u, true)
    }

    override suspend fun reputation(uid: Int): RepInfo {
        lag()
        val list = reps.filter { it.uid == uid }.sortedByDescending { it.date }
            .map { RepEntry(it.value, it.comment, it.date, userOut(userBy(it.from))) }
        return RepInfo(list.sumOf { it.value }, me?.let { m -> reps.find { it.uid == uid && it.from == m.uid }?.value } ?: 0, list)
    }

    override suspend fun giveRep(uid: Int, value: Int, comment: String): Int {
        lag()
        val m = requireMe()
        if (m.uid == uid) throw IOException("Kendine itibar veremezsin")
        reps.removeAll { it.uid == uid && it.from == m.uid }
        if (value != 0) reps.add(R(uid, m.uid, value.coerceIn(-1, 1), comment.take(200), System.currentTimeMillis()))
        return reps.filter { it.uid == uid }.sumOf { it.value }
    }

    private fun M.out(full: Boolean) = PrivateMessage(pmid, folder, subject, date, read,
        userOut(userBy(from)), toids.firstOrNull()?.let { id -> users.find { it.uid == id }?.let { userOut(it) } }, if (full) message else "",
        recipients = toids.mapNotNull { id -> users.find { it.uid == id }?.let { userOut(it) } }, receipt = receipt,
        readBy = if (folder == 2 && receipt) readBy.map { (uid, at) -> PmReceipt(uid, userBy(uid).name, at) } else emptyList(),
        draftTo = draftTo)

    override suspend fun pms(folder: Int, page: Int): PmPage {
        lag()
        val m = requireMe()
        val fs = foldersOf(m.uid)
        if (fs.none { it.id == folder }) throw IOException("Klasör bulunamadı")
        val mine = pmsList.filter { it.owner == m.uid }
        return PmPage(mine.filter { it.folder == folder }.sortedByDescending { it.date }.map { it.out(false) },
            1, 1, mine.count { it.folder !in 2..4 && !it.read }, folder,
            fs.map { f -> f.copy(count = mine.count { it.folder == f.id }, unread = mine.count { it.folder == f.id && !it.read }) })
    }

    override suspend fun pm(pmid: Int): PrivateMessage {
        lag()
        val m = requireMe()
        val x = pmsList.find { it.pmid == pmid && it.owner == m.uid } ?: throw IOException("Mesaj bulunamadı")
        if (!x.read) {
            x.read = true
            if (x.receipt && x.sentId > 0) pmsList.find { it.pmid == x.sentId }?.readBy?.putIfAbsent(m.uid, System.currentTimeMillis())
        }
        return x.out(true)
    }

    override suspend fun sendPm(to: String, subject: String, message: String, receipt: Boolean, draftId: Int) {
        lag()
        val m = requireMe()
        val names = to.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
        if (!canDo(m, "canPm")) throw IOException("Özel mesaj gönderme iznin yok")
        if (names.isEmpty()) throw IOException("Alıcı yaz")
        val tos = names.map { n -> users.find { it.name.equals(n, true) } ?: throw IOException("Alıcı bulunamadı: $n") }.distinct()
        if (tos.size > 5) throw IOException("En fazla 5 alıcıya aynı anda gönderebilirsin")
        tos.forEach { t ->
            if (t.uid == m.uid) throw IOException("Kendine mesaj gönderemezsin")
            if (m.uid in t.ignored) throw IOException("${t.name} senden özel mesaj almıyor")
        }
        if (message.isBlank()) throw IOException("Mesaj boş olamaz")
        val now = System.currentTimeMillis()
        val subj = subject.ifBlank { "[Konusuz]" }
        val ids = tos.map { it.uid }
        val sent = M(nextPm++, m.uid, 2, m.uid, ids.first(), subj, message, now, true, ids, receipt)
        pmsList.add(sent)
        tos.forEach { t -> pmsList.add(M(nextPm++, t.uid, 1, m.uid, t.uid, subj, message, now, false, ids, receipt, sentId = sent.pmid)) }
        if (draftId > 0) pmsList.removeAll { it.pmid == draftId && it.owner == m.uid && it.folder == 3 }
        // Demo: alıcılar mesajı okumuş ve ilki yanıt vermiş gibi yap
        if (receipt) tos.forEach { sent.readBy[it.uid] = now + 1500 }
        pmsList.add(M(nextPm++, m.uid, 1, tos.first().uid, m.uid, "RE: $subj",
            "[quote=\"${m.name}\"]${message.take(200)}[/quote]\nMesajın geldi, teşekkürler! (demo otomatik yanıt) :)", now + 1000, false))
    }

    override suspend fun deletePm(pmid: Int): Boolean {
        lag()
        val m = requireMe()
        val x = pmsList.find { it.pmid == pmid && it.owner == m.uid } ?: throw IOException("Mesaj bulunamadı")
        return if (x.folder == 4 || x.folder == 3) { pmsList.remove(x); false } else { x.folder = 4; x.read = true; true }
    }

    // ================= Parti 3: özel mesajlar ve moderasyon (demo) =================
    private data class Fold(val id: Int, var name: String)
    private val pmFoldersOf = mutableMapOf<Int, MutableList<Fold>>()
    private fun foldersOf(uid: Int): List<PmFolder> = listOf(PmFolder(1, "Gelen Kutusu", false), PmFolder(2, "Gönderilmiş", false),
        PmFolder(3, "Taslaklar", false), PmFolder(4, "Çöp Kutusu", false)) + pmFoldersOf[uid].orEmpty().map { PmFolder(it.id, it.name, true) }

    override suspend fun pmFolder(op: String, id: Int, name: String): List<PmFolder> {
        lag()
        val m = requireMe()
        val list = pmFoldersOf.getOrPut(m.uid) { mutableListOf() }
        fun ok(n: String): String {
            val v = n.trim().take(30)
            if (v.isEmpty()) throw IOException("Klasör adı boş olamaz")
            if (foldersOf(m.uid).any { it.name.equals(v, true) }) throw IOException("Bu adda bir klasör zaten var")
            return v
        }
        when (op) {
            "create" -> { if (list.size >= 20) throw IOException("En fazla 20 klasör açabilirsin"); list.add(Fold(maxOf(4, list.maxOfOrNull { it.id } ?: 4) + 1, ok(name))) }
            "rename" -> (list.find { it.id == id } ?: throw IOException("Hazır klasörlerin adı değiştirilemez")).name = ok(name)
            else -> {
                if (list.none { it.id == id }) throw IOException("Hazır klasörler silinemez")
                list.removeAll { it.id == id }
                pmsList.filter { it.owner == m.uid && it.folder == id }.forEach { it.folder = 1 }
            }
        }
        return foldersOf(m.uid)
    }

    override suspend fun movePm(pmid: Int, folder: Int) {
        lag()
        val m = requireMe()
        val x = pmsList.find { it.pmid == pmid && it.owner == m.uid } ?: throw IOException("Mesaj bulunamadı")
        if (foldersOf(m.uid).none { it.id == folder }) throw IOException("Klasör bulunamadı")
        if (folder == 3 || x.folder == 3) throw IOException("Taslaklar klasörüne taşınamaz")
        x.folder = folder
    }

    override suspend fun emptyPmTrash() { lag(); val m = requireMe(); pmsList.removeAll { it.owner == m.uid && it.folder == 4 } }

    override suspend fun savePmDraft(pmid: Int, to: String, subject: String, message: String, receipt: Boolean): PrivateMessage {
        lag()
        val m = requireMe()
        if (message.isBlank() && subject.isBlank()) throw IOException("Boş taslak kaydedilmez")
        pmsList.removeAll { it.pmid == pmid && it.owner == m.uid && it.folder == 3 }
        val d = M(nextPm++, m.uid, 3, m.uid, 0, subject.ifBlank { "[Konusuz]" }, message, System.currentTimeMillis(), true,
            receipt = receipt, draftTo = to.trim())
        pmsList.add(d)
        return d.out(true)
    }

    // ---- moderasyon ----
    private data class Entry(val id: Int, val kind: String, val thread: T?, val posts: List<P>, val tid: Int,
                             val by: String, val reason: String, val date: Long)
    private val queue = mutableListOf<Entry>()
    private val trash = mutableListOf<Entry>()
    private var nextEntry = 1
    private data class Rep(val rid: Int, val pid: Int, val tid: Int, val uid: Int, val reason: String, val date: Long, var open: Boolean = true)
    private val reportList = mutableListOf<Rep>()
    private data class W(val wid: Int, val uid: Int, val points: Int, val reason: String, val by: String, val date: Long, val expires: Long,
                         var revoked: Boolean = false, var revokeReason: String = "")
    private val warnList = mutableListOf<W>()
    private data class Ban(val by: String, val reason: String, val date: Long, val until: Long)
    private val bans = mutableMapOf<Int, Ban>()
    private val modlog = mutableListOf<ModLogEntry>()

    private fun warnPoints(uid: Int) = warnList.filter { it.uid == uid && !it.revoked && (it.expires == 0L || it.expires > System.currentTimeMillis()) }
        .sumOf { it.points }.coerceAtMost(10)
    private fun isBanned(uid: Int): Boolean {
        val b = bans[uid] ?: return false
        if (b.until in 1..System.currentTimeMillis()) { bans.remove(uid); return false }
        return true
    }
    private fun requireMod(): U { val u = requireMe(); if (!u.isModU) throw IOException("Bu işlem için moderatör olmalısın"); return u }
    private fun log(u: U, action: String, tid: Int = 0, info: String = "") {
        modlog.add(0, ModLogEntry(modlog.size + 1, u.name, action, tid, threads.find { it.tid == tid }?.fid ?: 0, 0, info.take(200), System.currentTimeMillis()))
    }
    private fun trashThread(t: T, u: U, reason: String) {
        val ps = posts.filter { it.tid == t.tid }
        trash.add(0, Entry(nextEntry++, "thread", t, ps, t.tid, u.name, reason, System.currentTimeMillis()))
        posts.removeAll { it.tid == t.tid }; threads.remove(t)
    }
    private fun plain(s: String) = s.replace(Regex("""\[[^\]]*\]"""), "").replace(Regex("\\s+"), " ").trim().take(160)
    private fun Entry.out(): ModEntry {
        val t = thread ?: threads.find { it.tid == tid }
        val first = posts.firstOrNull()
        return ModEntry(id, kind, tid, t?.fid ?: 0, t?.let { tt -> forums.find { it.fid == tt.fid }?.name } ?: "", t?.subject ?: "(silinmiş konu)",
            first?.let { userOut(userBy(it.uid)) }, posts.size, plain(first?.message ?: ""), date, by, reason)
    }

    private fun applyAction(u: U, t: T, action: String, fid: Int) {
        when (action) {
            "stick" -> { t.sticky = true; log(u, "Konu sabitlendi", t.tid, t.subject) }
            "unstick" -> { t.sticky = false; log(u, "Sabitleme kaldırıldı", t.tid, t.subject) }
            "close" -> { t.closed = true; log(u, "Konu kilitlendi", t.tid, t.subject) }
            "open" -> { t.closed = false; log(u, "Kilit açıldı", t.tid, t.subject) }
            "move" -> {
                val f = forums.find { it.fid == fid && !it.cat } ?: throw IOException("Hedef forum bulunamadı")
                if (f.fid == t.fid) throw IOException("Konu zaten bu forumda")
                log(u, "Konu taşındı", t.tid, "${forums.first { it.fid == t.fid }.name} → ${f.name}")
                t.fid = f.fid
                if (t.prefix != 0 && prefixesFor(f.fid).none { it.id == t.prefix }) t.prefix = 0
            }
            "delete" -> { log(u, "Konu silindi", t.tid, t.subject); trashThread(t, u, "") }
            else -> throw IOException("Geçersiz işlem")
        }
    }

    override suspend fun splitThread(tid: Int, pids: List<Int>, subject: String, fid: Int): ForumThread {
        lag()
        val u = requireMod()
        val t = threads.find { it.tid == tid } ?: throw IOException("Konu bulunamadı")
        val all = posts.filter { it.tid == tid }
        val moving = all.filter { it.pid in pids }
        if (moving.isEmpty()) throw IOException("Bölünecek mesajları seç")
        if (moving.size == all.size) throw IOException("Tüm mesajlar taşınamaz; en az bir mesaj konuda kalmalı")
        val f = forums.find { it.fid == (if (fid > 0) fid else t.fid) && !it.cat } ?: throw IOException("Hedef forum bulunamadı")
        val first = moving.minBy { it.date }
        val nt = T(threads.maxOf { it.tid } + 1, f.fid, subject.trim().ifBlank { "[Bölündü] ${t.subject}" }.take(120), first.uid, 0)
        threads.add(nt)
        moving.forEach { it.tid = nt.tid }
        log(u, "Konu bölündü", tid, "${moving.size} mesaj → #${nt.tid} \"${nt.subject}\"")
        return nt.out()
    }

    override suspend fun bulkModerate(tids: List<Int>, action: String, fid: Int): Int {
        lag()
        val u = requireMod()
        var n = 0
        tids.distinct().forEach { id ->
            val t = threads.find { it.tid == id } ?: return@forEach
            if (action == "move" && t.fid == fid) return@forEach
            applyAction(u, t, action, fid); n++
        }
        return n
    }

    override suspend fun modcp(logPage: Int): ModCp {
        lag()
        requireMod()
        bans.keys.toList().forEach { isBanned(it) }
        val reps = reportList.filter { it.open }.sortedByDescending { it.date }.map { r ->
            val p = posts.find { it.pid == r.pid }
            Report(r.rid, r.pid, r.tid, threads.find { it.tid == r.tid }?.subject ?: "(silinmiş konu)", r.reason, r.date, r.open,
                userOut(userBy(r.uid)), p?.let { userOut(userBy(it.uid)) }, p?.let { plain(it.message) } ?: "(mesaj silinmiş)", p != null)
        }
        val banned = bans.map { (uid, b) -> BannedEntry(userOut(userBy(uid)), b.by, b.reason, b.date, b.until) }
        val pages = maxOf(1, (modlog.size + 49) / 50)
        val lp = logPage.coerceIn(1, pages)
        return ModCp(ModCounts(reps.size, queue.size, trash.size, banned.size), reps, queue.map { it.out() }, trash.map { it.out() },
            banned, modlog.drop((lp - 1) * 50).take(50), lp, pages, me?.isAdminU == true)
    }

    override suspend fun closeReport(rid: Int) {
        lag(); val u = requireMod()
        val r = reportList.find { it.rid == rid } ?: throw IOException("Rapor bulunamadı")
        r.open = false; log(u, "Rapor kapatıldı", r.tid, r.reason)
    }

    override suspend fun modEntry(where: String, id: Int, action: String) {
        lag()
        val u = requireMod()
        val list = if (where == "queue") queue else trash
        val e = list.find { it.id == id } ?: throw IOException("Kayıt bulunamadı")
        when (action) {
            "approve", "restore" -> {
                if (e.kind == "thread") { threads.add(e.thread!!); posts.addAll(e.posts) }
                else { if (threads.none { it.tid == e.tid }) throw IOException("Mesajın konusu silinmiş; önce konuyu geri al"); posts.addAll(e.posts) }
                log(u, when { action == "approve" && e.kind == "thread" -> "Konu onaylandı"; action == "approve" -> "Mesaj onaylandı"
                    e.kind == "thread" -> "Konu geri alındı"; else -> "Mesaj geri alındı" }, e.tid, userBy(e.posts.first().uid).name)
            }
            "delete" -> { trash.add(0, e.copy(id = nextEntry++, by = u.name, reason = "Onaylanmadı", date = System.currentTimeMillis()))
                log(u, if (e.kind == "thread") "Konu reddedildi" else "Mesaj reddedildi", e.tid) }
            "purge" -> log(u, "Kalıcı olarak silindi", e.tid, e.thread?.subject ?: userBy(e.posts.first().uid).name)
            else -> throw IOException("Geçersiz işlem")
        }
        list.remove(e)
    }

    override suspend fun warnings(uid: Int): WarnInfo {
        lag()
        val m = requireMe()
        val t = users.find { it.uid == uid } ?: throw IOException("Üye bulunamadı")
        if (m.uid != uid && !m.isModU) throw IOException("Bu üyenin uyarılarını göremezsin")
        val now = System.currentTimeMillis()
        val pts = warnPoints(uid)
        return WarnInfo(uid, pts, 10, pts * 10.0, m.isModU && m.uid != uid,
            if (isBanned(uid)) bans[uid]!!.let { BanInfo(it.by, it.reason, it.until) } else null,
            warnList.filter { it.uid == t.uid }.sortedByDescending { it.date }.map {
                Warning(it.wid, it.points, it.reason, it.by, it.date, it.expires, it.revoked, it.revokeReason,
                    !it.revoked && (it.expires == 0L || it.expires > now))
            })
    }

    private fun canPunish(m: U, t: U) {
        if (t.uid == m.uid) throw IOException("Kendine bu işlemi yapamazsın")
        if (t.isAdminU || ((t.isModU && !t.isAdminU) && !m.isAdminU)) throw IOException("Bu üyeye bu işlemi yapamazsın")
    }

    override suspend fun warn(uid: Int, points: Int, reason: String, days: Int, pid: Int): WarnResult {
        lag()
        val m = requireMod()
        val t = users.find { it.uid == uid } ?: throw IOException("Üye bulunamadı")
        canPunish(m, t)
        if (points !in 1..10) throw IOException("Puan 1 ile 10 arasında olmalı")
        if (reason.trim().length < 3) throw IOException("Uyarı nedenini yaz")
        val now = System.currentTimeMillis()
        warnList.add(W(warnList.size + 1, uid, points, reason.trim().take(300), m.name, now, if (days > 0) now + days * day else 0))
        val pts = warnPoints(uid)
        log(m, "Üye uyarıldı", 0, "${t.name} +$points puan: ${reason.trim()}")
        pmsList.add(M(nextPm++, uid, 1, m.uid, uid, "Bir uyarı aldın",
            "Merhaba ${t.name},\n\n${m.name} sana $points uyarı puanı verdi.\n\n[b]Neden:[/b] ${reason.trim()}\n\nŞu anki uyarı seviyen: %${pts * 10}.", now, false))
        var auto = false
        if (pts >= 10 && !isBanned(uid)) { bans[uid] = Ban(m.name, "Uyarı seviyesi %100 (${reason.trim()})", now, now + 7 * day); auto = true
            log(m, "Üye yasaklandı", 0, "${t.name}: 7 gün (uyarı seviyesi %100)") }
        return WarnResult(pts, pts * 10.0, auto)
    }

    override suspend fun revokeWarning(wid: Int, reason: String) {
        lag()
        val m = requireMod()
        val w = warnList.find { it.wid == wid } ?: throw IOException("Uyarı bulunamadı")
        if (w.revoked) throw IOException("Bu uyarı zaten geri alınmış")
        w.revoked = true; w.revokeReason = reason.trim().take(200)
        log(m, "Uyarı geri alındı", 0, "${userBy(w.uid).name}: ${w.reason}")
    }

    override suspend fun setBan(uid: Int, on: Boolean, days: Int, reason: String): User {
        lag()
        val m = requireMod()
        val t = users.find { it.uid == uid } ?: throw IOException("Üye bulunamadı")
        if (on) {
            canPunish(m, t)
            if (reason.trim().length < 3) throw IOException("Yasaklama nedenini yaz")
            val now = System.currentTimeMillis()
            bans[uid] = Ban(m.name, reason.trim().take(200), now, if (days > 0) now + days * day else 0)
            log(m, "Üye yasaklandı", 0, "${t.name}: ${if (days > 0) "$days gün" else "süresiz"} — ${reason.trim()}")
        } else {
            if (bans.remove(uid) == null) throw IOException("Bu üye yasaklı değil")
            log(m, "Yasak kaldırıldı", 0, t.name)
        }
        return userOut(t, true)
    }

    init {
        // Moderatör panelinde görülsün diye örnek kayıtlar
        val now = System.currentTimeMillis()
        reportList.add(Rep(1, 21, 9, 4, "Pazar yeri kurallarına uymuyor (fiyat yazılmamış)", now - 5 * hour))
        reported.add(4 to 21)
        queue.add(Entry(nextEntry++, "post", null, listOf(P(nextPid++, 4, 5, "Filmleri bedava izlemek için şu siteye bakın: www.bedava-film.example", now - 40 * min)),
            4, "", "", now - 40 * min))
        trash.add(Entry(nextEntry++, "post", null, listOf(P(nextPid++, 8, 6, "Bu arada kim pizza ısmarlıyor? 🍕", now - 3 * hour)),
            8, "deniz", "Konu dışı", now - 2 * hour))
        warnList.add(W(1, 5, 2, "Reklam içerikli mesaj", "deniz", now - 2 * day, now + 28 * day))
        modlog.add(ModLogEntry(1, "deniz", "Mesaj silindi", 8, 9, 0, "ece: Bu arada kim pizza ısmarlıyor?", now - 2 * hour))
        modlog.add(ModLogEntry(2, "deniz", "Üye uyarıldı", 0, 0, 0, "kaan +2 puan: Reklam içerikli mesaj", now - 2 * day))
    }


    // ================= Parti 4: yönetim paneli (demo) =================
    private data class G(val gid: Int, var name: String, var color: String, var isMod: Boolean, val isAdmin: Boolean,
                         val perms: MutableMap<String, Boolean>)
    private fun allPerms(v: Boolean) = DEFAULT_PERM_KEYS.associateWith { v }.toMutableMap()
    private val groups = mutableListOf(
        G(1, "Misafir", "", false, false, allPerms(false).apply { this["canView"] = true; this["canSearch"] = true }),
        G(2, "Üye", "", false, false, allPerms(true)),
        G(3, "Moderatör", "#1E9E4A", true, false, allPerms(true)),
        G(4, "Yönetici", "#CC0000", true, true, allPerms(true)),
    )
    private fun groupOf(u: U?) = groups.find { it.gid == (u?.group ?: 1) } ?: groups[1]
    private val U.isModU get() = groupOf(this).let { it.isMod || it.isAdmin }
    private val U.isAdminU get() = groupOf(this).isAdmin
    private fun forumF(fid: Int) = forums.find { it.fid == fid }
    private fun canDo(u: U?, key: String, fid: Int = 0): Boolean {
        val g = groupOf(u)
        if (g.isAdmin) return true
        var v = g.perms[key] == true
        if (fid > 0 && key in listOf("canView", "canPostThreads", "canPostReplies")) {
            var f = forumF(fid)
            while (f != null) { val o = f.perms[g.gid]?.get(key); if (o != null) { v = o; break }; f = forumF(f.pid) }
        }
        return v
    }
    private fun canSee(u: U?, fid: Int): Boolean {
        if (groupOf(u).isAdmin) return true
        if (!canDo(u, "canView")) return false
        var f = forumF(fid)
        while (f != null) { if (!canDo(u, "canView", f.fid)) return false; f = forumF(f.pid) }
        return true
    }
    private fun kids(pid: Int) = forums.filter { it.pid == pid && canSee(me, it.fid) }.sortedBy { it.order }

    private var boardName = "Demo Forum"
    private var boardClosed = false
    private var closedMessage = "Forum kısa bir bakımda, birazdan döneceğiz."
    private var registration = true
    private var floodSec: Int? = null
    private var nameDays: Int? = null
    private var minMsg = 2
    private fun checkOpen() { if (boardClosed && me?.isAdminU != true) throw IOException(closedMessage) }

    private data class A(val aid: Int, var fid: Int, var subject: String, var message: String, val uid: Int, val date: Long, var end: Long)
    private val anns = mutableListOf(A(1, 0, "Uygulamamıza hoş geldiniz 📢", "Bu bir [b]duyuru[/b]. Yöneticiler Yönetim Paneli → Duyurular'dan ekler.", 1, ago(3 * day), 0))
    private fun A.out() = Announcement(aid, fid, if (fid > 0) forumF(fid)?.name ?: "" else "", subject, message, userOut(userBy(uid)), date, end)
    private fun annsFor(fid: Int) = anns.filter { (it.fid == 0 || it.fid == fid) && (it.end == 0L || it.end > System.currentTimeMillis()) && (it.fid == 0 || canSee(me, it.fid)) }
        .sortedByDescending { it.date }.map { it.out() }

    private val badList = mutableListOf<BadWord>()
    private fun requireAdmin(): U { val u = requireMe(); if (!u.isAdminU) throw IOException("Sadece yöneticiler"); return u }

    private fun forumTree(): List<AdminForum> {
        val out = mutableListOf<AdminForum>()
        fun walk(pid: Int, depth: Int) {
            forums.filter { it.pid == pid }.sortedBy { it.order }.forEach { f ->
                out += AdminForum(f.fid, if (f.cat) "c" else "f", f.pid, f.name, f.desc, depth, f.modposts, f.modthreads,
                    f.perms.mapValues { it.value.toMap() }, threads.count { it.fid == f.fid })
                walk(f.fid, depth + 1)
            }
        }
        walk(0, 0)
        return out
    }
    private fun groupsOut() = groups.map { g -> AdminGroup(g.gid, g.name, g.color, g.isMod, g.isAdmin, g.gid <= 4, users.count { it.group == g.gid }, g.perms.toMap()) }
    private fun settingsOut() = BoardSettings(boardName, "", boardClosed, closedMessage, registration, floodSec, nameDays, minMsg)

    override suspend fun admin(): AdminData {
        lag(); requireAdmin()
        return AdminData(mapOf("users" to users.size, "threads" to threads.size, "posts" to posts.size, "pms" to pmsList.size, "queue" to queue.size,
            "reports" to reportList.count { it.open }, "banned" to bans.size, "online" to users.count { System.currentTimeMillis() - it.last < 15 * min }),
            settingsOut(), groupsOut(), DEFAULT_PERM_KEYS, DEFAULT_PERM_KEYS.take(3), forumTree(), anns.sortedByDescending { it.date }.map { it.out() }, badList.toList())
    }

    override suspend fun saveSettings(values: Map<String, Any?>) {
        lag(); val u = requireAdmin()
        fun num(k: String, lo: Int, hi: Int): Int? {
            val v = values[k] ?: return null
            val n = v.toString().toIntOrNull() ?: throw IOException("$k bir sayı olmalı")
            if (n !in lo..hi) throw IOException("$k $lo-$hi arasında olmalı")
            return n
        }
        values["boardName"]?.let { boardName = it.toString().trim().take(60).ifBlank { "Demo Forum" } }
        values["closed"]?.let { boardClosed = it == true }
        values["closedMessage"]?.let { closedMessage = it.toString().take(300).ifBlank { closedMessage } }
        values["registration"]?.let { registration = it == true }
        if ("floodSeconds" in values) floodSec = num("floodSeconds", 0, 600)
        if ("nameChangeDays" in values) nameDays = num("nameChangeDays", 0, 365)
        if ("minMessageLength" in values) minMsg = num("minMessageLength", 1, 1000) ?: 2
        log(u, "Genel ayarlar değişti", 0, values.keys.joinToString())
    }

    override suspend fun addForum(type: String, name: String, description: String, pid: Int): List<AdminForum> {
        lag(); val u = requireAdmin()
        if (name.trim().length < 2) throw IOException("Forum adı en az 2 karakter olmalı")
        val cat = type == "c"
        val p = if (cat) 0 else pid
        if (!cat && forumF(p) == null) throw IOException("Forum bir kategorinin ya da forumun altında olmalı")
        forums.add(F(forums.maxOf { it.fid } + 1, p, cat, name.trim().take(80), description.trim().take(300), order = (forums.filter { it.pid == p }.maxOfOrNull { it.order } ?: 0) + 1))
        log(u, if (cat) "Kategori eklendi" else "Forum eklendi", 0, name.trim())
        return forumTree()
    }

    override suspend fun forumAction(fid: Int, action: String, body: Map<String, Any?>): List<AdminForum> {
        lag(); val u = requireAdmin()
        val f = forumF(fid) ?: throw IOException("Forum bulunamadı")
        when (action) {
            "edit" -> {
                (body["name"] as? String)?.let { if (it.trim().length < 2) throw IOException("Forum adı en az 2 karakter olmalı"); f.name = it.trim().take(80) }
                (body["description"] as? String)?.let { f.desc = it.take(300) }
                (body["modposts"] as? Boolean)?.let { f.modposts = it }
                (body["modthreads"] as? Boolean)?.let { f.modthreads = it }
                (body["pid"] as? Int)?.let { np ->
                    if (!f.cat && np != f.pid) {
                        if (forumF(np) == null) throw IOException("Üst forum bulunamadı")
                        if (np == f.fid || np in descendants(f.fid)) throw IOException("Forum kendi altına taşınamaz")
                        f.pid = np; f.order = (forums.filter { it.pid == np }.maxOfOrNull { it.order } ?: 0) + 1
                    }
                }
                log(u, "Forum düzenlendi", 0, f.name)
            }
            "delete" -> {
                if (forums.any { it.pid == fid }) throw IOException("Önce alt forumları sil ya da taşı")
                val n = threads.count { it.fid == fid }
                if (n > 0) throw IOException("Bu forumda $n konu var; önce konuları başka foruma taşı ya da sil")
                forums.remove(f); anns.removeAll { it.fid == fid }
                log(u, "Forum silindi", 0, f.name)
            }
            "up", "down" -> {
                val sib = forums.filter { it.pid == f.pid }.sortedBy { it.order }
                sib.forEachIndexed { i, x -> x.order = i + 1 }
                val i = sib.indexOf(f); val j = if (action == "up") i - 1 else i + 1
                if (j in sib.indices) { val o = sib[i].order; sib[i].order = sib[j].order; sib[j].order = o }
            }
            "perms" -> {
                val gid = (body["gid"] as? Int) ?: throw IOException("Grup bulunamadı")
                val g = groups.find { it.gid == gid } ?: throw IOException("Grup bulunamadı")
                if (g.isAdmin) throw IOException("Yöneticiler her forumu görür; izinleri değiştirilemez")
                if (body["reset"] == true) f.perms.remove(gid)
                else f.perms[gid] = listOf("canView", "canPostThreads", "canPostReplies").mapNotNull { k -> (body[k] as? Boolean)?.let { k to it } }.toMap().toMutableMap()
                log(u, "Forum izinleri değişti", 0, "${f.name} · ${g.name}")
            }
            else -> throw IOException("Geçersiz işlem")
        }
        return forumTree()
    }

    override suspend fun groupAction(gid: Int, action: String, body: Map<String, Any?>): List<AdminGroup> {
        lag(); val u = requireAdmin()
        when (action) {
            "create" -> {
                val name = (body["name"] as? String)?.trim().orEmpty()
                if (name.length < 2) throw IOException("Grup adı en az 2 karakter olmalı")
                if (groups.any { it.name.equals(name, true) }) throw IOException("Bu adda bir grup var")
                val base = groups.find { it.gid == ((body["copyFrom"] as? Int) ?: 2) } ?: groups[1]
                groups.add(G(groups.maxOf { it.gid }.coerceAtLeast(4) + 1, name.take(40), (body["color"] as? String).orEmpty(), base.isMod && !base.isAdmin, false, base.perms.toMutableMap()))
                log(u, "Grup eklendi", 0, name)
            }
            "delete" -> {
                if (gid <= 4) throw IOException("Hazır gruplar silinemez")
                val g = groups.find { it.gid == gid } ?: throw IOException("Grup bulunamadı")
                users.filter { it.group == gid }.forEach { it.group = 2 }
                forums.forEach { it.perms.remove(gid) }
                groups.remove(g); log(u, "Grup silindi", 0, g.name)
            }
            else -> {
                val g = groups.find { it.gid == gid } ?: throw IOException("Grup bulunamadı")
                (body["name"] as? String)?.let { if (it.trim().length < 2) throw IOException("Grup adı en az 2 karakter olmalı"); g.name = it.trim().take(40) }
                (body["color"] as? String)?.let { if (it.isNotEmpty() && !Regex("^#[0-9a-fA-F]{6}$").matches(it)) throw IOException("Renk #RRGGBB biçiminde olmalı"); g.color = it }
                (body["isMod"] as? Boolean)?.let { if (gid != 1 && !g.isAdmin) g.isMod = it }
                DEFAULT_PERM_KEYS.forEach { k -> (body[k] as? Boolean)?.let { v ->
                    if (g.isAdmin) throw IOException("Yönetici grubunun izinleri kısıtlanamaz")
                    if (gid == 1 && v && k !in listOf("canView", "canSearch")) throw IOException("Misafirler sadece görebilir ve arayabilir")
                    g.perms[k] = v } }
                log(u, "Grup düzenlendi", 0, g.name)
            }
        }
        return groupsOut()
    }

    override suspend fun setUserGroup(uid: Int, gid: Int): User {
        lag(); val m = requireAdmin()
        val t = users.find { it.uid == uid } ?: throw IOException("Üye bulunamadı")
        val g = groups.find { it.gid == gid } ?: throw IOException("Grup bulunamadı")
        if (gid == 1) throw IOException("Üye misafir grubuna alınamaz")
        if (t.uid == m.uid) throw IOException("Kendi grubunu değiştiremezsin (en az bir yönetici kalmalı)")
        val old = groupOf(t).name
        t.group = gid
        log(m, "Üyenin grubu değişti", 0, "${t.name}: $old → ${g.name}")
        return userOut(t, true)
    }

    override suspend fun saveAnnouncement(aid: Int, fid: Int, subject: String, message: String, days: Int): List<Announcement> {
        lag(); val u = requireAdmin()
        if (subject.trim().length < 3) throw IOException("Duyuru başlığı en az 3 karakter olmalı")
        if (message.isBlank()) throw IOException("Duyuru metni boş olamaz")
        if (fid > 0 && forumF(fid)?.cat != false) throw IOException("Forum bulunamadı")
        val now = System.currentTimeMillis()
        val a = anns.find { it.aid == aid } ?: A((anns.maxOfOrNull { it.aid } ?: 0) + 1, fid, "", "", u.uid, now, 0).also { anns.add(it) }
        a.fid = fid; a.subject = subject.trim().take(120); a.message = message.trim(); a.end = if (days > 0) a.date + days * day else 0
        log(u, if (aid > 0) "Duyuru düzenlendi" else "Duyuru eklendi", 0, a.subject)
        return anns.sortedByDescending { it.date }.map { it.out() }
    }

    override suspend fun deleteAnnouncement(aid: Int): List<Announcement> {
        lag(); val u = requireAdmin()
        anns.removeAll { it.aid == aid }; log(u, "Duyuru silindi", 0, "#$aid")
        return anns.sortedByDescending { it.date }.map { it.out() }
    }

    override suspend fun announcement(aid: Int): Announcement {
        lag(); checkOpen()
        val a = anns.find { it.aid == aid } ?: throw IOException("Duyuru bulunamadı")
        if (a.fid > 0 && !canSee(me, a.fid)) throw IOException("Bu duyuruyu görme iznin yok")
        return a.out()
    }

    override suspend fun badword(id: Int, find: String, replace: String): List<BadWord> {
        lag(); requireAdmin()
        if (find.isBlank()) badList.removeAll { it.id == id }
        else {
            if (find.replace("*", "").trim().length < 2) throw IOException("Filtrelenecek kelime en az 2 harf olmalı")
            if (badList.any { it.find.equals(find.trim(), true) }) throw IOException("Bu kelime zaten listede")
            badList.add(BadWord((badList.maxOfOrNull { it.id } ?: 0) + 1, find.trim().take(50), replace.trim().ifBlank { "****" }.take(50)))
        }
        return badList.toList()
    }
    /** Demo kelime filtresi: '*' joker, kelime sınırında, büyük/küçük harf duyarsız */
    private fun filt(text: String): String {
        var out = text
        for (w in badList) {
            val pat = Regex.escape(w.find).replace("*", "\\E[\\p{L}\\p{N}]*\\Q")
            out = out.replace(Regex("(?<![\\p{L}\\p{N}])$pat(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE), w.replace)
        }
        return out
    }


    // ================= Parti 5: topluluk sayfaları (demo) =================
    private data class Ev(val eid: Int, val uid: Int, var name: String, var desc: String, var date: String, var end: String, var time: String,
                          var priv: Boolean, val created: Long)
    private fun iso(y: Int, m: Int, d: Int) = "%04d-%02d-%02d".format(y, m, d)
    private fun todayIso(): String { val c = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Europe/Istanbul"))
        return iso(c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH) + 1, c.get(java.util.Calendar.DAY_OF_MONTH)) }
    private fun plusDays(n: Int): String { val c = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Europe/Istanbul")); c.add(java.util.Calendar.DAY_OF_MONTH, n)
        return iso(c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH) + 1, c.get(java.util.Calendar.DAY_OF_MONTH)) }
    private val events = mutableListOf(
        Ev(1, 6, "Cuma akşamı LAN turnuvası 🎮", "21:00'de başlıyoruz, 8 kişi olursak iki takım.", plusDays(3), "", "21:00", false, ago(2 * day)),
        Ev(2, 1, "Forum 1. yıl buluşması", "İstanbul'da bir kafede tanışma. Yer konusu forumda.", plusDays(12), plusDays(12), "", false, ago(5 * day)),
    )
    private fun Ev.out() = CalEvent(eid, name, desc, date, end, time, priv, userOut(userBy(uid)), me != null && (me?.uid == uid || me?.isModU == true))
    private fun visibleEvents() = events.filter { !it.priv || it.uid == me?.uid }
    private fun bdayOf(u: U): Triple<Int, Int, Int>? = Regex("^(\\d{4})-(\\d{2})-(\\d{2})$").find(u.profile.birthday)?.groupValues?.let { Triple(it[1].toInt(), it[2].toInt(), it[3].toInt()) }
    private fun birthdaysToday(): List<Birthday> {
        val t = todayIso().split("-").map { it.toInt() }
        return users.mapNotNull { u -> bdayOf(u)?.takeIf { it.second == t[1] && it.third == t[2] }?.let { Birthday(userOut(u), t[0] - it.first) } }
    }
    // kimler çevrimiçi: üyenin son konumu
    private val whereOf = mutableMapOf(2 to ("Konuyu okuyor: MyBB'ye eklenti yazmak için kaynak önerisi" to ("thread" to 7)),
        3 to ("Forumu görüntülüyor: Android" to ("forum" to 6)), 6 to ("Takvime bakıyor" to ("" to 0)))
    private fun here(text: String, type: String = "", id: Int = 0) { me?.let { whereOf[it.uid] = text to (type to id) } }
    private var mostOnline = 7 to ago(9 * day)

    override suspend fun portal(): PortalData {
        lag(); checkOpen(); here("Portala bakıyor")
        val news = threads.filter { it.fid == 2 && canSee(me, it.fid) }.map { it.out() }.sortedByDescending { it.dateline }.take(5).map { t ->
            PortalNews(t, forumF(t.fid)?.name ?: "", filt(posts.filter { it.tid == t.tid }.minBy { it.date }.message), userOut(userBy(t.uid)))
        }
        val today = todayIso(); val week = plusDays(7)
        return PortalData(news, visibleEvents().filter { it.date in today..week }.sortedBy { it.date }.map { it.out() }, birthdaysToday(),
            threads.filter { canSee(me, it.fid) }.map { it.out() }.sortedByDescending { it.lastpost.dateline }.take(10).map { LatestThread(it, forumF(it.fid)?.name ?: "") },
            mapOf("members" to users.size, "threads" to threads.size, "posts" to posts.size,
                "online" to users.count { System.currentTimeMillis() - it.last < 15 * min }, "guests" to 3),
            me?.let { userOut(it, true) }, me?.let { m -> pmsList.count { it.owner == m.uid && it.folder !in 2..4 && !it.read } } ?: 0)
    }

    override suspend fun calendar(year: Int, month: Int): CalendarMonth {
        lag(); checkOpen(); here("Takvime bakıyor")
        if (month !in 1..12) throw IOException("Geçersiz tarih")
        val prefix = "%04d-%02d-".format(year, month)
        val bds = users.mapNotNull { u -> bdayOf(u)?.takeIf { it.second == month }?.let { CalBirthday(it.third, userOut(u), year - it.first) } }.sortedBy { it.day }
        return CalendarMonth(year, month, todayIso(), visibleEvents().filter { it.date.startsWith(prefix) }.sortedBy { it.date }.map { it.out() }, bds, me != null)
    }

    override suspend fun event(eid: Int): CalEvent {
        lag()
        return visibleEvents().find { it.eid == eid }?.out() ?: throw IOException("Etkinlik bulunamadı")
    }

    override suspend fun saveEvent(eid: Int, name: String, description: String, date: String, endDate: String, time: String, isPrivate: Boolean): CalEvent {
        lag()
        val u = requireMe()
        if (name.trim().length < 3) throw IOException("Etkinlik adı en az 3 karakter olmalı")
        fun valid(d: String) = Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(d) && runCatching { java.time.LocalDate.parse(d) }.isSuccess
        if (!valid(date)) throw IOException("Tarih YYYY-AA-GG biçiminde olmalı")
        if (endDate.isNotBlank() && (!valid(endDate) || endDate < date)) throw IOException("Bitiş tarihi başlangıçtan önce olamaz")
        if (time.isNotBlank() && !Regex("^([01]\\d|2[0-3]):[0-5]\\d$").matches(time)) throw IOException("Saat SS:DD biçiminde olmalı")
        val e = if (eid > 0) (events.find { it.eid == eid } ?: throw IOException("Etkinlik bulunamadı")).also {
            if (it.uid != u.uid && !u.isModU) throw IOException("Bu etkinliği düzenleyemezsin")
        } else Ev((events.maxOfOrNull { it.eid } ?: 0) + 1, u.uid, "", "", "", "", "", false, System.currentTimeMillis()).also { events.add(it) }
        e.name = name.trim().take(120); e.desc = description.take(5000); e.date = date; e.end = endDate; e.time = time; e.priv = isPrivate
        return e.out()
    }

    override suspend fun deleteEvent(eid: Int) {
        lag()
        val u = requireMe()
        val e = events.find { it.eid == eid } ?: throw IOException("Etkinlik bulunamadı")
        if (e.uid != u.uid && !u.isModU) throw IOException("Bu etkinliği silemezsin")
        events.remove(e)
    }

    override suspend fun team(): List<TeamGroup> {
        lag(); checkOpen(); here("Forum ekibine bakıyor")
        return groups.filter { it.isAdmin || it.isMod }.sortedByDescending { it.isAdmin }.map { g ->
            TeamGroup(g.gid, g.name, g.color.ifBlank { null }, users.filter { it.group == g.gid }.sortedBy { it.name.lowercase() }.map { userOut(it, true) })
        }.filter { it.members.isNotEmpty() }
    }

    override suspend fun online(): OnlineData {
        lag(); checkOpen(); here("Kimler çevrimiçi sayfasında")
        val now = System.currentTimeMillis()
        val act = users.filter { now - it.last < 15 * min }.sortedByDescending { it.last }
        val mod = me?.isModU == true
        val shown = act.filter { !it.invisible || mod || it == me }
        val list = shown.map { u -> val w = whereOf[u.uid] ?: ("Ana sayfaya bakıyor" to ("index" to 0))
            OnlineEntry(userOut(u), u.invisible, u.last, w.first, w.second.first, w.second.second) }
        val guestList = listOf(OnlineEntry(null, false, now - 2 * min, "Ana sayfaya bakıyor", "index", 0),
            OnlineEntry(null, false, now - 6 * min, "Konuyu okuyor: Forum kuralları — okumadan konu açmayın", "thread", 1),
            OnlineEntry(null, false, now - 11 * min, "Forumu görüntülüyor: Oyunlar", "forum", 9))
        val total = act.size + guestList.size
        if (total > mostOnline.first) mostOnline = total to now
        return OnlineData(list, guestList.size, guestList, act.size - shown.size, 15, mostOnline.first, mostOnline.second)
    }

    init {
        // ece'nin doğum günü bugün olsun ki "Bugün doğanlar" görünsün
        val t = todayIso().split("-")
        users.find { it.uid == 6 }?.profile = ProfileFields(location = "İzmir", birthday = "${t[0].toInt() - 22}-${t[1]}-${t[2]}")
    }

    /** Kayıtlı demo oturumunu geri yükle */
    fun restore(token: String?) {
        val uid = token?.removePrefix("demo-")?.toIntOrNull() ?: return
        me = users.find { it.uid == uid }
    }

    fun logout() { me = null }
}
