package com.yerel.forum

import android.app.Application
import android.os.Build
import java.io.File

/** Çökmeleri yakalar ve dosyaya yazar; bir sonraki açılışta ekranda gösterilir. */
class ForumApp : Application(), coil3.SingletonImageLoader.Factory {
    /**
     * Resim yükleyici: forumun kendi adresine giden isteklere oturum anahtarını ekler (üyelere açık ekler görünsün)
     * ve tarayıcı gibi tanıtır (bazı hostingler "okhttp" kimliğiyle gelen resim isteklerini reddediyor).
     */
    override fun newImageLoader(context: coil3.PlatformContext): coil3.ImageLoader {
        val client = okhttp3.OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            val b = req.newBuilder()
                .header("User-Agent", "Mozilla/5.0 (Linux; Android ${Build.VERSION.RELEASE}) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36 ForumFenaApp")
            if (com.yerel.forum.data.SiteSession.isSite(req.url.host)) {
                b.header("Referer", com.yerel.forum.data.SiteSession.origin + "/")
                com.yerel.forum.data.SiteSession.token?.let { b.header("Authorization", "Bearer $it").header("X-Yerel-Token", it) }
            }
            chain.proceed(b.build())
        }.build()
        return coil3.ImageLoader.Builder(context)
            .components { add(coil3.network.okhttp.OkHttpNetworkFetcherFactory(callFactory = { client })) }
            .build()
    }

    override fun onCreate() {
        super.onCreate()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val version = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull()
                crashFile(this).writeText(
                    "Cihaz: ${Build.MANUFACTURER} ${Build.MODEL}\n" +
                        "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · Uygulama $version\n\n" +
                        error.stackTraceToString().take(6000)
                )
            }
            previous?.uncaughtException(thread, error)
        }
    }

    companion object {
        fun crashFile(app: Application) = File(app.filesDir, "son-cokme.txt")
    }
}
