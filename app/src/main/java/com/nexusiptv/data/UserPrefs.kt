package com.nexusiptv.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "nexus_iptv_prefs")
class UserPrefs(private val context: Context) {
    private object Keys {
        val SERVER_URL = stringPreferencesKey("xtream_server_url")
        val USERNAME = stringPreferencesKey("xtream_username")
        val PASSWORD = stringPreferencesKey("xtream_password")
    }
    val credentials: Flow<XtreamCredentials> = context.dataStore.data.map { prefs ->
        XtreamCredentials(prefs[Keys.SERVER_URL] ?: "", prefs[Keys.USERNAME] ?: "", prefs[Keys.PASSWORD] ?: "")
    }
    suspend fun saveCredentials(creds: XtreamCredentials) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SERVER_URL] = creds.serverUrl.trim()
            prefs[Keys.USERNAME] = creds.username.trim()
            prefs[Keys.PASSWORD] = creds.password
        }
    }
}
