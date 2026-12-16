package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.AppSettings
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.EditProtectionType
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.EnlargeSpeed
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.KeepScreenOnMode
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.NavBarPosition
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.SettingsDataStore
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.WordSupportMode
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.ScanMethod
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.json.JSONObject
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SettingsDataStoreTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun defaultsAndAllSettingsSurviveReopening() = runTest {
        val file = File(temporaryFolder.root, "settings.preferences_pb")
        val job = Job(backgroundScope.coroutineContext[Job])
        val scope = CoroutineScope(backgroundScope.coroutineContext + job)
        val store = SettingsDataStore(PreferenceDataStoreFactory.create(scope = scope) { file })
        assertEquals(AppSettings(), store.settings.first())
        val expected = AppSettings(
            portraitColumns = 4, landscapeColumns = 6,
            shortenLongTileLabels = true,
            showMessageBar = false, showMessageBarArrows = true,
            smartSentenceFormatting = true, hideSystemNavigationBar = false,
            navBarPosition = NavBarPosition.LEFT, showGridScrollArrows = true,
            minPressDurationMs = 500, doubleTapBlockMs = 600,
            enlargeSpeed = EnlargeSpeed.SLOW, hapticFeedbackEnabled = false,
            globalAudioVolume = 0.5f, globalSpeechRate = 0.8f, globalSpeechPitch = 1.2f,
            speakOnCardTap = false, wordSupportMode = WordSupportMode.SYLLABLES,
            syllableLimitFirstThree = true,
            editProtectionType = EditProtectionType.PIN, editPinCode = "5678",
            keepScreenOnMode = KeepScreenOnMode.UNTIL_TIME, keepScreenOnMinutes = 45,
            keepScreenOnUntilHour = 21, keepScreenOnUntilMinute = 15,
            scanModeEnabled = true, scanIntervalMs = 1500,
            scanMethod = ScanMethod.MANUAL, scanIncludeNavigation = false, scanShowManualControls = false,
        )
        store.update { expected }
        assertEquals(expected, store.settings.first())
        job.cancelAndJoin()
        val reopened = SettingsDataStore(PreferenceDataStoreFactory.create(scope = backgroundScope) { file })
        assertEquals(expected, reopened.settings.first())
        reopened.update { it.copy(shortenLongTileLabels = false) }
        assertFalse(reopened.settings.first().shortenLongTileLabels)
        assertEquals(expected.copy(shortenLongTileLabels = false), reopened.settings.first())
    }

    @Test
    fun legacyPreferencesWithoutNewKeysUseDefaults() = runTest {
        val file = File(temporaryFolder.root, "legacy.preferences_pb")
        val preferences = PreferenceDataStoreFactory.create(scope = backgroundScope) { file }
        preferences.edit { it[intPreferencesKey("portrait_columns")] = 4 }
        val settings = SettingsDataStore(preferences).settings.first()
        assertEquals(4, settings.portraitColumns)
        assertFalse(settings.shortenLongTileLabels)
        assertFalse(settings.smartSentenceFormatting)
        assertTrue(settings.hideSystemNavigationBar)
    }

    @Test
    fun simultaneousUpdatesDoNotLoseChanges() = runTest {
        val file = File(temporaryFolder.root, "concurrent.preferences_pb")
        val store = SettingsDataStore(PreferenceDataStoreFactory.create(scope = backgroundScope) { file })
        List(20) { launch { store.update { it.copy(portraitColumns = it.portraitColumns + 1) } } }.joinAll()
        assertEquals(23, store.settings.first().portraitColumns)
        assertEquals(5, store.settings.first().landscapeColumns)
    }

    @Test
    fun practiceCountsAreTypedSaturatedAndSurviveReopeningAndSettingsChanges() = runTest {
        val file = File(temporaryFolder.root, "practice.preferences_pb")
        val job = Job(backgroundScope.coroutineContext[Job])
        val store = SettingsDataStore(PreferenceDataStoreFactory.create(
            scope = CoroutineScope(backgroundScope.coroutineContext + job),
        ) { file })
        assertFalse(store.settings.first().syllableLimitFirstThree)
        repeat(3) { assertTrue(store.consumeSyllablePractice("card_7")) }
        repeat(5) { assertFalse(store.consumeSyllablePractice("card_7")) }
        assertTrue(store.consumeSyllablePractice("folder_7"))
        assertTrue(store.consumeSyllablePractice("hotspot_7"))
        store.update { it.copy(syllableLimitFirstThree = true) }
        val counts = JSONObject(store.practiceCountsSnapshot())
        assertEquals(3, counts.getInt("card_7"))
        assertEquals(1, counts.getInt("folder_7"))
        assertEquals(1, counts.getInt("hotspot_7"))
        job.cancelAndJoin()
        val reopened = SettingsDataStore(PreferenceDataStoreFactory.create(scope = backgroundScope) { file })
        assertFalse(reopened.consumeSyllablePractice("card_7"))
        assertTrue(reopened.settings.first().syllableLimitFirstThree)
        reopened.resetSyllablePractice()
        assertEquals("{}", reopened.practiceCountsSnapshot())
        assertTrue(reopened.consumeSyllablePractice("card_7"))
        assertTrue(reopened.settings.first().syllableLimitFirstThree)
    }

    @Test
    fun concurrentPracticeActivationsAcceptExactlyThree() = runTest {
        val file = File(temporaryFolder.root, "practice_concurrent.preferences_pb")
        val store = SettingsDataStore(PreferenceDataStoreFactory.create(scope = backgroundScope) { file })
        var accepted = 0
        List(20) { launch { if (store.consumeSyllablePractice("hotspot_42")) accepted++ } }.joinAll()
        assertEquals(3, accepted)
        assertEquals(3, JSONObject(store.practiceCountsSnapshot()).getInt("hotspot_42"))
    }

    @Test
    fun restoreResetsCountsAndRollbackCanRestoreSnapshot() = runTest {
        val file = File(temporaryFolder.root, "practice_restore.preferences_pb")
        val store = SettingsDataStore(PreferenceDataStoreFactory.create(scope = backgroundScope) { file })
        val original = store.settings.first()
        repeat(3) { store.consumeSyllablePractice("folder_2") }
        val snapshot = store.practiceCountsSnapshot()
        store.restoreSettings(original.copy(syllableLimitFirstThree = true))
        assertEquals("{}", store.practiceCountsSnapshot())
        assertTrue(store.settings.first().syllableLimitFirstThree)
        store.restoreSettings(original, snapshot)
        assertFalse(store.settings.first().syllableLimitFirstThree)
        assertFalse(store.consumeSyllablePractice("folder_2"))
    }

    @Test
    fun feedbackIdsCannotAccidentallyBecomeCounterKeys() = runTest {
        val file = File(temporaryFolder.root, "practice_invalid.preferences_pb")
        val store = SettingsDataStore(PreferenceDataStoreFactory.create(scope = backgroundScope) { file })
        for (invalid in listOf("card_-42", "42", "hotspot_1_card_1", "folder_")) {
            try {
                store.consumeSyllablePractice(invalid)
                org.junit.Assert.fail("Invalid key accepted: $invalid")
            } catch (_: IllegalArgumentException) {
                assertEquals("{}", store.practiceCountsSnapshot())
            }
        }
    }

    @Test
    fun everyEnumValueRoundTrips() = runTest {
        val file = File(temporaryFolder.root, "enums.preferences_pb")
        val store = SettingsDataStore(PreferenceDataStoreFactory.create(scope = backgroundScope) { file })
        NavBarPosition.entries.forEach { value ->
            store.update { it.copy(navBarPosition = value) }
            assertEquals(value, store.settings.first().navBarPosition)
        }
        EnlargeSpeed.entries.forEach { value ->
            store.update { it.copy(enlargeSpeed = value) }
            assertEquals(value, store.settings.first().enlargeSpeed)
        }
        WordSupportMode.entries.forEach { value ->
            store.update { it.copy(wordSupportMode = value) }
            assertEquals(value, store.settings.first().wordSupportMode)
        }
        EditProtectionType.entries.forEach { value ->
            store.update { it.copy(editProtectionType = value) }
            assertEquals(value, store.settings.first().editProtectionType)
        }
        KeepScreenOnMode.entries.forEach { value ->
            store.update { it.copy(keepScreenOnMode = value) }
            assertEquals(value, store.settings.first().keepScreenOnMode)
        }
        ScanMethod.entries.forEach { value ->
            store.update { it.copy(scanMethod = value) }
            assertEquals(value, store.settings.first().scanMethod)
        }
    }
}
