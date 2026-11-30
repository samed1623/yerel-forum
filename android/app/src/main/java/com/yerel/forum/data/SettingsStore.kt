package com.yerel.forum.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "ayarlar")

enum class AppTheme(val label: String) { MYBB("Klasik MyBB"), ACID("Gece Asidi") }

data class AppSettings(
    /** Domain / IP / köprü adresi. Ör: "192.168.1.20:3000", "forum.site.com", "site.com/yerelforum-api.php" */
    val address: String = "",
    val https: Boolean = false,
    val theme: AppTheme = AppTheme.MYBB,
    val dynamicColor: Boolean = false,
    /** Giriş oturumu — hangi sunucuya ait olduğu da saklanır, adres değişince geçersiz sayılır */
    val token: String? = null,
    val tokenFor: String = "",
    val myUid: Int = 0,
    val myName: String = "",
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
        val token = stringPreferencesKey("token")
        val tokenFor = stringPreferencesKey("token_for")
        val myUid = intPreferencesKey("my_uid")
        val myName = stringPreferencesKey("my_name")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            address = p[K.address] ?: "",
            https = p[K.https] ?: false,
            theme = runCatching { AppTheme.valueOf(p[K.theme] ?: "MYBB") }.getOrDefault(AppTheme.MYBB),
            dynamicColor = p[K.dynamic] ?: false,
            token = p[K.token],
            tokenFor = p[K.tokenFor] ?: "",
            myUid = p[K.myUid] ?: 0,
            myName = p[K.myName] ?: "",
        )
    }

    suspend fun saveServer(address: String, https: Boolean) = context.dataStore.edit {
        it[K.address] = address.trim(); it[K.https] = https
    }

    suspend fun saveLook(theme: AppTheme, dynamic: Boolean) = context.dataStore.edit {
        it[K.theme] = theme.name; it[K.dynamic] = dynamic
    }

    suspend fun saveSession(baseUrl: String, s: Session?) = context.dataStore.edit {
        if (s == null) {
            it.remove(K.token); it.remove(K.tokenFor); it.remove(K.myUid); it.remove(K.myName)
        } else {
            it[K.token] = s.token; it[K.tokenFor] = baseUrl; it[K.myUid] = s.user.uid; it[K.myName] = s.user.username
        }
    }
}
