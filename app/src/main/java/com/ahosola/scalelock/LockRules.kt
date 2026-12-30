package com.ahosola.scalelock

import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZonedDateTime

/** What the lock is doing at a given moment. */
sealed interface LockState {
    /** Switched off, or outside the lock hours. */
    data object Off : LockState

    /** Locked until today's weigh-in shows up. */
    data object WaitingForWeighIn : LockState

    /** Weighed in; still locked until [until] so there is time for the morning routine. */
    data class MorningTimer(val until: Instant) : LockState

    /** Done for today. */
    data object Unlocked : LockState

    val isLocked: Boolean
        get() = this is WaitingForWeighIn || this is MorningTimer
}

data class LockConfig(
    val enabled: Boolean,
    val start: LocalTime,
    val end: LocalTime,
    val timerMinutes: Int
)

/** The whole locking decision, kept free of Android classes so it can be tested on its own. */
object LockRules {

    /** People who get up a bit before the lock starts can weigh in early and have it count. */
    private const val EARLY_WEIGH_IN_HOURS = 2L

    fun state(
        now: ZonedDateTime,
        config: LockConfig,
        weighedInAt: Instant?,
        skippedToday: Boolean
    ): LockState {
        if (!config.enabled) return LockState.Off

        val time = now.toLocalTime()
        // The end time always wins, so a broken scale or sync can never lock someone out all day.
        if (time.isBefore(config.start) || !time.isBefore(config.end)) return LockState.Off
        if (skippedToday) return LockState.Unlocked

        val counts = weighedInAt != null &&
            !weighedInAt.isBefore(earliestWeighIn(now, config)) &&
            !weighedInAt.isAfter(now.toInstant())
        if (!counts) return LockState.WaitingForWeighIn

        val timerEnd = weighedInAt.plus(Duration.ofMinutes(config.timerMinutes.toLong()))
        if (!timerEnd.isAfter(now.toInstant())) return LockState.Unlocked

        val windowEnd = now.with(config.end).toInstant()
        return LockState.MorningTimer(minOf(timerEnd, windowEnd))
    }

    /** The earliest moment today from which a weigh-in counts. */
    fun earliestWeighIn(now: ZonedDateTime, config: LockConfig): Instant {
        val midnight = now.toLocalDate().atStartOfDay(now.zone)
        val early = now.with(config.start).minusHours(EARLY_WEIGH_IN_HOURS)
        return (if (early.isBefore(midnight)) midnight else early).toInstant()
    }
}
