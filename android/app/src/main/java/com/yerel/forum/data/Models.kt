package com.yerel.forum.data

import org.json.JSONArray
import org.json.JSONObject

// MyBB yapısı: Kategori → Forum → (Alt forum) → Konu → Mesaj

data class ServerInfo(
    val name: String,
    val software: String,          // "yerel-forum" | "mybb" | "demo"
    val canRegister: Boolean,
    val registerUrl: String?,
    val captcha: Boolean = false,
    /** Sunucu e-posta gönderebiliyor mu (şifremi unuttum, doğrulama) */
    val email: Boolean = false,
    val requireEmail: Boolean = false,
    /** MyBB: şifre sıfırlama sitede yapılır */
    val lostpwUrl: String? = null,
)

data class Captcha(val id: String, val question: String)

/** Profil alanları (konum, doğum tarihi YYYY-AA-GG, web sitesi, hakkımda) */
data class ProfileFields(val location: String = "", val birthday: String = "", val website: String = "", val bio: String = "")

/** KP: listeler, tercihler, e-posta durumu */
data class AccountInfo(
    val buddies: List<User>, val ignored: List<User>, val ppp: Int, val tpp: Int,
    val invisible: Boolean, val emailVerified: Boolean, val email: String,
)

data class ResultPage(val results: List<SearchResult>, val page: Int, val pages: Int, val total: Int)

data class ForumRef(val fid: Int, val name: String)

data class LastPost(val tid: Int, val subject: String, val uid: Int, val username: String, val dateline: Long)

data class Forum(
    val fid: Int,
    val name: String,
    val description: String,
    val threads: Int,
    val posts: Int,
    val lastpost: LastPost?,
    val subforums: List<ForumRef>,
    val unread: Boolean = false,
)

data class Category(val fid: Int, val name: String, val forums: List<Forum>)

data class Stats(val members: Int, val threads: Int, val posts: Int, val newestMember: ForumRef?)

data class BoardIndex(
    val categories: List<Category>,
    val stats: Stats,
    val online: List<User>,
    val latest: List<LatestThread> = emptyList(),
    val unreadPms: Int = 0,
    val onlineBuddies: List<User> = emptyList(),
    val icons: List<PostIcon> = emptyList(),
)

data class LatestThread(val thread: ForumThread, val forumName: String)

data class SearchResult(
    val tid: Int, val pid: Int, val subject: String, val fid: Int, val forumName: String,
    val uid: Int, val username: String, val dateline: Long, val snippet: String,
    val replies: Int = 0, val prefix: Prefix? = null,
)

/** Mesaj silindiğinde: konu da gittiyse foruma dönülür */
data class DeleteResult(val deletedThread: Boolean, val tid: Int, val fid: Int)

data class User(
    val uid: Int,
    val username: String,
    val usertitle: String,
    val stars: Int,
    val postnum: Int,
    val regdate: Long,
    val groupName: String,
    val groupColor: String?,
    val threadnum: Int = 0,
    val lastactive: Long = 0,
    val online: Boolean = false,
    val isMod: Boolean = false,
    val avatar: String = "",
    val signature: String = "",
    val reputation: Int = 0,
    val profile: ProfileFields = ProfileFields(),
)

data class MemberPage(val members: List<User>, val page: Int, val pages: Int, val total: Int)

data class RepEntry(val value: Int, val comment: String, val dateline: Long, val from: User?)
data class RepInfo(val reputation: Int, val mine: Int, val list: List<RepEntry>)

data class PrivateMessage(
    val pmid: Int, val folder: Int, val subject: String, val dateline: Long, val read: Boolean,
    val from: User?, val to: User?, val message: String = "",
)
data class PmPage(val messages: List<PrivateMessage>, val page: Int, val pages: Int, val unread: Int)

data class ThreadLast(val uid: Int, val username: String, val dateline: Long)

data class ForumThread(
    val tid: Int,
    val fid: Int,
    val subject: String,
    val uid: Int,
    val username: String,
    val dateline: Long,
    val replies: Int,
    val views: Int,
    val sticky: Boolean,
    val closed: Boolean,
    val lastpost: ThreadLast,
    val canModerate: Boolean = false,
    val canReply: Boolean = true,
    val subscribed: Boolean = false,
    val prefix: Prefix? = null,
    val icon: Int = 0,
    val rating: Double = 0.0,
    val numratings: Int = 0,
    val unread: Boolean = false,
    val myRating: Int = 0,
    val canEditPrefix: Boolean = false,
    val prefixes: List<Prefix> = emptyList(),
)

