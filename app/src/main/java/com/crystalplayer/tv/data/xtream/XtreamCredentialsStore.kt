package com.crystalplayer.tv.data.xtream

import android.content.Context

data class XtreamCredentials(
    val serverUrl: String,
    val username: String,
    val password: String
) {
    fun isValid(): Boolean =
        serverUrl.isNotBlank() && username.isNotBlank() && password.isNotBlank()
}

class XtreamCredentialsStore(context: Context) {
    private val prefs = context.getSharedPreferences("crystal_xtream_prefs", Context.MODE_PRIVATE)

    fun load(): XtreamCredentials? {
        val server = prefs.getString(KEY_SERVER, "")?.trim().orEmpty()
        val user = prefs.getString(KEY_USER, "")?.trim().orEmpty()
        val pass = prefs.getString(KEY_PASS, "")?.trim().orEmpty()
        val creds = XtreamCredentials(server, user, pass)
        return creds.takeIf { it.isValid() }
    }

    fun save(credentials: XtreamCredentials) {
        val normalizedServer = credentials.serverUrl.trim().trimEnd('/')
        prefs.edit()
            .putString(KEY_SERVER, normalizedServer)
            .putString(KEY_USER, credentials.username.trim())
            .putString(KEY_PASS, credentials.password.trim())
            .apply()
    }

    fun hasCredentials(): Boolean = load() != null

    fun clear() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val KEY_SERVER = "server_url"
        private const val KEY_USER = "username"
        private const val KEY_PASS = "password"
    }
}