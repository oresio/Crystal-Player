package com.crystalplayer.tv.xtream

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Stores Xtream credentials encrypted at rest.
 *
 * If Android Keystore cannot initialize the encrypted preferences, operations fail
 * closed. Credentials are never written to an unencrypted SharedPreferences file.
 */
class XtreamCredentialsStore(context: Context) {
    private val appContext = context.applicationContext

    @Volatile
    private var cachedPrefs: SharedPreferences? = null

    @Synchronized
    private fun prefs(): SharedPreferences {
        cachedPrefs?.let { return it }
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            appContext,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        ).also { cachedPrefs = it }
    }

    fun read(): XtreamCredentials? {
        val store = prefs()
        val host = store.getString(KEY_HOST, null)?.trim()?.trimEnd('/').orEmpty()
        val username = store.getString(KEY_USER, null)?.trim().orEmpty()
        val password = store.getString(KEY_PASS, null).orEmpty()
        if (host.isBlank() || username.isBlank() || password.isBlank()) return null
        return XtreamCredentials(host, username, password)
    }

    fun save(credentials: XtreamCredentials) {
        require(credentials.host.isNotBlank()) { "Servidor Xtream vazio." }
        require(credentials.username.isNotBlank()) { "Utilizador Xtream vazio." }
        require(credentials.password.isNotBlank()) { "Palavra-passe Xtream vazia." }
        val ok = prefs().edit()
            .putString(KEY_HOST, credentials.baseUrl())
            .putString(KEY_USER, credentials.username.trim())
            .putString(KEY_PASS, credentials.password)
            .commit()
        check(ok) { "Não foi possível guardar as credenciais cifradas." }
    }

    fun clear() {
        val ok = prefs().edit().clear().commit()
        check(ok) { "Não foi possível limpar as credenciais cifradas." }
    }

    companion object {
        private const val PREFS_NAME = "crystal_xtream_credentials"
        private const val KEY_HOST = "host"
        private const val KEY_USER = "username"
        private const val KEY_PASS = "password"
    }
}
