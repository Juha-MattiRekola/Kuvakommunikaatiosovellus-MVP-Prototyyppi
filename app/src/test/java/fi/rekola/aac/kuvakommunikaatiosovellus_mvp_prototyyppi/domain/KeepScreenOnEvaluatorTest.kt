package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.AppSettings
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.KeepScreenOnMode
import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Test

class KeepScreenOnEvaluatorTest {
    private val morning = LocalDateTime.of(2026, 12, 10, 10, 0)
    private fun evaluate(mode: KeepScreenOnMode, now: LocalDateTime = morning, last: LocalDateTime = morning) =
        KeepScreenOnEvaluator.shouldKeepScreenOn(AppSettings(keepScreenOnMode = mode,
            keepScreenOnMinutes = 30, keepScreenOnUntilHour = 20, keepScreenOnUntilMinute = 15), now, last)

    @Test fun offNeverKeepsScreenAwake() {
        assertFalse(evaluate(KeepScreenOnMode.OFF))
    }

    @Test fun alwaysIgnoresElapsedTimeAndMidnight() {
        assertTrue(evaluate(KeepScreenOnMode.ALWAYS, morning.plusDays(2)))
    }

    @Test fun durationExpiresExactlyAtDeadline() {
        assertTrue(evaluate(KeepScreenOnMode.DURATION, morning.plusMinutes(30).minusNanos(1)))
        assertFalse(evaluate(KeepScreenOnMode.DURATION, morning.plusMinutes(30)))
        assertFalse(evaluate(KeepScreenOnMode.DURATION, morning.plusHours(1)))
    }

    @Test fun activityRestartsDurationAlsoAcrossMidnight() {
        val late = morning.withHour(23).withMinute(50)
        assertTrue(evaluate(KeepScreenOnMode.DURATION, late.plusMinutes(20), late))
        assertFalse(evaluate(KeepScreenOnMode.DURATION, late.plusMinutes(30), late))
        assertTrue(evaluate(KeepScreenOnMode.DURATION, morning.plusHours(1), morning.plusMinutes(50)))
    }

    @Test fun untilTimeUsesDailyClockAndExcludesDeadline() {
        val deadline = morning.withHour(20).withMinute(15)
        assertTrue(evaluate(KeepScreenOnMode.UNTIL_TIME, deadline.minusNanos(1)))
        assertFalse(evaluate(KeepScreenOnMode.UNTIL_TIME, deadline))
        assertFalse(evaluate(KeepScreenOnMode.UNTIL_TIME, deadline.plusMinutes(1)))
        assertFalse(evaluate(KeepScreenOnMode.UNTIL_TIME, morning.withHour(23).withMinute(59)))
        assertTrue(evaluate(KeepScreenOnMode.UNTIL_TIME, morning.plusDays(1).toLocalDate().atStartOfDay()))
    }

    @Test fun midnightDeadlineNeverExtendsToFollowingDay() {
        val settings = AppSettings(keepScreenOnMode = KeepScreenOnMode.UNTIL_TIME,
            keepScreenOnUntilHour = 0, keepScreenOnUntilMinute = 0)
        assertFalse(KeepScreenOnEvaluator.shouldKeepScreenOn(settings, morning.toLocalDate().atStartOfDay(), morning))
        assertFalse(KeepScreenOnEvaluator.shouldKeepScreenOn(settings, morning, morning))
    }
}
