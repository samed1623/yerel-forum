package com.yerel.forum.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "ayarlar")

enum class AppTheme(val label: String) { MYBB("Klasik MyBB"), ACID("Gece Asidi") }

/** forumfena.com "ForumFena M3 Zero" temasındaki vurgu renkleri */
enum class Accent(val label: String, val argb: Long) {
    // Renkler forumfena.com "ForumFena M3 Zero" temasının ffm3.css dosyasından (--ff-primary-vivid)
    COBALT("Electric Cobalt", 0xFF3B82F6), VIOLET("Neon Violet", 0xFF8B5CF6), EMERALD("Emerald Cyber", 0xFF14B8A6),
    CORAL("Coral Sunset", 0xFFF43F5E), GOLD("Solar Gold", 0xFFF59E0B),
}

/** Uygulamanın bağlandığı forum: forumfena.com (MyBB). Gelişmiş ayarlardan değiştirilebilir. */
const val DEFAULT_ADDRESS = "forumfena.com"

data class AppSettings(
    /** Domain / IP / köprü adresi. Ör: "192.168.1.20:3000", "forum.site.com", "site.com/yerelforum-api.php" */
    val address: String = DEFAULT_ADDRESS,
    val https: Boolean = true,
    val theme: AppTheme = AppTheme.MYBB,
    val dynamicColor: Boolean = false,
    val accent: Accent = Accent.COBALT,
    /** Site gibi koyu tema (varsayılan) */
    val dark: Boolean = true,
    /** Balon stili (iOS × Android 17): yüzen cam çubuk, baloncuk kartlar ve mesajlar */
    val bubble: Boolean = true,
    /** Dokunuşlarda hafif titreşim */
    val haptics: Boolean = true,
    /** Sitenin gerçek tema renkleri (ForumFena M3 Zero, ffm3.css) */
    val sitePalette: Boolean = true,
    /** Cam arka planı: lights (süzülen ışıklar), still (sabit ışıklar), plain (düz renk), image (galeriden görsel) */
    val background: String = "lights",
    /** Arka plan görseli her değiştiğinde artar (önbelleği tazelemek için) */
    val backgroundVer: Long = 0,
    /** Giriş oturumu — hangi sunucuya ait olduğu da saklanır, adres değişince geçersiz sayılır */
    val token: String? = null,
    val tokenFor: String = "",
    val myUid: Int = 0,
    val myName: String = "",
    /** Bildirim merkezinde en son bakılan zaman (ms) */
    val noticeSeen: Long = 0,
    /** Telefona en son bildirim gönderilen zaman (ms) — arka plan işi kullanır */
    val noticePushed: Long = 0,
    val pushEnabled: Boolean = true,
    /** Tarihleri "5 dk önce" biçiminde göster (kapalıysa MyBB: "Bugün, 14:05") */
    val relativeDates: Boolean = false,
) {
    val isConfigured get() = address.isNotBlank()

    val baseUrl: String
        get() {
            val a = address.trim().trimEnd('/')
            if (a.isEmpty()) return ""
            return if ("://" in a) a else (if (https) "https://" else "http://") + a
        }

    /** Bu sunucu için geçerli oturum var mı */
    val session: Pair<String, Int>? get() = token?.takeIf { tokenFor == baseUrl }?.let { it to myUid }
    val loggedIn get() = session != null
}