/** Konu ön eki: [Soru], [Çözüldü] … */
data class Prefix(val id: Int, val name: String, val color: String)

/** Mesaj ikonu: Node sunucusunda emoji, MyBB'de resim adresi */
data class PostIcon(val id: Int, val emoji: String?, val url: String?)

data class Draft(
    val did: Int, val type: String, val fid: Int, val tid: Int, val subject: String, val message: String,
    val icon: Int, val prefix: Int, val dateline: Long, val forumName: String, val threadSubject: String,
)

data class HistEntry(val message: String, val dateline: Long, val username: String, val reason: String)
data class EditHistory(val current: HistEntry, val history: List<HistEntry>)

/** Gelişmiş arama ölçütleri */
data class SearchFilter(
    val q: String = "", val author: String = "", val fid: Int = 0, val days: Int = 0,
    val titlesOnly: Boolean = false, val sort: String = "date", val page: Int = 1,
)

data class LatestPage(val threads: List<LatestThread>, val page: Int, val pages: Int, val total: Int)
data class RatingResult(val rating: Double, val numratings: Int, val myRating: Int)

data class ForumPage(
    val fid: Int,
    val name: String,
    val description: String,
    val breadcrumb: List<ForumRef>,
    val subforums: List<Forum>,
    val threads: List<ForumThread>,
    val page: Int,
    val pages: Int,
    val prefixes: List<Prefix> = emptyList(),
)

data class Post(
    val pid: Int,
    val tid: Int,
    val uid: Int,
    val username: String,
    val message: String,
    val dateline: Long,
    val author: User?,
    val canEdit: Boolean = false,
    val editdateline: Long = 0,
    val edituser: String? = null,
    val attachments: List<Attachment> = emptyList(),
    /** Yazar, okuyanın engel listesinde */
    val ignored: Boolean = false,
    val icon: Int = 0,
    val editreason: String = "",
    val hasHistory: Boolean = false,
    val reported: Boolean = false,
)

/** MyBB ek dosyası */
data class Attachment(val aid: Int, val filename: String, val url: String, val isImage: Boolean)

/** Anket (polls.php) */
data class Poll(
    val pollid: Int, val question: String, val options: List<String>, val votes: List<Int>,
    val numvoters: Int, val multiple: Boolean, val closed: Boolean, val myVotes: List<Int>,
) {
    val voted get() = myVotes.isNotEmpty()
    val total get() = votes.sum()
}

/** Yeni konuda eklenecek anket */
data class PollDraft(val question: String, val options: List<String>, val multiple: Boolean)

data class Notice(
    val type: String,          // reply | quote | pm | rep
    val id: String, val tid: Int, val pid: Int, val pmid: Int, val uid: Int,
    val dateline: Long, val title: String, val text: String,
)
data class NoticePage(val now: Long, val items: List<Notice>)

data class UploadResult(val url: String, val bbcode: String, val isImage: Boolean = true)

data class ThreadPage(
    val thread: ForumThread,
    val breadcrumb: List<ForumRef>,
    val posts: List<Post>,
    val page: Int,
    val pages: Int,
    val poll: Poll? = null,
    /** "İlk okunmamış mesaja git" ile gelinen mesaj */
    val focusPid: Int = 0,
)

data class Session(val token: String, val user: User)

// ---------------- JSON → model ----------------

private fun JSONObject.str(k: String, d: String = "") = if (isNull(k)) d else optString(k, d)
private fun JSONObject.strOrNull(k: String) = if (isNull(k) || !has(k)) null else optString(k).takeIf { it.isNotBlank() }
internal fun <T> JSONArray?.list(f: (JSONObject) -> T): List<T> =
    if (this == null) emptyList() else (0 until length()).map { f(getJSONObject(it)) }

internal fun JSONObject.toInfo() = ServerInfo(
    name = str("name", "Forum"),
    software = str("software", "yerel-forum"),
    canRegister = optBoolean("canRegister", true),
    registerUrl = strOrNull("registerUrl"),
    captcha = optBoolean("captcha"),
    email = optBoolean("email"),
    requireEmail = optBoolean("requireEmail"),
    lostpwUrl = strOrNull("lostpwUrl"),
)

internal fun JSONObject.toCaptcha() = Captcha(getString("id"), str("question"))

