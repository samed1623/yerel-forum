package com.yerel.forum.data

import kotlinx.coroutines.delay
import java.io.IOException

/**
 * Sahte MyBB forumu: sunucu adresi girilmemişken uygulama bununla çalışır.
 * Her şey bellekte; uygulama kapanınca sıfırlanır. Giriş: herhangi bir ad + en az 1 karakter şifre.
 */
class DemoBackend : ForumBackend {

    private val min = 60_000L
    private val hour = 60 * min
    private val day = 24 * hour
    private fun ago(ms: Long) = System.currentTimeMillis() - ms

    // ---- üyeler ----
    private data class U(val uid: Int, val name: String, val group: Int, val reg: Long, var last: Long,
                         var sig: String = "", var avatar: String = "")

    private val users = mutableListOf(
        U(1, "admin", 4, ago(400 * day), ago(5 * min), sig = "[b]Forum Yönetimi[/b] · Kurallar için [i]Duyurular[/i] forumuna bakın."),
        U(2, "deniz", 3, ago(300 * day), ago(2 * hour), sig = "Linux, Kotlin ve kahve ☕"),
        U(3, "mert", 2, ago(120 * day), ago(8 * min), sig = "[color=#1E88E5]Bir gün herkes Android kullanacak[/color] :)"),
        U(4, "ayse", 2, ago(90 * day), ago(1 * day)),
        U(5, "kaan", 2, ago(30 * day), ago(3 * hour)),
        U(6, "ece", 2, ago(6 * day), ago(12 * min)),
    )

    private data class F(val fid: Int, val pid: Int, val cat: Boolean, val name: String, val desc: String)

    private val forums = listOf(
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

    private data class T(val tid: Int, val fid: Int, val subject: String, val uid: Int,
                         var views: Int, var sticky: Boolean = false, var closed: Boolean = false)

    private data class P(val pid: Int, val tid: Int, val uid: Int, var message: String, val date: Long,
                         var editDate: Long = 0, var editUser: String? = null)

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

    private data class M(val pmid: Int, val owner: Int, val folder: Int, val from: Int, val to: Int,
                         val subject: String, val message: String, val date: Long, var read: Boolean)
    private var nextPm = 1
    private val pmsList = mutableListOf<M>()

    private var me: U? = null
    private val perPage = 20

    // ---- yardımcılar ----
    private suspend fun lag() = delay(200)

    private fun userOut(u: U, full: Boolean = false): User {
        val postnum = posts.count { it.uid == u.uid }
        val (title, stars) = when (u.group) {
            4 -> "Yönetici" to 5
            3 -> "Moderatör" to 4
            else -> when {
                postnum >= 100 -> "Kıdemli Üye" to 4
                postnum >= 50 -> "Aktif Üye" to 3
                postnum >= 3 -> "Üye" to 2
                else -> "Yeni Üye" to 1
            }
        }
        val (gname, gcolor) = when (u.group) {
            4 -> "Yönetici" to "#CC0000"
            3 -> "Moderatör" to "#1E9E4A"
            else -> "Üye" to null
        }
        return User(u.uid, u.name, title, stars, postnum, u.reg, gname, gcolor,
            threadnum = if (full) threads.count { it.uid == u.uid } else 0,
            lastactive = u.last, online = System.currentTimeMillis() - u.last < 15 * min, isMod = u.group >= 3,
            avatar = u.avatar, signature = u.sig, reputation = reps.filter { it.uid == u.uid }.sumOf { it.value })
    }

    private fun userBy(uid: Int) = users.first { it.uid == uid }

    private fun T.out(): ForumThread {
        val ps = posts.filter { it.tid == tid }
        val last = ps.maxByOrNull { it.date }
        return ForumThread(tid, fid, subject, uid, userBy(uid).name, ps.minOf { it.date }, ps.size - 1, views, sticky, closed,
            ThreadLast(last?.uid ?: uid, last?.let { userBy(it.uid).name } ?: "", last?.date ?: 0))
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
            forums.filter { it.pid == fid }.map { ForumRef(it.fid, it.name) })
    }

    private fun crumb(fid: Int): List<ForumRef> {
        val out = mutableListOf<ForumRef>()
        var f = forums.find { it.fid == fid }
        while (f != null) { out.add(0, ForumRef(f.fid, f.name)); f = forums.find { it.fid == f!!.pid } }
        return out
    }

    private fun requireMe(): U = me ?: throw AuthRequiredException("Bu işlem için giriş yapmalısın")

    // ---- API ----
    override suspend fun info(): ServerInfo { lag(); return ServerInfo("Demo Forum", "demo", true, null) }

