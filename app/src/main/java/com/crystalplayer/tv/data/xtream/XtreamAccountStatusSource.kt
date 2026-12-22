package com.crystalplayer.tv.data.xtream

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class XtreamAccountStatus(
    val status: String, val expiry: String, val active: Boolean
)

class XtreamAccountStatusSource {
    fun fetch(credentials: XtreamCredentials): XtreamAccountStatus {
        val u = URLEncoder.encode(credentials.username, "UTF-8")
        val p = URLEncoder.encode(credentials.password, "UTF-8")
        val endpoint = credentials.serverUrl.trimEnd('/') + "/player_api.php?username=$u&password=$p"
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000; readTimeout = 10000; requestMethod = "GET"
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) return XtreamAccountStatus("Erro HTTP $code", "Indisponível", false)
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val user = json.optJSONObject("user_info") ?: return XtreamAccountStatus("Resposta inválida", "Indisponível", false)
            val active = user.optInt("auth", 0) == 1 && user.optString("status").equals("Active", true)
            val exp = user.optString("exp_date").takeIf { it.isNotBlank() && it != "null" }
            val expiry = exp?.toLongOrNull()?.let { java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.getDefault()).format(java.util.Date(it * 1000L)) }
                ?: "Sem data indicada"
            return XtreamAccountStatus(if (active) "Ativa" else user.optString("status").ifBlank { "Inativa" }, expiry, active)
        } finally { conn.disconnect() }
    }
}