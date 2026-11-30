package com.yerel.forum

import android.app.Application
import android.os.Build
import java.io.File

/** Çökmeleri yakalar ve dosyaya yazar; bir sonraki açılışta ekranda gösterilir. */
class ForumApp : Application() {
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
