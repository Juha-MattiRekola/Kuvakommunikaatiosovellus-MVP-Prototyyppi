package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.AppSettings
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.KeepScreenOnMode
import java.time.LocalDateTime
import java.time.LocalTime

object KeepScreenOnEvaluator {
    /** Aikajakso alkaa viimeisestä kosketuksesta. Kellonaikaraja koskee jokaista päivää erikseen. */
    fun shouldKeepScreenOn(settings: AppSettings, now: LocalDateTime, lastActivity: LocalDateTime): Boolean =
        when (settings.keepScreenOnMode) {
            KeepScreenOnMode.OFF -> false
            KeepScreenOnMode.ALWAYS -> true
            KeepScreenOnMode.DURATION -> now.isBefore(lastActivity.plusMinutes(settings.keepScreenOnMinutes.toLong()))
            KeepScreenOnMode.UNTIL_TIME -> now.toLocalTime().isBefore(
                LocalTime.of(settings.keepScreenOnUntilHour, settings.keepScreenOnUntilMinute),
            )
        }
}
