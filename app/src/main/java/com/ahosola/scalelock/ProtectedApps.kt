package com.ahosola.scalelock

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager

/**
 * Apps that must stay usable: calls, messages, alarms, settings, the home screen and the
 * keyboard. They are looked up on the phone, because every manufacturer ships different ones.
 */
object ProtectedApps {

    private val ALWAYS = setOf(
        "android",
        "com.android.systemui",
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.incallui",
        "com.samsung.android.incallui",
        "com.android.emergency",
        "com.google.android.apps.safetyhub",
        "com.android.settings",
        "com.google.android.apps.healthdata",
        "com.google.android.healthconnect.controller",
        "com.android.healthconnect.controller",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller"
    )

    fun find(context: Context): Set<String> {
        val pm = context.packageManager
        fun handlers(intent: Intent) =
            pm.queryIntentActivities(intent, 0).map { it.activityInfo.packageName }

        return buildSet {
            addAll(ALWAYS)
            add(context.packageName)
            Prefs(context).scaleApp?.let(::add)

            context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage?.let(::add)
            Telephony.Sms.getDefaultSmsPackage(context)?.let(::add)
            Settings.Secure.getString(
                context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD
            )?.substringBefore('/')?.let(::add)

            addAll(homeApps(context))
            addAll(handlers(Intent(AlarmClock.ACTION_SHOW_ALARMS)))
            addAll(handlers(Intent(Settings.ACTION_SETTINGS)))
            // Only phone apps that came with the device: many chat apps also accept phone numbers.
            handlers(Intent(Intent.ACTION_DIAL, Uri.parse("tel:")))
                .filter { isSystemApp(pm, it) }
                .let(::addAll)
        }
    }

    fun homeApps(context: Context): Set<String> =
        context.packageManager
            .queryIntentActivities(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0
            )
            .map { it.activityInfo.packageName }
            .toSet()

    private fun isSystemApp(pm: PackageManager, pkg: String): Boolean = try {
        val flags = pm.getApplicationInfo(pkg, 0).flags
        flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM != 0
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }
}
