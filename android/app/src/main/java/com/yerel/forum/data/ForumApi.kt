package com.yerel.forum.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Sunucu 401 döndürdüğünde: oturum düşmüş, yeniden giriş gerekir */
class AuthRequiredException(msg: String) : IOException(msg)

/** Uygulamanın veri kaynağı: kendi sunucumuz, MyBB köprüsü (ikisi de ForumApi) ya da demo. */
interface ForumBackend {
    suspend fun info(): ServerInfo
    suspend fun index(): BoardIndex
    /** sort: lastpost/subject/replies/views/starter/started/rating, order: asc/desc, datecut: son X gün (0 = hepsi) */
    suspend fun forum(fid: Int, page: Int, prefix: Int = 0, sort: String = "lastpost", order: String = "desc", datecut: Int = 0): ForumPage
    /** goto: null | "unread" | "last" */
    suspend fun thread(tid: Int, page: Int, goto: String? = null): ThreadPage
    suspend fun newThread(fid: Int, subject: String, message: String, poll: PollDraft? = null, posthash: String = "",
                          prefix: Int = 0, icon: Int = 0, draftId: Int = 0): ForumThread
    suspend fun reply(tid: Int, message: String, posthash: String = "", icon: Int = 0, draftId: Int = 0): Post
    suspend fun login(username: String, password: String): Session
    suspend fun register(username: String, password: String, email: String, captchaId: String = "", captchaAnswer: String = ""): Session
    suspend fun user(uid: Int): User
    suspend fun search(filter: SearchFilter): ResultPage
    suspend fun editPost(pid: Int, message: String, reason: String = ""): Post
    suspend fun deletePost(pid: Int, reason: String = ""): DeleteResult
    /** action: stick | unstick | close | open | delete | move (fid) | merge (into: konu no/bağlantı) */
    suspend fun moderate(tid: Int, action: String, fid: Int = 0, into: String = ""): DeleteResult
    suspend fun members(page: Int, sort: String, query: String): MemberPage
    suspend fun updateProfile(signature: String?, avatar: String?, customTitle: String? = null, profile: ProfileFields? = null): User
    suspend fun reputation(uid: Int): RepInfo
    /** value: 1 olumlu, -1 olumsuz, 0 geri al */
    suspend fun giveRep(uid: Int, value: Int, comment: String): Int
    /** folder: 1 Gelen, 2 Gönderilmiş, 3 Taslaklar, 4 Çöp Kutusu, 5+ özel */
    suspend fun pms(folder: Int, page: Int): PmPage
    suspend fun pm(pmid: Int): PrivateMessage
    /** to: virgülle ayrılmış en fazla 5 alıcı */
    suspend fun sendPm(to: String, subject: String, message: String, receipt: Boolean = false, draftId: Int = 0)
    /** true: Çöp Kutusu'na taşındı, false: kalıcı silindi */
    suspend fun deletePm(pmid: Int): Boolean
    suspend fun vote(tid: Int, options: List<Int>): Poll
    suspend fun subscribe(tid: Int, on: Boolean): Boolean
    suspend fun subscriptions(): List<LatestThread>
    /** ForumFena M3 Zero: tepki ver/değiştir/geri al → (sayılar, benim tepkim) */
    suspend fun react(pid: Int, reaction: String): Pair<Map<String, Int>, String>
    /** En iyi cevap seç (pid=0 kaldırır) → seçilen pid */
    suspend fun solve(tid: Int, pid: Int): Int
    suspend fun bookmark(tid: Int, on: Boolean): Boolean
    suspend fun bookmarks(): List<LatestThread>
    /** Site kuralları (ForumFena kural eklentisi) */
    suspend fun rules(): RulesData
    // MyBB: forum aboneliği, önceki/sonraki konu, kimler yazdı, not defteri
    suspend fun subscribeForum(fid: Int, on: Boolean): Boolean
    suspend fun forumSubscriptions(): List<Forum>
    /** next=true: daha yeni konu, false: daha eski. 0 = yok */
    suspend fun nearThread(tid: Int, next: Boolean): Int
    suspend fun whoPosted(tid: Int): WhoPosted
    suspend fun notepad(): String
    suspend fun saveNotepad(text: String): String
    suspend fun notifications(since: Long): NoticePage
    suspend fun upload(bytes: ByteArray, mime: String, filename: String, posthash: String): UploadResult