internal fun JSONObject.toAccount(): AccountInfo {
    val pr = optJSONObject("prefs")
    return AccountInfo(
        optJSONArray("buddies").list { it.toUser() }, optJSONArray("ignored").list { it.toUser() },
        pr?.optInt("ppp", 20) ?: 20, pr?.optInt("tpp", 20) ?: 20,
        optBoolean("invisible"), optBoolean("emailVerified", true), str("email"),
    )
}

internal fun JSONObject.toResultPage() = ResultPage(toSearch(), optInt("page", 1), optInt("pages", 1), optInt("total"))

internal fun JSONObject.toRef() = ForumRef(optInt("fid", optInt("uid")), str("name", str("username")))

internal fun JSONObject.toForum() = Forum(
    fid = getInt("fid"),
    name = str("name"),
    description = str("description"),
    threads = optInt("threads"),
    posts = optInt("posts"),
    lastpost = optJSONObject("lastpost")?.let {
        LastPost(it.optInt("tid"), it.str("subject"), it.optInt("uid"), it.str("username", "Misafir"), it.optLong("dateline"))
    },
    subforums = optJSONArray("subforums").list { it.toRef() },
    unread = optBoolean("unread"),
)

internal fun JSONObject.toPrefix() = Prefix(optInt("id"), str("name"), str("color", "#1E88E5"))
internal fun JSONObject.toIcon() = PostIcon(optInt("id"), strOrNull("emoji"), strOrNull("url"))
internal fun JSONObject.toDraft() = Draft(optInt("did"), str("type", "thread"), optInt("fid"), optInt("tid"), str("subject"), str("message"),
    optInt("icon"), optInt("prefix"), optLong("dateline"), str("forumName"), str("threadSubject"))
internal fun JSONObject.toHist() = HistEntry(str("message"), optLong("dateline"), str("username"), str("reason"))

internal fun JSONObject.toUser() = User(
    uid = optInt("uid"),
    username = str("username", "Misafir"),
    usertitle = str("usertitle"),
    stars = optInt("stars"),
    postnum = optInt("postnum"),
    regdate = optLong("regdate"),
    groupName = str("groupName", "Üye"),
    groupColor = strOrNull("groupColor"),
    threadnum = optInt("threadnum"),
    lastactive = optLong("lastactive"),
    online = optBoolean("online"),
    isMod = optBoolean("isMod"),
    avatar = str("avatar"),
    signature = str("signature"),
    reputation = optInt("reputation"),
    profile = optJSONObject("profile")?.let { ProfileFields(it.str("location"), it.str("birthday"), it.str("website"), it.str("bio")) } ?: ProfileFields(),
)

internal fun JSONObject.toMembers() = MemberPage(
    optJSONArray("members").list { it.toUser() }, optInt("page", 1), optInt("pages", 1), optInt("total"),
)

internal fun JSONObject.toRep() = RepInfo(
    optInt("reputation"), optInt("mine"),
    optJSONArray("list").list { RepEntry(it.optInt("value"), it.str("comment"), it.optLong("dateline"), it.optJSONObject("from")?.toUser()) },
)

internal fun JSONObject.toPm() = PrivateMessage(
    getInt("pmid"), optInt("folder", 1), str("subject"), optLong("dateline"), optBoolean("read"),
    optJSONObject("from")?.toUser(), optJSONObject("to")?.toUser(), str("message"),
)

internal fun JSONObject.toPmPage() = PmPage(optJSONArray("messages").list { it.toPm() }, optInt("page", 1), optInt("pages", 1), optInt("unread"))

internal fun JSONObject.toIndex(): BoardIndex {
    val s = getJSONObject("stats")
    return BoardIndex(
        categories = getJSONArray("categories").list { c ->
            Category(c.getInt("fid"), c.str("name"), c.getJSONArray("forums").list { it.toForum() })
        },
        stats = Stats(
            members = s.optInt("members"), threads = s.optInt("threads"), posts = s.optInt("posts"),
            newestMember = s.optJSONObject("newestMember")?.let { ForumRef(it.optInt("uid"), it.str("username")) },
        ),
        online = optJSONArray("online").list { it.toUser() },
        latest = optJSONArray("latest").list { LatestThread(it.toThread(), it.str("forumName")) },
        unreadPms = optInt("unreadPms"),
        onlineBuddies = optJSONArray("onlineBuddies").list { it.toUser() },
        icons = optJSONArray("icons").list { it.toIcon() },
    )
}

