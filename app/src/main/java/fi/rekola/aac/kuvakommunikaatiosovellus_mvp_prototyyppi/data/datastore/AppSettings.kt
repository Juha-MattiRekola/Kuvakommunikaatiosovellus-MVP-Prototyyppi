package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore

enum class NavBarPosition { BOTTOM, TOP, LEFT, RIGHT }
enum class EnlargeSpeed { SLOW, MEDIUM, FAST, OFF }
enum class WordSupportMode { OFF, SYLLABLES, INFLECTIONS }
enum class EditProtectionType { NONE, PIN, MATH, SWIPE }
enum class KeepScreenOnMode { OFF, ALWAYS, DURATION, UNTIL_TIME }
enum class ScanMethod { AUTOMATIC, MANUAL }

/** Käyttötilan yhteiset valinnat. Tallennetut arvot eivät riipu hetkellisestä ikkunakoosta. */
data class AppSettings(
    val portraitColumns: Int = 3,
    val landscapeColumns: Int = 5,
    val showMessageBar: Boolean = true,
    val showMessageBarArrows: Boolean = false,
    val navBarPosition: NavBarPosition = NavBarPosition.BOTTOM,
    val showGridScrollArrows: Boolean = false,
    val minPressDurationMs: Long = 0L,
    val doubleTapBlockMs: Long = 300L,
    val enlargeSpeed: EnlargeSpeed = EnlargeSpeed.MEDIUM,
    val hapticFeedbackEnabled: Boolean = true,
    val globalAudioVolume: Float = 1.0f,
    val globalSpeechRate: Float = 1.0f,
    val globalSpeechPitch: Float = 1.0f,
    val speakOnCardTap: Boolean = true,
    val wordSupportMode: WordSupportMode = WordSupportMode.OFF,
    val syllableLimitFirstThree: Boolean = false,
    val editProtectionType: EditProtectionType = EditProtectionType.MATH,
    val editPinCode: String = "1234",
    val keepScreenOnMode: KeepScreenOnMode = KeepScreenOnMode.OFF,
    val keepScreenOnMinutes: Int = 30,
    val keepScreenOnUntilHour: Int = 20,
    val keepScreenOnUntilMinute: Int = 0,
    val scanModeEnabled: Boolean = false,
    val scanIntervalMs: Long = 2000L,
    val scanMethod: ScanMethod = ScanMethod.AUTOMATIC,
    val scanIncludeNavigation: Boolean = true,
    val scanShowManualControls: Boolean = true,
    val shortenLongTileLabels: Boolean = false,
    val smartSentenceFormatting: Boolean = false,
    val hideSystemNavigationBar: Boolean = true,
) {
    // Vanhojen ZIP- ja DataStore-tietojen ääriarvoja ei kirjoiteta yli muiden asetusten muuttuessa.
    val landscapeGridColumns: Int get() = landscapeColumns.coerceIn(3, 7)

    init {
        require(portraitColumns > 0 && landscapeColumns > 0) { "Sarakkeita on oltava vähintään yksi." }
        require(minPressDurationMs >= 0 && doubleTapBlockMs >= 0 && scanIntervalMs > 0) {
            "Painallusviive ei saa olla negatiivinen ja skannausvälin on oltava positiivinen."
        }
        require(globalAudioVolume in 0f..1f) { "Äänenvoimakkuuden on oltava välillä 0–1." }
        require(globalSpeechRate.isFinite() && globalSpeechRate > 0f &&
            globalSpeechPitch.isFinite() && globalSpeechPitch > 0f) {
            "Puheen nopeuden ja korkeuden on oltava positiivisia."
        }
        require(editPinCode.isNotEmpty() && editPinCode.all { it in '0'..'9' }) {
            "PIN-koodi saa sisältää vain numeroita."
        }
        require(keepScreenOnMinutes > 0 && keepScreenOnUntilHour in 0..23 && keepScreenOnUntilMinute in 0..59) {
            "Tarkista näytön päälläoloaika."
        }
    }
}
