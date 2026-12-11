package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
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
            showMessageBar = false, showMessageBarArrows = true,
            navBarPosition = NavBarPosition.LEFT, showGridScrollArrows = true,
            minPressDurationMs = 500, doubleTapBlockMs = 600,
            enlargeSpeed = EnlargeSpeed.SLOW, hapticFeedbackEnabled = false,
            globalAudioVolume = 0.5f, globalSpeechRate = 0.8f, globalSpeechPitch = 1.2f,
            speakOnCardTap = false, wordSupportMode = WordSupportMode.SYLLABLES,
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
