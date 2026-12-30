package com.ahosola.scalelock

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class LockRulesTest {

    private val zone = ZoneId.of("Europe/Helsinki")
    private val config = LockConfig(true, LocalTime.of(5, 0), LocalTime.of(11, 0), 30)

    private fun at(h: Int, m: Int, day: Int = 10) = ZonedDateTime.of(2027, 1, day, h, m, 0, 0, zone)

    private fun state(
        now: ZonedDateTime,
        weighIn: Instant? = null,
        skipped: Boolean = false,
        c: LockConfig = config
    ) = LockRules.state(now, c, weighIn, skipped)

    @Test fun `only locks inside the chosen hours`() {
        assertEquals(LockState.Off, state(at(4, 59)))
        assertEquals(LockState.WaitingForWeighIn, state(at(5, 0)))
        assertEquals(LockState.WaitingForWeighIn, state(at(10, 59)))
        assertEquals(LockState.Off, state(at(11, 0)))
    }

    @Test fun `does nothing when switched off`() {
        assertEquals(LockState.Off, state(at(7, 0), c = config.copy(enabled = false)))
    }

    @Test fun `weigh-in starts the timer and then unlocks`() {
        val weighIn = at(7, 0).toInstant()
        assertEquals(LockState.MorningTimer(at(7, 30).toInstant()), state(at(7, 0), weighIn))
        assertEquals(LockState.MorningTimer(at(7, 30).toInstant()), state(at(7, 29), weighIn))
        assertEquals(LockState.Unlocked, state(at(7, 30), weighIn))
    }

    @Test fun `no timer unlocks right away`() {
        assertEquals(LockState.Unlocked, state(at(7, 0), at(7, 0).toInstant(), c = config.copy(timerMinutes = 0)))
    }

    @Test fun `timer never runs past the end time`() {
        val c = config.copy(timerMinutes = 120)
        assertEquals(LockState.MorningTimer(at(11, 0).toInstant()), state(at(10, 30), at(10, 30).toInstant(), c = c))
    }

    @Test fun `slow sync does not cost extra time`() {
        assertEquals(LockState.Unlocked, state(at(8, 0), at(7, 0).toInstant()))
    }

    @Test fun `early weigh-in counts, yesterday's does not`() {
        assertEquals(LockState.Unlocked, state(at(5, 0), at(3, 30).toInstant()))
        assertEquals(LockState.WaitingForWeighIn, state(at(5, 0), at(2, 59).toInstant()))
        assertEquals(LockState.WaitingForWeighIn, state(at(7, 0), at(7, 0, day = 9).toInstant()))
    }

    @Test fun `early margin stops at midnight`() {
        val c = config.copy(start = LocalTime.of(1, 0))
        assertEquals(at(0, 0).toInstant(), LockRules.earliestWeighIn(at(2, 0), c))
    }

    @Test fun `weigh-in from the future is ignored`() {
        assertEquals(LockState.WaitingForWeighIn, state(at(7, 0), at(8, 0).toInstant()))
    }

    @Test fun `skipping unlocks the day`() {
        assertEquals(LockState.Unlocked, state(at(7, 0), skipped = true))
    }

    @Test fun `works on the day the clocks change`() {
        val now = ZonedDateTime.of(2027, 3, 28, 5, 30, 0, 0, zone)
        assertEquals(LockState.WaitingForWeighIn, state(now))
        assertEquals(LockState.Unlocked, state(now, now.minusMinutes(30).toInstant()))
    }
}
