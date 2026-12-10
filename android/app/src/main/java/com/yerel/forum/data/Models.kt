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
    /** Bakım modu (yöneticiler yine girebilir) */
    val closed: Boolean = false,
    val closedMessage: String = "",
    val description: String = "",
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
    val announcements: List<Announcement> = emptyList(),
    val birthdays: List<Birthday> = emptyList(),
    val guests: Int = 0,
    val mostOnline: Int = 0,
)

data class LatestThread(val thread: ForumThread, val forumName: String)

data class SearchResult(
    val tid: Int, val pid: Int, val subject: String, val fid: Int, val forumName: String,
    val uid: Int, val username: String, val dateline: Long, val snippet: String,
    val replies: Int = 0, val prefix: Prefix? = null,
)

/** Mesaj silindiğinde: konu da gittiyse foruma dönülür. mergedInto: birleştirilen hedef konu */
data class DeleteResult(val deletedThread: Boolean, val tid: Int, val fid: Int, val mergedInto: Int = 0)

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
    val banned: Boolean = false,
    val bannedUntil: Long = 0,
    val isAdmin: Boolean = false,
    /** Birincil grup (yönetim panelinde grup değiştirme için) */
    val gid: Int = 0,
)

data class MemberPage(val members: List<User>, val page: Int, val pages: Int, val total: Int)

data class RepEntry(val value: Int, val comment: String, val dateline: Long, val from: User?)
data class RepInfo(val reputation: Int, val mine: Int, val list: List<RepEntry>)

data class PrivateMessage(
    val pmid: Int, val folder: Int, val subject: String, val dateline: Long, val read: Boolean,
    val from: User?, val to: User?, val message: String = "",
    val recipients: List<User> = emptyList(),
    /** Gönderen okundu bilgisi istedi mi */
    val receipt: Boolean = false,
    /** Gönderilmiş kopyada: kim ne zaman okudu */
    val readBy: List<PmReceipt> = emptyList(),
    /** Taslakta: alıcılar ("ali, veli") */
    val draftTo: String = "",
)
data class PmReceipt(val uid: Int, val username: String, val readAt: Long)
/** 1 Gelen, 2 Gönderilmiş, 3 Taslaklar, 4 Çöp Kutusu, 5+ üyenin klasörleri */
data class PmFolder(val id: Int, val name: String, val custom: Boolean, val count: Int = 0, val unread: Int = 0)
data class PmPage(val messages: List<PrivateMessage>, val page: Int, val pages: Int, val unread: Int,
                  val folder: Int = 1, val folders: List<PmFolder> = emptyList())

// ---- Parti 3: moderasyon ----
data class Warning(val wid: Int, val points: Int, val reason: String, val byName: String, val dateline: Long,
                   val expires: Long, val revoked: Boolean, val revokeReason: String, val active: Boolean)
data class BanInfo(val by: String, val reason: String, val until: Long)
data class WarnInfo(val uid: Int, val points: Int, val max: Int, val percent: Double, val canWarn: Boolean,
                    val banned: BanInfo?, val warnings: List<Warning>)
data class WarnResult(val points: Int, val percent: Double, val autoBanned: Boolean)
data class Report(val rid: Int, val pid: Int, val tid: Int, val subject: String, val reason: String, val dateline: Long,
                  val open: Boolean, val reporter: User?, val author: User?, val snippet: String, val exists: Boolean)
/** Onay kuyruğu ya da Silinenler kaydı; kind: thread | post */
data class ModEntry(val id: Int, val kind: String, val tid: Int, val fid: Int, val forumName: String, val subject: String,
                    val author: User?, val posts: Int, val snippet: String, val dateline: Long, val by: String, val reason: String)
data class BannedEntry(val user: User?, val by: String, val reason: String, val dateline: Long, val until: Long)
data class ModLogEntry(val lid: Int, val username: String, val action: String, val tid: Int, val fid: Int, val pid: Int, val info: String, val dateline: Long)
data class ModCounts(val reports: Int, val queue: Int, val trash: Int, val banned: Int)
// ---- Parti 5: topluluk ----
data class Birthday(val user: User?, val age: Int)
data class CalBirthday(val day: Int, val user: User?, val age: Int)
data class CalEvent(val eid: Int, val name: String, val description: String, val date: String, val endDate: String, val time: String,
                    val isPrivate: Boolean, val author: User?, val canEdit: Boolean = false)
