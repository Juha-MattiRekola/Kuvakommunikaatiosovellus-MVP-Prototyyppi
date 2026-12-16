package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.usage

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.FinnishSentenceComposer.Punctuation

import androidx.lifecycle.ViewModelStore
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.*
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.StarterVocabulary
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KansioEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KuvakorttiEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KuvaresurssiEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.VsdHotspotEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.CardWithImages
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.FolderWithImages
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.repository.UsageRepository
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.VsdGeometry
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.audio.AudioFeedback
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.audio.AudioFeedbackState
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.input.TouchInputGuard
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.input.ScanCommand
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UsageViewModelTest {
    @Test fun `sixth core word participates in scanning`() = runTest(dispatcher) {
        repository.extraCore.value = card.copy(card = card.card.copy(id = 900, isCoreWord = true))
        repository.settings.value = AppSettings(scanModeEnabled = true, scanMethod = ScanMethod.MANUAL)
        runCurrent()
        vm.setUsageVisible(true); runCurrent()
        assertEquals(6, vm.uiState.value.coreWords.size)
        assertTrue("core:900" in vm.scanController.state.value.targets)
    }

    @Test fun `folder syllable overlay survives navigation and entire speech`() = runTest(dispatcher) {
        repository.settings.value = AppSettings(wordSupportMode = WordSupportMode.SYLLABLES, doubleTapBlockMs = 0)
        runCurrent()
        val folder = vm.uiState.value.folders.first()
        audio.state.value = AudioFeedbackState(isSpeaking = true)
        assertTrue(vm.accessibleFolder(folder)); runCurrent()
        assertEquals(folder.folder.id, vm.uiState.value.currentFolderId)
        assertEquals(folder.folder.title, vm.uiState.value.enlargedCard?.card?.label)
        assertTrue(vm.uiState.value.wordForms.syllables.isNotBlank())
        advanceTimeBy(5000); runCurrent()
        assertNotNull(vm.uiState.value.enlargedCard)
        audio.state.value = AudioFeedbackState(isSpeaking = false); runCurrent()
        assertNull(vm.uiState.value.enlargedCard)
    }

    @Test fun `target hotspot keeps syllable overlay above new folder`() = runTest(dispatcher) {
        repository.settings.value = AppSettings(wordSupportMode = WordSupportMode.SYLLABLES, doubleTapBlockMs = 0)
        repository.hotspots.value = listOf(VsdHotspotEntity(
            id = 81, folderId = 1, targetId = 2, label = "Ruokaan", coordsJson = "[0,0,1,1]"))
        runCurrent()
        audio.state.value = AudioFeedbackState(isSpeaking = true)
        vm.accessibleHotspot(vm.uiState.value.hotspots.single()); runCurrent()
        assertEquals(2L, vm.uiState.value.currentFolderId)
        assertEquals("Ruokaan", vm.uiState.value.enlargedCard?.card?.label)
        advanceTimeBy(5000); runCurrent()
        assertNotNull(vm.uiState.value.enlargedCard)
        vm.accessibleCard(card); runCurrent()
        assertEquals(card, vm.uiState.value.enlargedCard)
        advanceTimeBy(20000); runCurrent()
        assertNull(vm.uiState.value.enlargedCard)
    }

    @Test fun `hotspot thumbnail stays paired with message and hidden bar queues nothing`() = runTest(dispatcher) {
        repository.vsdFolderId = 2
        repository.settings.value = AppSettings(doubleTapBlockMs = 0)
        repository.hotspots.value = listOf(VsdHotspotEntity(
            id = 87, folderId = 2, label = "Maito", coordsJson = "[0.1,0.2,0.3,0.4]"))
        runCurrent()
        vm.openFolder(2); runCurrent()
        vm.accessibleHotspot(vm.uiState.value.hotspots.single()); runCurrent()
        assertEquals("icon:home", vm.uiState.value.messageItems.single().thumbnail?.imagePath)
        assertEquals(vm.uiState.value.messageItems.single().thumbnail, vm.uiState.value.enlargedThumbnail)
        vm.accessibleCard(card); runCurrent()
        assertNull(vm.uiState.value.messageItems.last().thumbnail)
        assertNull(vm.uiState.value.enlargedThumbnail)
        vm.removeLastMessageCard()
        assertNotNull(vm.uiState.value.messageItems.single().thumbnail)
        vm.clearMessageBar()
        repository.settings.value = AppSettings(showMessageBar = false, doubleTapBlockMs = 0); runCurrent()
        vm.accessibleHotspot(vm.uiState.value.hotspots.single()); runCurrent()
        assertTrue(vm.uiState.value.messageItems.isEmpty())
        val thumbnail = requireNotNull(vm.uiState.value.enlargedThumbnail)
        assertEquals("icon:home", thumbnail.imagePath)
        assertEquals(VsdGeometry.decode("RECT", "[0.1,0.2,0.3,0.4]"), thumbnail.coords)
        assertEquals("Maito", vm.uiState.value.enlargedCard?.card?.label)
        assertEquals(2, audio.spokenCards.count { it.label == "Maito" })
        advanceTimeBy(850); runCurrent()
        assertNull(vm.uiState.value.enlargedCard)
        assertNull(vm.uiState.value.enlargedThumbnail)
    }

    @Test fun `VSD cover fallback is shared by grid category picker and current folder without creating image rows`() = runTest(dispatcher) {
        repository.vsdFolderId = 2
        runCurrent()
        val grid = vm.uiState.value.folders.first { it.folder.id == 2L }
        val category = vm.uiState.value.allFolders.first { it.folder.id == 2L }
        vm.openFolder(2); runCurrent()
        for (folder in listOf(grid, category, requireNotNull(vm.uiState.value.currentFolder))) {
            assertTrue(folder.usesVsdCover)
            assertEquals("icon:home", folder.coverImages.single().imagePath)
            assertTrue(folder.images.isEmpty())
            val explicit = KuvaresurssiEntity(id = 9, folderId = folder.folder.id, imagePath = "images/cover.jpg",
                scale = 1.4f, offsetX = .2f)
            val custom = folder.copy(images = listOf(explicit))
            assertFalse(custom.usesVsdCover)
            assertEquals(listOf(explicit), custom.coverImages)
            assertTrue(folder.copy(folder = folder.folder.copy(pageType = "GRID")).coverImages.isEmpty())
            assertTrue(folder.copy(folder = folder.folder.copy(vsdBgPath = null)).coverImages.isEmpty())
            assertEquals("images/scene.jpg", folder.copy(folder = folder.folder.copy(vsdBgPath = "images/scene.jpg"))
                .coverImages.single().imagePath)
        }
    }

    @Test fun `target hotspot keeps source crop after navigating and clears it when enlargement is disabled`() = runTest(dispatcher) {
        repository.vsdFolderId = 2
        repository.settings.value = AppSettings(showMessageBar = false, doubleTapBlockMs = 0)
        repository.hotspots.value = listOf(VsdHotspotEntity(id = 82, folderId = 2, targetId = 3,
            label = "Seuraava", coordsJson = "[0.1,0.2,0.3,0.4]"))
        runCurrent()
        vm.openFolder(2); runCurrent()
        vm.accessibleHotspot(vm.uiState.value.hotspots.single()); runCurrent()
        assertEquals(3L, vm.uiState.value.currentFolderId)
        assertEquals("icon:home", vm.uiState.value.enlargedThumbnail?.imagePath)
        assertTrue(vm.uiState.value.messageItems.isEmpty())
        repository.settings.value = repository.settings.value.copy(enlargeSpeed = EnlargeSpeed.OFF)
        runCurrent()
        assertNull(vm.uiState.value.enlargedThumbnail)
        assertNull(vm.uiState.value.enlargedCard)
    }

    private val dispatcher = StandardTestDispatcher()
    private val store = ViewModelStore()
    private val repository = FakeRepository()
    private val audio = FakeAudio()
    private var now = 0L
    private val haptics = mutableListOf<AppSettings>()
    private val practiceCounts = mutableMapOf<String, Int>()
    private val practiceKeys = mutableListOf<String>()
    private var practiceGate: CompletableDeferred<Unit>? = null
    private var practiceError: IOException? = null
    private lateinit var vm: UsageViewModel
    private val card = repository.cards.first { !it.card.isCoreWord }

    @Test fun `inflected card waits for chosen form and closes selector immediately`() = runTest(dispatcher) {
        repository.settings.value = AppSettings(wordSupportMode = WordSupportMode.INFLECTIONS, doubleTapBlockMs = 0)
        runCurrent()
        vm.accessibleCard(card); runCurrent()
        assertTrue(vm.uiState.value.messageItems.isEmpty())
        assertEquals(card, vm.uiState.value.pendingMessage?.card)
        assertTrue(card.card.label in vm.wordFormOptions())
        vm.accessibleWordForm("vettä"); runCurrent()
        assertEquals("vettä", vm.uiState.value.messageItems.single().card.card.label)
        assertNull(vm.uiState.value.pendingMessage)
        assertTrue(vm.wordFormOptions().isEmpty())
        vm.accessibleWordForm("veden"); runCurrent()
        assertEquals(1, vm.uiState.value.messageItems.size)
    }

    @Test fun `inflected VSD item retains thumbnail until chosen form`() = runTest(dispatcher) {
        repository.vsdFolderId = 2
        repository.settings.value = AppSettings(wordSupportMode = WordSupportMode.INFLECTIONS, doubleTapBlockMs = 0)
        repository.hotspots.value = listOf(VsdHotspotEntity(id = 87, folderId = 2, label = "Vesi",
            audioPath = "audio/water.m4a", coordsJson = "[0.1,0.2,0.3,0.4]", wordForms = card.card.wordForms))
        runCurrent()
        vm.openFolder(2); runCurrent()
        vm.accessibleHotspot(vm.uiState.value.hotspots.single()); runCurrent()
        assertTrue(vm.uiState.value.messageItems.isEmpty())
        val thumbnail = vm.uiState.value.pendingMessage?.thumbnail
        assertNotNull(thumbnail)
        vm.accessibleWordForm("vettä"); runCurrent()
        assertNull(vm.uiState.value.pendingMessage)
        val item = vm.uiState.value.messageItems.single()
        assertEquals("vettä", item.card.card.label)
        assertEquals(thumbnail, item.thumbnail)
        assertEquals(thumbnail, vm.uiState.value.enlargedThumbnail)
        assertNull(item.card.card.audioPath)
        assertEquals("vettä", audio.spokenCards.last().speechText)
    }

    @Test fun `base form is selectable and another plain card dismisses pending form`() = runTest(dispatcher) {
        repository.settings.value = AppSettings(wordSupportMode = WordSupportMode.INFLECTIONS, doubleTapBlockMs = 0)
        runCurrent()
        vm.accessibleCard(card); runCurrent()
        vm.accessibleWordForm(card.card.label); runCurrent()
        assertEquals(card.card.label, vm.uiState.value.messageItems.single().card.card.label)
        vm.accessibleCard(card); runCurrent()
        assertNotNull(vm.uiState.value.pendingMessage)
        val plain = card.copy(card = card.card.copy(label = "Omena", wordForms = null))
        vm.accessibleCard(plain); runCurrent()
        assertNull(vm.uiState.value.pendingMessage)
        assertEquals(listOf(card.card.label, "Omena"), vm.uiState.value.messageItems.map { it.card.card.label })
        vm.accessibleCard(card); runCurrent()
        vm.dismissWordForms()
        assertNull(vm.uiState.value.pendingMessage)
        assertEquals(2, vm.uiState.value.messageItems.size)
    }

    @Test fun `disabled support missing forms and hidden bar keep immediate behavior`() = runTest(dispatcher) {
        runCurrent()
        for (mode in listOf(WordSupportMode.OFF, WordSupportMode.SYLLABLES)) {
            repository.settings.value = AppSettings(wordSupportMode = mode, doubleTapBlockMs = 0); runCurrent()
            vm.accessibleCard(card); runCurrent()
            assertNull(vm.uiState.value.pendingMessage)
        }
        assertEquals(2, vm.uiState.value.messageItems.size)
        repository.settings.value = AppSettings(wordSupportMode = WordSupportMode.INFLECTIONS, doubleTapBlockMs = 0)
        runCurrent()
        val plain = card.copy(card = card.card.copy(wordForms = """{"inflections":[" "]}"""))
        vm.accessibleCard(plain); runCurrent()
        assertEquals(3, vm.uiState.value.messageItems.size)
        assertNull(vm.uiState.value.pendingMessage)
        repository.settings.value = repository.settings.value.copy(showMessageBar = false); runCurrent()
        vm.accessibleCard(card); runCurrent()
        assertNull(vm.uiState.value.pendingMessage)
        assertEquals(3, vm.uiState.value.messageItems.size)
        assertEquals(card.card, audio.spokenCards.last())
    }

    @Test fun `flipped playback waits 550 ms follows audio indices and finishes after 500 ms`() = runTest(dispatcher) {
        repository.settings.value = AppSettings(doubleTapBlockMs = 0); runCurrent()
        vm.accessibleCard(card); runCurrent()
        vm.accessibleCard(card); runCurrent()
        audio.sequenceDurations = listOf(300L, 700L)
        vm.flipMessageBar()
        vm.speakSentence(); runCurrent()
        advanceTimeBy(549); runCurrent()
        assertTrue(audio.sequences.isEmpty())
        assertFalse(vm.uiState.value.messagePresentation)
        advanceTimeBy(1); runCurrent()
        assertTrue(vm.uiState.value.messagePresentation)
        assertEquals(0, vm.uiState.value.messagePlaybackIndex)
        advanceTimeBy(299); runCurrent()
        assertEquals(0, vm.uiState.value.messagePlaybackIndex)
        advanceTimeBy(1); runCurrent()
        assertEquals(1, vm.uiState.value.messagePlaybackIndex)
        advanceTimeBy(700); runCurrent()
        assertTrue(vm.uiState.value.messagePresentation)
        assertEquals(1, vm.uiState.value.messagePlaybackIndex)
        advanceTimeBy(499); runCurrent()
        assertTrue(vm.uiState.value.messagePresentation)
        advanceTimeBy(1); runCurrent()
        assertFalse(vm.uiState.value.messagePresentation)
        assertNull(vm.uiState.value.messagePlaybackIndex)
        assertTrue(vm.uiState.value.isMessageFlipped)
    }

    @Test fun `flipped playback repeat tap and clear cancel both delay and active sequence`() = runTest(dispatcher) {
        repository.settings.value = AppSettings(doubleTapBlockMs = 0); runCurrent()
        vm.accessibleCard(card); runCurrent()
        audio.sequenceDurations = listOf(1000L)
        vm.flipMessageBar()
        vm.speakSentence(); runCurrent()
        advanceTimeBy(200); vm.speakSentence(); runCurrent()
        advanceTimeBy(1000); runCurrent()
        assertTrue(audio.sequences.isEmpty())
        vm.speakSentence(); runCurrent()
        advanceTimeBy(200); vm.clearMessageBar(); runCurrent()
        advanceTimeBy(1000); runCurrent()
        assertTrue(audio.sequences.isEmpty())
        vm.accessibleCard(card); runCurrent()
        vm.speakSentence(); runCurrent()
        advanceTimeBy(550); runCurrent()
        assertEquals(0, vm.uiState.value.messagePlaybackIndex)
        vm.clearMessageBar(); runCurrent()
        advanceTimeBy(2000); runCurrent()
        assertFalse(vm.uiState.value.messagePresentation)
        assertNull(vm.uiState.value.messagePlaybackIndex)
        assertTrue(vm.uiState.value.messageItems.isEmpty())
    }

    @Test fun `unflipped presentation starts immediately follows speech and keeps 500 ms reading delay`() = runTest(dispatcher) {
        repository.settings.value = AppSettings(doubleTapBlockMs = 0)
        runCurrent()
        tap(); tap()
        audio.sequenceDurations = listOf(300L, 700L)
        audio.sequenceStartDelay = 100
        vm.speakSentence()
        assertTrue(vm.uiState.value.messagePresentation)
        assertNull(vm.uiState.value.enlargedCard)
        runCurrent()
        assertEquals(1, audio.sequences.size)
        assertNull(vm.uiState.value.messagePlaybackIndex)
        advanceTimeBy(100); runCurrent()
        assertEquals(0, vm.uiState.value.messagePlaybackIndex)
        advanceTimeBy(300); runCurrent()
        assertEquals(1, vm.uiState.value.messagePlaybackIndex)
        advanceTimeBy(700); runCurrent()
        assertTrue(vm.uiState.value.messagePresentation)
        assertEquals(1, vm.uiState.value.messagePlaybackIndex)
        advanceTimeBy(499); runCurrent()
        assertTrue(vm.uiState.value.messagePresentation)
        advanceTimeBy(1); runCurrent()
        assertFalse(vm.uiState.value.messagePresentation)
        assertFalse(vm.uiState.value.isMessageFlipped)
        assertNull(vm.uiState.value.messagePlaybackIndex)
    }

    @Test fun `upright sequence cancels on close new card clear navigation and leaving usage`() = runTest(dispatcher) {
        repository.settings.value = AppSettings(doubleTapBlockMs = 0, speakOnCardTap = false)
        runCurrent()
        val actions: List<() -> Unit> = listOf(
            { vm.cancelMessagePlayback() }, { vm.accessibleCard(card) }, { vm.clearMessageBar() },
            { vm.removeLastMessageCard() }, { vm.openFolder(2) }, { vm.setUsageVisible(false) },
            { vm.setScanBlocked(true) }, { vm.speakSentence() },
        )
        for (action in actions) {
            vm.goHome(); vm.setUsageVisible(true); vm.setScanBlocked(false); runCurrent()
            vm.clearMessageBar(); tap()
            audio.sequenceDurations = listOf(2000L)
            vm.speakSentence(); runCurrent()
            assertTrue(audio.state.value.isSpeaking)
            action(); runCurrent()
            assertFalse(vm.uiState.value.messagePresentation)
            assertNull(vm.uiState.value.messagePlaybackIndex)
            assertFalse(audio.state.value.isSpeaking)
            advanceTimeBy(2500); runCurrent()
            assertFalse(vm.uiState.value.messagePresentation)
            assertNull(vm.uiState.value.messagePlaybackIndex)
        }
    }

    @Test fun `sequence errors close presentation without reading delay`() = runTest(dispatcher) {
        runCurrent()
        tap()
        audio.sequenceDurations = listOf(1000L)
        audio.sequenceError = "Puhe keskeytyi."
        vm.speakSentence(); runCurrent()
        advanceTimeBy(1000); runCurrent()
        assertFalse(vm.uiState.value.messagePresentation)
        assertNull(vm.uiState.value.messagePlaybackIndex)
        assertEquals("Puhe keskeytyi.", vm.uiState.value.audioState.errorMessage)
    }

    @Test fun `VSD scan order starts with hotspots then hybrid cards and navigation`() = runTest(dispatcher) {
        repository.vsdFolderId = 2
        repository.settings.value = AppSettings(scanModeEnabled = true, scanMethod = ScanMethod.MANUAL, doubleTapBlockMs = 0)
        repository.hotspots.value = listOf(
            VsdHotspotEntity(
                id = 87, folderId = 2, label = "Toinen", coordsJson = "[0,0,1,1]", scanIndex = 5),
            VsdHotspotEntity(
                id = 88, folderId = 2, label = "Ensimmäinen", coordsJson = "[0,0,1,1]", scanIndex = 1),
        )
        runCurrent()
        vm.openFolder(2); vm.setUsageVisible(true); runCurrent()
        val keys = vm.scanController.state.value.targets
        assertEquals(listOf("hotspot:88", "hotspot:87"), keys.take(2))
        assertTrue(keys.drop(2).first().startsWith("card:"))
        assertTrue(keys.indexOf("back") > keys.indexOf("card:${vm.uiState.value.cards.last().card.id}"))
        assertTrue("home" in keys && "categories" in keys)
        vm.scanController.command(ScanCommand.SELECT)
        runCurrent()
        assertEquals("Ensimmäinen", vm.uiState.value.messageBarCards.single().card.label)
        assertEquals("Ensimmäinen", audio.spokenCards.single().label)
    }

    @Test fun `hotspot uses hold guard recorded audio message and syllable feedback`() = runTest(dispatcher) {
        repository.settings.value = AppSettings(minPressDurationMs = 600, wordSupportMode = WordSupportMode.SYLLABLES)
        repository.hotspots.value = listOf(VsdHotspotEntity(
            id = 80, folderId = 1, label = "Vesi", audioPath = "audio/water.m4a", coordsJson = "[0,0,1,1]"))
        runCurrent()
        val hotspot = vm.uiState.value.hotspots.single()
        assertTrue(vm.beginPress(1))
        now = 599
        assertFalse(vm.releaseHotspot(1, hotspot, held = true))
        now = 600
        assertTrue(vm.releaseHotspot(1, hotspot, held = true)); runCurrent()
        assertEquals("Vesi", vm.uiState.value.messageBarCards.single().card.label)
        assertEquals("audio/water.m4a", audio.syllableCards.single().audioPath)
        assertEquals("Ve-si", vm.uiState.value.wordForms.syllables)
        assertEquals(1, haptics.size)
        now = 2000
        assertFalse(vm.releaseHotspot(1, hotspot))
        vm.cancelPress(1)
        assertEquals(1, audio.syllableCards.size)
    }

    @Test fun `hotspot target navigation speaks without adding a message`() = runTest(dispatcher) {
        repository.hotspots.value = listOf(VsdHotspotEntity(
            id = 81, folderId = 1, targetId = 2, label = "Ruokaan", coordsJson = "[0,0,1,1]"))
        runCurrent()
        assertTrue(vm.accessibleHotspot(vm.uiState.value.hotspots.single())); runCurrent()
        assertEquals(2L, vm.uiState.value.currentFolderId)
        assertEquals("Ruokaan", audio.spokenCards.single().label)
        assertTrue(vm.uiState.value.messageBarCards.isEmpty())
    }

    @Test fun `scan targets pause for protection and hidden usage and reset with navigation`() = runTest(dispatcher) {
        repository.settings.value = AppSettings(scanModeEnabled = true, scanMethod = ScanMethod.MANUAL,
            scanIncludeNavigation = false)
        runCurrent()
        assertFalse(vm.scanController.state.value.running)
        vm.setUsageVisible(true); runCurrent()
        assertEquals(vm.uiState.value.folders.map { "folder:${it.folder.id}" }, vm.scanController.state.value.targets)
        vm.scanController.command(ScanCommand.NEXT)
        runCurrent()
        assertEquals(1, vm.scanController.state.value.index)
        vm.setScanBlocked(true); runCurrent()
        assertFalse(vm.scanController.state.value.running)
        vm.setScanBlocked(false); runCurrent()
        assertTrue(vm.scanController.state.value.running)
        vm.openFolder(2); runCurrent()
        assertEquals(0, vm.scanController.state.value.index)
        assertTrue("back" in vm.scanController.state.value.targets)
        assertFalse("home" in vm.scanController.state.value.targets)
        vm.setUsageVisible(false); runCurrent()
        assertFalse(vm.scanController.state.value.running)
    }

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        vm = UsageViewModel(repository, audio, TouchInputGuard { now }, haptics::add,
            consumeSyllablePractice = { key ->
                practiceGate?.await()
                practiceError?.let { throw it }
                practiceKeys += key
                val old = practiceCounts[key] ?: 0
                practiceCounts[key] = (old + 1).coerceAtMost(3)
                old < 3
            })
        store.put("usage", vm)
    }

    @After fun tearDown() {
        store.clear()
        Dispatchers.resetMain()
    }

    @Test fun `startup seeds and observes live contents settings and speech state`() = runTest(dispatcher) {
        runCurrent()
        assertEquals(1, repository.initializations)
        assertEquals(1L, vm.uiState.value.currentFolderId)
        assertEquals(4, vm.uiState.value.folders.size)
        assertEquals(5, vm.uiState.value.coreWords.size)
        assertEquals(5, vm.uiState.value.allFolders.size)
        assertFalse(vm.uiState.value.isLoading)
        repository.settings.value = AppSettings(portraitColumns = 4)
        audio.state.value = AudioFeedbackState(isTtsReady = true, finnishVoiceAvailable = true)
        runCurrent()
        assertEquals(4, vm.uiState.value.settings.portraitColumns)
        assertTrue(vm.uiState.value.audioState.finnishVoiceAvailable)
    }

    @Test fun `opening folders back and home preserve navigation history`() = runTest(dispatcher) {
        runCurrent()
        vm.openFolder(2)
        runCurrent()
        assertEquals(2L, vm.uiState.value.currentFolderId)
        assertEquals(listOf(1L), vm.uiState.value.folderBackStack)
        assertEquals(5, vm.uiState.value.cards.size)
        vm.openFolder(3)
        runCurrent()
        assertEquals(listOf(1L, 2L), vm.uiState.value.folderBackStack)
        vm.goBack()
        runCurrent()
        assertEquals(2L, vm.uiState.value.currentFolderId)
        vm.goHome()
        runCurrent()
        assertEquals(1L, vm.uiState.value.currentFolderId)
        assertTrue(vm.uiState.value.folderBackStack.isEmpty())
        assertFalse(vm.uiState.value.canGoBack)
        vm.goBack()
        assertEquals(1L, vm.uiState.value.currentFolderId)
    }

    @Test fun `folder activation uses guard and speaks folder`() = runTest(dispatcher) {
        runCurrent()
        val folder = vm.uiState.value.folders.first()
        assertTrue(vm.beginPress(1))
        assertFalse(vm.beginPress(2))
        assertTrue(vm.releaseFolder(1, folder))
        runCurrent()
        assertEquals(folder.folder.id, vm.uiState.value.currentFolderId)
        assertEquals(listOf(folder.folder), audio.folders)
        assertFalse(vm.beginPress(3))
    }

    @Test fun `backup restore clears old messages word forms and navigation`() = runTest(dispatcher) {
        runCurrent()
        tap()
        vm.flipMessageBar()
        vm.openFolder(2); runCurrent()
        vm.onBackupRestored(); runCurrent()
        assertEquals(1L, vm.uiState.value.currentFolderId)
        assertTrue(vm.uiState.value.folderBackStack.isEmpty())
        assertTrue(vm.uiState.value.messageBarCards.isEmpty())
        assertFalse(vm.uiState.value.isMessageFlipped)
        assertNull(vm.uiState.value.supportedCard)
        assertNull(vm.uiState.value.enlargedCard)
        assertNotNull(vm.uiState.value.currentFolder)
        assertFalse(vm.uiState.value.isLoading)
    }

    @Test fun `message cards can be appended removed cleared flipped and spoken in order`() = runTest(dispatcher) {
        runCurrent()
        tap()
        now += 301
        val next = repository.cards.first { it.card.id == card.card.id + 1 }
        assertTrue(vm.accessibleCard(next))
        runCurrent()
        assertEquals(listOf(card, next), vm.uiState.value.messageBarCards)
        vm.speakSentence()
        runCurrent()
        assertEquals(listOf(card.card, next.card), audio.sequences.single())
        vm.flipMessageBar()
        assertTrue(vm.uiState.value.isMessageFlipped)
        vm.flipMessageBar()
        assertFalse(vm.uiState.value.isMessageFlipped)
        vm.removeLastMessageCard()
        assertEquals(listOf(card), vm.uiState.value.messageBarCards)
        vm.clearMessageBar()
        vm.removeLastMessageCard()
        assertTrue(vm.uiState.value.messageBarCards.isEmpty())
    }

    @Test fun `formatted message keeps punctuation with its card and deletes it separately`() = runTest(dispatcher) {
        repository.settings.value = AppSettings(smartSentenceFormatting = true, doubleTapBlockMs = 0)
        runCurrent()
        fun select(label: String) {
            assertTrue(vm.accessibleCard(card.copy(card = card.card.copy(label = label, speechText = null))))
            runCurrent()
        }
        select("hei")
        vm.addPunctuation(Punctuation.COMMA)
        select("Mitä kuuluu")
        vm.addPunctuation(Punctuation.QUESTION)
        assertEquals("Hei, mitä kuuluu?", vm.uiState.value.formattedMessage?.text)
        vm.removeLastMessageCard()
        assertEquals("Hei, mitä kuuluu", vm.uiState.value.formattedMessage?.text)
        assertEquals(2, vm.uiState.value.messageItems.size)
    }

    @Test fun `smart formatting preserves the inflection selected from the word form picker`() = runTest(dispatcher) {
        repository.settings.value = AppSettings(smartSentenceFormatting = true, doubleTapBlockMs = 0,
            wordSupportMode = WordSupportMode.INFLECTIONS)
        runCurrent()
        val request = card.copy(card = card.card.copy(label = "Saisinko", speechText = null, wordForms = null))
        val fruit = card.copy(card = card.card.copy(label = "Omena", speechText = null,
            wordForms = """{"inflections":["omenoita"]}"""))
        assertTrue(vm.accessibleCard(request)); runCurrent()
        assertTrue(vm.accessibleCard(fruit)); runCurrent()
        assertTrue(vm.accessibleWordForm("omenoita")); runCurrent()
        assertTrue(vm.uiState.value.messageItems.last().explicitForm)
        assertEquals("Saisinko omenoita?", vm.uiState.value.formattedMessage?.text)

        vm.removeLastMessageCard()
        runCurrent()
        assertTrue(vm.accessibleCard(fruit)); runCurrent()
        assertTrue(vm.accessibleWordForm("Omena")); runCurrent()
        assertEquals("Saisinko omena?", vm.uiState.value.formattedMessage?.text)
    }

    @Test fun `unified speech highlights the card containing each reported character range`() = runTest(dispatcher) {
        repository.settings.value = AppSettings(smartSentenceFormatting = true, doubleTapBlockMs = 0)
        runCurrent()
        for (label in listOf("Voitko antaa", "Omena")) {
            assertTrue(vm.accessibleCard(card.copy(card = card.card.copy(
                label = label, speechText = null, audioPath = null,
            ))))
            runCurrent()
        }
        vm.speakSentence()
        runCurrent()
        assertEquals("Voitko antaa omenan?", audio.unifiedText)
        assertTrue(audio.sequences.isEmpty())
        val range = requireNotNull(audio.unifiedRange)
        range(7, 12)
        assertEquals(0, vm.uiState.value.messagePlaybackIndex)
        range(13, 19)
        assertEquals(1, vm.uiState.value.messagePlaybackIndex)
        vm.cancelMessagePlayback()
        runCurrent()
        assertTrue(audio.unifiedJob.isCancelled)
        range(7, 12)
        assertNull(vm.uiState.value.messagePlaybackIndex)
    }

    @Test fun `mixed formatted speech keeps recordings and inflects TTS cards`() = runTest(dispatcher) {
        repository.settings.value = AppSettings(smartSentenceFormatting = true, doubleTapBlockMs = 0)
        runCurrent()
        val request = card.copy(card = card.card.copy(label = "Saisinko", audioPath = "audio/pyynto.m4a",
            speechText = null))
        val milk = card.copy(card = card.card.copy(label = "Maito", audioPath = null, speechText = null))
        assertTrue(vm.accessibleCard(request)); runCurrent()
        assertTrue(vm.accessibleCard(milk)); runCurrent()
        vm.speakSentence()
        runCurrent()
        assertEquals("Saisinko maitoa?", vm.uiState.value.formattedMessage?.text)
        val sequence = audio.sequences.single()
        assertEquals(request.card.audioPath, sequence.first().audioPath)
        assertEquals("maitoa?", sequence.last().speechText)
    }

    @Test fun `overlapping pointers and double taps are blocked globally`() = runTest(dispatcher) {
        runCurrent()
        assertTrue(vm.beginPress(1))
        assertFalse(vm.beginPress(2))
        assertFalse(vm.releaseCard(2, card))
        assertTrue(vm.releaseCard(1, card))
        runCurrent()
        assertEquals(1, vm.uiState.value.messageBarCards.size)
        now = 299
        assertFalse(vm.beginPress(3))
        assertFalse(vm.accessibleCard(card))
        now = 300
        tap()
        assertEquals(2, vm.uiState.value.messageBarCards.size)
    }

    @Test fun `activation remains locked until audio command completes`() = runTest(dispatcher) {
        runCurrent()
        audio.gate = CompletableDeferred()
        tap()
        now = 1000
        assertFalse(vm.beginPress(2))
        audio.gate!!.complete(Unit)
        runCurrent()
        assertTrue(vm.beginPress(2))
        vm.cancelPress(2)
    }

    @Test fun `hold duration cancellation and accessible activation use correct policy`() = runTest(dispatcher) {
        repository.settings.value = AppSettings(minPressDurationMs = 500)
        runCurrent()
        assertTrue(vm.beginPress(1))
        now = 499
        assertFalse(vm.releaseCard(1, card))
        runCurrent()
        assertTrue(vm.uiState.value.messageBarCards.isEmpty())
        assertTrue(vm.beginPress(2))
        vm.cancelPress(2)
        now = 1500
        assertFalse(vm.releaseCard(2, card))
        assertTrue(vm.beginPress(3))
        now += 500
        vm.releaseCard(3, card)
        runCurrent()
        now += 300
        assertTrue(vm.accessibleCard(card))
        runCurrent()
        assertEquals(2, vm.uiState.value.messageBarCards.size)
    }

    @Test fun `enlargement uses exact configured durations including off`() = runTest(dispatcher) {
        runCurrent()
        for ((speed, duration) in listOf(
            EnlargeSpeed.SLOW to 1400L, EnlargeSpeed.MEDIUM to 850L, EnlargeSpeed.FAST to 450L,
        )) {
            repository.settings.value = AppSettings(enlargeSpeed = speed, doubleTapBlockMs = 0)
            runCurrent()
            tap()
            assertEquals(card, vm.uiState.value.enlargedCard)
            advanceTimeBy(duration - 1)
            runCurrent()
            assertEquals(card, vm.uiState.value.enlargedCard)
            advanceTimeBy(1)
            runCurrent()
            assertNull(vm.uiState.value.enlargedCard)
        }
        repository.settings.value = AppSettings(enlargeSpeed = EnlargeSpeed.OFF, doubleTapBlockMs = 0)
        runCurrent()
        tap()
        assertNull(vm.uiState.value.enlargedCard)
    }

    @Test fun `new enlargement cancels previous timeout`() = runTest(dispatcher) {
        repository.settings.value = AppSettings(doubleTapBlockMs = 0)
        runCurrent()
        tap()
        advanceTimeBy(500)
        tap()
        advanceTimeBy(350)
        runCurrent()
        assertNotNull(vm.uiState.value.enlargedCard)
        advanceTimeBy(500)
        runCurrent()
        assertNull(vm.uiState.value.enlargedCard)
    }

    @Test fun `hidden message bar and disabled speech do not queue or speak`() = runTest(dispatcher) {
        repository.settings.value = AppSettings(showMessageBar = false, speakOnCardTap = false)
        runCurrent()
        tap()
        assertTrue(vm.uiState.value.messageBarCards.isEmpty())
        assertTrue(audio.spokenCards.isEmpty())
        assertEquals(1, haptics.size)
    }

    @Test fun `held activation provides all feedback at threshold and never again on lift`() = runTest(dispatcher) {
        repository.settings.value = AppSettings(minPressDurationMs = 500, doubleTapBlockMs = 0)
        runCurrent()
        assertTrue(vm.beginPress(1))
        now = 499
        assertFalse(vm.releaseCard(1, card, held = true))
        runCurrent()
        assertTrue(audio.spokenCards.isEmpty())
        now = 500
        assertTrue(vm.releaseCard(1, card, held = true))
        runCurrent()
        assertEquals(listOf(card), vm.uiState.value.messageBarCards)
        assertEquals(card, vm.uiState.value.enlargedCard)
        assertEquals(1, haptics.size)
        assertEquals(listOf(card.card), audio.spokenCards)
        now = 5000
        assertFalse(vm.beginPress(2))
        assertFalse(vm.releaseCard(1, card))
        runCurrent()
        assertEquals(1, audio.spokenCards.size)
        assertTrue(vm.beginPress(2))
        vm.cancelPress(2)
    }

    @Test fun `syllable mode selects two phase card and folder commands but sentence remains normal`() = runTest(dispatcher) {
        repository.settings.value = AppSettings(wordSupportMode = WordSupportMode.SYLLABLES, doubleTapBlockMs = 0)
        runCurrent()
        assertTrue(vm.accessibleCard(card))
        runCurrent()
        assertEquals(listOf(card.card), audio.syllableCards)
        assertEquals("ve-si", vm.uiState.value.wordForms.syllables)
        assertTrue(audio.spokenCards.isEmpty())
        vm.speakSentence()
        runCurrent()
        assertEquals(listOf(listOf(card.card)), audio.sequences)
        val folder = vm.uiState.value.folders.first()
        assertTrue(vm.accessibleFolder(folder))
        runCurrent()
        assertEquals(listOf(folder.folder), audio.syllableFolders)
        assertTrue(audio.folders.isEmpty())
    }

    @Test fun `only first three accepted card activations show and speak syllables`() = runTest(dispatcher) {
        repository.settings.value = AppSettings(wordSupportMode = WordSupportMode.SYLLABLES,
            syllableLimitFirstThree = true, doubleTapBlockMs = 0)
        runCurrent()
        repeat(4) { index ->
            assertTrue(vm.accessibleCard(card)); runCurrent()
            assertEquals(index < 3, vm.uiState.value.showSyllables)
            if (index == 3) assertEquals("", vm.uiState.value.wordForms.syllables)
        }
        assertEquals(3, audio.syllableCards.size)
        assertEquals(listOf(card.card), audio.spokenCards)
        assertEquals(3, practiceCounts["card_${card.card.id}"])
        vm.speakSentence(); runCurrent()
        assertEquals(1, audio.sequences.size)
        assertEquals(4, practiceKeys.size)
        assertEquals(3, audio.syllableCards.size)
        advanceTimeBy(850); runCurrent()
        assertNull(vm.uiState.value.enlargedCard)
    }

    @Test fun `unlimited syllables and other support modes never consume practice counts`() = runTest(dispatcher) {
        repository.settings.value = AppSettings(wordSupportMode = WordSupportMode.SYLLABLES,
            syllableLimitFirstThree = false, doubleTapBlockMs = 0)
        runCurrent()
        repeat(5) { vm.accessibleCard(card); runCurrent(); assertTrue(vm.uiState.value.showSyllables) }
        assertEquals(5, audio.syllableCards.size)
        assertTrue(practiceKeys.isEmpty())
        repository.settings.value = repository.settings.value.copy(wordSupportMode = WordSupportMode.OFF,
            syllableLimitFirstThree = true)
        runCurrent()
        assertFalse(vm.uiState.value.showSyllables)
        vm.accessibleCard(card); runCurrent()
        assertTrue(practiceKeys.isEmpty())
        repository.settings.value = repository.settings.value.copy(wordSupportMode = WordSupportMode.INFLECTIONS)
        runCurrent()
        vm.accessibleCard(card); runCurrent()
        vm.accessibleWordForm("vettä"); runCurrent()
        assertTrue(practiceKeys.isEmpty())
        repository.settings.value = repository.settings.value.copy(wordSupportMode = WordSupportMode.SYLLABLES)
        runCurrent()
        vm.accessibleCard(card); runCurrent()
        assertTrue(vm.uiState.value.showSyllables)
        assertEquals(1, practiceCounts["card_${card.card.id}"])
    }

    @Test fun `folder navigation and negative hotspot feedback ids use independent typed counters`() = runTest(dispatcher) {
        repository.settings.value = AppSettings(wordSupportMode = WordSupportMode.SYLLABLES,
            syllableLimitFirstThree = true, doubleTapBlockMs = 0)
        val hotspot = VsdHotspotEntity(id = 2, folderId = 1, targetId = 3,
            label = "Ruokaan", audioPath = "audio/area.m4a", coordsJson = "[0,0,1,1]")
        repository.hotspots.value = listOf(hotspot)
        runCurrent()
        val folder = vm.uiState.value.folders.first { it.folder.id == 2L }.let {
            it.copy(folder = it.folder.copy(audioPath = "audio/folder.m4a", audioStartMs = 100, audioEndMs = 800))
        }
        val sameIdCard = card.copy(card = card.card.copy(id = 2))
        repeat(4) { index ->
            vm.goHome(); runCurrent()
            assertTrue(vm.accessibleFolder(folder)); runCurrent()
            assertEquals(2L, vm.uiState.value.currentFolderId)
            assertEquals(index < 3, vm.uiState.value.showSyllables)
            assertEquals(folder.folder.title, vm.uiState.value.enlargedCard?.card?.label)
            if (index == 3) assertEquals("", vm.uiState.value.wordForms.syllables)
            vm.goHome(); runCurrent()
            assertTrue(vm.accessibleHotspot(hotspot)); runCurrent()
            assertEquals(3L, vm.uiState.value.currentFolderId)
            assertEquals(index < 3, vm.uiState.value.showSyllables)
            assertEquals("Ruokaan", vm.uiState.value.enlargedCard?.card?.label)
            if (index == 3) assertEquals("", vm.uiState.value.wordForms.syllables)
        }
        assertTrue(vm.accessibleCard(sameIdCard)); runCurrent()
        assertTrue(vm.uiState.value.showSyllables)
        assertEquals(mapOf("folder_2" to 3, "hotspot_2" to 3, "card_2" to 1), practiceCounts)
        assertEquals(3, audio.syllableFolders.size)
        assertEquals(listOf(folder.folder), audio.folders)
        assertEquals("audio/area.m4a", audio.spokenCards.single().audioPath)
        assertTrue(audio.spokenCards.single().id < 0)
        assertEquals(4, audio.syllableCards.size)
    }

    @Test fun `cancelled debounce and overlapping presses do not consume practice counts`() = runTest(dispatcher) {
        repository.settings.value = AppSettings(wordSupportMode = WordSupportMode.SYLLABLES,
            syllableLimitFirstThree = true, minPressDurationMs = 500, doubleTapBlockMs = 300)
        runCurrent()
        assertTrue(vm.beginPress(1)); now = 499
        assertFalse(vm.releaseCard(1, card)); runCurrent()
        assertTrue(practiceCounts.isEmpty())
        assertTrue(vm.beginPress(2)); vm.cancelPress(2)
        assertFalse(vm.releaseCard(2, card)); runCurrent()
        assertTrue(practiceCounts.isEmpty())
        practiceGate = CompletableDeferred()
        assertTrue(vm.accessibleCard(card)); runCurrent()
        now += 1000
        assertFalse(vm.accessibleCard(card))
        assertTrue(practiceCounts.isEmpty())
        practiceGate!!.complete(Unit); runCurrent()
        assertEquals(1, practiceCounts["card_${card.card.id}"])
        assertTrue(vm.accessibleCard(card)); runCurrent()
        assertFalse(vm.accessibleCard(card)); runCurrent()
        assertEquals(2, practiceCounts["card_${card.card.id}"])
    }

    @Test fun `silent and hidden message bar selections still limit visual syllables`() = runTest(dispatcher) {
        repository.settings.value = AppSettings(wordSupportMode = WordSupportMode.SYLLABLES,
            syllableLimitFirstThree = true, doubleTapBlockMs = 0, speakOnCardTap = false,
            showMessageBar = false, enlargeSpeed = EnlargeSpeed.OFF)
        runCurrent()
        repeat(4) { index ->
            vm.accessibleCard(card); runCurrent()
            assertEquals(index < 3, vm.uiState.value.showSyllables)
        }
        assertTrue(audio.spokenCards.isEmpty())
        assertTrue(audio.syllableCards.isEmpty())
        assertTrue(vm.uiState.value.messageItems.isEmpty())
        assertEquals(3, practiceCounts["card_${card.card.id}"])
    }

    @Test fun `practice write failure reports error and releases activation lock`() = runTest(dispatcher) {
        repository.settings.value = AppSettings(wordSupportMode = WordSupportMode.SYLLABLES,
            syllableLimitFirstThree = true, doubleTapBlockMs = 0)
        runCurrent()
        practiceError = IOException("storage")
        assertTrue(vm.accessibleCard(card)); runCurrent()
        assertNotNull(vm.uiState.value.errorMessage)
        assertTrue(practiceCounts.isEmpty())
        assertTrue(audio.syllableCards.isEmpty())
        assertFalse(vm.uiState.value.showSyllables)
        practiceError = null
        assertTrue(vm.accessibleCard(card)); runCurrent()
        assertTrue(vm.uiState.value.showSyllables)
        assertEquals(1, practiceCounts["card_${card.card.id}"])
    }

    @Test fun `missing practice injection cannot silently bypass enabled limit`() = runTest(dispatcher) {
        repository.settings.value = AppSettings(wordSupportMode = WordSupportMode.SYLLABLES,
            syllableLimitFirstThree = true, doubleTapBlockMs = 0)
        val unwired = UsageViewModel(repository, audio, TouchInputGuard { now }, haptics::add)
        store.put("unwired", unwired)
        runCurrent()
        assertTrue(unwired.accessibleCard(card)); runCurrent()
        assertNotNull(unwired.uiState.value.errorMessage)
        assertFalse(unwired.uiState.value.showSyllables)
        assertTrue(audio.syllableCards.isEmpty())
        assertTrue(audio.spokenCards.isEmpty())
    }

    @Test fun `syllable display falls back for new cards and prefers explicit forms`() = runTest(dispatcher) {
        repository.settings.value = AppSettings(wordSupportMode = WordSupportMode.SYLLABLES, doubleTapBlockMs = 0)
        runCurrent()
        val created = card.copy(card = card.card.copy(label = "Omena", speechText = null, wordForms = null))
        assertTrue(vm.accessibleCard(created))
        runCurrent()
        assertEquals("O-me-na", vm.uiState.value.wordForms.syllables)
        val explicit = created.copy(card = created.card.copy(wordForms = """{"syllables":"oma-tavutus"}"""))
        assertTrue(vm.accessibleCard(explicit))
        runCurrent()
        assertEquals("oma-tavutus", vm.uiState.value.wordForms.syllables)
    }

    @Test fun `disabled speech in syllable mode silences both cards and folders`() = runTest(dispatcher) {
        repository.settings.value = AppSettings(
            wordSupportMode = WordSupportMode.SYLLABLES, speakOnCardTap = false, doubleTapBlockMs = 0,
        )
        runCurrent()
        assertTrue(vm.accessibleCard(card))
        runCurrent()
        assertTrue(vm.accessibleFolder(vm.uiState.value.folders.first()))
        runCurrent()
        assertTrue(audio.spokenCards.isEmpty())
        assertTrue(audio.syllableCards.isEmpty())
        assertTrue(audio.folders.isEmpty())
        assertTrue(audio.syllableFolders.isEmpty())
    }

    @Test fun `new syllable activation is allowed once previous command returns`() = runTest(dispatcher) {
        repository.settings.value = AppSettings(wordSupportMode = WordSupportMode.SYLLABLES, doubleTapBlockMs = 0)
        runCurrent()
        repeat(2) {
            assertTrue(vm.accessibleCard(card))
            runCurrent()
        }
        assertEquals(listOf(card.card, card.card), audio.syllableCards)
    }

    @Test fun `word form selection changes spoken text without reusing original recording`() = runTest(dispatcher) {
        repository.settings.value = AppSettings(wordSupportMode = WordSupportMode.INFLECTIONS, doubleTapBlockMs = 0)
        runCurrent()
        val recorded = card.copy(card = card.card.copy(audioPath = "audio/vesi.m4a"))
        vm.accessibleCard(recorded)
        runCurrent()
        assertEquals("ve-si", vm.uiState.value.wordForms.syllables)
        assertEquals(listOf("vesi", "vettä", "veden"), vm.uiState.value.wordForms.inflections)
        vm.accessibleWordForm("vettä")
        runCurrent()
        assertEquals("vettä", vm.uiState.value.messageBarCards.last().card.label)
        assertEquals("vettä", audio.spokenCards.last().speechText)
        assertNull(audio.spokenCards.last().audioPath)
        assertEquals(recorded, vm.uiState.value.supportedCard)
    }

    @Test fun `audio failure is visible and unlocks subsequent activation`() = runTest(dispatcher) {
        repository.settings.value = AppSettings(doubleTapBlockMs = 0)
        audio.failure = IOException("Äänilaite ei vastaa.")
        runCurrent()
        tap()
        assertEquals("Äänen toistaminen epäonnistui.", vm.uiState.value.errorMessage)
        assertTrue(vm.beginPress(2))
        vm.cancelPress(2)
    }

    private fun TestScope.tap() {
        assertTrue(vm.beginPress(1))
        assertTrue(vm.releaseCard(1, card))
        runCurrent()
    }

    private class FakeRepository : UsageRepository {
        val extraCore = MutableStateFlow<CardWithImages?>(null)
        private val vsdFolder = MutableStateFlow<Long?>(null)
        var vsdFolderId: Long?
            get() = vsdFolder.value
            set(value) { vsdFolder.value = value }
        val hotspots = MutableStateFlow(emptyList<VsdHotspotEntity>())
        override fun observeHotspots(folderId: Long) = hotspots.map { rows ->
            rows.filter { it.folderId == folderId && !it.isDeleted }.sortedWith(compareBy({ it.scanIndex }, { it.id }))
        }
        override val settings = MutableStateFlow(AppSettings())
        val folders = StarterVocabulary.folders.map { FolderWithImages(it, emptyList()) }
        val cards = StarterVocabulary.cards.map { CardWithImages(it, emptyList()) }
        var initializations = 0
        override suspend fun initialize() { initializations++ }
        private fun scene(folder: FolderWithImages) = if (folder.folder.id == vsdFolderId)
            folder.copy(folder = folder.folder.copy(pageType = "VSD", vsdBgPath = "icon:home")) else folder
        override fun observeChildren(parentId: Long?) = vsdFolder.map { folders.filter { it.folder.parentId == parentId }.map(::scene) }
        override fun observeActiveFolders() = vsdFolder.map { folders.map(::scene) }
        override fun observeFolder(id: Long) = vsdFolder.map { folders.firstOrNull { it.folder.id == id }?.let(::scene) }
        override fun observeFolderCards(folderId: Long) =
            flowOf(cards.filter { it.card.folderId == folderId && !it.card.isCoreWord })
        override fun observeCoreWords() = extraCore.map { cards.filter { it.card.isCoreWord } + listOfNotNull(it) }
    }

    private class FakeAudio : AudioFeedback {
        var unifiedText: String? = null
        var unifiedRange: ((Int, Int) -> Unit)? = null
        lateinit var unifiedJob: Job
        override suspend fun speakUnified(text: String, onRange: (Int, Int) -> Unit): Job {
            unifiedText = text
            unifiedRange = onRange
            return Job().also { unifiedJob = it }
        }
        override val state = MutableStateFlow(AudioFeedbackState())
        val spokenCards = mutableListOf<KuvakorttiEntity>()
        val folders = mutableListOf<KansioEntity>()
        val syllableCards = mutableListOf<KuvakorttiEntity>()
        val syllableFolders = mutableListOf<KansioEntity>()
        val sequences = mutableListOf<List<KuvakorttiEntity>>()
        var sequenceDurations = emptyList<Long>()
        var sequenceStartDelay = 0L
        var sequenceError: String? = null
        var gate: CompletableDeferred<Unit>? = null
        var failure: IOException? = null
        override suspend fun speakCard(card: KuvakorttiEntity) {
            failure?.let { throw it }
            spokenCards += card
            gate?.await()
        }
        override suspend fun speakFolder(folder: KansioEntity) { folders += folder }
        override suspend fun speakCardWithSyllables(card: KuvakorttiEntity) { syllableCards += card }
        override suspend fun speakFolderWithSyllables(folder: KansioEntity) { syllableFolders += folder }
        override suspend fun speakSequence(cards: List<KuvakorttiEntity>) { sequences += cards }
        override suspend fun speakMessageSequence(cards: List<KuvakorttiEntity>, sequenceId: Long) {
            sequences += cards
            try {
                kotlinx.coroutines.delay(sequenceStartDelay)
                sequenceDurations.forEachIndexed { index, duration ->
                    state.value = state.value.copy(isSpeaking = true, sequenceId = sequenceId, playbackIndex = index)
                    kotlinx.coroutines.delay(duration)
                }
                state.value = state.value.copy(errorMessage = sequenceError)
            } finally {
                state.value = state.value.copy(isSpeaking = false, sequenceId = null, playbackIndex = null)
            }
        }
        override suspend fun stop() = Unit
        override suspend fun release() = Unit
    }

    @Test fun syllableEnlargementLastsLongEnoughForSyllableSpeech() {
        assertEquals(3200L, UsageViewModel.syllableEnlargeDurationMs(850, 2))
        assertEquals(1400L + 10 * 450L, UsageViewModel.syllableEnlargeDurationMs(850, 10))
        assertEquals(9000L, UsageViewModel.syllableEnlargeDurationMs(9000, 1))
    }
}