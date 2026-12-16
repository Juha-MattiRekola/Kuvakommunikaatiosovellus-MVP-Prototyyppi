package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.usage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.AppSettings
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.EnlargeSpeed
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.WordSupportMode
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.StarterVocabulary
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.CardWithImages
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.FolderWithImages
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.repository.UsageRepository
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.WordForms
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.WordFormsParser
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.FinnishSyllabifier
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.FinnishSentenceComposer
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.FinnishSentenceComposer.Punctuation
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.VsdGeometry
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KuvakorttiEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.audio.AudioFeedback
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.audio.asFeedbackCard
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.input.InputPolicy
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.input.TouchInputGuard
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.input.ScanController
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.VsdHotspotEntity
import java.io.IOException
import java.util.logging.Level
import java.util.logging.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Yhdistää paikallisen sanaston, viestin ja palautteen käyttötilan tilavirraksi.
 * Skannaus käyttää sisältötunnisteita, joten rivin vaihtuminen näytön kääntyessä ei muuta valintaa.
 */
class UsageViewModel(
    private val repository: UsageRepository,
    private val audio: AudioFeedback,
    private val inputGuard: TouchInputGuard,
    private val haptic: (AppSettings) -> Unit,
    private val wordFormsParser: WordFormsParser = WordFormsParser,
    private val consumeSyllablePractice: suspend (String) -> Boolean = {
        error("Tavutuksen harjoittelulaskuria ei ole yhdistetty.")
    },
) : ViewModel() {
    private val mutableState = MutableStateFlow(UsageUiState())
    val uiState = mutableState.asStateFlow()
    private val folderId = MutableStateFlow(StarterVocabulary.ROOT_ID)
    private var enlargement: Job? = null
    val scanController = ScanController(viewModelScope, ::activateScanTarget)
    private var usageVisible = false
    private var scanBlocked = false
    private var sentenceJob: Job? = null
    private var sequenceId = 0L
    private var unifiedSequenceId: Long? = null

    fun setUsageVisible(visible: Boolean) {
        usageVisible = visible
        refreshScan()
        if (!visible) { resetInput(); cancelMessagePlayback(); dismissWordForms() }
    }

    fun setScanBlocked(blocked: Boolean) {
        scanBlocked = blocked
        if (blocked) cancelMessagePlayback()
        resetInput()
        refreshScan()
    }

    fun showCategories(show: Boolean) = mutableState.update { it.copy(categoriesVisible = show) }

    private fun refreshScan() {
        val s = uiState.value
        val targets = buildList {
            if (s.isReady) {
                if (s.pendingMessage != null) {
                    addAll(wordFormOptions().indices.map { "form:$it" })
                    add("closeForms")
                } else if (s.categoriesVisible) {
                    addAll(s.allFolders.map { "category:${it.folder.id}" })
                    add("closeCategories")
                } else {
                    if (s.currentFolder?.folder?.pageType == "VSD") addAll(s.hotspots.map { "hotspot:${it.id}" })
                    addAll(s.folders.map { "folder:${it.folder.id}" })
                    addAll(s.cards.map { "card:${it.card.id}" })
                    if (s.canGoBack) add("back")
                    if (s.settings.scanIncludeNavigation) {
                        add("home"); add("categories")
                        addAll(s.coreWords.take(6).map { "core:${it.card.id}" })
                        if (s.settings.showMessageBar) {
                            if (s.messageBarCards.isNotEmpty()) addAll(listOf("sentence", "removeLast", "clearMessage"))
                            if (s.settings.smartSentenceFormatting && s.messageItems.isNotEmpty() &&
                                !s.messagePresentation
                            ) addAll(Punctuation.entries.map { "punctuation:${it.name}" })
                            add(if (s.messagePresentation) "closeMessage" else "flipMessage")
                        }
                    }
                }
            }
        }
        scanController.configure(Triple(s.currentFolderId, s.categoriesVisible, s.pendingMessage), targets,
            usageVisible && !scanBlocked && s.settings.scanModeEnabled && s.isReady,
            s.settings.scanMethod, s.settings.scanIntervalMs)
    }

    private fun activateScanTarget(key: String) {
        val s = uiState.value
        when (key.substringBefore(':')) {
            "folder" -> s.folders.firstOrNull { "folder:${it.folder.id}" == key }?.let(::accessibleFolder)
            "card" -> s.cards.firstOrNull { "card:${it.card.id}" == key }?.let(::accessibleCard)
            "core" -> s.coreWords.firstOrNull { "core:${it.card.id}" == key }?.let(::accessibleCard)
            "hotspot" -> s.hotspots.firstOrNull { "hotspot:${it.id}" == key }?.let(::accessibleHotspot)
            "category" -> s.allFolders.firstOrNull { "category:${it.folder.id}" == key }?.let {
                if (accessibleFolder(it)) showCategories(false)
            }
            "home" -> goHome()
            "back" -> goBack()
            "categories" -> showCategories(true)
            "closeCategories" -> showCategories(false)
            "sentence" -> speakSentence()
            "removeLast" -> removeLastMessageCard()
            "punctuation" -> Punctuation.entries.firstOrNull { "punctuation:${it.name}" == key }
                ?.let(::addPunctuation)
            "clearMessage" -> clearMessageBar()
            "flipMessage" -> flipMessageBar()
            "closeMessage" -> cancelMessagePlayback()
            "form" -> wordFormOptions().getOrNull(key.substringAfter(':').toInt())?.let(::accessibleWordForm)
            "closeForms" -> dismissWordForms()
        }
    }

    init {
        viewModelScope.launch { uiState.collect { refreshScan() } }
        viewModelScope.launch {
            scanController.state.collect { scan -> mutableState.update { it.copy(scanKey = scan.currentKey) } }
        }
        viewModelScope.launch {
            try {
                repository.initialize()
                val initialSettings = repository.settings.first()
                mutableState.update { it.copy(settings = initialSettings) }
                observe(repository.settings) { settings ->
                    copy(settings = settings,
                        showSyllables = showSyllables && settings.wordSupportMode == WordSupportMode.SYLLABLES,
                        enlargedCard = enlargedCard.takeUnless {
                        settings.enlargeSpeed == EnlargeSpeed.OFF
                    }, enlargedThumbnail = enlargedThumbnail.takeUnless {
                        settings.enlargeSpeed == EnlargeSpeed.OFF
                    }, pendingMessage = pendingMessage.takeIf {
                        settings.showMessageBar && settings.wordSupportMode == WordSupportMode.INFLECTIONS
                    })
                }
                observe(repository.observeCoreWords()) { copy(coreWords = it) }
                observe(repository.observeActiveFolders()) { copy(allFolders = it) }
                observe(audio.state) { playback ->
                    copy(audioState = playback, messagePlaybackIndex = when {
                        playback.sequenceId == sequenceId -> playback.playbackIndex
                        unifiedSequenceId == sequenceId && playback.errorMessage == null -> messagePlaybackIndex
                        messagePresentation && !playback.isSpeaking && playback.errorMessage == null -> messagePlaybackIndex
                        else -> null
                    })
                }
                folderId.collectLatest { id ->
                    combine(
                        repository.observeFolder(id),
                        repository.observeChildren(id),
                        repository.observeFolderCards(id),
                        repository.observeHotspots(id),
                    ) { folder, folders, cards, hotspots ->
                        UsageUiState(currentFolder = folder, folders = folders, cards = cards, hotspots = hotspots)
                    }
                        .catch { report("Kansion lataaminen epäonnistui.", it) }
                        .collect { content ->
                            val folder = content.currentFolder
                            mutableState.update {
                                it.copy(
                                    isLoading = false, currentFolder = folder,
                                    folders = content.folders, cards = content.cards, hotspots = content.hotspots,
                                    errorMessage = if (folder == null) "Kansiota ei löydy." else it.errorMessage,
                                )
                            }
                        }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                report("Aloitussanaston lataaminen epäonnistui.", error)
            }
        }
    }

    private fun <T> observe(flow: Flow<T>, update: UsageUiState.(T) -> UsageUiState) {
        viewModelScope.launch {
            flow.catch { report("Tietojen lukeminen epäonnistui.", it) }
                .collect { value -> mutableState.update { it.update(value) } }
        }
    }

    private fun report(message: String, error: Throwable) {
        if (error is CancellationException) throw error
        Logger.getLogger(UsageViewModel::class.java.name).log(Level.WARNING, message, error)
        mutableState.update { it.copy(isLoading = false, errorMessage = message) }
    }

    fun beginPress(pointerId: Long): Boolean =
        uiState.value.isReady && inputGuard.onPress(pointerId, InputPolicy.from(uiState.value.settings))

    fun cancelPress(pointerId: Long) = inputGuard.cancelPress(pointerId)

    fun releaseFolder(pointerId: Long, folder: FolderWithImages, held: Boolean = false) =
        activate(pointerId, held) {
            cancelMessagePlayback()
            dismissWordForms()
            openFolder(folder.folder.id)
            val settings = uiState.value.settings
            if (settings.wordSupportMode == WordSupportMode.SYLLABLES) {
                val feedback = CardWithImages(KuvakorttiEntity(id = -folder.folder.id,
                    folderId = folder.folder.id, label = folder.folder.title,
                    bgColor = folder.folder.bgColor, borderColor = folder.folder.textColor,
                    textColor = folder.folder.textColor), folder.coverImages)
                selectCard(feedback, addToMessage = false, practiceKey = "folder_${folder.folder.id}",
                    normalPlayback = { audio.speakFolder(folder.folder) },
                    syllablePlayback = { audio.speakFolderWithSyllables(folder.folder) })
            } else {
                haptic(settings)
                if (settings.speakOnCardTap) audio.speakFolder(folder.folder)
            }
        }

    fun releaseCard(pointerId: Long, card: CardWithImages, held: Boolean = false) =
        activate(pointerId, held) { selectCard(card) }

    fun releaseHotspot(pointerId: Long, hotspot: VsdHotspotEntity, held: Boolean = false) =
        activate(pointerId, held) {
            val active = uiState.value.hotspots.firstOrNull { it.id == hotspot.id } ?: return@activate
            val scene = uiState.value.currentFolder?.folder
            val thumbnail = scene?.vsdBgPath?.let {
                VsdThumbnail(it, VsdGeometry.decode(active.shapeType, active.coordsJson))
            }
            active.targetId?.let { openFolder(it) }
            val feedback = active.asFeedbackCard().let { card ->
                if (scene == null) card else card.copy(
                    bgColor = scene.bgColor, textColor = scene.textColor, borderColor = scene.textColor,
                )
            }
            selectCard(CardWithImages(feedback, emptyList()),
                addToMessage = active.targetId == null && active.label.isNotBlank(), thumbnail = thumbnail,
                practiceKey = "hotspot_${active.id}")
        }

    fun accessibleHotspot(hotspot: VsdHotspotEntity) = accessible { releaseHotspot(it, hotspot) }

    fun releaseWordForm(pointerId: Long, form: String, held: Boolean = false) = activate(pointerId, held) {
        val pending = uiState.value.pendingMessage
        val source = pending?.card
        if (source != null && form in wordFormOptions()) {
            dismissWordForms()
            selectCard(source.copy(card = source.card.copy(
                label = form, speechText = form, audioPath = null, audioStartMs = 0, audioEndMs = 0,
                wordForms = null,
            )), preserveForms = true, explicitForm = true, thumbnail = pending.thumbnail)
        }
    }

    fun wordFormOptions(): List<String> = uiState.value.pendingMessage?.let {
        (listOf(it.card.card.label) + uiState.value.wordForms.inflections).filter(String::isNotBlank).distinct()
    }.orEmpty()

    fun dismissWordForms() = mutableState.update { it.copy(pendingMessage = null) }

    /** Apuvälineen aktivointi on jo valmis painallus: kesto ohitetaan, muut estot säilyvät. */
    fun accessibleCard(card: CardWithImages) = accessible { releaseCard(it, card) }
    fun accessibleFolder(folder: FolderWithImages) = accessible { releaseFolder(it, folder) }
    fun accessibleWordForm(form: String) = accessible { releaseWordForm(it, form) }

    private fun accessible(release: (Long) -> Boolean): Boolean {
        if (uiState.value.isReady && inputGuard.onPress(
                Long.MIN_VALUE, InputPolicy.from(uiState.value.settings).copy(minPressDurationMs = 0),
            )
        ) return release(Long.MIN_VALUE)
        return false
    }

    private fun activate(pointerId: Long, held: Boolean = false, action: suspend () -> Unit): Boolean {
        if (!(if (held) inputGuard.onHold(pointerId) else inputGuard.onRelease(pointerId))) return false
        viewModelScope.launch {
            try {
                action()
            } catch (error: IOException) {
                report("Äänen toistaminen epäonnistui.", error)
            } catch (error: IllegalStateException) {
                report("Valinta epäonnistui.", error)
            } catch (error: IllegalArgumentException) {
                report("Valinnan tiedot ovat virheelliset.", error)
            } finally {
                inputGuard.finishActivation()
            }
        }
        return true
    }

    private suspend fun selectCard(card: CardWithImages, preserveForms: Boolean = false, explicitForm: Boolean = false,
        addToMessage: Boolean = true, thumbnail: VsdThumbnail? = null,
        practiceKey: String = "card_${card.card.id}",
        normalPlayback: (suspend () -> Unit)? = null,
        syllablePlayback: (suspend () -> Unit)? = null) {
        val settings = uiState.value.settings
        cancelMessagePlayback()
        val showSyllables = try {
            settings.wordSupportMode == WordSupportMode.SYLLABLES &&
                (!settings.syllableLimitFirstThree || consumeSyllablePractice(practiceKey))
        } catch (error: IOException) {
            report("Harjoittelukerran tallentaminen epäonnistui.", error)
            return
        }
        var syllableCount = 0
        val forms = try {
            val parsed = wordFormsParser.parse(card.card.wordForms)
            val words = FinnishSyllabifier.syllabify(
                card.card.speechText?.takeIf(String::isNotBlank) ?: card.card.label, parsed,
            )
            syllableCount = words.sumOf { it.size }
            parsed.copy(syllables = if (settings.wordSupportMode == WordSupportMode.SYLLABLES && !showSyllables)
                "" else FinnishSyllabifier.display(words),
                inflections = parsed.inflections.map(String::trim).filter(String::isNotBlank).distinct())
        } catch (error: IllegalArgumentException) {
            report("Sanan muotoja ei voitu näyttää.", error)
            WordForms()
        }
        val pending = settings.showMessageBar && addToMessage &&
            settings.wordSupportMode == WordSupportMode.INFLECTIONS && forms.inflections.isNotEmpty()
        mutableState.update {
            it.copy(
                messageItems = if (settings.showMessageBar && addToMessage && !pending)
                    it.messageItems + MessageItem(card, thumbnail, explicitForm) else it.messageItems,
                pendingMessage = MessageItem(card, thumbnail).takeIf { pending },
                supportedCard = if (preserveForms) it.supportedCard else card,
                wordForms = if (preserveForms) it.wordForms else forms,
                showSyllables = showSyllables,
            )
        }
        enlargement?.cancel()
        val baseDuration = when (settings.enlargeSpeed) {
            EnlargeSpeed.SLOW -> 1400L
            EnlargeSpeed.MEDIUM -> 850L
            EnlargeSpeed.FAST -> 450L
            EnlargeSpeed.OFF -> 0L
        }
        val syllableSpeech = showSyllables && settings.speakOnCardTap
        val duration = if (baseDuration > 0 && syllableSpeech)
            syllableEnlargeDurationMs(baseDuration, syllableCount).coerceAtMost(MAX_SYLLABLE_WAIT_MS)
            else baseDuration
        mutableState.update { it.copy(enlargedCard = card.takeIf { duration > 0 },
            enlargedThumbnail = thumbnail.takeIf { duration > 0 }) }
        if (duration > 0) enlargement = viewModelScope.launch {
            delay(duration)
            // Tavutettu puhe voi kestää laskettua pidempään; kortti pysyy näkyvissä puheen loppuun.
            if (syllableSpeech && duration < MAX_SYLLABLE_WAIT_MS)
                withTimeoutOrNull(MAX_SYLLABLE_WAIT_MS - duration) { audio.state.first { !it.isSpeaking } }
            mutableState.update { it.copy(enlargedCard = null, enlargedThumbnail = null) }
        }
        haptic(settings)
        if (settings.speakOnCardTap) {
            if (showSyllables) {
                if (syllablePlayback != null) syllablePlayback() else audio.speakCardWithSyllables(card.card)
            } else if (normalPlayback != null) normalPlayback() else audio.speakCard(card.card)
        }
    }

    fun openFolder(id: Long) {
        if (id == uiState.value.currentFolderId) return
        val history = if (id == StarterVocabulary.ROOT_ID) emptyList()
        else uiState.value.folderBackStack + uiState.value.currentFolderId
        navigate(id, history)
    }

    fun goBack() {
        if (!uiState.value.canGoBack) return
        navigate(uiState.value.folderBackStack.lastOrNull() ?: StarterVocabulary.ROOT_ID,
            uiState.value.folderBackStack.dropLast(1))
    }

    fun goHome() = navigate(StarterVocabulary.ROOT_ID, emptyList())

    private fun navigate(id: Long, history: List<Long>) {
        if (id == uiState.value.currentFolderId) return
        cancelMessagePlayback()
        mutableState.update {
            it.copy(currentFolderId = id, folderBackStack = history, isLoading = true,
                currentFolder = null, folders = emptyList(), cards = emptyList(), hotspots = emptyList(),
                supportedCard = null, wordForms = WordForms(), enlargedCard = null, enlargedThumbnail = null,
                pendingMessage = null, showSyllables = false)
        }
        folderId.value = id
    }

    fun removeLastMessageCard() {
        cancelMessagePlayback()
        mutableState.update { state ->
            val last = state.messageItems.lastOrNull()
            val remaining = state.messageItems.dropLast(1)
            state.copy(messageItems = if (state.settings.smartSentenceFormatting && last != null &&
                last.punctuation.isNotEmpty()
            ) remaining + last.copy(punctuation = last.punctuation.dropLast(1)) else remaining)
        }
    }

    fun addPunctuation(mark: Punctuation) {
        val state = uiState.value
        if (!state.settings.showMessageBar || !state.settings.smartSentenceFormatting ||
            state.messageItems.isEmpty() || state.messagePresentation
        ) return
        cancelMessagePlayback()
        mutableState.update {
            val last = it.messageItems.last()
            it.copy(messageItems = it.messageItems.dropLast(1) + last.copy(punctuation = last.punctuation + mark))
        }
    }
    fun clearMessageBar() {
        cancelMessagePlayback()
        dismissWordForms()
        mutableState.update { it.copy(messageItems = emptyList()) }
    }
    fun flipMessageBar() {
        cancelMessagePlayback()
        mutableState.update { it.copy(isMessageFlipped = !it.isMessageFlipped) }
    }

    fun cancelMessagePlayback() {
        sentenceJob?.cancel()
        sentenceJob = null
        sequenceId++
        unifiedSequenceId = null
        mutableState.update { it.copy(messagePresentation = false, messagePlaybackIndex = null) }
    }

    fun speakSentence() {
        val state = uiState.value
        val cards = state.messageItems.map { it.card.card }
        if (cards.isEmpty()) return
        if (sentenceJob?.isActive == true) { cancelMessagePlayback(); return }
        val id = ++sequenceId
        val flipped = state.isMessageFlipped
        val sentence = if (state.settings.smartSentenceFormatting)
            FinnishSentenceComposer.compose(state.messageItems.map { it.sentenceWord(forSpeech = true) })
        else null
        val unified = sentence?.takeIf {
            it.text.isNotBlank() && it.text.length <= MAX_UNIFIED_TTS_LENGTH && cards.none { card ->
                !card.audioPath.isNullOrBlank()
            }
        }
        unifiedSequenceId = id.takeIf { unified != null }
        enlargement?.cancel()
        mutableState.update { it.copy(enlargedCard = null, enlargedThumbnail = null,
            messagePresentation = !flipped) }
        sentenceJob = viewModelScope.launch {
            try {
                audio.stop()
                if (flipped) delay(550)
                mutableState.update { it.copy(messagePresentation = true) }
                if (unified != null) {
                    val playback = audio.speakUnified(unified.text) { start, end ->
                        if (unifiedSequenceId == id) {
                            val index = unified.parts.indexOfFirst { start < it.endExclusive && end > it.start }
                            if (index >= 0) mutableState.update { it.copy(messagePlaybackIndex = index) }
                        }
                    }
                    try {
                        playback.join()
                    } finally {
                        withContext(NonCancellable) { playback.cancelAndJoin() }
                    }
                } else {
                    val formattedCards = if (sentence != null) cards.mapIndexed { index, card ->
                        card.copy(speechText = sentence.parts[index].text)
                    } else cards
                    audio.speakMessageSequence(formattedCards, id)
                }
                if (audio.state.value.errorMessage == null) delay(500)
            } catch (error: IOException) {
                report("Lauseen toistaminen epäonnistui.", error)
            } catch (error: IllegalStateException) {
                report("Lauseen toistaminen epäonnistui.", error)
            } finally {
                if (sequenceId == id) {
                    unifiedSequenceId = null
                    mutableState.update { it.copy(messagePresentation = false, messagePlaybackIndex = null) }
                }
            }
        }
    }

    fun resetInput() = inputGuard.reset()

    fun onBackupRestored() {
        cancelMessagePlayback()
        resetInput()
        enlargement?.cancel()
        mutableState.update {
            it.copy(messageItems = emptyList(), isMessageFlipped = false,
                supportedCard = null, wordForms = WordForms(), enlargedCard = null, enlargedThumbnail = null, errorMessage = null,
                categoriesVisible = false, pendingMessage = null, showSyllables = false)
        }
        goHome()
    }

    override fun onCleared() {
        cancelMessagePlayback()
        scanController.pause()
        inputGuard.reset()
    }

    companion object {
        private const val MAX_SYLLABLE_WAIT_MS = 20_000L
        private const val MAX_UNIFIED_TTS_LENGTH = 4_000

        /** Tavutuspuheen vähimmäisnäkyvyys: normaali sana, tauko ja noin 450 ms tavua kohti, vähintään 3,2 s. */
        internal fun syllableEnlargeDurationMs(baseDurationMs: Long, syllableCount: Int): Long =
            maxOf(baseDurationMs, 3_200L, 1_400L + syllableCount.coerceAtLeast(0) * 450L)
    }
}
