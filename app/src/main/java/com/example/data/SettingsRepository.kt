package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.RootfsPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "anux_settings")

data class AppSettings(
    val rootfsUrl: String = SettingsRepository.DEFAULT_ROOTFS_URL,
    val dnsServer: String = SettingsRepository.DEFAULT_DNS_SERVER,
    val darkTheme: Boolean = true
)

class SettingsRepository(private val context: Context) {

    companion object {
        const val DEFAULT_ROOTFS_URL =
            "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.2-base-arm64.tar.gz"
        const val DEFAULT_DNS_SERVER = "223.5.5.5"

        val ROOTFS_PRESETS = listOf(
            RootfsPreset(
                label = "Ubuntu 24.04.2 LTS (官方)",
                description = "Canonical Noble arm64 base",
                url = "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.2-base-arm64.tar.gz"
            ),
            RootfsPreset(
                label = "Ubuntu 24.04.2 LTS (清华镜像)",
                description = "TUNA 国内加速源 arm64",
                url = "https://mirrors.tuna.tsinghua.edu.cn/ubuntu-cdimage/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.2-base-arm64.tar.gz"
            ),
            RootfsPreset(
                label = "Ubuntu 22.04.5 LTS (官方)",
                description = "Canonical Jammy arm64 base",
                url = "https://cdimage.ubuntu.com/ubuntu-base/releases/22.04/release/ubuntu-base-22.04.5-base-arm64.tar.gz"
            )
        )

        private val KEY_ROOTFS_URL = stringPreferencesKey("rootfs_url")
        private val KEY_DNS_SERVER = stringPreferencesKey("dns_server")
        private val KEY_DARK_THEME = booleanPreferencesKey("dark_theme")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            rootfsUrl = prefs[KEY_ROOTFS_URL]?.takeIf { it.isNotBlank() } ?: DEFAULT_ROOTFS_URL,
            dnsServer = prefs[KEY_DNS_SERVER]?.takeIf { it.isNotBlank() } ?: DEFAULT_DNS_SERVER,
            darkTheme = prefs[KEY_DARK_THEME] ?: true
        )
    }

    suspend fun updateRootfsUrl(url: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_ROOTFS_URL] = url.trim()
        }
    }

    suspend fun updateDnsServer(dns: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_DNS_SERVER] = dns.trim()
        }
    }

    suspend fun updateDarkTheme(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[KEY_DARK_THEME] = enabled
        }
    }

    suspend fun resetDefaults() {
        context.dataStore.edit { prefs ->
            prefs[KEY_ROOTFS_URL] = DEFAULT_ROOTFS_URL
            prefs[KEY_DNS_SERVER] = DEFAULT_DNS_SERVER
        }
    }
}
