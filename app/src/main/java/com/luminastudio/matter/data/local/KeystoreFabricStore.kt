package com.luminastudio.matter.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.security.SecureRandom

/**
 * Local-only Android Keystore backed store for Matter fabric identifiers and local node allocation.
 * Never synced to cloud backup (allowBackup="false") and never shared with Google or bulb vendors.
 */
class KeystoreFabricStore(context: Context) {

    private val prefs: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "lumina_local_fabric_keystore",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun getOrCreateLocalFabricId(): Long {
        val existing = prefs.getLong(KEY_FABRIC_ID, -1L)
        if (existing > 0L) return existing
        val generated = (SecureRandom().nextLong() ushr 1).coerceAtLeast(0x1000L)
        prefs.edit().putLong(KEY_FABRIC_ID, generated).apply()
        return generated
    }

    fun allocateNextNodeId(): Long {
        val next = prefs.getLong(KEY_NEXT_NODE_ID, 2001L)
        prefs.edit().putLong(KEY_NEXT_NODE_ID, next + 1L).apply()
        return next
    }

    fun getActiveSelectedNodeId(): Long? {
        val id = prefs.getLong(KEY_ACTIVE_NODE_ID, -1L)
        return if (id > 0L) id else null
    }

    fun setActiveSelectedNodeId(nodeId: Long) {
        prefs.edit().putLong(KEY_ACTIVE_NODE_ID, nodeId).apply()
    }

    fun getSavedWifiSsid(): String =
        prefs.getString(KEY_WIFI_SSID, "") ?: ""

    fun getSavedWifiPassphrase(): String =
        prefs.getString(KEY_WIFI_PASSPHRASE, "") ?: ""

    fun saveWifiCredentials(ssid: String, passphrase: String) {
        val cleanedSsid = ssid.trim()
        if (cleanedSsid.isEmpty()) {
            clearSavedWifiCredentials()
            return
        }
        prefs.edit()
            .putString(KEY_WIFI_SSID, cleanedSsid)
            .putString(KEY_WIFI_PASSPHRASE, passphrase)
            .apply()
    }

    fun clearSavedWifiCredentials() {
        prefs.edit()
            .remove(KEY_WIFI_SSID)
            .remove(KEY_WIFI_PASSPHRASE)
            .apply()
    }

    companion object {
        private const val KEY_FABRIC_ID = "local_fabric_id"
        private const val KEY_NEXT_NODE_ID = "next_matter_node_id"
        private const val KEY_ACTIVE_NODE_ID = "active_selected_node_id"
        private const val KEY_WIFI_SSID = "local_wifi_ssid"
        private const val KEY_WIFI_PASSPHRASE = "local_wifi_passphrase"
    }
}
