package com.yerel.forum.ui

import androidx.compose.ui.platform.UriHandler
import com.yerel.forum.data.SiteSession

/**
 * Forumun kendi bağlantılarını uygulamanın içinde açar; başka sitelerin bağlantıları tarayıcıya gider.
 * Tanınan biçimler (MyBB + ForumFena M3 Zero SEO adresleri):
 *  showthread.php?tid=5 · konu-baslik-5 · thread-5.html     → konu
 *  forumdisplay.php?fid=3 · forum-baslik-3                    → forum
 *  member.php?action=profile&uid=1 · uye-ad-1                 → profil
 *  announcements.php?aid=2 · portal · takvim · liderlik · memberlist.php · showteam.php · online.php
 *  private.php · usercp.php · search.php · index.php · site kökü
 *  sitedeki resim dosyaları (jpg/png/gif/webp)                → uygulama içi resim görüntüleyici
 */
class ForumLinkHandler(private val vm: ForumViewModel, private val fallback: UriHandler) : UriHandler {
    override fun openUri(uri: String) {
        val target = route(uri)
        when {
            target is Route.Go -> vm.go(target.screen)
            target is Route.Image -> vm.openImage(target.url)
            else -> runCatching { fallback.openUri(uri) }
        }
    }

    sealed interface Route {
        data class Go(val screen: Screen) : Route
        data class Image(val url: String) : Route
    }

    companion object {
        private val imgExt = Regex("""\.(jpe?g|png|gif|webp|bmp)(\?.*)?$""", RegexOption.IGNORE_CASE)

        /** Bağlantı sitenin kendisine aitse uygulama içi hedefi döner, değilse null */
        fun route(raw: String): Route? {
            val full = SiteSession.absolute(raw.trim())
            val u = runCatching { java.net.URI(full) }.getOrNull() ?: return null
            if (!SiteSession.isSite(u.host)) return null
            val path = (u.path ?: "").trimEnd('/').substringAfterLast('/').lowercase()
            val q = (u.rawQuery ?: "").split('&').mapNotNull { p -> p.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0].lowercase() to it[1] } }.toMap()
            fun qi(k: String) = q[k]?.toIntOrNull() ?: 0
            fun tail(prefix: String) = Regex("""^$prefix-.*?-(\d+)(?:-s(\d+))?$""").find(path)?.groupValues

            if (imgExt.containsMatchIn(u.path ?: "")) return Route.Image(full)
            val screen: Screen? = when {
                path == "showthread.php" && qi("tid") > 0 -> Screen.Thread(qi("tid"), page = qi("page").coerceAtLeast(1))
                tail("konu") != null -> tail("konu")!!.let { Screen.Thread(it[1].toInt(), page = it[2].toIntOrNull() ?: 1) }
                Regex("""^thread-(\d+)(?:-page-(\d+))?\.html$""").find(path) != null ->
                    Regex("""^thread-(\d+)(?:-page-(\d+))?\.html$""").find(path)!!.groupValues.let { Screen.Thread(it[1].toInt(), page = it[2].toIntOrNull() ?: 1) }
                path == "forumdisplay.php" && qi("fid") > 0 -> Screen.Forum(qi("fid"))
                tail("forum") != null -> Screen.Forum(tail("forum")!![1].toInt())
                Regex("""^forum-(\d+)\.html$""").find(path) != null -> Screen.Forum(Regex("""^forum-(\d+)\.html$""").find(path)!!.groupValues[1].toInt())
                path == "member.php" && qi("uid") > 0 -> Screen.Profile(qi("uid"))
                tail("uye") != null -> Screen.Profile(tail("uye")!![1].toInt())
                Regex("""^user-(\d+)\.html$""").find(path) != null -> Screen.Profile(Regex("""^user-(\d+)\.html$""").find(path)!!.groupValues[1].toInt())
                path == "announcements.php" && qi("aid") > 0 -> Screen.Announcement(qi("aid"))
                path == "kurallar" || (path == "misc.php" && q["action"] == "rules") -> Screen.Rules(u.fragment.orEmpty())
                path == "portal.php" || path == "portal" -> Screen.Portal
                path == "calendar.php" || path == "takvim" -> Screen.Calendar()
                path == "liderlik" || (path == "misc.php" && q["action"] == "leaderboard") -> Screen.Leaderboard
                path == "memberlist.php" -> Screen.Members
                path == "showteam.php" -> Screen.Team
                path == "online.php" -> Screen.Online
                path == "private.php" -> Screen.PmList()
                path == "usercp.php" -> Screen.UserCP
                path == "search.php" -> Screen.Search
                path == "" || path == "index.php" || path == u.host?.lowercase() -> Screen.Index
                else -> null
            }
            return screen?.let { Route.Go(it) }
        }
    }
}