class SettingsStore(private val context: Context) {
    private object K {
        val address = stringPreferencesKey("address")
        val https = booleanPreferencesKey("https")
        val theme = stringPreferencesKey("theme")
        val dynamic = booleanPreferencesKey("dynamic_color")
        val accent = stringPreferencesKey("accent")
        val dark = booleanPreferencesKey("dark")
        val bubble = booleanPreferencesKey("bubble_style")
        val haptics = booleanPreferencesKey("haptics")
        val sitePal = booleanPreferencesKey("site_palette")
        val bg = stringPreferencesKey("glass_background")
        val bgVer = longPreferencesKey("glass_background_ver")
        val token = stringPreferencesKey("token")
        val tokenFor = stringPreferencesKey("token_for")
        val myUid = intPreferencesKey("my_uid")
        val myName = stringPreferencesKey("my_name")
        val noticeSeen = longPreferencesKey("notice_seen")
        val noticePushed = longPreferencesKey("notice_pushed")
        val push = booleanPreferencesKey("push_enabled")
        val relDates = booleanPreferencesKey("relative_dates")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            address = p[K.address] ?: DEFAULT_ADDRESS,
            https = if (p[K.address] == null) true else p[K.https] ?: false,
            // Forum FENA: tek görünüm, sitedeki MyBB teması
            theme = AppTheme.MYBB,
            dynamicColor = false,
            accent = runCatching { Accent.valueOf(p[K.accent] ?: "COBALT") }.getOrDefault(Accent.COBALT),
            dark = p[K.dark] ?: true,
            bubble = p[K.bubble] ?: true,
            haptics = p[K.haptics] ?: true,
            sitePalette = p[K.sitePal] ?: true,
            background = p[K.bg] ?: "lights",
            backgroundVer = p[K.bgVer] ?: 0L,
            token = p[K.token],
            tokenFor = p[K.tokenFor] ?: "",
            myUid = p[K.myUid] ?: 0,
            myName = p[K.myName] ?: "",
            noticeSeen = p[K.noticeSeen] ?: 0L,
            noticePushed = p[K.noticePushed] ?: 0L,
            pushEnabled = p[K.push] ?: true,
            relativeDates = p[K.relDates] ?: false,
        )
    }

    suspend fun markNoticesSeen(t: Long) = context.dataStore.edit { it[K.noticeSeen] = t }
    suspend fun markNoticesPushed(t: Long) = context.dataStore.edit { it[K.noticePushed] = t }
    suspend fun setPush(on: Boolean) = context.dataStore.edit { it[K.push] = on }
    suspend fun setRelativeDates(on: Boolean) = context.dataStore.edit { it[K.relDates] = on }
    /** Şifre değişince MyBB yeni oturum anahtarı verir */
    suspend fun replaceToken(token: String) = context.dataStore.edit { it[K.token] = token }

    suspend fun saveServer(address: String, https: Boolean) = context.dataStore.edit {
        it[K.address] = address.trim(); it[K.https] = https
    }

    suspend fun saveBubble(on: Boolean) = context.dataStore.edit { it[K.bubble] = on }
    suspend fun saveHaptics(on: Boolean) = context.dataStore.edit { it[K.haptics] = on }
    suspend fun saveSitePalette(on: Boolean) = context.dataStore.edit { it[K.sitePal] = on }
    suspend fun saveBackground(mode: String, bump: Boolean = false) = context.dataStore.edit {
        it[K.bg] = mode; if (bump) it[K.bgVer] = System.currentTimeMillis()
    }

    suspend fun saveFena(accent: Accent, dark: Boolean) = context.dataStore.edit { it[K.accent] = accent.name; it[K.dark] = dark }

    suspend fun saveLook(theme: AppTheme, dynamic: Boolean) = context.dataStore.edit {
        it[K.theme] = theme.name; it[K.dynamic] = dynamic
    }

    suspend fun saveSession(baseUrl: String, s: Session?) = context.dataStore.edit {
        if (s == null) {
            it.remove(K.token); it.remove(K.tokenFor); it.remove(K.myUid); it.remove(K.myName)
        } else {
            it[K.token] = s.token; it[K.tokenFor] = baseUrl; it[K.myUid] = s.user.uid; it[K.myName] = s.user.username
            val now = System.currentTimeMillis()
            it[K.noticeSeen] = now - 3 * 86_400_000L   // girişte son 3 günü göster
            it[K.noticePushed] = now                   // ama eskiler için telefona bildirim yağdırma
        }
    }
}