    // ---- Parti 1: hesap ve güvenlik ----
    suspend fun captcha(): Captcha
    /** Yeni oturum anahtarı döndürebilir (MyBB şifre değişince loginkey yenilenir) */
    suspend fun changePassword(current: String, password: String): String?
    suspend fun changeUsername(username: String, password: String): User
    suspend fun uploadAvatar(bytes: ByteArray, mime: String, filename: String): User
    suspend fun savePrefs(ppp: Int?, tpp: Int?, invisible: Boolean?)
    suspend fun account(): AccountInfo
    suspend fun setBuddy(uid: Int, on: Boolean)
    suspend fun setIgnore(uid: Int, on: Boolean)
    /** kind: "posts" | "threads" */
    suspend fun userContent(uid: Int, kind: String, page: Int): ResultPage
    suspend fun sendVerify(email: String?): String
    suspend fun verify(code: String)
    suspend fun lostPassword(username: String): String
    suspend fun resetPassword(username: String, code: String, password: String): Session

    // ---- Parti 2: konu ve mesaj ----
    suspend fun prefixes(fid: Int): Pair<List<Prefix>, List<PostIcon>>
    suspend fun setPrefix(tid: Int, prefix: Int): ForumThread
    suspend fun rate(tid: Int, rating: Int): RatingResult
    suspend fun markRead(fid: Int)
    /** mode: "new" | "today" */
    suspend fun latest(mode: String, page: Int): LatestPage
    suspend fun drafts(): List<Draft>
    suspend fun saveDraft(d: Draft): Draft
    suspend fun deleteDraft(did: Int)
    suspend fun history(pid: Int): EditHistory
    suspend fun report(pid: Int, reason: String)

    // ---- Parti 3: özel mesajlar ve moderasyon ----
    /** op: create (name) | rename (id, name) | delete (id) */
    suspend fun pmFolder(op: String, id: Int, name: String): List<PmFolder>
    suspend fun movePm(pmid: Int, folder: Int)
    suspend fun emptyPmTrash()
    suspend fun savePmDraft(pmid: Int, to: String, subject: String, message: String, receipt: Boolean): PrivateMessage
    suspend fun splitThread(tid: Int, pids: List<Int>, subject: String, fid: Int): ForumThread
    /** action: stick | unstick | close | open | delete | move */
    suspend fun bulkModerate(tids: List<Int>, action: String, fid: Int = 0): Int
    suspend fun modcp(logPage: Int = 1): ModCp
    suspend fun closeReport(rid: Int)
    /** where: queue (approve | delete) ya da trash (restore | purge) */
    suspend fun modEntry(where: String, id: Int, action: String)
    suspend fun warnings(uid: Int): WarnInfo
    suspend fun warn(uid: Int, points: Int, reason: String, days: Int, pid: Int = 0): WarnResult
    suspend fun revokeWarning(wid: Int, reason: String)
    /** on: yasakla (days 0 = süresiz) / kaldır */
    suspend fun setBan(uid: Int, on: Boolean, days: Int = 0, reason: String = ""): User

    // ---- Parti 4: yönetim paneli ----
    suspend fun admin(): AdminData
    /** Değeri null olan ayar "varsayılana dön" demektir */
    suspend fun saveSettings(values: Map<String, Any?>)
    /** type: "c" kategori | "f" forum */
    suspend fun addForum(type: String, name: String, description: String, pid: Int): List<AdminForum>
    /** action: edit | delete | up | down | perms */
    suspend fun forumAction(fid: Int, action: String, body: Map<String, Any?> = emptyMap()): List<AdminForum>
    /** gid 0 + create: yeni grup; edit | delete */
    suspend fun groupAction(gid: Int, action: String, body: Map<String, Any?> = emptyMap()): List<AdminGroup>
    suspend fun setUserGroup(uid: Int, gid: Int): User
    suspend fun saveAnnouncement(aid: Int, fid: Int, subject: String, message: String, days: Int): List<Announcement>
    suspend fun deleteAnnouncement(aid: Int): List<Announcement>
    suspend fun announcement(aid: Int): Announcement
    /** find boşsa id'yi siler */
    suspend fun badword(id: Int, find: String, replace: String): List<BadWord>

