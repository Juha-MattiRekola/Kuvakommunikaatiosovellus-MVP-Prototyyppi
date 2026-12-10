package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.usage

import androidx.lifecycle.ViewModelStore
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.*
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.StarterVocabulary
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KansioEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KuvakorttiEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.CardWithImages
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.FolderWithImages
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.repository.UsageRepository
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.audio.AudioFeedback
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.audio.AudioFeedbackState
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.input.TouchInputGuard
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UsageViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val store = ViewModelStore()
    private val repository = FakeRepository()
    private val audio = FakeAudio()
    private var now = 0L
    private val haptics = mutableListOf<AppSettings>()
    private lateinit var vm: UsageViewModel
    private val card = repository.cards.first { !it.card.isCoreWord }

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        vm = UsageViewModel(repository, audio, TouchInputGuard { now }, haptics::add)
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
        override val settings = MutableStateFlow(AppSettings())
        val folders = StarterVocabulary.folders.map { FolderWithImages(it, emptyList()) }
        val cards = StarterVocabulary.cards.map { CardWithImages(it, emptyList()) }
        var initializations = 0
        override suspend fun initialize() { initializations++ }
        override fun observeChildren(parentId: Long?) = flowOf(folders.filter { it.folder.parentId == parentId })
        override fun observeActiveFolders() = flowOf(folders)
        override fun observeFolder(id: Long) = flowOf(folders.firstOrNull { it.folder.id == id })
        override fun observeFolderCards(folderId: Long) =
            flowOf(cards.filter { it.card.folderId == folderId && !it.card.isCoreWord })
        override fun observeCoreWords() = flowOf(cards.filter { it.card.isCoreWord })
    }

    private class FakeAudio : AudioFeedback {
        override val state = MutableStateFlow(AudioFeedbackState())
        val spokenCards = mutableListOf<KuvakorttiEntity>()
        val folders = mutableListOf<KansioEntity>()
        val syllableCards = mutableListOf<KuvakorttiEntity>()
        val syllableFolders = mutableListOf<KansioEntity>()
        val sequences = mutableListOf<List<KuvakorttiEntity>>()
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
        override suspend fun stop() = Unit
        override suspend fun release() = Unit
    }
}
