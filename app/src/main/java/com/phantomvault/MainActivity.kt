package com.phantomvault

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.view.MotionEvent
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.phantomvault.security.SessionManager
import com.phantomvault.security.SoundProfile
import com.phantomvault.ui.AppRoot
import com.phantomvault.ui.PhantomTheme

class MainActivity : FragmentActivity() {
    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                // Lock first, then remove this task so the launcher is shown when the screen wakes.
                SessionManager.onBackground(applicationContext)
                finishAndRemoveTask()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Recover the saved media level if Android killed the process during an unlocked session.
        SoundProfile.recoverInterruptedSession(applicationContext)
        // Block screenshots, screen recording and the recent-apps thumbnail.
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        ContextCompat.registerReceiver(
            this,
            screenOffReceiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent { PhantomTheme { AppRoot() } }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(screenOffReceiver) }
        super.onDestroy()
    }

    override fun onPause() {
        super.onPause()
        SessionManager.onBackground(applicationContext)
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) SessionManager.onStop(applicationContext)
    }

    override fun onResume() {
        super.onResume()
        SessionManager.onForeground(applicationContext)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        SessionManager.touch()
        return super.dispatchTouchEvent(ev)
    }
}
