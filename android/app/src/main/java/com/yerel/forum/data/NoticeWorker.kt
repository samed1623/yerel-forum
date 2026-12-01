package com.yerel.forum.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.yerel.forum.MainActivity
import com.yerel.forum.R
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Arka planda (yaklaşık 15 dakikada bir) yeni bildirimleri kontrol eder ve telefona bildirim gösterir.
 * Sadece gerçek bir sunucuya giriş yapılmışsa çalışır (demo modu bellekte olduğu için arka planda çalışamaz).
 */
class NoticeWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val store = SettingsStore(applicationContext)
        val s = store.settings.first()
        val session = s.session ?: return Result.success()
        if (!s.pushEnabled || !s.isConfigured) return Result.success()
        return try {
            val since = maxOf(s.noticePushed, System.currentTimeMillis() - 2 * 86_400_000L)
            val page = ForumApi(s.baseUrl, session.first).notifications(since)
            show(applicationContext, page.items.take(5))
            store.markNoticesPushed(page.now)
            Result.success()
        } catch (e: AuthRequiredException) {
            Result.success()          // oturum düşmüş; kullanıcı uygulamayı açınca yeniden girer
        } catch (e: Exception) {
            Result.retry()
        }
    }

    companion object {
        const val CHANNEL = "forum_bildirimleri"
        private const val WORK = "forum-bildirim-kontrolu"
        const val EXTRA_TID = "tid"
        const val EXTRA_PMID = "pmid"

        fun schedule(ctx: Context) {
            val req = PeriodicWorkRequestBuilder<NoticeWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, req)
        }

        fun cancel(ctx: Context) = WorkManager.getInstance(ctx).cancelUniqueWork(WORK)

        fun ensureChannel(ctx: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = ctx.getSystemService(NotificationManager::class.java)
                nm.createNotificationChannel(NotificationChannel(CHANNEL, "Forum bildirimleri", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Yanıtlar, alıntılar, özel mesajlar ve itibar"
                })
            }
        }

        fun show(ctx: Context, items: List<Notice>) {
            if (items.isEmpty()) return
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
            ensureChannel(ctx)
            val nm = NotificationManagerCompat.from(ctx)
            for (n in items) {
                val intent = Intent(ctx, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    if (n.tid > 0) putExtra(EXTRA_TID, n.tid)
                    if (n.pmid > 0) putExtra(EXTRA_PMID, n.pmid)
                }
                val pi = PendingIntent.getActivity(ctx, n.id.hashCode(), intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                val icon = when (n.type) { "pm" -> "✉ "; "quote" -> "❝ "; "rep" -> "⭐ "; else -> "💬 " }
                val notif = NotificationCompat.Builder(ctx, CHANNEL)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(icon + n.title)
                    .setContentText(n.text)
                    .setAutoCancel(true)
                    .setContentIntent(pi)
                    .setWhen(n.dateline)
                    .build()
                try { nm.notify(n.id.hashCode(), notif) } catch (_: SecurityException) { }
            }
        }
    }
}