    // ---- Parti 5: topluluk sayfaları ----
    suspend fun portal(): PortalData
    suspend fun calendar(year: Int, month: Int): CalendarMonth
    suspend fun event(eid: Int): CalEvent
    /** eid 0 = yeni; date/endDate YYYY-AA-GG, time SS:DD ya da boş */
    suspend fun saveEvent(eid: Int, name: String, description: String, date: String, endDate: String, time: String, isPrivate: Boolean): CalEvent
    suspend fun deleteEvent(eid: Int)
    suspend fun team(): List<TeamGroup>
    suspend fun online(): OnlineData
}

/**
 * HTTP istemcisi.
 *  - Kendi sunucumuz:  http://192.168.1.20:3000             → /api/index
 *  - MyBB köprüsü:     https://site.com/yerelforum-api.php  → ?r=/api/index
 */
class ForumApi(private val baseUrl: String, private val token: String?) : ForumBackend {

    override suspend fun info() = obj("/api/info").toInfo()
    override suspend fun index() = obj("/api/index").toIndex()
    override suspend fun forum(fid: Int, page: Int, prefix: Int, sort: String, order: String, datecut: Int) =
        obj("/api/forum/$fid?page=$page&sort=$sort&order=$order" + (if (prefix > 0) "&prefix=$prefix" else "") + (if (datecut > 0) "&datecut=$datecut" else "")).toForumPage()
    override suspend fun thread(tid: Int, page: Int, goto: String?) =
        obj("/api/thread/$tid?page=$page" + (goto?.let { "&goto=$it" } ?: "")).toThreadPage()
    override suspend fun user(uid: Int) = obj("/api/user/$uid").toUser()

    override suspend fun newThread(fid: Int, subject: String, message: String, poll: PollDraft?, posthash: String, prefix: Int, icon: Int, draftId: Int) =
        obj("/api/forum/$fid/newthread", JSONObject().put("subject", subject).put("message", message).put("posthash", posthash)
            .put("prefix", prefix).put("icon", icon).put("draftId", draftId).apply {
            if (poll != null) put("poll", JSONObject().put("question", poll.question)
                .put("options", org.json.JSONArray(poll.options)).put("multiple", poll.multiple))
        }).toThread()

    override suspend fun reply(tid: Int, message: String, posthash: String, icon: Int, draftId: Int) =
        obj("/api/thread/$tid/reply", JSONObject().put("message", message).put("posthash", posthash).put("icon", icon).put("draftId", draftId)).toPost()

    override suspend fun vote(tid: Int, options: List<Int>) =
        obj("/api/thread/$tid/vote", JSONObject().put("options", org.json.JSONArray(options))).toPoll()

    override suspend fun subscribe(tid: Int, on: Boolean) =
        obj("/api/thread/$tid/subscribe", JSONObject().put("on", on)).optBoolean("subscribed")

    override suspend fun subscriptions() =
        obj("/api/subscriptions").optJSONArray("threads").list { LatestThread(it.toThread(), it.optString("forumName")) }

    override suspend fun notifications(since: Long) = obj("/api/notifications?since=$since").toNotices()

    override suspend fun react(pid: Int, reaction: String) =
        obj("/api/post/$pid/react", JSONObject().put("reaction", reaction)).let { o ->
            val r = o.optJSONObject("reactions")
            (r?.keys()?.asSequence()?.associateWith { r.optInt(it) } ?: emptyMap()) to o.optString("myReaction")
        }
    override suspend fun solve(tid: Int, pid: Int) = obj("/api/thread/$tid/solve", JSONObject().put("pid", pid)).optInt("solvedPid")
    override suspend fun bookmark(tid: Int, on: Boolean) = obj("/api/thread/$tid/bookmark", JSONObject().put("on", on)).optBoolean("bookmarked")
    override suspend fun subscribeForum(fid: Int, on: Boolean) = obj("/api/forum/$fid/subscribe", JSONObject().put("on", on)).optBoolean("subscribed")
    override suspend fun forumSubscriptions() = obj("/api/forumsubscriptions").optJSONArray("forums").list { it.toForum() }
    override suspend fun nearThread(tid: Int, next: Boolean) = obj("/api/thread/$tid/near?dir=" + if (next) "next" else "prev").optInt("tid")
    override suspend fun whoPosted(tid: Int) = obj("/api/thread/$tid/whoposted").let { o ->
        WhoPosted(o.optJSONArray("users").list { (it.getJSONObject("user").toUser()) to it.optInt("count") }, o.optInt("total"))
    }
    override suspend fun notepad() = obj("/api/ucp/notepad").optString("text")
    override suspend fun saveNotepad(text: String) = obj("/api/ucp/notepad", JSONObject().put("text", text)).optString("text")
    override suspend fun rules() = obj("/api/rules").toRules()
    override suspend fun bookmarks() = obj("/api/bookmarks").optJSONArray("threads").list { LatestThread(it.toThread(), it.optString("forumName")) }

