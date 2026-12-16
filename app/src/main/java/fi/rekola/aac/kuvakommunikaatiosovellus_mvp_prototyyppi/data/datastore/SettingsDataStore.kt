package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONObject

val Context.aacSettingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "aac_settings")

internal data class BackupSettingsSnapshot(
    val settings: AppSettings,
    val practiceCounts: String,
    val hiddenLibraryImages: Set<String>,
)

/** Eristää pysyvät avaimet käyttöliittymästä. Vanhoista asennuksista puuttuvat valinnat saavat oletusarvot. */
class SettingsDataStore(private val dataStore: DataStore<Preferences>) {
    val settings: Flow<AppSettings> = dataStore.data.map(::read)

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        updateSettings(transform = transform)
    }

    suspend fun consumeSyllablePractice(key: String): Boolean {
        require(key.matches(Regex("(card|folder|hotspot)_[0-9]+"))) { "Harjoittelun tunniste on virheellinen." }
        var accepted = false
        dataStore.edit { preferences ->
            val counts = JSONObject(preferences[Keys.syllablePracticeCounts] ?: "{}")
            val previous = counts.optInt(key, 0).coerceIn(0, 3)
            accepted = previous < 3
            if (accepted) {
                counts.put(key, previous + 1)
                preferences[Keys.syllablePracticeCounts] = counts.toString()
            }
        }
        return accepted
    }

    suspend fun resetSyllablePractice() {
        dataStore.edit { it.remove(Keys.syllablePracticeCounts) }
    }

    suspend fun practiceCountsSnapshot(): String =
        dataStore.data.first()[Keys.syllablePracticeCounts] ?: "{}"

    suspend fun hiddenLibraryImages(): Set<String> =
        dataStore.data.first()[Keys.hiddenLibraryImages].orEmpty()

    internal suspend fun backupSnapshot(): BackupSettingsSnapshot = dataStore.data.first().let {
        BackupSettingsSnapshot(read(it), it[Keys.syllablePracticeCounts] ?: "{}",
            it[Keys.hiddenLibraryImages].orEmpty())
    }

    // Palauta laskurit samalla kirjoituksella: tunnisteet viittaavat tuotuun sanastoon.
    suspend fun restoreSettings(settings: AppSettings, practiceCounts: String = "{}") {
        updateSettings(practiceCounts) { settings }
    }

    internal suspend fun restoreSnapshot(snapshot: BackupSettingsSnapshot) {
        updateSettings(snapshot.practiceCounts, snapshot.hiddenLibraryImages) { snapshot.settings }
    }

    private suspend fun updateSettings(
        practiceCounts: String? = null,
        hiddenLibraryImages: Set<String>? = null,
        transform: (AppSettings) -> AppSettings,
    ) {
        dataStore.edit { preferences ->
            val settings = transform(read(preferences))
            if (practiceCounts != null) preferences[Keys.syllablePracticeCounts] = practiceCounts
            if (hiddenLibraryImages != null) preferences[Keys.hiddenLibraryImages] = hiddenLibraryImages
            preferences[Keys.portraitColumns] = settings.portraitColumns
            preferences[Keys.landscapeColumns] = settings.landscapeColumns
            preferences[Keys.shortenLongTileLabels] = settings.shortenLongTileLabels
            preferences[Keys.showMessageBar] = settings.showMessageBar
            preferences[Keys.showMessageBarArrows] = settings.showMessageBarArrows
            preferences[Keys.smartSentenceFormatting] = settings.smartSentenceFormatting
            preferences[Keys.hideSystemNavigationBar] = settings.hideSystemNavigationBar
            preferences[Keys.navBarPosition] = settings.navBarPosition.name
            preferences[Keys.showGridScrollArrows] = settings.showGridScrollArrows
            preferences[Keys.minPressDurationMs] = settings.minPressDurationMs
            preferences[Keys.doubleTapBlockMs] = settings.doubleTapBlockMs
            preferences[Keys.enlargeSpeed] = settings.enlargeSpeed.name
            preferences[Keys.hapticFeedbackEnabled] = settings.hapticFeedbackEnabled
            preferences[Keys.globalAudioVolume] = settings.globalAudioVolume
            preferences[Keys.globalSpeechRate] = settings.globalSpeechRate
            preferences[Keys.globalSpeechPitch] = settings.globalSpeechPitch
            preferences[Keys.speakOnCardTap] = settings.speakOnCardTap
            preferences[Keys.wordSupportMode] = settings.wordSupportMode.name
            preferences[Keys.syllableLimitFirstThree] = settings.syllableLimitFirstThree
            preferences[Keys.editProtectionType] = settings.editProtectionType.name
            preferences[Keys.editPinCode] = settings.editPinCode
            preferences[Keys.keepScreenOnMode] = settings.keepScreenOnMode.name
            preferences[Keys.keepScreenOnMinutes] = settings.keepScreenOnMinutes
            preferences[Keys.keepScreenOnUntilHour] = settings.keepScreenOnUntilHour
            preferences[Keys.keepScreenOnUntilMinute] = settings.keepScreenOnUntilMinute
            preferences[Keys.scanModeEnabled] = settings.scanModeEnabled
            preferences[Keys.scanIntervalMs] = settings.scanIntervalMs
            preferences[Keys.scanMethod] = settings.scanMethod.name
            preferences[Keys.scanIncludeNavigation] = settings.scanIncludeNavigation
            preferences[Keys.scanShowManualControls] = settings.scanShowManualControls
        }
    }

    private fun read(preferences: Preferences): AppSettings {
        val defaults = AppSettings()
        return AppSettings(
            portraitColumns = preferences[Keys.portraitColumns] ?: defaults.portraitColumns,
            landscapeColumns = preferences[Keys.landscapeColumns] ?: defaults.landscapeColumns,
            shortenLongTileLabels = preferences[Keys.shortenLongTileLabels] ?: defaults.shortenLongTileLabels,
            showMessageBar = preferences[Keys.showMessageBar] ?: defaults.showMessageBar,
            showMessageBarArrows = preferences[Keys.showMessageBarArrows] ?: defaults.showMessageBarArrows,
            smartSentenceFormatting = preferences[Keys.smartSentenceFormatting] ?: defaults.smartSentenceFormatting,
            hideSystemNavigationBar = preferences[Keys.hideSystemNavigationBar] ?: defaults.hideSystemNavigationBar,
            navBarPosition = preferences[Keys.navBarPosition]?.let { enumValueOf<NavBarPosition>(it) }
                ?: defaults.navBarPosition,
            showGridScrollArrows = preferences[Keys.showGridScrollArrows] ?: defaults.showGridScrollArrows,
            minPressDurationMs = preferences[Keys.minPressDurationMs] ?: defaults.minPressDurationMs,
            doubleTapBlockMs = preferences[Keys.doubleTapBlockMs] ?: defaults.doubleTapBlockMs,
            enlargeSpeed = preferences[Keys.enlargeSpeed]?.let { enumValueOf<EnlargeSpeed>(it) } ?: defaults.enlargeSpeed,
            hapticFeedbackEnabled = preferences[Keys.hapticFeedbackEnabled] ?: defaults.hapticFeedbackEnabled,
            globalAudioVolume = preferences[Keys.globalAudioVolume] ?: defaults.globalAudioVolume,
            globalSpeechRate = preferences[Keys.globalSpeechRate] ?: defaults.globalSpeechRate,
            globalSpeechPitch = preferences[Keys.globalSpeechPitch] ?: defaults.globalSpeechPitch,
            speakOnCardTap = preferences[Keys.speakOnCardTap] ?: defaults.speakOnCardTap,
            wordSupportMode = preferences[Keys.wordSupportMode]?.let { enumValueOf<WordSupportMode>(it) }
                ?: defaults.wordSupportMode,
            syllableLimitFirstThree = preferences[Keys.syllableLimitFirstThree] ?: defaults.syllableLimitFirstThree,
            editProtectionType = preferences[Keys.editProtectionType]?.let { enumValueOf<EditProtectionType>(it) }
                ?: defaults.editProtectionType,
            editPinCode = preferences[Keys.editPinCode] ?: defaults.editPinCode,
            keepScreenOnMode = preferences[Keys.keepScreenOnMode]?.let { enumValueOf<KeepScreenOnMode>(it) }
                ?: defaults.keepScreenOnMode,
            keepScreenOnMinutes = preferences[Keys.keepScreenOnMinutes] ?: defaults.keepScreenOnMinutes,
            keepScreenOnUntilHour = preferences[Keys.keepScreenOnUntilHour] ?: defaults.keepScreenOnUntilHour,
            keepScreenOnUntilMinute = preferences[Keys.keepScreenOnUntilMinute] ?: defaults.keepScreenOnUntilMinute,
            scanModeEnabled = preferences[Keys.scanModeEnabled] ?: defaults.scanModeEnabled,
            scanIntervalMs = preferences[Keys.scanIntervalMs] ?: defaults.scanIntervalMs,
            scanMethod = preferences[Keys.scanMethod]?.let { enumValueOf<ScanMethod>(it) } ?: defaults.scanMethod,
            scanIncludeNavigation = preferences[Keys.scanIncludeNavigation] ?: defaults.scanIncludeNavigation,
            scanShowManualControls = preferences[Keys.scanShowManualControls] ?: defaults.scanShowManualControls,
        )
    }

    private object Keys {
        val portraitColumns = intPreferencesKey("portrait_columns")
        val landscapeColumns = intPreferencesKey("landscape_columns")
        val shortenLongTileLabels = booleanPreferencesKey("shorten_long_tile_labels")
        val showMessageBar = booleanPreferencesKey("show_message_bar")
        val showMessageBarArrows = booleanPreferencesKey("show_message_bar_arrows")
        val smartSentenceFormatting = booleanPreferencesKey("smart_sentence_formatting")
        val hideSystemNavigationBar = booleanPreferencesKey("hide_system_navigation_bar")
        val navBarPosition = stringPreferencesKey("nav_bar_position")
        val showGridScrollArrows = booleanPreferencesKey("show_grid_scroll_arrows")
        val minPressDurationMs = longPreferencesKey("min_press_duration_ms")
        val doubleTapBlockMs = longPreferencesKey("double_tap_block_ms")
        val enlargeSpeed = stringPreferencesKey("enlarge_speed")
        val hapticFeedbackEnabled = booleanPreferencesKey("haptic_feedback_enabled")
        val globalAudioVolume = floatPreferencesKey("global_audio_volume")
        val globalSpeechRate = floatPreferencesKey("global_speech_rate")
        val globalSpeechPitch = floatPreferencesKey("global_speech_pitch")
        val speakOnCardTap = booleanPreferencesKey("speak_on_card_tap")
        val wordSupportMode = stringPreferencesKey("word_support_mode")
        val syllableLimitFirstThree = booleanPreferencesKey("syllable_limit_first_three")
        val syllablePracticeCounts = stringPreferencesKey("syllable_practice_counts")
        val hiddenLibraryImages = stringSetPreferencesKey("hidden_library_images")
        val editProtectionType = stringPreferencesKey("edit_protection_type")
        val editPinCode = stringPreferencesKey("edit_pin_code")
        val keepScreenOnMode = stringPreferencesKey("keep_screen_on_mode")
        val keepScreenOnMinutes = intPreferencesKey("keep_screen_on_minutes")
        val keepScreenOnUntilHour = intPreferencesKey("keep_screen_on_until_hour")
        val keepScreenOnUntilMinute = intPreferencesKey("keep_screen_on_until_minute")
        val scanModeEnabled = booleanPreferencesKey("scan_mode_enabled")
        val scanIntervalMs = longPreferencesKey("scan_interval_ms")
        val scanMethod = stringPreferencesKey("scan_method")
        val scanIncludeNavigation = booleanPreferencesKey("scan_include_navigation")
        val scanShowManualControls = booleanPreferencesKey("scan_show_manual_controls")
    }
}