data class CalendarMonth(val year: Int, val month: Int, val today: String, val events: List<CalEvent>, val birthdays: List<CalBirthday>, val canAdd: Boolean)
data class PortalNews(val thread: ForumThread, val forumName: String, val message: String, val author: User?)
data class PortalData(val news: List<PortalNews>, val upcoming: List<CalEvent>, val birthdays: List<Birthday>, val latest: List<LatestThread>,
                      val stats: Map<String, Int>, val me: User?, val unreadPms: Int)
data class TeamGroup(val gid: Int, val name: String, val color: String?, val members: List<User>)
data class OnlineEntry(val user: User?, val invisible: Boolean, val at: Long, val where: String, val whereType: String, val whereId: Int)
data class OnlineData(val members: List<OnlineEntry>, val guests: Int, val guestList: List<OnlineEntry>, val hidden: Int, val minutes: Int,
                      val mostCount: Int, val mostAt: Long)

internal fun JSONObject.toBirthday() = Birthday(optJSONObject("user")?.toUser(), optInt("age"))
internal fun JSONObject.toEvent() = CalEvent(optInt("eid"), str("name"), str("description"), str("date"), str("endDate"), str("time"),
    optBoolean("private"), optJSONObject("author")?.toUser(), optBoolean("canEdit"))
internal fun JSONObject.toCalendar() = CalendarMonth(optInt("year"), optInt("month"), str("today"), optJSONArray("events").list { it.toEvent() },
    optJSONArray("birthdays").list { CalBirthday(it.optInt("day"), it.optJSONObject("user")?.toUser(), it.optInt("age")) }, optBoolean("canAdd"))
internal fun JSONObject.toPortal(): PortalData {
    val st = optJSONObject("stats") ?: JSONObject()
    val me = optJSONObject("me")
    return PortalData(optJSONArray("news").list { PortalNews(it.toThread(), it.str("forumName"), it.str("message"), it.optJSONObject("author")?.toUser()) },
        optJSONArray("upcoming").list { it.toEvent() }, optJSONArray("birthdays").list { it.toBirthday() },
        optJSONArray("latest").list { LatestThread(it.toThread(), it.str("forumName")) }, st.keys().asSequence().associateWith { st.optInt(it) },
        me?.toUser(), me?.optInt("unreadPms") ?: 0)
}
internal fun JSONObject.toTeam() = optJSONArray("groups").list { g -> TeamGroup(g.optInt("gid"), g.str("name"), g.strOrNull("color"), g.optJSONArray("members").list { it.toUser() }) }
private fun JSONObject.toOnline(): OnlineEntry {
    val w = optJSONObject("where") ?: JSONObject()
    return OnlineEntry(optJSONObject("user")?.toUser(), optBoolean("invisible"), optLong("at"), w.str("text"), w.str("type"), w.optInt("id"))
}
internal fun JSONObject.toOnlineData(): OnlineData {
    val most = optJSONObject("mostOnline") ?: JSONObject()
    return OnlineData(optJSONArray("members").list { it.toOnline() }, optInt("guests"), optJSONArray("guestList").list { it.toOnline() },
        optInt("hidden"), optInt("minutes", 15), most.optInt("count"), most.optLong("at"))
}

// ---- Parti 4: yönetim paneli ----
data class Announcement(val aid: Int, val fid: Int, val forumName: String, val subject: String, val message: String,
                        val author: User?, val dateline: Long, val end: Long)
data class BadWord(val id: Int, val find: String, val replace: String)
data class AdminGroup(val gid: Int, val name: String, val color: String, val isMod: Boolean, val isAdmin: Boolean,
                      val builtin: Boolean, val members: Int, val perms: Map<String, Boolean>)