    override suspend fun index(): BoardIndex {
        lag()
        me?.let { it.last = System.currentTimeMillis() }
        val now = System.currentTimeMillis()
        return BoardIndex(
            categories = forums.filter { it.cat }.map { c -> Category(c.fid, c.name, forums.filter { it.pid == c.fid }.map { it.out() }) },
            stats = Stats(users.size, threads.size, posts.size, users.maxByOrNull { it.reg }?.let { ForumRef(it.uid, it.name) }),
            online = users.filter { now - it.last < 15 * min }.map { userOut(it) },
            unreadPms = me?.let { m -> pmsList.count { it.owner == m.uid && it.folder == 1 && !it.read } } ?: 0,
            latest = threads.map { it.out() }.sortedByDescending { it.lastpost.dateline }.take(5)
                .map { t -> LatestThread(t, forums.first { it.fid == t.fid }.name) },
        )
    }

    override suspend fun forum(fid: Int, page: Int): ForumPage {
        lag()
        val f = forums.find { it.fid == fid && !it.cat } ?: throw IOException("Forum bulunamadı")
        val list = threads.filter { it.fid == fid }.map { it.out() }
            .sortedWith(compareByDescending<ForumThread> { it.sticky }.thenByDescending { it.lastpost.dateline })
        val pages = maxOf(1, (list.size + perPage - 1) / perPage)
        val p = page.coerceIn(1, pages)
        return ForumPage(fid, f.name, f.desc, crumb(fid), forums.filter { it.pid == fid }.map { it.out() },
            list.drop((p - 1) * perPage).take(perPage), p, pages)
    }

    override suspend fun thread(tid: Int, page: Int): ThreadPage {
        lag()
        val t = threads.find { it.tid == tid } ?: throw IOException("Konu bulunamadı")
        t.views++
        val all = posts.filter { it.tid == tid }.sortedBy { it.date }
        val pages = maxOf(1, (all.size + perPage - 1) / perPage)
        val p = page.coerceIn(1, pages)
        val mod = (me?.group ?: 0) >= 3
        val out = all.drop((p - 1) * perPage).take(perPage).map {
            val u = userBy(it.uid)
            Post(it.pid, it.tid, u.uid, u.name, it.message, it.date, userOut(u),
                canEdit = me != null && (me?.uid == it.uid || mod), editdateline = it.editDate, edituser = it.editUser)
        }
        return ThreadPage(t.out().copy(canModerate = mod, canReply = me != null && (!t.closed || mod)), crumb(t.fid), out, p, pages)
    }

    override suspend fun newThread(fid: Int, subject: String, message: String): ForumThread {
        lag()
        val u = requireMe()
        if (subject.trim().length < 3) throw IOException("Konu başlığı en az 3 karakter olmalı")
        if (message.trim().length < 2) throw IOException("Mesaj çok kısa")
        val t = T((threads.maxOf { it.tid }) + 1, fid, subject.trim(), u.uid, 0)
        threads.add(t)
        posts.add(P(nextPid++, t.tid, u.uid, message.trim(), System.currentTimeMillis()))
        return t.out()
    }

    override suspend fun reply(tid: Int, message: String): Post {
        lag()
        val u = requireMe()
        val t = threads.find { it.tid == tid } ?: throw IOException("Konu bulunamadı")
        if (t.closed && u.group == 2) throw IOException("Bu konu kilitli")
        if (message.trim().length < 2) throw IOException("Mesaj çok kısa")
        val p = P(nextPid++, tid, u.uid, message.trim(), System.currentTimeMillis())
        posts.add(p)
        return Post(p.pid, tid, u.uid, u.name, p.message, p.date, userOut(u))
    }

    override suspend fun login(username: String, password: String): Session {
        lag()
        if (username.isBlank() || password.isEmpty()) throw IOException("Kullanıcı adı ve şifre gir")
        val u = users.find { it.name.equals(username.trim(), true) }
            ?: U(users.maxOf { it.uid } + 1, username.trim(), 2, System.currentTimeMillis(), System.currentTimeMillis()).also { users.add(it) }
        u.last = System.currentTimeMillis()
        me = u
        if (u.uid != 1 && pmsList.none { it.owner == u.uid }) {
            pmsList.add(M(nextPm++, u.uid, 1, 1, u.uid, "Hoş geldin ${u.name}! 👋",
                "Merhaba [b]${u.name}[/b],\n\nForumumuza hoş geldin. Kuralları okumayı unutma :)\n\nBu bir [i]özel mesaj[/i]; yanıtlayabilirsin.", System.currentTimeMillis(), false))
        }
        return Session("demo-${u.uid}", userOut(u, true))
    }

    override suspend fun register(username: String, password: String, email: String): Session {
        if (users.any { it.name.equals(username.trim(), true) }) { lag(); throw IOException("Bu kullanıcı adı alınmış") }
        return login(username, password)
    }

    override suspend fun user(uid: Int): User { lag(); return userOut(users.find { it.uid == uid } ?: throw IOException("Üye bulunamadı"), true) }

