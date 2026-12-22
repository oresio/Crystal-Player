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
            store.save(XtreamCredentials(server, user, pass))
            startActivity(Intent(this, TvShellActivity::class.java))
            finish()
        }
    }
}