data class AdminForum(val fid: Int, val type: String, val pid: Int, val name: String, val description: String, val depth: Int,
                      val modposts: Boolean, val modthreads: Boolean, val perms: Map<Int, Map<String, Boolean>>, val threads: Int)
data class BoardSettings(val boardName: String, val description: String, val closed: Boolean, val closedMessage: String,
                         val registration: Boolean, val floodSeconds: Int?, val nameChangeDays: Int?, val minMessageLength: Int)
data class AdminData(val stats: Map<String, Int>, val settings: BoardSettings, val groups: List<AdminGroup>, val permKeys: List<String>,
                     val forumPermKeys: List<String>, val forums: List<AdminForum>, val announcements: List<Announcement>, val badwords: List<BadWord>)

data class ModCp(val counts: ModCounts, val reports: List<Report>, val queue: List<ModEntry>, val trash: List<ModEntry>,
                 val banned: List<BannedEntry>, val log: List<ModLogEntry>, val logPage: Int, val logPages: Int, val isAdmin: Boolean)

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
    /** Onay bekliyor (moderatör onayından sonra görünür) */
    val pending: Boolean = false,
    /** ForumFena M3 Zero: en iyi cevap seçilmiş (Çözüldü) */
    val solved: Boolean = false,
    val solvedPid: Int = 0,
    val canSolve: Boolean = false,
    /** Kaydedilen konular listesinde */
    val bookmarked: Boolean = false,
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
    val announcements: List<Announcement> = emptyList(),
    /** Giriş yapan üye bu foruma konu açabilir mi (misafirde: giriş istenir) */
    val canPostThreads: Boolean = true,
    /** MyBB forum kuralları (başlık, metin) */
    val rules: Pair<String, String>? = null,
    /** Foruma abone (MyBB forumsubscriptions) */
    val subscribed: Boolean = false,
)

/** MyBB misc.php?action=whoposted */
data class WhoPosted(val users: List<Pair<User, Int>>, val total: Int)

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
    val pending: Boolean = false,
    /** ForumFena M3 Zero tepkileri: tür → sayı (like, fire, love, idea, haha) */
    val reactions: Map<String, Int> = emptyMap(),
    /** Benim verdiğim tepki ("" = yok) */
    val myReaction: String = "",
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
    /** MyBB "Bu konuyu görüntüleyenler" */
    val viewers: List<User> = emptyList(),
    val guestViewers: Int = 0,
    /** MyBB "Benzer Konular" */
    val similar: List<LatestThread> = emptyList(),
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
    closed = optBoolean("closed"),
    closedMessage = str("closedMessage"),
    description = str("description"),
)

private fun JSONObject.bools(): Map<String, Boolean> = keys().asSequence().associateWith { optBoolean(it) }
private fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).map { optString(it) }
private fun JSONObject.intOrNull(k: String): Int? = if (!has(k) || isNull(k)) null else optInt(k)

internal fun JSONObject.toAnnouncement() = Announcement(optInt("aid"), optInt("fid"), str("forumName"), str("subject"), str("message"),
    optJSONObject("author")?.toUser(), optLong("dateline"), optLong("end"))
internal fun JSONObject.toBadWord() = BadWord(optInt("id"), str("find"), str("replace"))
internal fun JSONObject.toAdminGroup(keys: List<String>) = AdminGroup(optInt("gid"), str("name"), str("color"), optBoolean("isMod"), optBoolean("isAdmin"),
    optBoolean("builtin"), optInt("members"), keys.associateWith { optBoolean(it) })
internal fun JSONObject.toAdminForum(): AdminForum {
    val pr = optJSONObject("perms")
    val perms = mutableMapOf<Int, Map<String, Boolean>>()
    if (pr != null) for (k in pr.keys()) { val gid = k.toIntOrNull() ?: continue; perms[gid] = pr.optJSONObject(k)?.bools() ?: emptyMap() }
    return AdminForum(optInt("fid"), str("type", "f"), optInt("pid"), str("name"), str("description"), optInt("depth"),
        optBoolean("modposts"), optBoolean("modthreads"), perms, optInt("threads"))
}
internal fun JSONObject.toSettings() = BoardSettings(str("boardName"), str("description"), optBoolean("closed"), str("closedMessage"),
    optBoolean("registration", true), intOrNull("floodSeconds"), intOrNull("nameChangeDays"), optInt("minMessageLength", 2))
