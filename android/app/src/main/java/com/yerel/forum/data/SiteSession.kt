package com.yerel.forum.data

/**
 * Bağlı forumun adresi ve oturum anahtarı — ekran dışı yerlerin (resim yükleyici, bağlantı yönlendirici) erişimi için.
 * MainActivity ayarlar her değiştiğinde günceller.
 */
object SiteSession {
    /** Ör. "forumfena.com" (www. olmadan, küçük harf) */
    @Volatile var host: String = ""
    /** Ör. "https://forumfena.com" — göreli resim/bağlantı adreslerini tamamlamak için */
    @Volatile var origin: String = ""
    @Volatile var token: String? = null

    fun update(baseUrl: String, token: String?) {
        val u = runCatching { java.net.URI(baseUrl) }.getOrNull()
        host = u?.host?.lowercase()?.removePrefix("www.").orEmpty()
        origin = if (u?.scheme != null && u.host != null) "${u.scheme}://${u.host}" + (if (u.port > 0) ":${u.port}" else "") else ""
        this.token = token
    }

    fun isSite(host: String?) = host != null && this.host.isNotEmpty() && host.lowercase().removePrefix("www.") == this.host

    /** Göreli adresi siteye göre tamamlar: "uploads/x.jpg" → "https://site.com/uploads/x.jpg" */
    fun absolute(url: String): String {
        val u = url.trim()
        if (u.startsWith("http://", true) || u.startsWith("https://", true) || origin.isEmpty()) return u
        if (u.startsWith("//")) return "https:$u"
        return origin + "/" + u.removePrefix("./").trimStart('/')
    }
}
