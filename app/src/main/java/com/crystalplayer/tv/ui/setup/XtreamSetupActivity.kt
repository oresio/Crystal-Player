package com.crystalplayer.tv.ui.setup

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.crystalplayer.tv.R
import com.crystalplayer.tv.data.xtream.XtreamCredentials
import com.crystalplayer.tv.data.xtream.XtreamCredentialsStore
import com.crystalplayer.tv.data.xtream.LiveChannelsSession
import com.crystalplayer.tv.home.SearchCatalogSession
import com.crystalplayer.tv.ui.TvShellActivity

class XtreamSetupActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_xtream_setup)

        val store = XtreamCredentialsStore(this)
        val inputServer = findViewById<EditText>(R.id.inputServerUrl)
        val inputUser = findViewById<EditText>(R.id.inputUsername)
        val inputPass = findViewById<EditText>(R.id.inputPassword)
        val tvError = findViewById<TextView>(R.id.tvSetupError)
        val btnSave = findViewById<Button>(R.id.btnSaveXtream)

        store.load()?.let { existing ->
            inputServer.setText(existing.serverUrl)
            inputUser.setText(existing.username)
            inputPass.setText(existing.password)
        }

        inputServer.requestFocus()

        btnSave.setOnClickListener {
            val server = inputServer.text.toString().trim()
            val user = inputUser.text.toString().trim()
            val pass = inputPass.text.toString().trim()

            if (server.isBlank() || user.isBlank() || pass.isBlank()) {
                tvError.text = "Preenche servidor, utilizador e palavra-passe."
                tvError.visibility = View.VISIBLE
                return@setOnClickListener
            }
            if (!server.startsWith("http://") && !server.startsWith("https://")) {
                tvError.text = "O endereço tem de começar por http:// ou https://"
                tvError.visibility = View.VISIBLE
                return@setOnClickListener
            }

            tvError.visibility = View.GONE
            btnSave.isEnabled = false
            btnSave.text = "A validar..."

            validateXtream(server, user, pass) { valid, error ->
                btnSave.isEnabled = true
                btnSave.text = "Guardar e entrar"

                if (!valid) {
                    tvError.text = error ?: "Não foi possível validar a conta Xtream."
                    tvError.visibility = View.VISIBLE
                    return@validateXtream
                }

                SearchCatalogSession.clear()
                store.save(XtreamCredentials(server, user, pass))
                startActivity(Intent(this, TvShellActivity::class.java))
                finish()
            }
        }
    }

    private fun validateXtream(
        serverUrl: String,
        username: String,
        password: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        Thread {
            try {
                val base = serverUrl.trim().trimEnd('/')
                val url = java.net.URL(
                    "$base/player_api.php?username=${java.net.URLEncoder.encode(username, "UTF-8")}" +
                        "&password=${java.net.URLEncoder.encode(password, "UTF-8")}"
                )
                val conn = (url.openConnection() as java.net.HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 8000
                    requestMethod = "GET"
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = org.json.JSONObject(body)
                val auth = json.optJSONObject("user_info")?.optInt("auth", 0) ?: 0
                val ok = conn.responseCode == 200 && auth == 1
                val msg = if (ok) null else "Credenciais inválidas ou conta inativa."
                conn.disconnect()
                runOnUiThread { onResult(ok, msg) }
            } catch (_: Exception) {
                runOnUiThread {
                    onResult(false, "Não foi possível contactar o servidor Xtream.")
                }
            }
        }.start()
    }
}