internal fun JSONObject.toThread(): ForumThread {
    val lp = optJSONObject("lastpost")
    return ForumThread(
        tid = getInt("tid"), fid = optInt("fid"), subject = str("subject"),
        uid = optInt("uid"), username = str("username", "Misafir"), dateline = optLong("dateline"),
        replies = optInt("replies"), views = optInt("views"),
        sticky = optBoolean("sticky"), closed = optBoolean("closed"),
        lastpost = ThreadLast(lp?.optInt("uid") ?: 0, lp?.str("username", "Misafir") ?: "", lp?.optLong("dateline") ?: 0),
        canModerate = optBoolean("canModerate"),
        canReply = optBoolean("canReply", true),
        subscribed = optBoolean("subscribed"),
        prefix = optJSONObject("prefix")?.toPrefix(),
        icon = optInt("icon"),
        rating = optDouble("rating", 0.0).let { if (it.isNaN()) 0.0 else it },
        numratings = optInt("numratings"),
        unread = optBoolean("unread"),
        myRating = optInt("myRating"),
        canEditPrefix = optBoolean("canEditPrefix"),
        prefixes = optJSONArray("prefixes").list { it.toPrefix() },
    )
}

internal fun JSONObject.toForumPage(): ForumPage {
    val f = getJSONObject("forum")
    return ForumPage(
        fid = f.getInt("fid"), name = f.str("name"), description = f.str("description"),
        breadcrumb = f.optJSONArray("breadcrumb").list { it.toRef() },
        subforums = optJSONArray("subforums").list { it.toForum() },
        threads = optJSONArray("threads").list { it.toThread() },
        page = optInt("page", 1), pages = optInt("pages", 1),
        prefixes = optJSONArray("prefixes").list { it.toPrefix() },
    )
}

internal fun JSONObject.toPost() = Post(
    pid = getInt("pid"), tid = optInt("tid"), uid = optInt("uid"), username = str("username", "Misafir"),
    message = str("message"), dateline = optLong("dateline"),
    author = optJSONObject("author")?.toUser(),
    canEdit = optBoolean("canEdit"),
    editdateline = optLong("editdateline"),
    edituser = strOrNull("edituser"),
    attachments = optJSONArray("attachments").list {
        Attachment(it.optInt("aid"), it.str("filename"), it.str("url"), it.optBoolean("isImage"))
    },
    ignored = optBoolean("ignored"),
    icon = optInt("icon"),
    editreason = str("editreason"),
    hasHistory = optBoolean("hasHistory"),
    reported = optBoolean("reported"),
)

internal fun JSONObject.toPoll(): Poll {
    fun ints(k: String) = optJSONArray(k)?.let { a -> (0 until a.length()).map { a.optInt(it) } } ?: emptyList()
    val opts = optJSONArray("options")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList()
    return Poll(optInt("pollid"), str("question"), opts, ints("votes"), optInt("numvoters"),
        optBoolean("multiple"), optBoolean("closed"), ints("myVotes"))
}

internal fun JSONObject.toNotices() = NoticePage(
    optLong("now", System.currentTimeMillis()),
    optJSONArray("items").list {
        Notice(it.str("type"), it.str("id"), it.optInt("tid"), it.optInt("pid"), it.optInt("pmid"), it.optInt("uid"),
            it.optLong("dateline"), it.str("title"), it.str("text"))
    },
)

internal fun JSONObject.toSearch() = optJSONArray("results").list {
    SearchResult(it.getInt("tid"), it.optInt("pid"), it.str("subject"), it.optInt("fid"), it.str("forumName"),
        it.optInt("uid"), it.str("username", "Misafir"), it.optLong("dateline"), it.str("snippet"),
        it.optInt("replies"), it.optJSONObject("prefix")?.toPrefix())
}

internal fun JSONObject.toDelete() = DeleteResult(optBoolean("deletedThread") || optBoolean("deleted"), optInt("tid"), optInt("fid"))

internal fun JSONObject.toThreadPage(): ThreadPage {
    val t = getJSONObject("thread")
    return ThreadPage(
        thread = t.toThread(),
        breadcrumb = t.optJSONArray("breadcrumb").list { it.toRef() },
        posts = getJSONArray("posts").list { it.toPost() },
        page = optInt("page", 1), pages = optInt("pages", 1),
        poll = optJSONObject("poll")?.toPoll(),
        focusPid = optInt("focusPid"),
    )
}

internal fun JSONObject.toSession() = Session(getString("token"), getJSONObject("user").toUser())