    /** multipart/form-data ile resim gönderir (Node sunucusu ve MyBB köprüsü aynı biçimi bekler) */
    override suspend fun upload(bytes: ByteArray, mime: String, filename: String, posthash: String): UploadResult {
        val o = JSONObject(multipart("/api/upload", bytes, mime, filename, posthash))
        return UploadResult(o.optString("url"), o.optString("bbcode"), o.optBoolean("isImage", true))
    }

    private suspend fun multipart(path: String, bytes: ByteArray, mime: String, filename: String, posthash: String): String =
        withContext(Dispatchers.IO) {
            val boundary = "----YerelForum" + System.nanoTime()
            // Gövdeyi önce bellekte kur → sabit uzunlukla gönder (bazı PHP sunucuları parçalı gövdeyi sevmez)
            val body = java.io.ByteArrayOutputStream(bytes.size + 512).apply {
                fun line(s: String) = write((s + "\r\n").toByteArray())
                line("--$boundary")
                line("Content-Disposition: form-data; name=\"posthash\"")
                line("")
                line(posthash)
                line("--$boundary")
                line("Content-Disposition: form-data; name=\"file\"; filename=\"${filename.replace("\"", "")}\"")
                line("Content-Type: $mime")
                line("")
                write(bytes)
                line("")
                line("--$boundary--")
            }.toByteArray()
            val conn = (URL(urlFor(path)).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"; doOutput = true
                connectTimeout = 10_000; readTimeout = 60_000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                if (token != null) { setRequestProperty("Authorization", "Bearer $token"); setRequestProperty("X-Yerel-Token", token) }
                setFixedLengthStreamingMode(body.size)
            }
            try {
                conn.outputStream.use { it.write(body) }
                val code = conn.responseCode
                val text = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code !in 200..299) {
                    val msg = runCatching { JSONObject(text).optString("error") }.getOrNull()?.takeIf { it.isNotBlank() }
                    if (code == 401) throw AuthRequiredException(msg ?: "Giriş yapmalısın")
                    throw IOException(msg ?: "Yükleme hatası ($code)")
                }
                text
            } finally {
                conn.disconnect()
            }
        }

    override suspend fun login(username: String, password: String) =
        obj("/api/login", JSONObject().put("username", username).put("password", password)).toSession()

    override suspend fun register(username: String, password: String, email: String, captchaId: String, captchaAnswer: String) =
        obj("/api/register", JSONObject().put("username", username).put("password", password).put("email", email)
            .put("captchaId", captchaId).put("captchaAnswer", captchaAnswer)).toSession()

    override suspend fun captcha() = obj("/api/captcha").toCaptcha()

    override suspend fun changePassword(current: String, password: String): String? =
        obj("/api/ucp/password", JSONObject().put("current", current).put("password", password)).optString("token").takeIf { it.isNotBlank() }

    override suspend fun changeUsername(username: String, password: String) =
        obj("/api/ucp/username", JSONObject().put("username", username).put("password", password)).toUser()

    override suspend fun uploadAvatar(bytes: ByteArray, mime: String, filename: String): User =
        JSONObject(multipart("/api/ucp/avatar", bytes, mime, filename, "")).toUser()

    override suspend fun savePrefs(ppp: Int?, tpp: Int?, invisible: Boolean?) {
        obj("/api/ucp/prefs", JSONObject().apply {
            if (ppp != null) put("ppp", ppp)
            if (tpp != null) put("tpp", tpp)
            if (invisible != null) put("invisible", invisible)
        })
    }

    override suspend fun account() = obj("/api/ucp/lists").toAccount()
    override suspend fun setBuddy(uid: Int, on: Boolean) { obj("/api/user/$uid/buddy", JSONObject().put("on", on)) }
    override suspend fun setIgnore(uid: Int, on: Boolean) { obj("/api/user/$uid/ignore", JSONObject().put("on", on)) }
    override suspend fun userContent(uid: Int, kind: String, page: Int) = obj("/api/user/$uid/$kind?page=$page").toResultPage()

    override suspend fun sendVerify(email: String?): String =
        obj("/api/verify/send", JSONObject().apply { if (email != null) put("email", email) }).optString("email")

    override suspend fun verify(code: String) { obj("/api/verify", JSONObject().put("code", code)) }

    override suspend fun lostPassword(username: String): String =
        obj("/api/lostpw", JSONObject().put("username", username)).optString("message", "Kod gönderildi")

    override suspend fun resetPassword(username: String, code: String, password: String) =
        obj("/api/resetpw", JSONObject().put("username", username).put("code", code).put("password", password)).toSession()

    override suspend fun search(filter: SearchFilter): ResultPage {
        val q = buildString {
            append("/api/search?page=${filter.page}&q=").append(URLEncoder.encode(filter.q, "UTF-8"))
            if (filter.author.isNotBlank()) append("&author=").append(URLEncoder.encode(filter.author, "UTF-8"))
            if (filter.fid > 0) append("&fid=${filter.fid}")
            if (filter.days > 0) append("&days=${filter.days}")
            if (filter.titlesOnly) append("&titles=1")
            if (filter.sort != "date") append("&sort=${filter.sort}")
        }
        return obj(q).toResultPage()
    }

    override suspend fun editPost(pid: Int, message: String, reason: String) =
        obj("/api/post/$pid/edit", JSONObject().put("message", message).put("reason", reason)).toPost()

    override suspend fun prefixes(fid: Int): Pair<List<Prefix>, List<PostIcon>> {
        val o = obj("/api/prefixes?fid=$fid")
        return o.optJSONArray("prefixes").list { it.toPrefix() } to o.optJSONArray("icons").list { it.toIcon() }
    }

    override suspend fun setPrefix(tid: Int, prefix: Int) = obj("/api/thread/$tid/prefix", JSONObject().put("prefix", prefix)).toThread()

    override suspend fun rate(tid: Int, rating: Int): RatingResult {
        val o = obj("/api/thread/$tid/rate", JSONObject().put("rating", rating))
        return RatingResult(o.optDouble("rating", 0.0), o.optInt("numratings"), o.optInt("myRating"))
    }

    override suspend fun markRead(fid: Int) { obj("/api/markread", JSONObject().put("fid", fid)) }

    override suspend fun latest(mode: String, page: Int): LatestPage {
        val o = obj("/api/latest?mode=$mode&page=$page")
        return LatestPage(o.optJSONArray("threads").list { LatestThread(it.toThread(), it.optString("forumName")) },
            o.optInt("page", 1), o.optInt("pages", 1), o.optInt("total"))
    }

    override suspend fun drafts() = obj("/api/drafts").optJSONArray("drafts").list { it.toDraft() }

    override suspend fun saveDraft(d: Draft) = obj("/api/drafts", JSONObject().apply {
        if (d.did > 0) put("did", d.did)
        put("type", d.type); put("fid", d.fid); put("tid", d.tid); put("subject", d.subject); put("message", d.message)
        put("icon", d.icon); put("prefix", d.prefix)
    }).toDraft()

    override suspend fun deleteDraft(did: Int) { obj("/api/drafts/$did/delete", JSONObject()) }

    override suspend fun history(pid: Int): EditHistory {
        val o = obj("/api/post/$pid/history")
        return EditHistory(o.getJSONObject("current").toHist(), o.optJSONArray("history").list { it.toHist() })
    }

    override suspend fun report(pid: Int, reason: String) { obj("/api/post/$pid/report", JSONObject().put("reason", reason)) }

    override suspend fun deletePost(pid: Int, reason: String) = obj("/api/post/$pid/delete", JSONObject().put("reason", reason)).toDelete()

    override suspend fun moderate(tid: Int, action: String, fid: Int, into: String) =
        obj("/api/thread/$tid/moderate", JSONObject().put("action", action).put("fid", fid).put("into", into)).toDelete().copy(tid = tid)

    // ---- Parti 5 ----
    override suspend fun portal() = obj("/api/portal").toPortal()
    override suspend fun calendar(year: Int, month: Int) = obj("/api/calendar?year=$year&month=$month").toCalendar()
    override suspend fun event(eid: Int) = obj("/api/calendar/event/$eid").toEvent()
    override suspend fun saveEvent(eid: Int, name: String, description: String, date: String, endDate: String, time: String, isPrivate: Boolean) =
        obj("/api/calendar", JSONObject().put("eid", eid).put("name", name).put("description", description).put("date", date)
            .put("endDate", endDate).put("time", time).put("private", isPrivate)).toEvent()
    override suspend fun deleteEvent(eid: Int) { obj("/api/calendar/event/$eid/delete", JSONObject()) }
    override suspend fun team() = obj("/api/team").toTeam()
    override suspend fun online() = obj("/api/online").toOnlineData()

    // ---- Parti 4 ----
    private fun jsonOf(m: Map<String, Any?>) = JSONObject().apply { m.forEach { (k, v) -> put(k, v ?: JSONObject.NULL) } }
    override suspend fun admin() = obj("/api/admin").toAdmin()
    override suspend fun saveSettings(values: Map<String, Any?>) { obj("/api/admin/settings", jsonOf(values)) }
    override suspend fun addForum(type: String, name: String, description: String, pid: Int) =
        obj("/api/admin/forums", JSONObject().put("type", type).put("name", name).put("description", description).put("pid", pid))
            .optJSONArray("forums").list { it.toAdminForum() }
    override suspend fun forumAction(fid: Int, action: String, body: Map<String, Any?>) =
        obj("/api/admin/forums/$fid/$action", jsonOf(body)).optJSONArray("forums").list { it.toAdminForum() }
    override suspend fun groupAction(gid: Int, action: String, body: Map<String, Any?>): List<AdminGroup> {
        val o = obj(if (action == "create") "/api/admin/groups" else "/api/admin/groups/$gid/$action", jsonOf(body))
        return o.optJSONArray("groups").list { it.toAdminGroup(DEFAULT_PERM_KEYS) }
    }
    override suspend fun setUserGroup(uid: Int, gid: Int) = obj("/api/admin/users/$uid/group", JSONObject().put("gid", gid)).toUser()
    override suspend fun saveAnnouncement(aid: Int, fid: Int, subject: String, message: String, days: Int) =
        obj("/api/admin/announcements", JSONObject().put("aid", aid).put("fid", fid).put("subject", subject).put("message", message).put("days", days))
            .optJSONArray("announcements").list { it.toAnnouncement() }
    override suspend fun deleteAnnouncement(aid: Int) =
        obj("/api/admin/announcements/$aid/delete", JSONObject()).optJSONArray("announcements").list { it.toAnnouncement() }
    override suspend fun announcement(aid: Int) = obj("/api/announcement/$aid").toAnnouncement()
    override suspend fun badword(id: Int, find: String, replace: String) =
        obj("/api/admin/badwords", if (find.isBlank()) JSONObject().put("delete", id) else JSONObject().put("find", find).put("replace", replace))
            .optJSONArray("badwords").list { it.toBadWord() }

    // ---- Parti 3 ----
    override suspend fun pmFolder(op: String, id: Int, name: String) = obj("/api/pm/folders", JSONObject().apply {
        when (op) { "create" -> put("create", name); "rename" -> { put("rename", id); put("name", name) }; else -> put("delete", id) }
    }).optJSONArray("folders").list { it.toPmFolder() }

    override suspend fun movePm(pmid: Int, folder: Int) { obj("/api/pm/$pmid/move", JSONObject().put("folder", folder)) }
    override suspend fun emptyPmTrash() { obj("/api/pm/trash/empty", JSONObject()) }
    override suspend fun savePmDraft(pmid: Int, to: String, subject: String, message: String, receipt: Boolean) =
        obj("/api/pm/draft", JSONObject().put("pmid", pmid).put("to", to).put("subject", subject).put("message", message).put("receipt", receipt)).toPm()

    override suspend fun splitThread(tid: Int, pids: List<Int>, subject: String, fid: Int) =
        obj("/api/thread/$tid/split", JSONObject().put("pids", org.json.JSONArray(pids)).put("subject", subject).put("fid", fid)).toThread()

    override suspend fun bulkModerate(tids: List<Int>, action: String, fid: Int) =
        obj("/api/moderate/bulk", JSONObject().put("tids", org.json.JSONArray(tids)).put("action", action).put("fid", fid)).optInt("count")

    override suspend fun modcp(logPage: Int) = obj("/api/modcp?page=$logPage").toModCp()
    override suspend fun closeReport(rid: Int) { obj("/api/reports/$rid/close", JSONObject()) }
    override suspend fun modEntry(where: String, id: Int, action: String) { obj("/api/modcp/$where/$id/$action", JSONObject()) }
    override suspend fun warnings(uid: Int) = obj("/api/user/$uid/warnings").toWarnInfo()
    override suspend fun warn(uid: Int, points: Int, reason: String, days: Int, pid: Int): WarnResult {
        val o = obj("/api/user/$uid/warn", JSONObject().put("points", points).put("reason", reason).put("days", days).put("pid", pid))
        return WarnResult(o.optInt("points"), o.optDouble("percent", 0.0), o.optBoolean("autoBanned"))
    }
    override suspend fun revokeWarning(wid: Int, reason: String) { obj("/api/warnings/$wid/revoke", JSONObject().put("reason", reason)) }
    override suspend fun setBan(uid: Int, on: Boolean, days: Int, reason: String) =
        obj("/api/user/$uid/" + (if (on) "ban" else "unban"), JSONObject().put("days", days).put("reason", reason)).toUser()

    override suspend fun members(page: Int, sort: String, query: String) =
        obj("/api/members?page=$page&sort=$sort&q=" + URLEncoder.encode(query, "UTF-8")).toMembers()

    override suspend fun updateProfile(signature: String?, avatar: String?, customTitle: String?, profile: ProfileFields?) =
        obj("/api/ucp/profile", JSONObject().apply {
            if (signature != null) put("signature", signature)
            if (avatar != null) put("avatar", avatar)
            if (customTitle != null) put("customTitle", customTitle)
            if (profile != null) put("profile", JSONObject().put("location", profile.location).put("birthday", profile.birthday)
                .put("website", profile.website).put("bio", profile.bio))
        }).toUser()

    override suspend fun reputation(uid: Int) = obj("/api/user/$uid/rep").toRep()

    override suspend fun giveRep(uid: Int, value: Int, comment: String) =
        obj("/api/user/$uid/rep", JSONObject().put("value", value).put("comment", comment)).optInt("reputation")

    override suspend fun pms(folder: Int, page: Int) = obj("/api/pm?folder=$folder&page=$page").toPmPage()
    override suspend fun pm(pmid: Int) = obj("/api/pm/$pmid").toPm()

    override suspend fun sendPm(to: String, subject: String, message: String, receipt: Boolean, draftId: Int) {
        obj("/api/pm/send", JSONObject().put("to", to).put("subject", subject).put("message", message).put("receipt", receipt).put("draftId", draftId))
    }

    override suspend fun deletePm(pmid: Int) = obj("/api/pm/$pmid/delete", JSONObject()).optBoolean("trashed")

    private fun urlFor(path: String): String {
        val base = baseUrl.trimEnd('/')
        if (!base.endsWith(".php", ignoreCase = true)) return base + path
        // PHP köprüsü: yolu ?r= parametresine taşı, kalan sorguyu & ile ekle
        val parts = path.split('?', limit = 2)
        return "$base?r=" + URLEncoder.encode(parts[0], "UTF-8") + (parts.getOrNull(1)?.let { "&$it" } ?: "")
    }

    private suspend fun obj(path: String, body: JSONObject? = null): JSONObject = withContext(Dispatchers.IO) {
        val conn = (URL(urlFor(path)).openConnection() as HttpURLConnection).apply {
            requestMethod = if (body != null) "POST" else "GET"
            connectTimeout = 6_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/json")
            if (token != null) { setRequestProperty("Authorization", "Bearer $token"); setRequestProperty("X-Yerel-Token", token) }
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (body != null) conn.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val msg = runCatching { JSONObject(text).optString("error") }.getOrNull()?.takeIf { it.isNotBlank() }
                if (code == 401) throw AuthRequiredException(msg ?: "Giriş yapmalısın")
                throw IOException(msg ?: "Sunucu hatası ($code)")
            }
            JSONObject(text)
        } finally {
            conn.disconnect()
        }
    }
}
