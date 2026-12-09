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

/** Sürüm notundan markdown işaretlerini ve kurulum talimatlarını çıkar; sadece "ne değişti" kalsın */
internal fun plainNotes(md: String): String = md.lines()
    .map { it.replace(Regex("[*_`#>]"), "").trim() }
    .filter { it.isNotBlank() && !it.contains("Play Protect") && !it.startsWith("Uygulama içinden") && !it.startsWith("Elle güncellerken")
        && !it.startsWith("Güncellerken") && !it.startsWith("Otomatik derlendi") }
    .joinToString("\n")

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
            UpdateInfo(tag, plainNotes(o.optString("body")), apk.getString("browser_download_url"), apk.optLong("size"))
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

    /**
     * Yeni sürümü uygulamanın içine indirir (önbellek/updates). onProgress 0..1.
     * İnen dosyanın imzası resmi anahtar değilse kurulmaz (bozuk ya da sahte dosyaya karşı).
     */
    suspend fun download(context: Context, info: UpdateInfo, onProgress: (Float) -> Unit): java.io.File = withContext(Dispatchers.IO) {
        val dir = java.io.File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }   // eski indirmeler yer kaplamasın
        val out = java.io.File(dir, "YerelForum-v${info.version}.apk")
        var url = URL(info.apkUrl)
        var conn: HttpURLConnection
        var hops = 0
        while (true) {   // GitHub indirmeleri başka bir sunucuya yönlendirir
            conn = (url.openConnection() as HttpURLConnection).apply { connectTimeout = 15_000; readTimeout = 30_000; instanceFollowRedirects = false }
            val code = conn.responseCode
            if (code in 300..399 && hops++ < 5) { url = URL(url, conn.getHeaderField("Location")); conn.disconnect(); continue }
            if (code != 200) { conn.disconnect(); throw IOException("İndirme başarısız (HTTP $code)") }
            break
        }
        try {
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: info.sizeBytes
            conn.inputStream.use { input ->
                out.outputStream().use { o ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        o.write(buf, 0, n); done += n
                        if (total > 0) onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
        } finally { conn.disconnect() }
        if (archiveIsOfficial(context, out) == false) { out.delete(); throw IOException("İndirilen dosyanın imzası tutmuyor, kurulmadı. Tekrar dene.") }
        out
    }

    /** İndirilen APK'nın imzası resmi mi */
    private fun archiveIsOfficial(context: Context, f: java.io.File): Boolean? = try {
        val pm = context.packageManager
        val certs: List<ByteArray> = if (android.os.Build.VERSION.SDK_INT >= 28) {
            val info = pm.getPackageArchiveInfo(f.path, android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES)?.signingInfo
            (if (info?.hasMultipleSigners() == true) info.apkContentsSigners else info?.signingCertificateHistory).orEmpty().map { it.toByteArray() }
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(f.path, android.content.pm.PackageManager.GET_SIGNATURES)?.signatures.orEmpty().map { it.toByteArray() }
        }
        if (certs.isEmpty()) null
        else { val md = java.security.MessageDigest.getInstance("SHA-256"); certs.any { c -> md.digest(c).joinToString("") { "%02x".format(it) } == OFFICIAL_CERT } }
    } catch (_: Exception) { null }

    /** "Bilinmeyen uygulamaları yükle" izni var mı (Android 8+) */
    fun canInstall(context: Context) = context.packageManager.canRequestPackageInstalls()

    /** İzin ekranını aç: bu uygulama için "Bu kaynağa izin ver" */
    fun openInstallPermission(context: Context) {
        context.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Sistemin kurulum ekranını aç */
    fun launchInstaller(context: Context, file: java.io.File) {
        val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Güncellemeyi tarayıcıda indir. Kurulumu sistem/tarayıcı yapar; uygulama "paket kurma" izni istemez
     *  (bu izin Play Protect'in "güvenli değil" uyarısını tetikleyen işaretlerden biri). */
    fun openDownload(context: Context, info: UpdateInfo) {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.apkUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun releasesPage() = "https://github.com/$REPO/releases/latest"

    /** Resmi sürümlerin (v1.0.18 ve sonrası) imza sertifikasının SHA-256 özeti */
    private const val OFFICIAL_CERT = "57080e790eeb8e8d4e16a098df8b0ff543e905611c1ce22b14f18497e7412bca"

    /**
     * Yüklü uygulama resmi anahtarla mı imzalı? Değilse (eski/ara derleme) üstüne güncelleme kurulamaz,
     * Android "paket çakışıyor" der. Bir kez silip son sürümü kurmak gerekir; sonra hep silmeden güncellenir.
     * Belirlenemezse null.
     */
    fun isOfficialBuild(context: Context): Boolean? = try {
        val pm = context.packageManager
        val certs: List<ByteArray> = if (android.os.Build.VERSION.SDK_INT >= 28) {
            val info = pm.getPackageInfo(context.packageName, android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES).signingInfo
            (if (info?.hasMultipleSigners() == true) info.apkContentsSigners else info?.signingCertificateHistory).orEmpty().map { it.toByteArray() }
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, android.content.pm.PackageManager.GET_SIGNATURES).signatures.orEmpty().map { it.toByteArray() }
        }
        val md = java.security.MessageDigest.getInstance("SHA-256")
        certs.any { c -> md.digest(c).joinToString("") { "%02x".format(it) } == OFFICIAL_CERT }
    } catch (_: Exception) { null }
}
