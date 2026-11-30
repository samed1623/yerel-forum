package com.yerel.forum.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.yerel.forum.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(val version: String, val notes: String, val apkUrl: String, val sizeBytes: Long)

/**
 * GitHub Releases üzerinden uygulama içi güncelleme.
 * Her derlemede CI "v1.0.<numara>" etiketiyle YerelForum.apk yayınlar; burada en sonuncusuna bakılır.
 */
object Updater {
    const val REPO = "samed1623/yerel-forum"
    val currentVersion: String get() = BuildConfig.VERSION_NAME

    /** Yeni sürüm varsa bilgisini, yoksa null döner. */
    suspend fun check(): UpdateInfo? = withContext(Dispatchers.IO) {
        val conn = (URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000; readTimeout = 10_000
            setRequestProperty("Accept", "application/vnd.github+json")
        }
        try {
            when (conn.responseCode) {
                200 -> Unit
                404 -> throw IOException("Sürüm bulunamadı (depo gizli olabilir)")
                else -> throw IOException("GitHub yanıtı: ${conn.responseCode}")
            }
            val o = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val tag = o.getString("tag_name").removePrefix("v")
            val assets = o.getJSONArray("assets")
            val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
                .firstOrNull { it.getString("name").endsWith(".apk") } ?: return@withContext null
            if (!isNewer(tag, currentVersion)) return@withContext null
            UpdateInfo(tag, o.optString("body"), apk.getString("browser_download_url"), apk.optLong("size"))
        } finally {
            conn.disconnect()
        }
    }

    /** "1.0.12" > "1.0.9" gibi sayısal karşılaştırma */
    fun isNewer(remote: String, local: String): Boolean {
        val r = remote.split('.', '-').map { it.toIntOrNull() ?: 0 }
        val l = local.split('.', '-').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(r.size, l.size)) {
            val a = r.getOrElse(i) { 0 }; val b = l.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    /** Güncellemeyi tarayıcıda indir. Kurulumu sistem/tarayıcı yapar; uygulama "paket kurma" izni istemez
     *  (bu izin Play Protect'in "güvenli değil" uyarısını tetikleyen işaretlerden biri). */
    fun openDownload(context: Context, info: UpdateInfo) {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.apkUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun releasesPage() = "https://github.com/$REPO/releases/latest"
}
