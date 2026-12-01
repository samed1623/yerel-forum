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
    suspend fun forum(fid: Int, page: Int, prefix: Int = 0): ForumPage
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
    suspend fun deletePost(pid: Int): DeleteResult
    /** action: stick | unstick | close | open | delete */
    suspend fun moderate(tid: Int, action: String): DeleteResult
    suspend fun members(page: Int, sort: String, query: String): MemberPage
    suspend fun updateProfile(signature: String?, avatar: String?, customTitle: String? = null, profile: ProfileFields? = null): User
    suspend fun reputation(uid: Int): RepInfo
    /** value: 1 olumlu, -1 olumsuz, 0 geri al */
    suspend fun giveRep(uid: Int, value: Int, comment: String): Int
    suspend fun pms(folder: String, page: Int): PmPage
    suspend fun pm(pmid: Int): PrivateMessage
    suspend fun sendPm(to: String, subject: String, message: String)
    suspend fun deletePm(pmid: Int)
    suspend fun vote(tid: Int, options: List<Int>): Poll
    suspend fun subscribe(tid: Int, on: Boolean): Boolean
    suspend fun subscriptions(): List<LatestThread>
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
}

/**
 * HTTP istemcisi.
 *  - Kendi sunucumuz:  http://192.168.1.20:3000             → /api/index
 *  - MyBB köprüsü:     https://site.com/yerelforum-api.php  → ?r=/api/index
 */
class ForumApi(private val baseUrl: String, private val token: String?) : ForumBackend {

    override suspend fun info() = obj("/api/info").toInfo()
    override suspend fun index() = obj("/api/index").toIndex()
    override suspend fun forum(fid: Int, page: Int, prefix: Int) = obj("/api/forum/$fid?page=$page" + if (prefix > 0) "&prefix=$prefix" else "").toForumPage()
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
                if (token != null) setRequestProperty("Authorization", "Bearer $token")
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

    override suspend fun deletePost(pid: Int) = obj("/api/post/$pid/delete", JSONObject()).toDelete()

    override suspend fun moderate(tid: Int, action: String) =
        obj("/api/thread/$tid/moderate", JSONObject().put("action", action)).toDelete().copy(tid = tid)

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

    override suspend fun pms(folder: String, page: Int) = obj("/api/pm?folder=$folder&page=$page").toPmPage()
    override suspend fun pm(pmid: Int) = obj("/api/pm/$pmid").toPm()

    override suspend fun sendPm(to: String, subject: String, message: String) {
        obj("/api/pm/send", JSONObject().put("to", to).put("subject", subject).put("message", message))
    }

    override suspend fun deletePm(pmid: Int) { obj("/api/pm/$pmid/delete", JSONObject()) }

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
            if (token != null) setRequestProperty("Authorization", "Bearer $token")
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