val DEFAULT_PERM_KEYS = listOf("canView", "canPostThreads", "canPostReplies", "canPm", "canSearch", "canUpload", "canRate", "canGiveRep", "canEditOwn", "canDeleteOwn")
internal fun JSONObject.toAdmin(): AdminData {
    val keys = optJSONArray("permKeys").strings().ifEmpty { DEFAULT_PERM_KEYS }
    val st = optJSONObject("stats") ?: JSONObject()
    return AdminData(st.keys().asSequence().associateWith { st.optInt(it) }, (optJSONObject("settings") ?: JSONObject()).toSettings(),
        optJSONArray("groups").list { it.toAdminGroup(keys) }, keys, optJSONArray("forumPermKeys").strings().ifEmpty { keys.take(3) },
        optJSONArray("forums").list { it.toAdminForum() }, optJSONArray("announcements").list { it.toAnnouncement() },
        optJSONArray("badwords").list { it.toBadWord() })
}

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
    banned = optBoolean("banned"),
    bannedUntil = optLong("bannedUntil"),
    isAdmin = optBoolean("isAdmin"),
    gid = optInt("gid"),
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
    recipients = optJSONArray("recipients").list { it.toUser() },
    receipt = optBoolean("receipt"),
    readBy = optJSONArray("readBy").list { PmReceipt(it.optInt("uid"), it.str("username"), it.optLong("readAt")) },
    draftTo = str("draftTo"),
)

internal fun JSONObject.toPmFolder() = PmFolder(optInt("id"), str("name"), optBoolean("custom"), optInt("count"), optInt("unread"))

internal fun JSONObject.toPmPage() = PmPage(optJSONArray("messages").list { it.toPm() }, optInt("page", 1), optInt("pages", 1), optInt("unread"),
    optInt("folder", 1), optJSONArray("folders").list { it.toPmFolder() })

internal fun JSONObject.toWarning() = Warning(optInt("wid"), optInt("points"), str("reason"), optJSONObject("by")?.str("username") ?: "",
    optLong("dateline"), optLong("expires"), optBoolean("revoked"), str("revokeReason"), optBoolean("active"))

internal fun JSONObject.toWarnInfo() = WarnInfo(optInt("uid"), optInt("points"), optInt("max", 10), optDouble("percent", 0.0), optBoolean("canWarn"),
    optJSONObject("banned")?.let { BanInfo(it.str("by"), it.str("reason"), it.optLong("until")) },
    optJSONArray("warnings").list { it.toWarning() })

internal fun JSONObject.toModEntry() = ModEntry(optInt("id"), str("kind", "post"), optInt("tid"), optInt("fid"), str("forumName"), str("subject"),
    optJSONObject("author")?.toUser(), optInt("posts", 1), str("snippet"), optLong("dateline"), str("by"), str("reason"))

