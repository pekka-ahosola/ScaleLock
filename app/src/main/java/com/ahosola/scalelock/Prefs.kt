package com.ahosola.scalelock

import android.content.Context
import androidx.core.content.edit
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/**
 * Settings, stored only on this phone. The time of the latest weigh-in is saved;
 * the weight itself never is.
 */
class Prefs(context: Context) {

    private val sp = context.applicationContext
        .getSharedPreferences("scalelock", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = sp.getBoolean("enabled", true)
        set(v) = sp.edit { putBoolean("enabled", v) }

    var start: LocalTime
        get() = LocalTime.ofSecondOfDay(sp.getInt("start_min", 5 * 60) * 60L)
        set(v) = sp.edit { putInt("start_min", v.hour * 60 + v.minute) }

    var end: LocalTime
        get() = LocalTime.ofSecondOfDay(sp.getInt("end_min", 11 * 60) * 60L)
        set(v) = sp.edit { putInt("end_min", v.hour * 60 + v.minute) }

    var timerMinutes: Int
        get() = sp.getInt("timer_min", 30)
        set(v) = sp.edit { putInt("timer_min", v) }

    var blockedApps: Set<String>
        get() = sp.getStringSet("blocked", emptySet())!!.toSet()
        set(v) = sp.edit { putStringSet("blocked", v) }

    /** The app that syncs the scale. It is never blocked, and the lock screen can open it. */
    var scaleApp: String?
        get() = sp.getString("scale_app", null)
        set(v) = sp.edit { putString("scale_app", v) }

    var weighedInAt: Instant?
        get() = sp.getLong("weighed_in_at", 0L).takeIf { it > 0 }?.let(Instant::ofEpochMilli)
        set(v) = sp.edit { putLong("weighed_in_at", v?.toEpochMilli() ?: 0L) }

    var skippedOn: LocalDate?
        get() = sp.getString("skipped_on", null)?.let(LocalDate::parse)
        set(v) = sp.edit { putString("skipped_on", v?.toString()) }

    val config: LockConfig
        get() = LockConfig(enabled, start, end, timerMinutes)

    fun state(now: ZonedDateTime = ZonedDateTime.now()): LockState =
        LockRules.state(now, config, weighedInAt, skippedOn == now.toLocalDate())
}
