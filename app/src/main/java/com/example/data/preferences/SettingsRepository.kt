package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "monitor_settings")

data class AppSettings(
    val streamUrl: String = DEFAULT_STREAM_URL,
    val targetBot: String = DEFAULT_TARGET_BOT,
    val autoFillName: String = "",
    val autoFillPhone: String = "",
    val autoFillRegion: String = "",
    val pollIntervalSec: Int = 5,
    val sendWithAllActiveAccounts: Boolean = true,
    val defaultApiId: String = resolvedBundledApiId(),
    val defaultApiHash: String = resolvedBundledApiHash(),
    val bannerKeywords: String = DEFAULT_KEYWORDS
) {
    companion object {
        const val DEFAULT_STREAM_URL = "https://stream8.cinerama.uz/1014/tracks-v1a1/playlist.m3u8"
        const val DEFAULT_TARGET_BOT = "@Milliydaman_bot"
        const val DEFAULT_KEYWORDS = "MILLIY,PROMO,KOD,AKSIYA,BONUS,YUTUQ,MILLIYDAMAN,BOT"

        fun resolvedBundledApiId(): String {
            val raw = runCatching { BuildConfig.TELEGRAM_API_ID }.getOrDefault("")
            return if (raw.isBlank() || raw.contains("YOUR_TELEGRAM")) "" else raw.trim()
        }

        fun resolvedBundledApiHash(): String {
            val raw = runCatching { BuildConfig.TELEGRAM_API_HASH }.getOrDefault("")
            return if (raw.isBlank() || raw.contains("YOUR_TELEGRAM")) "" else raw.trim()
        }
    }
}

class SettingsRepository(private val context: Context) {

    private object Keys {
        val STREAM_URL = stringPreferencesKey("stream_url")
        val TARGET_BOT = stringPreferencesKey("target_bot")
        val AUTO_FILL_NAME = stringPreferencesKey("auto_fill_name")
        val AUTO_FILL_PHONE = stringPreferencesKey("auto_fill_phone")
        val AUTO_FILL_REGION = stringPreferencesKey("auto_fill_region")
        val POLL_INTERVAL_SEC = intPreferencesKey("poll_interval_sec")
        val SEND_ALL_ACCOUNTS = booleanPreferencesKey("send_all_accounts")
        val DEFAULT_API_ID = stringPreferencesKey("default_api_id")
        val DEFAULT_API_HASH = stringPreferencesKey("default_api_hash")
        val BANNER_KEYWORDS = stringPreferencesKey("banner_keywords")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            streamUrl = prefs[Keys.STREAM_URL]?.takeIf { it.isNotBlank() } ?: AppSettings.DEFAULT_STREAM_URL,
            targetBot = prefs[Keys.TARGET_BOT]?.takeIf { it.isNotBlank() } ?: AppSettings.DEFAULT_TARGET_BOT,
            autoFillName = prefs[Keys.AUTO_FILL_NAME] ?: "",
            autoFillPhone = prefs[Keys.AUTO_FILL_PHONE] ?: "",
            autoFillRegion = prefs[Keys.AUTO_FILL_REGION] ?: "",
            pollIntervalSec = (prefs[Keys.POLL_INTERVAL_SEC] ?: 5).coerceIn(3, 30),
            sendWithAllActiveAccounts = prefs[Keys.SEND_ALL_ACCOUNTS] ?: true,
            defaultApiId = prefs[Keys.DEFAULT_API_ID]?.takeIf { it.isNotBlank() }
                ?: AppSettings.resolvedBundledApiId(),
            defaultApiHash = prefs[Keys.DEFAULT_API_HASH]?.takeIf { it.isNotBlank() }
                ?: AppSettings.resolvedBundledApiHash(),
            bannerKeywords = prefs[Keys.BANNER_KEYWORDS]?.takeIf { it.isNotBlank() } ?: AppSettings.DEFAULT_KEYWORDS
        )
    }

    suspend fun getCurrentSettings(): AppSettings = settingsFlow.first()

    suspend fun saveSettings(settings: AppSettings) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.STREAM_URL] = settings.streamUrl.trim().ifBlank { AppSettings.DEFAULT_STREAM_URL }
            prefs[Keys.TARGET_BOT] = normalizeBotUsername(settings.targetBot)
            prefs[Keys.AUTO_FILL_NAME] = settings.autoFillName.trim()
            prefs[Keys.AUTO_FILL_PHONE] = settings.autoFillPhone.trim()
            prefs[Keys.AUTO_FILL_REGION] = settings.autoFillRegion.trim()
            prefs[Keys.POLL_INTERVAL_SEC] = settings.pollIntervalSec.coerceIn(3, 30)
            prefs[Keys.SEND_ALL_ACCOUNTS] = settings.sendWithAllActiveAccounts
            prefs[Keys.DEFAULT_API_ID] = settings.defaultApiId.trim()
            prefs[Keys.DEFAULT_API_HASH] = settings.defaultApiHash.trim()
            prefs[Keys.BANNER_KEYWORDS] = settings.bannerKeywords.trim().ifBlank { AppSettings.DEFAULT_KEYWORDS }
        }
    }

    suspend fun saveApiCredentials(apiId: String, apiHash: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.DEFAULT_API_ID] = apiId.trim()
            prefs[Keys.DEFAULT_API_HASH] = apiHash.trim()
        }
    }

    suspend fun savePollInterval(seconds: Int) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.POLL_INTERVAL_SEC] = seconds.coerceIn(3, 30)
        }
    }

    private fun normalizeBotUsername(raw: String): String {
        val cleaned = raw.trim().ifBlank { AppSettings.DEFAULT_TARGET_BOT }
        return if (cleaned.startsWith("@")) cleaned else "@$cleaned"
    }
}
