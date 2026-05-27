package com.example.potholemapper.data

import android.content.Context
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.UUID

class SyncSettingsStore(context: Context) {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun load(): SyncSettings = SyncSettings(
        serverBaseUrl = preferences.getString(KEY_SERVER_BASE_URL, "").orEmpty(),
        deviceInstallId = getOrCreateDeviceInstallId()
    )

    fun saveServerBaseUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) {
            preferences.edit().remove(KEY_SERVER_BASE_URL).apply()
            return ""
        }

        val parsed = trimmed.toHttpUrlOrNull()
            ?: throw IllegalArgumentException("Enter a full website URL, for example http://192.168.1.20:8000/")

        val normalized = parsed.newBuilder()
            .encodedPath("/")
            .build()
            .toString()

        preferences.edit().putString(KEY_SERVER_BASE_URL, normalized).apply()
        return normalized
    }

    private fun getOrCreateDeviceInstallId(): String {
        val existing = preferences.getString(KEY_DEVICE_INSTALL_ID, null)
        if (!existing.isNullOrBlank()) {
            return existing
        }
        val generated = UUID.randomUUID().toString()
        preferences.edit().putString(KEY_DEVICE_INSTALL_ID, generated).apply()
        return generated
    }

    private companion object {
        const val PREFERENCES_NAME = "sync_settings"
        const val KEY_SERVER_BASE_URL = "server_base_url"
        const val KEY_DEVICE_INSTALL_ID = "device_install_id"
    }
}
