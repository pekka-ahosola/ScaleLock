package com.ahosola.scalelock

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat

/**
 * Sees which app comes to the front and covers it with the lock screen if it is blocked.
 * It cannot read what is on the screen (canRetrieveWindowContent is false).
 */
class AppBlockerService : AccessibilityService() {

    private var frontApp: String? = null

    /** Catches an app that was already open when the lock started, or when the phone wakes up. */
    private val recheck = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = coverIfBlocked()
    }

    private var registered = false

    override fun onServiceConnected() {
        if (registered) return
        val filter = IntentFilter(Intent.ACTION_TIME_TICK).apply {
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(this, recheck, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        registered = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        // The notification shade and the keyboard sit on top of an app without replacing it.
        if (pkg == "com.android.systemui" || pkg == keyboard()) return
        frontApp = pkg
        coverIfBlocked()
    }

    private fun coverIfBlocked() {
        val pkg = frontApp ?: return
        val prefs = Prefs(this)
        if (!prefs.state().isLocked) return
        if (pkg !in prefs.blockedApps || pkg in ProtectedApps.find(this)) return
        startActivity(
            Intent(this, LockActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        )
    }

    private fun keyboard(): String? =
        Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            ?.substringBefore('/')

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (registered) unregisterReceiver(recheck)
        registered = false
        super.onDestroy()
    }
}