    override suspend fun search(query: String): List<SearchResult> {
        lag()
        val q = query.trim().lowercase()
        if (q.length < 3) throw IOException("Arama en az 3 karakter olmalı")
        return threads.sortedByDescending { it.tid }.mapNotNull { t ->
            val ps = posts.filter { it.tid == t.tid }
            val hit = ps.firstOrNull { it.message.lowercase().contains(q) }
            if (!t.subject.lowercase().contains(q) && hit == null) return@mapNotNull null
            val x = hit ?: ps.first()
            val plain = x.message.replace(Regex("""\[[^\]]*\]"""), "")
            val i = plain.lowercase().indexOf(q).coerceAtLeast(0)
            val start = (i - 40).coerceAtLeast(0)
            SearchResult(t.tid, x.pid, t.subject, t.fid, forums.first { it.fid == t.fid }.name, x.uid, userBy(x.uid).name,
                x.date, (if (start > 0) "…" else "") + plain.drop(start).take(160))
        }.take(50)
    }

    private fun canTouch(p: P): U {
        val u = requireMe()
        if (p.uid != u.uid && u.group < 3) throw IOException("Bu mesajı değiştirme iznin yok")
        return u
    }

    override suspend fun editPost(pid: Int, message: String): Post {
        lag()
        val p = posts.find { it.pid == pid } ?: throw IOException("Mesaj bulunamadı")
        val u = canTouch(p)
        if (message.trim().length < 2) throw IOException("Mesaj çok kısa")
        p.message = message.trim(); p.editDate = System.currentTimeMillis(); p.editUser = u.name
        val a = userBy(p.uid)
        return Post(p.pid, p.tid, a.uid, a.name, p.message, p.date, userOut(a), true, p.editDate, p.editUser)
    }

    override suspend fun deletePost(pid: Int): DeleteResult {
        lag()
        val p = posts.find { it.pid == pid } ?: throw IOException("Mesaj bulunamadı")
        canTouch(p)
        val t = threads.first { it.tid == p.tid }
        val first = posts.filter { it.tid == t.tid }.minBy { it.date }
        return if (first.pid == p.pid) {
            posts.removeAll { it.tid == t.tid }; threads.remove(t)
            DeleteResult(true, t.tid, t.fid)
        } else {
            posts.remove(p)
            DeleteResult(false, t.tid, t.fid)
        }
    }

    override suspend fun moderate(tid: Int, action: String): DeleteResult {
        lag()
        if ((requireMe().group) < 3) throw IOException("Bu işlem için moderatör olmalısın")
        val t = threads.find { it.tid == tid } ?: throw IOException("Konu bulunamadı")
        when (action) {
            "stick" -> t.sticky = true
            "unstick" -> t.sticky = false
            "close" -> t.closed = true
            "open" -> t.closed = false
            "delete" -> { posts.removeAll { it.tid == tid }; threads.remove(t); return DeleteResult(true, tid, t.fid) }
            else -> throw IOException("Geçersiz işlem")
        }
        return DeleteResult(false, tid, t.fid)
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

    override suspend fun updateProfile(signature: String?, avatar: String?): User {
        lag()
        val u = requireMe()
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
        userOut(userBy(from)), userOut(userBy(to)), if (full) message else "")

    override suspend fun pms(folder: String, page: Int): PmPage {
        lag()
        val m = requireMe()
        val f = if (folder == "sent") 2 else 1
        return PmPage(pmsList.filter { it.owner == m.uid && it.folder == f }.sortedByDescending { it.date }.map { it.out(false) },
            1, 1, pmsList.count { it.owner == m.uid && it.folder == 1 && !it.read })
    }

    override suspend fun pm(pmid: Int): PrivateMessage {
        lag()
        val m = requireMe()
        val x = pmsList.find { it.pmid == pmid && it.owner == m.uid } ?: throw IOException("Mesaj bulunamadı")
        x.read = true
        return x.out(true)
    }

    override suspend fun sendPm(to: String, subject: String, message: String) {
        lag()
        val m = requireMe()
        val t = users.find { it.name.equals(to.trim(), true) } ?: throw IOException("Alıcı bulunamadı")
        if (t.uid == m.uid) throw IOException("Kendine mesaj gönderemezsin")
        if (message.isBlank()) throw IOException("Mesaj boş olamaz")
        val now = System.currentTimeMillis()
        val subj = subject.ifBlank { "[Konusuz]" }
        pmsList.add(M(nextPm++, t.uid, 1, m.uid, t.uid, subj, message, now, false))
        pmsList.add(M(nextPm++, m.uid, 2, m.uid, t.uid, subj, message, now, true))
        // Demo: alıcı birkaç saniye sonra otomatik yanıt verir
        if (t.uid != m.uid) pmsList.add(M(nextPm++, m.uid, 1, t.uid, m.uid, "RE: $subj",
            "[quote=\"${m.name}\"]${message.take(200)}[/quote]\nMesajın geldi, teşekkürler! (demo otomatik yanıt) :)", now + 1000, false))
    }

    override suspend fun deletePm(pmid: Int) {
        lag()
        val m = requireMe()
        pmsList.removeAll { it.pmid == pmid && it.owner == m.uid }
    }

    /** Kayıtlı demo oturumunu geri yükle */
    fun restore(token: String?) {
        val uid = token?.removePrefix("demo-")?.toIntOrNull() ?: return
        me = users.find { it.uid == uid }
    }

    fun logout() { me = null }
}