internal fun JSONObject.toModCp(): ModCp {
    val c = optJSONObject("counts") ?: JSONObject()
    return ModCp(
        ModCounts(c.optInt("reports"), c.optInt("queue"), c.optInt("trash"), c.optInt("banned")),
        optJSONArray("reports").list {
            Report(it.optInt("rid"), it.optInt("pid"), it.optInt("tid"), it.str("subject"), it.str("reason"), it.optLong("dateline"),
                it.str("status", "open") == "open", it.optJSONObject("reporter")?.toUser(), it.optJSONObject("author")?.toUser(),
                it.str("snippet"), it.optBoolean("exists", true))
        },
        optJSONArray("queue").list { it.toModEntry() },
        optJSONArray("trash").list { it.toModEntry() },
        optJSONArray("banned").list { BannedEntry(it.optJSONObject("user")?.toUser(), it.str("by"), it.str("reason"), it.optLong("dateline"), it.optLong("until")) },
        optJSONArray("log").list { ModLogEntry(it.optInt("lid"), it.str("username"), it.str("action"), it.optInt("tid"), it.optInt("fid"), it.optInt("pid"), it.str("info"), it.optLong("dateline")) },
        optInt("logPage", 1), optInt("logPages", 1), optBoolean("isAdmin"),
    )
}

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
        announcements = optJSONArray("announcements").list { it.toAnnouncement() },
        birthdays = optJSONArray("birthdays").list { it.toBirthday() },
        guests = optInt("guests"),
        mostOnline = optJSONObject("mostOnline")?.optInt("count") ?: 0,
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
        pending = optBoolean("pending"),
        solved = optBoolean("solved") || optInt("solvedPid") > 0,
        solvedPid = optInt("solvedPid"),
        canSolve = optBoolean("canSolve"),
        bookmarked = optBoolean("bookmarked"),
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
        announcements = optJSONArray("announcements").list { it.toAnnouncement() },
        canPostThreads = f.optBoolean("canPostThreads", true),
        rules = f.optJSONObject("rules")?.let { it.str("title", "Forum Kuralları") to it.str("text") },
        subscribed = f.optBoolean("subscribed"),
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
    pending = optBoolean("pending"),
    reactions = optJSONObject("reactions")?.let { o -> o.keys().asSequence().associateWith { o.optInt(it) } } ?: emptyMap(),
    myReaction = str("myReaction"),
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

internal fun JSONObject.toDelete() = DeleteResult(optBoolean("deletedThread") || optBoolean("deleted"), optInt("tid"), optInt("fid"), optInt("mergedInto"))

internal fun JSONObject.toThreadPage(): ThreadPage {
    val t = getJSONObject("thread")
    return ThreadPage(
        thread = t.toThread(),
        breadcrumb = t.optJSONArray("breadcrumb").list { it.toRef() },
        posts = getJSONArray("posts").list { it.toPost() },
        page = optInt("page", 1), pages = optInt("pages", 1),
        poll = optJSONObject("poll")?.toPoll(),
        focusPid = optInt("focusPid"),
        viewers = optJSONArray("viewers").list { it.toUser() },
        guestViewers = optInt("guestViewers"),
        similar = optJSONArray("similar").list { LatestThread(it.toThread(), it.str("forumName")) },
    )
}

internal fun JSONObject.toSession() = Session(getString("token"), getJSONObject("user").toUser())

/** Site kuralı (ForumFena kural eklentisi). severity: info / important / critical */
data class SiteRule(val rid: Int, val seq: Int, val code: String, val title: String, val body: String, val severity: String, val category: String)
data class RulesData(val available: Boolean, val categories: List<Pair<String, List<SiteRule>>>)

fun JSONObject.toRules() = RulesData(
    available = optBoolean("available"),
    categories = optJSONArray("categories").list { c ->
        val cat = c.str("title", "Genel Kurallar")
        cat to c.optJSONArray("items").list { r ->
            SiteRule(r.optInt("rid"), r.optInt("seq"), r.str("code"), r.str("title"), r.str("body"), r.str("severity", "info"), cat)
        }
    },
)

/**
 * Kural defteri: mesajlardaki [kural=1.2] atıflarını çözmek için uygulama genelinde tutulur.
 * Arama sitedeki gibi: önce kod (1.2 / madde 1.2), sonra kural no (rid), sonra sıra numarası.
 */
object RuleBook {
    @Volatile var rules: List<SiteRule> = emptyList()
    private fun norm(raw: String) = raw.trim().lowercase(java.util.Locale("tr"))
        .replace(Regex("^(madde|kural|rule|#)\\s*"), "").replace(",", ".").replace("-", ".").replace(" ", "").trim('.')
    fun find(ref: String): SiteRule? {
        val n = norm(ref)
        if (n.isEmpty()) return null
        rules.firstOrNull { norm(it.code) == n }?.let { return it }
        n.toIntOrNull()?.let { k -> rules.firstOrNull { it.rid == k }?.let { return it }; rules.firstOrNull { it.seq == k }?.let { return it } }
        return null
    }
}
