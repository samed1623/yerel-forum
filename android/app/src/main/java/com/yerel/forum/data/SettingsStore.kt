package com.yerel.forum.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "ayarlar")

data class AppSettings(
    /** Kullanıcının girdiği domain / IP. Ör: "192.168.1.20:3000", "forum.benimsite.com" */
    val address: String = "",
    val https: Boolean = false,
    val nickname: String = "",
    val dynamicColor: Boolean = false,
) {
    val isConfigured get() = address.isNotBlank()

    /** Girilen adresi tam URL'e çevirir. Kullanıcı http:// yazdıysa ona dokunmaz. */
    val baseUrl: String
        get() {
            val a = address.trim().trimEnd('/')
            if (a.isEmpty()) return ""
            return if ("://" in a) a else (if (https) "https://" else "http://") + a
        }

    val author get() = nickname.ifBlank { "Anonim" }
}

class SettingsStore(private val context: Context) {
    private object K {
        val address = stringPreferencesKey("address")
        val https = booleanPreferencesKey("https")
        val nickname = stringPreferencesKey("nickname")
        val dynamic = booleanPreferencesKey("dynamic_color")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            address = p[K.address] ?: "",
            https = p[K.https] ?: false,
            nickname = p[K.nickname] ?: "",
            dynamicColor = p[K.dynamic] ?: false,
        )
    }

    suspend fun save(s: AppSettings) {
        context.dataStore.edit { p ->
            p[K.address] = s.address.trim()
            p[K.https] = s.https
            p[K.nickname] = s.nickname.trim()
            p[K.dynamic] = s.dynamicColor
        }
    }
}
