package com.crystalplayer.tv.ui.splash

import android.content.Intent
import android.os.Bundle
import android.util.AtomicFile
import android.view.View
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.crystalplayer.tv.R
import com.crystalplayer.tv.ui.shell.CrystalShellActivity
import com.crystalplayer.tv.xtream.XtreamClient
import com.crystalplayer.tv.xtream.XtreamCredentials
import com.crystalplayer.tv.xtream.XtreamCredentialsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class CrystalSplashActivity : AppCompatActivity() {
    private val store by lazy { XtreamCredentialsStore(this) }
    private val client = XtreamClient()
    private lateinit var progress: ProgressBar
    private lateinit var status: TextView
    private lateinit var addButton: TextView
    private var bootstrapJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_crystal_splash)
        progress = findViewById(R.id.progressSplash)
        status = findViewById(R.id.tvSplashStatus)
        addButton = findViewById(R.id.btnAddXtream)

        addButton.setOnFocusChangeListener { view, focused ->
            view.animate().scaleX(if (focused) 1.08f else 1f)
                .scaleY(if (focused) 1.08f else 1f)
                .translationZ(if (focused) 12f else 0f).setDuration(120L).start()
        }
        addButton.setOnClickListener {
            val saved = runCatching { store.read() }.getOrNull()
            XtreamCredentialsDialogFragment.newInstance(saved?.host, saved?.username, saved?.password)
                .show(supportFragmentManager, "crystal_xtream_credentials")
        }

        supportFragmentManager.setFragmentResultListener(
            XtreamCredentialsDialogFragment.RESULT_KEY, this
        ) { _, result ->
            val credentials = XtreamCredentials(
                result.getString(XtreamCredentialsDialogFragment.ARG_HOST).orEmpty(),
                result.getString(XtreamCredentialsDialogFragment.ARG_USER).orEmpty(),
                result.getString(XtreamCredentialsDialogFragment.ARG_PASS).orEmpty()
            )
            try {
                store.save(credentials)
                startBootstrap(credentials)
            } catch (error: Exception) {
                showSetupState(getString(R.string.xtream_save_failed, error.localizedMessage.orEmpty()))
            }
        }

        val credentials = try {
            store.read()
        } catch (_: Exception) {
            showSetupState(getString(R.string.xtream_secure_storage_error))
            null
        }
        if (credentials == null) {
            if (addButton.visibility != View.VISIBLE) showSetupState(getString(R.string.xtream_no_credentials))
        } else {
            startBootstrap(credentials)
        }
    }

    private fun showSetupState(message: String) {
        bootstrapJob?.cancel()
        progress.visibility = View.GONE
        status.text = message
        addButton.visibility = View.VISIBLE
        addButton.requestFocus()
    }

    private fun startBootstrap(credentials: XtreamCredentials) {
        bootstrapJob?.cancel()
        addButton.visibility = View.GONE
        progress.visibility = View.VISIBLE
        status.text = getString(R.string.xtream_authenticating)
        bootstrapJob = lifecycleScope.launch {
            try {
                if (!client.authenticate(credentials)) {
                    showSetupState(getString(R.string.xtream_invalid_credentials))
                    return@launch
                }

                status.text = getString(R.string.xtream_epg_sync)
                val xmltv = cacheDir.resolve("xtream_epg.xml")
                val xmltvReady = client.fetchXmlTvEpg(credentials, xmltv)
                if (xmltvReady) {
                    cacheDir.resolve("xtream_short_epg.json").delete()
                    status.text = getString(R.string.xtream_epg_ready)
                } else {
                    status.text = getString(R.string.xtream_epg_fallback)
                    syncShortEpgFallback(credentials)
                }
                startActivity(Intent(this@CrystalSplashActivity, CrystalShellActivity::class.java))
                finish()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                showSetupState(getString(R.string.xtream_connection_failed, error.localizedMessage.orEmpty()))
            }
        }
    }

    private suspend fun syncShortEpgFallback(credentials: XtreamCredentials) {
        val channels = client.fetchLiveStreams(credentials)
        val cached = JSONArray()
        channels.chunked(6).forEach { group ->
            val entries = coroutineScope {
                group.map { channel ->
                    async(Dispatchers.IO) {
                        channel.streamId to client.fetchShortEpg(credentials, channel.streamId, 10)
                    }
                }.awaitAll()
            }
            entries.forEach { (id, listings) ->
                if (listings.length() > 0) {
                    val channel = channels.firstOrNull { it.streamId == id }
                    cached.put(JSONObject()
                        .put("stream_id", id)
                        .put("epg_channel_id", channel?.epgChannelId.orEmpty())
                        .put("epg_listings", listings))
                }
            }
        }
        withContext(Dispatchers.IO) {
            val atomic = AtomicFile(cacheDir.resolve("xtream_short_epg.json"))
            var output: java.io.FileOutputStream? = null
            try {
                val stream = atomic.startWrite()
                output = stream
                stream.write(cached.toString().toByteArray(Charsets.UTF_8))
                atomic.finishWrite(stream)
                output = null
            } catch (error: Exception) {
                output?.let { atomic.failWrite(it) }
                throw error
            }
        }
    }

    override fun onDestroy() {
        bootstrapJob?.cancel()
        super.onDestroy()
    }
}