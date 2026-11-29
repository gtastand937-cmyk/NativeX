package com.example.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "uab_settings"
)

data class AppSettings(
    val serverUrl: String = "http://10.0.2.2:8787",
    val apiToken: String = "",
    val themePreference: ThemePreference = ThemePreference.DARK,
    val defaultMinSdk: Int = 24,
    val defaultTargetSdk: Int = 35,
    val autoVerifyApk: Boolean = true,
    val cleanBuildCacheOnFailure: Boolean = false,
    val customKeystoreAlias: String = "upload",
    val customKeystoreBase64: String = ""
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val SERVER_URL = stringPreferencesKey("server_url")
        val API_TOKEN = stringPreferencesKey("api_token")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DEFAULT_MIN_SDK = intPreferencesKey("default_min_sdk")
        val DEFAULT_TARGET_SDK = intPreferencesKey("default_target_sdk")
        val AUTO_VERIFY_APK = booleanPreferencesKey("auto_verify_apk")
        val CLEAN_CACHE_ON_FAIL = booleanPreferencesKey("clean_cache_on_fail")
        val KEYSTORE_ALIAS = stringPreferencesKey("keystore_alias")
        val KEYSTORE_BASE64 = stringPreferencesKey("keystore_base64")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        val themeStr = prefs[Keys.THEME_MODE] ?: ThemePreference.DARK.name
        val theme = runCatching { ThemePreference.valueOf(themeStr) }
            .getOrDefault(ThemePreference.DARK)
        AppSettings(
            serverUrl = prefs[Keys.SERVER_URL] ?: "http://10.0.2.2:8787",
            apiToken = prefs[Keys.API_TOKEN] ?: "",
            themePreference = theme,
            defaultMinSdk = prefs[Keys.DEFAULT_MIN_SDK] ?: 24,
            defaultTargetSdk = prefs[Keys.DEFAULT_TARGET_SDK] ?: 35,
            autoVerifyApk = prefs[Keys.AUTO_VERIFY_APK] ?: true,
            cleanBuildCacheOnFailure = prefs[Keys.CLEAN_CACHE_ON_FAIL] ?: false,
            customKeystoreAlias = prefs[Keys.KEYSTORE_ALIAS] ?: "upload",
            customKeystoreBase64 = prefs[Keys.KEYSTORE_BASE64] ?: ""
        )
    }

    suspend fun updateServerConnection(url: String, token: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.SERVER_URL] = url.trim().trimEnd('/')
            prefs[Keys.API_TOKEN] = token.trim()
        }
    }

    suspend fun updateTheme(theme: ThemePreference) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = theme.name
        }
    }

    suspend fun updateSdkDefaults(minSdk: Int, targetSdk: Int) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.DEFAULT_MIN_SDK] = minSdk.coerceIn(21, 36)
            prefs[Keys.DEFAULT_TARGET_SDK] = targetSdk.coerceIn(minSdk, 36)
        }
    }

    suspend fun updateBuildOptions(autoVerify: Boolean, cleanOnFail: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.AUTO_VERIFY_APK] = autoVerify
            prefs[Keys.CLEAN_CACHE_ON_FAIL] = cleanOnFail
        }
    }

    suspend fun updateSigningKeystore(alias: String, keystoreBase64: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.KEYSTORE_ALIAS] = alias.ifBlank { "upload" }
            prefs[Keys.KEYSTORE_BASE64] = keystoreBase64
        }
    }
}
