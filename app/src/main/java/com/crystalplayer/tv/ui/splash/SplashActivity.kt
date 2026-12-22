package com.crystalplayer.tv.ui.splash

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import com.crystalplayer.tv.R
import com.crystalplayer.tv.data.xtream.XtreamCredentialsStore
import com.crystalplayer.tv.ui.TvShellActivity
import com.crystalplayer.tv.ui.setup.XtreamSetupActivity

class SplashActivity : AppCompatActivity() {

    private val handler = Handler(Looper.getMainLooper())
    private val navigateRunnable = Runnable {
        val store = XtreamCredentialsStore(this)
        val next = if (store.hasCredentials()) {
            Intent(this, TvShellActivity::class.java)
        } else {
            Intent(this, XtreamSetupActivity::class.java)
        }
        startActivity(next)
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        findViewById<View>(R.id.splashContent)?.apply {
            alpha = 0f
            animate().alpha(1f).setDuration(450L).start()
        }

        handler.postDelayed(navigateRunnable, 1600L)
    }

    override fun onDestroy() {
        handler.removeCallbacks(navigateRunnable)
        super.onDestroy()
    }
}