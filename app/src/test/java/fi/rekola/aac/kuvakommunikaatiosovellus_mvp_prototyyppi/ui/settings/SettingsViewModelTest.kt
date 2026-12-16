package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.settings

import androidx.lifecycle.ViewModelStore
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.AppSettings
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.EditProtectionType
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KansioEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KuvakorttiEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.audio.AudioFeedback
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.audio.AudioFeedbackState
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.test.resetMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val store = ViewModelStore()
    private val settings = MutableStateFlow(AppSettings())
    private val audio = FakeAudio()
    private var writeGate: CompletableDeferred<Unit>? = null
    private var writeError: Exception? = null
    private var resetGate: CompletableDeferred<Unit>? = null
    private var resetError: Exception? = null
    private var resetCount = 0
    private var archiveGate: CompletableDeferred<Unit>? = null
    private var archiveError: Exception? = null
    private val events = mutableListOf<String>()
    private var exports = 0
    private var restores = 0
    private var restoredCallbacks = 0
    private val exportedSettings = mutableListOf<AppSettings>()
    private lateinit var vm: SettingsViewModel

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        vm = SettingsViewModel(
            settings = settings,
            updateSettings = { transform ->
                writeGate?.await()
                writeError?.let { throw it }
                settings.value = transform(settings.value)
                events += "write"
            },
            audio = audio,
            exportArchive = { output ->
                exports++
                events += "export"
                exportedSettings += settings.value
                archiveGate?.await()
                archiveError?.let { throw it }
                output.write(byteArrayOf(1, 2, 3))
            },
            restoreArchive = { input ->
                restores++
                events += "restore"
                archiveGate?.await()
                archiveError?.let { throw it }
                assertEquals(7, input.read())
            },
            onRestored = { restoredCallbacks++; events += "restored" },
            ioDispatcher = dispatcher,
            resetSyllablePractice = {
                resetGate?.await()
                resetError?.let { throw it }
                resetCount++
            },
        )
        store.put("settings", vm)
    }

    @After fun tearDown() {
        store.clear()
        Dispatchers.resetMain()
    }

    @Test fun `settings and audio become ready and follow their sources`() = runTest(dispatcher) {
        runCurrent()
        assertTrue(vm.uiState.value.canEdit)
        assertEquals(300L, vm.uiState.value.settings.doubleTapBlockMs)
        settings.value = AppSettings(portraitColumns = 5)
        audio.state.value = AudioFeedbackState(isTtsReady = true, finnishVoiceAvailable = true)
        runCurrent()
        assertEquals(5, vm.uiState.value.settings.portraitColumns)
        assertTrue(vm.uiState.value.audioState.finnishVoiceAvailable)
    }

    @Test fun `duration feedback waits for persistence and lasts 900 milliseconds`() = runTest(dispatcher) {
        runCurrent()
        writeGate = CompletableDeferred()
        vm.saveDuration("15")
        runCurrent()
        assertNull(vm.uiState.value.savedTimeField)
        assertEquals(30, settings.value.keepScreenOnMinutes)
        writeGate!!.complete(Unit)
        runCurrent()
        assertEquals(15, settings.value.keepScreenOnMinutes)
        assertEquals(SavedTimeField.DURATION, vm.uiState.value.savedTimeField)
        advanceTimeBy(899)
        runCurrent()
        assertEquals(SavedTimeField.DURATION, vm.uiState.value.savedTimeField)
        advanceTimeBy(1)
        runCurrent()
        assertNull(vm.uiState.value.savedTimeField)
    }

    @Test fun `practice reset confirms only successful persistence and does not change settings`() = runTest(dispatcher) {
        runCurrent()
        resetGate = CompletableDeferred()
        vm.resetPracticeCounts()
        runCurrent()
        assertFalse(vm.uiState.value.practiceResetSaved)
        assertFalse(vm.uiState.value.canEdit)
        assertEquals(0, resetCount)
        vm.resetPracticeCounts()
        resetGate!!.complete(Unit)
        runCurrent()
        assertEquals(1, resetCount)
        assertTrue(vm.uiState.value.practiceResetSaved)
        assertEquals(AppSettings(), settings.value)
        advanceTimeBy(899); runCurrent()
        assertTrue(vm.uiState.value.practiceResetSaved)
        advanceTimeBy(1); runCurrent()
        assertFalse(vm.uiState.value.practiceResetSaved)
    }

    @Test fun `failed practice reset never claims success`() = runTest(dispatcher) {
        runCurrent()
        vm.resetPracticeCounts(); runCurrent()
        assertTrue(vm.uiState.value.practiceResetSaved)
        resetError = IOException("storage")
        vm.resetPracticeCounts(); runCurrent()
        assertFalse(vm.uiState.value.practiceResetSaved)
        assertNull(vm.uiState.value.message)
        assertTrue(vm.uiState.value.error!!.startsWith("Harjoittelukertojen nollaaminen epäonnistui."))
        assertTrue(vm.uiState.value.canEdit)
        assertEquals(1, resetCount)
    }

    @Test fun `missing practice reset injection never reports success`() = runTest(dispatcher) {
        val unwired = SettingsViewModel(settings, { settings.value = it(settings.value) }, audio, {}, {})
        store.put("unwired", unwired)
        runCurrent()
        unwired.resetPracticeCounts(); runCurrent()
        assertFalse(unwired.uiState.value.practiceResetSaved)
        assertNull(unwired.uiState.value.message)
        assertNotNull(unwired.uiState.value.error)
    }

    @Test fun `practice limit setting follows successful write and survives reset`() = runTest(dispatcher) {
        runCurrent()
        writeGate = CompletableDeferred()
        vm.changeSettings { it.copy(syllableLimitFirstThree = true) }
        runCurrent()
        assertFalse(vm.uiState.value.settings.syllableLimitFirstThree)
        vm.resetPracticeCounts()
        writeGate!!.complete(Unit)
        runCurrent()
        assertTrue(vm.uiState.value.settings.syllableLimitFirstThree)
        assertEquals(1, resetCount)
    }

    @Test fun `clock feedback follows successful persistence and failures never show saved`() = runTest(dispatcher) {
        runCurrent()
        vm.saveUntilTime("23", "45")
        runCurrent()
        assertEquals(23, settings.value.keepScreenOnUntilHour)
        assertEquals(45, settings.value.keepScreenOnUntilMinute)
        assertEquals(SavedTimeField.UNTIL_TIME, vm.uiState.value.savedTimeField)
        writeError = IOException()
        vm.saveUntilTime("22", "30")
        runCurrent()
        assertNull(vm.uiState.value.savedTimeField)
        assertNotNull(vm.uiState.value.error)
        vm.saveDuration("10")
        runCurrent()
        assertNull(vm.uiState.value.savedTimeField)
        assertEquals(30, settings.value.keepScreenOnMinutes)
        writeError = null
        vm.saveUntilTime("24", "00")
        runCurrent()
        assertNull(vm.uiState.value.savedTimeField)
        assertNotNull(vm.uiState.value.timeError)
    }

    @Test fun `changed numeric settings are checked before the writer can persist them`() = runTest(dispatcher) {
        runCurrent()
        val invalidChanges: List<(AppSettings) -> AppSettings> = listOf(
            { it.copy(portraitColumns = 6) },
            { it.copy(landscapeColumns = 1) },
            { it.copy(minPressDurationMs = 50) },
            { it.copy(minPressDurationMs = 1600) },
            { it.copy(doubleTapBlockMs = 100) },
            { it.copy(doubleTapBlockMs = 4250) },
            { it.copy(globalAudioVolume = -0.1f) },
            { it.copy(globalSpeechRate = 0.4f) },
            { it.copy(globalSpeechPitch = 2.1f) },
            { it.copy(keepScreenOnMinutes = 1441) },
            { it.copy(editPinCode = "12") },
        )
        for (transform in invalidChanges) {
            vm.changeSettings(transform)
            runCurrent()
            assertEquals(AppSettings(), settings.value)
            assertNotNull(vm.uiState.value.error)
            assertEquals(0, vm.uiState.value.pendingWrites)
        }
        vm.changeSettings {
            it.copy(portraitColumns = 5, landscapeColumns = 8, minPressDurationMs = 1500,
                doubleTapBlockMs = 4000, globalAudioVolume = 0f, globalSpeechRate = 0.5f,
                globalSpeechPitch = 2f, keepScreenOnMinutes = 1440)
        }
        runCurrent()
        assertNull(vm.uiState.value.error)
        assertEquals(1500L, settings.value.minPressDurationMs)
        assertEquals(4000L, settings.value.doubleTapBlockMs)
    }

    @Test fun `back stops the preview before navigating and cannot overlap itself`() = runTest(dispatcher) {
        runCurrent()
        vm.previewAudio()
        runCurrent()
        audio.stopGate = CompletableDeferred()
        var backs = 0
        vm.leaveSettings { assertEquals(1, audio.stops); backs++ }
        vm.leaveSettings { error("Overlapping leave") }
        runCurrent()
        assertEquals(SettingsOperation.STOP_AUDIO, vm.uiState.value.operation)
        assertEquals(0, backs)
        audio.stopGate!!.complete(Unit)
        runCurrent()
        assertEquals(1, backs)
        assertEquals(1, audio.stops)
        assertFalse(vm.uiState.value.isBusy)
    }

    @Test fun `back can stop audio and leave even if settings have not loaded`() = runTest(dispatcher) {
        val unloaded = SettingsViewModel(MutableSharedFlow(), {}, audio, {}, {}, ioDispatcher = dispatcher)
        store.put("unloaded", unloaded)
        var backs = 0
        unloaded.leaveSettings { backs++ }
        runCurrent()
        assertEquals(1, audio.stops)
        assertEquals(1, backs)
    }

    @Test fun `no updates preview or archives before initial settings`() = runTest(dispatcher) {
        val source = MutableSharedFlow<AppSettings>()
        var updates = 0
        val unloaded = SettingsViewModel(source, { updates++ }, audio, { exports++ }, { restores++ },
            ioDispatcher = dispatcher)
        store.put("unloaded", unloaded)
        runCurrent()
        unloaded.changeSettings { it.copy(showMessageBar = false) }
        unloaded.previewAudio()
        unloaded.exportBackup { error("Must not open") }
        unloaded.restoreBackup { error("Must not open") }
        runCurrent()
        assertEquals(0, updates)
        assertEquals(0, exports)
        assertEquals(0, restores)
        assertTrue(audio.cards.isEmpty())
        assertFalse(unloaded.uiState.value.canEdit)
    }

    @Test fun `ordered transformations retain each change and preserve legacy debounce`() = runTest(dispatcher) {
        runCurrent()
        writeGate = CompletableDeferred()
        vm.changeSettings { it.copy(portraitColumns = it.portraitColumns + 1) }
        vm.changeSettings { it.copy(portraitColumns = it.portraitColumns + 1, showMessageBar = false) }
        vm.changeSettings { it.copy(landscapeColumns = 8) }
        runCurrent()
        assertEquals(3, vm.uiState.value.pendingWrites)
        assertFalse(vm.uiState.value.canGoBack)
        writeGate!!.complete(Unit)
        runCurrent()
        assertEquals(5, settings.value.portraitColumns)
        assertEquals(8, settings.value.landscapeColumns)
        assertFalse(settings.value.showMessageBar)
        assertEquals(300L, settings.value.doubleTapBlockMs)
        assertEquals(0, vm.uiState.value.pendingWrites)
        assertTrue(vm.uiState.value.canGoBack)
    }

    @Test fun `write failure is visible and later changes can still save`() = runTest(dispatcher) {
        runCurrent()
        writeError = IOException("disk")
        vm.changeSettings { it.copy(portraitColumns = 4) }
        runCurrent()
        assertNotNull(vm.uiState.value.error)
        assertEquals(3, settings.value.portraitColumns)
        assertEquals(0, vm.uiState.value.pendingWrites)
        writeError = null
        vm.changeSettings { it.copy(portraitColumns = 5) }
        runCurrent()
        assertNull(vm.uiState.value.error)
        assertEquals(5, settings.value.portraitColumns)
    }

    @Test fun `failed pending settings prevent archive and preview from using stale settings`() = runTest(dispatcher) {
        runCurrent()
        writeError = IOException()
        vm.changeSettings { it.copy(globalAudioVolume = 0.4f) }
        vm.exportBackup { error("Must not open after failed settings") }
        runCurrent()
        assertEquals(0, exports)
        assertNotNull(vm.uiState.value.error)
        assertFalse(vm.uiState.value.isBusy)
        vm.changeSettings { it.copy(globalAudioVolume = 0.4f) }
        vm.previewAudio()
        runCurrent()
        assertTrue(audio.cards.isEmpty())
        assertNotNull(vm.uiState.value.error)
        assertFalse(vm.uiState.value.isBusy)
    }

    @Test fun `PIN requires explicit save of exactly four digits and never exposes saved PIN as input`() = runTest(dispatcher) {
        runCurrent()
        vm.selectProtection(EditProtectionType.PIN)
        runCurrent()
        assertEquals(EditProtectionType.MATH, settings.value.editProtectionType)
        assertEquals("", vm.uiState.value.pinInput)
        for (invalid in listOf("", "123", "12345", "12a4", "１２３４")) {
            vm.editPin(invalid)
            vm.savePin()
            runCurrent()
            assertNotNull(vm.uiState.value.pinError)
            assertEquals(EditProtectionType.MATH, settings.value.editProtectionType)
        }
        vm.editPin("9081")
        vm.savePin()
        runCurrent()
        assertEquals(EditProtectionType.PIN, settings.value.editProtectionType)
        assertEquals("9081", settings.value.editPinCode)
        assertEquals("", vm.uiState.value.pinInput)
        assertNull(vm.uiState.value.pinError)
        assertEquals("PIN-koodi tallennettiin.", vm.uiState.value.message)
    }

    @Test fun `protection selection survives a preceding write and all other protections save`() = runTest(dispatcher) {
        runCurrent()
        writeGate = CompletableDeferred()
        vm.selectProtection(EditProtectionType.SWIPE)
        vm.selectProtection(EditProtectionType.PIN)
        runCurrent()
        writeGate!!.complete(Unit)
        runCurrent()
        assertEquals(EditProtectionType.PIN, vm.uiState.value.selectedProtection)
        assertEquals(EditProtectionType.SWIPE, settings.value.editProtectionType)
        for (type in listOf(EditProtectionType.NONE, EditProtectionType.MATH, EditProtectionType.SWIPE)) {
            vm.selectProtection(type)
            runCurrent()
            assertEquals(type, settings.value.editProtectionType)
        }
    }

    @Test fun `PIN failure retains draft and leaves previous protection intact`() = runTest(dispatcher) {
        runCurrent()
        writeError = SecurityException()
        vm.selectProtection(EditProtectionType.PIN)
        vm.editPin("4782")
        vm.savePin()
        runCurrent()
        assertEquals(EditProtectionType.MATH, settings.value.editProtectionType)
        assertEquals("4782", vm.uiState.value.pinInput)
        assertNotNull(vm.uiState.value.error)
    }

    @Test fun `duration and clock validate before persistence`() = runTest(dispatcher) {
        runCurrent()
        for (invalid in listOf("", "0", "-1", "1441", "abc", "999999999999")) {
            vm.saveDuration(invalid)
            runCurrent()
            assertNotNull(vm.uiState.value.timeError)
            assertEquals(30, settings.value.keepScreenOnMinutes)
        }
        vm.saveDuration("1440")
        runCurrent()
        assertEquals(1440, settings.value.keepScreenOnMinutes)
        assertNull(vm.uiState.value.timeError)
        for ((hour, minute) in listOf("24" to "0", "0" to "60", "-1" to "0", "" to "0")) {
            vm.saveUntilTime(hour, minute)
            runCurrent()
            assertNotNull(vm.uiState.value.timeError)
            assertEquals(20, settings.value.keepScreenOnUntilHour)
        }
        vm.saveUntilTime("0", "59")
        runCurrent()
        assertEquals(0, settings.value.keepScreenOnUntilHour)
        assertEquals(59, settings.value.keepScreenOnUntilMinute)
        assertNull(vm.uiState.value.timeError)
    }

    @Test fun `preview waits for writes and uses a neutral sample card`() = runTest(dispatcher) {
        runCurrent()
        writeGate = CompletableDeferred()
        audio.onSpeak = { assertEquals(0.4f, settings.value.globalAudioVolume) }
        vm.changeSettings { it.copy(globalAudioVolume = 0.4f, globalSpeechRate = 1.4f) }
        vm.previewAudio()
        runCurrent()
        assertTrue(audio.cards.isEmpty())
        assertTrue(vm.uiState.value.isBusy)
        writeGate!!.complete(Unit)
        runCurrent()
        val sample = audio.cards.single()
        assertNull(sample.audioPath)
        assertEquals(1f, sample.audioVolume)
        assertEquals(1f, sample.speechRate)
        assertEquals(1f, sample.speechPitch)
        assertFalse(vm.uiState.value.isBusy)
    }

    @Test fun `export waits for writes reserves busy immediately blocks overlap and closes stream`() = runTest(dispatcher) {
        runCurrent()
        writeGate = CompletableDeferred()
        archiveGate = CompletableDeferred()
        val output = TrackingOutput()
        vm.changeSettings { it.copy(showMessageBar = false) }
        vm.exportBackup { output }
        assertEquals(SettingsOperation.EXPORT, vm.uiState.value.operation)
        assertFalse(vm.uiState.value.canGoBack)
        vm.exportBackup { error("Overlapping export") }
        vm.restoreBackup { error("Overlapping restore") }
        vm.changeSettings { it.copy(portraitColumns = 5) }
        vm.editPin("9999")
        runCurrent()
        assertEquals(0, exports)
        writeGate!!.complete(Unit)
        runCurrent()
        assertEquals(listOf("write", "export"), events)
        assertFalse(exportedSettings.single().showMessageBar)
        assertFalse(output.closed)
        archiveGate!!.complete(Unit)
        runCurrent()
        assertTrue(output.closed)
        assertArrayEquals(byteArrayOf(1, 2, 3), output.toByteArray())
        assertEquals(1, exports)
        assertEquals(0, restores)
        assertEquals(3, settings.value.portraitColumns)
        assertFalse(vm.uiState.value.isBusy)
        assertEquals("Varmuuskopio tallennettiin.", vm.uiState.value.message)
    }

    @Test fun `restore waits for writes closes stream then notifies parent once`() = runTest(dispatcher) {
        runCurrent()
        writeGate = CompletableDeferred()
        archiveGate = CompletableDeferred()
        val input = TrackingInput()
        vm.changeSettings { it.copy(showMessageBar = false) }
        vm.restoreBackup { input }
        vm.restoreBackup { error("Overlapping restore") }
        vm.exportBackup { error("Overlapping export") }
        runCurrent()
        assertEquals(0, restores)
        writeGate!!.complete(Unit)
        runCurrent()
        assertEquals(SettingsOperation.RESTORE, vm.uiState.value.operation)
        assertEquals(0, restoredCallbacks)
        archiveGate!!.complete(Unit)
        runCurrent()
        assertTrue(input.closed)
        assertEquals(listOf("write", "restore", "restored"), events)
        assertEquals(1, restoredCallbacks)
        assertEquals("Varmuuskopio palautettiin.", vm.uiState.value.message)
        assertTrue(vm.uiState.value.canGoBack)
    }

    @Test fun `archive errors are visible release busy close streams and never notify restored`() = runTest(dispatcher) {
        runCurrent()
        for (error in listOf(IOException(), SecurityException(), IllegalArgumentException(), IllegalStateException(), RuntimeException())) {
            archiveError = error
            val input = TrackingInput()
            vm.restoreBackup { input }
            runCurrent()
            assertTrue(input.closed)
            assertNotNull(vm.uiState.value.error)
            assertNull(vm.uiState.value.message)
            assertFalse(vm.uiState.value.isBusy)
            assertEquals(0, restoredCallbacks)
        }
        val output = TrackingOutput()
        vm.exportBackup { output }
        runCurrent()
        assertTrue(output.closed)
        assertNotNull(vm.uiState.value.error)
        archiveError = null
        vm.exportBackup { TrackingOutput() }
        runCurrent()
        assertNull(vm.uiState.value.error)
        assertEquals("Varmuuskopio tallennettiin.", vm.uiState.value.message)
    }

    @Test fun `stream open failures are reported without invoking archive`() = runTest(dispatcher) {
        runCurrent()
        vm.exportBackup { throw SecurityException() }
        runCurrent()
        assertEquals(0, exports)
        assertNotNull(vm.uiState.value.error)
        vm.restoreBackup { throw IOException() }
        runCurrent()
        assertEquals(0, restores)
        assertNotNull(vm.uiState.value.error)
        assertTrue(vm.uiState.value.canGoBack)
    }

    @Test fun `cancelled archive is not reported as failure and still closes stream`() = runTest(dispatcher) {
        runCurrent()
        archiveError = CancellationException("cancelled")
        val input = TrackingInput()
        vm.restoreBackup { input }
        runCurrent()
        assertTrue(input.closed)
        assertNull(vm.uiState.value.error)
        assertNull(vm.uiState.value.message)
        assertFalse(vm.uiState.value.isBusy)
        assertEquals(0, restoredCallbacks)
        archiveError = null
        vm.exportBackup { TrackingOutput() }
        runCurrent()
        assertEquals(1, exports)
        assertEquals("Varmuuskopio tallennettiin.", vm.uiState.value.message)
    }

    @Test fun `committed restore still notifies parent when closing input fails`() = runTest(dispatcher) {
        runCurrent()
        val input = object : ByteArrayInputStream(byteArrayOf(7)) {
            override fun close() { super.close(); throw IOException("close") }
        }
        vm.restoreBackup { input }
        runCurrent()
        assertEquals(1, restoredCallbacks)
        assertEquals("Varmuuskopio palautettiin.", vm.uiState.value.message)
        assertEquals("Tiedot palautettiin, mutta varmuuskopiotiedoston sulkeminen epäonnistui.", vm.uiState.value.error)
        assertFalse(vm.uiState.value.isBusy)
    }

    @Test fun `cancellation immediately after restore commit cannot skip the main callback`() = runTest(dispatcher) {
        val input = TrackingInput()
        var callbacks = 0
        val committing = SettingsViewModel(
            settings, {}, audio, {},
            restoreArchive = {
                assertEquals(7, it.read())
                currentCoroutineContext().cancel()
            },
            onRestored = { assertTrue(input.closed); callbacks++ },
            ioDispatcher = dispatcher,
        )
        store.put("committing", committing)
        runCurrent()
        committing.restoreBackup { input }
        runCurrent()
        assertEquals(1, callbacks)
        assertTrue(input.closed)
        assertFalse(committing.uiState.value.isBusy)
        assertEquals("Varmuuskopio palautettiin.", committing.uiState.value.message)
    }

    @Test fun `clearing the viewmodel during restore closes opened input without success callback`() = runTest(dispatcher) {
        runCurrent()
        archiveGate = CompletableDeferred()
        val input = TrackingInput()
        vm.restoreBackup { input }
        runCurrent()
        assertEquals(1, restores)
        assertFalse(input.closed)
        store.clear()
        runCurrent()
        assertTrue(input.closed)
        assertEquals(0, restoredCallbacks)
        assertEquals(0, vm.uiState.value.pendingWrites)
        assertFalse(vm.uiState.value.isBusy)
    }

    @Test fun `cancelled write does not strand subsequent updates or use stale settings for an archive`() = runTest(dispatcher) {
        runCurrent()
        writeError = CancellationException()
        vm.changeSettings { it.copy(globalAudioVolume = 0.5f) }
        vm.exportBackup { error("No export after cancelled write") }
        runCurrent()
        assertEquals(0, exports)
        assertEquals(0, vm.uiState.value.pendingWrites)
        assertFalse(vm.uiState.value.isBusy)
        writeError = null
        vm.changeSettings { it.copy(globalAudioVolume = 0.5f) }
        runCurrent()
        assertEquals(0.5f, settings.value.globalAudioVolume)
    }

    @Test fun `settings read failure remains visibly unavailable`() = runTest(dispatcher) {
        val failing = SettingsViewModel(flow { throw IOException() }, {}, audio, {}, {}, ioDispatcher = dispatcher)
        store.put("failing", failing)
        runCurrent()
        assertTrue(failing.uiState.value.isLoading)
        assertFalse(failing.uiState.value.canEdit)
        assertNotNull(failing.uiState.value.error)
    }

    private class TrackingOutput : ByteArrayOutputStream() {
        var closed = false
        override fun close() { closed = true; super.close() }
    }

    private class TrackingInput : ByteArrayInputStream(byteArrayOf(7)) {
        var closed = false
        override fun close() { closed = true; super.close() }
    }

    private class FakeAudio : AudioFeedback {
        override val state = MutableStateFlow(AudioFeedbackState())
        val cards = mutableListOf<KuvakorttiEntity>()
        var onSpeak: () -> Unit = {}
        var stops = 0
        var stopGate: CompletableDeferred<Unit>? = null
        override suspend fun speakCard(card: KuvakorttiEntity) { onSpeak(); cards += card }
        override suspend fun speakFolder(folder: KansioEntity) = Unit
        override suspend fun speakCardWithSyllables(card: KuvakorttiEntity) = error("Unexpected syllable preview")
        override suspend fun speakFolderWithSyllables(folder: KansioEntity) = error("Unexpected syllable preview")
        override suspend fun speakSequence(cards: List<KuvakorttiEntity>) = Unit
        override suspend fun speakMessageSequence(cards: List<KuvakorttiEntity>, sequenceId: Long) = Unit
        override suspend fun speakUnified(text: String, onRange: (Int, Int) -> Unit): Job = Job().apply { complete() }
        override suspend fun stop() { stopGate?.await(); stops++ }
        override suspend fun release() = Unit
    }
}
