package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.edit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.StarterVocabulary
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.*
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.repository.*
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.*
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.input.*
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components.contrastingColor
import java.io.IOException
import java.util.logging.Level
import java.util.logging.Logger
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.WordFormsParser

class EditViewModel(
    private val repository: EditRepository,
    private val purgeDeleted: suspend () -> Unit,
    private val deleteFiles: suspend (Set<String>) -> Unit,
    private val inputGuard: TouchInputGuard = TouchInputGuard(),
) : ViewModel() {
    private val state = MutableStateFlow(EditUiState())
    val uiState = state.asStateFlow()
    private val folderId = MutableStateFlow(StarterVocabulary.ROOT_ID)
    private val undo = ArrayDeque<DeletionSnapshot>()
    private val draftMedia = linkedSetOf<String>()
    private val obsoleteMedia = linkedSetOf<String>()

    init {
        viewModelScope.launch {
            repository.settings.catch { report("Asetusten lukeminen epäonnistui.", it) }
                .collect { settings -> state.update { it.copy(settings = settings) } }
        }
        viewModelScope.launch {
            folderId.collectLatest { id ->
                combine(repository.observeFolder(id), repository.observeChildren(id),
                    repository.observeFolderCards(id), repository.observeCoreWords()) { folder, folders, cards, core ->
                    Triple(folder, folders, (cards + core.filter { it.card.folderId == id }).sortedBy { it.card.sortOrder })
                }.catch { report("Kansion lukeminen epäonnistui.", it) }.collect { (folder, folders, cards) ->
                    state.update { it.copy(currentFolder = folder, folders = folders, cards = cards, loading = false) }
                }
            }
        }
    }

    fun startSession(id: Long) {
        inputGuard.reset()
        state.update { it.copy(sessionUnlocked = true) }
        navigate(id, emptyList())
    }
    fun lockSession() = state.update { it.copy(sessionUnlocked = false) }

    fun onBackupRestored() {
        undo.clear()
        draftMedia.clear()
        obsoleteMedia.clear()
        inputGuard.reset()
        state.update {
            it.copy(drafts = emptyList(), draftIndex = 0, pendingImages = emptyList(),
                undoCount = 0, selectedFolders = emptySet(), selectedCards = emptySet(),
                selectionMode = false, errorMessage = null)
        }
        navigate(StarterVocabulary.ROOT_ID, emptyList())
    }

    fun activate(action: () -> Unit) {
        if (state.value.busy) return
        val pointer = Long.MIN_VALUE
        if (inputGuard.onPress(pointer, InputPolicy.from(state.value.settings, isEditMode = true))) {
            try { if (inputGuard.onRelease(pointer)) action() }
            finally { inputGuard.cancelPress(pointer); inputGuard.finishActivation() }
        }
    }

    fun openFolder(id: Long) = activate { navigate(id, state.value.history + state.value.currentFolderId) }
    fun goBack() {
        if (state.value.canGoBack) navigate(state.value.history.lastOrNull()
            ?: state.value.currentFolder?.folder?.parentId ?: StarterVocabulary.ROOT_ID, state.value.history.dropLast(1))
    }
    private fun navigate(id: Long, history: List<Long>) {
        state.update { it.copy(currentFolderId = id, history = history, selectedCards = emptySet(),
            selectedFolders = emptySet(), selectionMode = false, loading = it.currentFolderId != id) }
        folderId.value = id
    }

    fun selectCard(id: Long) = state.update {
        if (it.busy) it else it.copy(selectionMode = true, selectedCards = toggle(it.selectedCards, id))
    }
    fun selectFolder(id: Long) = state.update {
        if (it.busy) it else it.copy(selectionMode = true, selectedFolders = toggle(it.selectedFolders, id))
    }
    private fun toggle(ids: Set<Long>, id: Long) = if (id in ids) ids - id else ids + id
    fun clearSelection() = state.update {
        it.copy(selectionMode = false, selectedCards = emptySet(), selectedFolders = emptySet())
    }

    fun newContent(folder: Boolean) {
        if (state.value.busy || state.value.currentFolder == null) return
        val bg = Color(0xFFFFF3CD).toArgb()
        val text = contrastingColor(Color(bg), Color.Black).toArgb()
        val draft = if (folder) ContentDraft(folder = KansioEntity(
            parentId = state.value.currentFolderId, title = "", bgColor = bg, textColor = text,
            sortOrder = (state.value.folders.maxOfOrNull { it.folder.sortOrder } ?: -1) + 1,
        )) else ContentDraft(card = KuvakorttiEntity(
            folderId = state.value.currentFolderId, label = "", bgColor = bg,
            borderColor = Color.Black.toArgb(), textColor = text,
            sortOrder = (state.value.cards.maxOfOrNull { it.card.sortOrder } ?: -1) + 1,
        ))
        state.update { it.copy(drafts = listOf(draft), draftIndex = 0, errorMessage = null) }
    }

    fun editFolder(id: Long) = operation("Kansion avaaminen epäonnistui.") {
        val row = requireNotNull(repository.observeFolder(id).first()) { "Kansiota ei löydy." }
        state.update { it.copy(drafts = listOf(ContentDraft(folder = row.folder, images = row.images)), draftIndex = 0) }
    }
    fun editCards(ids: List<Long>) = operation("Kuvakortin avaaminen epäonnistui.") {
        val drafts = ids.map { id ->
            val row = requireNotNull(repository.observeCard(id).first()) { "Kuvakorttia ei löydy." }
            ContentDraft(card = row.card, images = row.images)
        }
        require(drafts.isNotEmpty()) { "Valitse kuvakortti." }
        state.update { it.copy(drafts = drafts, draftIndex = 0) }
    }
    fun moveDraft(delta: Int) {
        if (!state.value.busy) state.update {
            it.copy(draftIndex = (it.draftIndex + delta).coerceIn(0, (it.drafts.size - 1).coerceAtLeast(0)))
        }
    }
    fun updateDraft(transform: (ContentDraft) -> ContentDraft) {
        state.update { current -> current.copy(drafts = current.drafts.mapIndexed { index, draft ->
            if (index == current.draftIndex) transform(draft) else draft
        }) }
    }
    fun selectImage(index: Int) = updateDraft {
        require(index in it.images.indices) { "Valitse olemassa oleva kuva." }
        it.copy(selectedImageIndex = index)
    }
    fun updateSelectedImage(transform: (KuvaresurssiEntity) -> KuvaresurssiEntity) = updateDraft { draft ->
        draft.copy(images = draft.images.mapIndexed { index, image ->
            if (index == draft.selectedImageIndex) transform(image) else image
        })
    }
    fun resetImageTransform() = updateSelectedImage { it.copy(scale = 1f, offsetX = 0f, offsetY = 0f) }
    fun removeSelectedImage() = updateDraft { draft ->
        val images = draft.images.filterIndexed { index, _ -> index != draft.selectedImageIndex }
        draft.copy(images = images, selectedImageIndex = draft.selectedImageIndex.coerceAtMost(images.lastIndex).coerceAtLeast(0))
    }
    fun setBackground(color: Int) = updateDraft {
        val text = contrastingColor(Color(color), Color(it.textColor)).toArgb()
        it.copy(card = it.card?.copy(bgColor = color, textColor = text),
            folder = it.folder?.copy(bgColor = color, textColor = text))
    }

    fun addImages(paths: List<String>, separateCards: Boolean = false) {
        draftMedia += paths.filterNot { it.startsWith("icon:") }
        val draft = state.value.draft ?: run {
            obsoleteMedia += paths.filterNot { it.startsWith("icon:") }
            return
        }
        fun image(path: String, index: Int) = KuvaresurssiEntity(
            folderId = draft.folder?.id, cardId = draft.card?.id,
            imagePath = path, sortOrder = index,
        )
        if (separateCards && draft.card?.id == 0L) {
            val originals = state.value.drafts
            val replacements = paths.mapIndexed { index, path ->
                draft.copy(card = draft.card.copy(label = draft.label.ifBlank { "Uusi kuvakortti ${index + 1}" },
                    sortOrder = draft.card.sortOrder + index), images = listOf(image(path, 0)), selectedImageIndex = 0)
            }
            state.update { it.copy(drafts = originals.take(it.draftIndex) + replacements +
                originals.drop(it.draftIndex + 1)) }
        } else updateDraft { it.copy(images = it.images + paths.mapIndexed { i, path -> image(path, it.images.size + i) }) }
    }
    fun addRecording(path: String, durationMs: Long) {
        draftMedia += path
        updateDraft { it.withAudio(path, end = durationMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), duration = durationMs) }
    }
    fun setDuration(path: String, duration: Long) = updateDraft {
        if (it.audioPath == path) it.copy(audioDurationMs = duration) else it
    }

    fun trackMedia(paths: List<String>) { draftMedia += paths.filterNot { it.startsWith("icon:") } }
    fun offerImages(paths: List<String>) {
        trackMedia(paths)
        state.update { it.copy(pendingImages = paths) }
    }
    fun attachPendingImages(separate: Boolean) {
        addImages(state.value.pendingImages, separate)
        dismissPendingImages()
    }
    fun dismissPendingImages() = state.update { it.copy(pendingImages = emptyList()) }
    fun mediaAction(message: String, action: suspend () -> Unit) = operation(message, action)
    fun interruptMedia(message: String, action: suspend () -> Unit) {
        viewModelScope.launch {
            try { action() }
            catch (error: IOException) { report(message, error) }
            catch (error: IllegalStateException) { report(message, error) }
        }
    }

    fun saveEditor(beforeSave: suspend () -> Unit = {}) = operation("Tallentaminen epäonnistui. Muutokset ovat edelleen auki.") {
        beforeSave()
        require(state.value.pendingImages.isEmpty()) { "Valitse ensin, miten kuvat liitetään." }
        val drafts = state.value.drafts
        require(drafts.all { it.label.isNotBlank() }) { "Kirjoita jokaiselle kortille ja kansiolle nimi." }
        drafts.forEach { WordFormsParser.parse(it.card?.wordForms) }
        obsoleteMedia += repository.saveContents(
            drafts.mapNotNull { d -> d.card?.let { CardWithImages(it, d.images) } },
            drafts.mapNotNull { d -> d.folder?.let { FolderWithImages(it, d.images) } },
        )
        obsoleteMedia += draftMedia
        draftMedia.clear()
        state.update { it.copy(drafts = emptyList(), draftIndex = 0, pendingImages = emptyList()) }
        clearSelection()
    }
    fun cancelEditor(beforeCancel: suspend () -> Unit = {}) = operation("Keskeneräisen median poistaminen epäonnistui. Yritä uudelleen.") {
        beforeCancel()
        deleteFiles(repository.unreferencedPaths(draftMedia.toSet()))
        draftMedia.clear()
        state.update { it.copy(drafts = emptyList(), draftIndex = 0, pendingImages = emptyList()) }
    }
    fun deleteSelected() = operation("Poistaminen epäonnistui.") {
        val selected = state.value
        require(selected.selectedCards.isNotEmpty() || selected.selectedFolders.isNotEmpty()) { "Valitse poistettavat kuvat." }
        undo.addLast(repository.softDeleteSelection(selected.selectedFolders, selected.selectedCards))
        state.update { it.copy(undoCount = undo.size) }
        clearSelection()
    }
    fun undoDeletion() = operation("Poiston kumoaminen epäonnistui.") {
        val snapshot = undo.lastOrNull() ?: return@operation
        repository.restore(snapshot)
        undo.removeLast()
        state.update { it.copy(undoCount = undo.size) }
    }
    fun exit(onExit: () -> Unit) = operation("Muokkaustilan siivous epäonnistui. Yritä poistua uudelleen.") {
        check(state.value.drafts.isEmpty()) { "Sulje ensin kortin muokkaus." }
        undo.clear()
        state.update { it.copy(undoCount = 0) }
        purgeDeleted()
        deleteFiles(repository.unreferencedPaths(obsoleteMedia.toSet()))
        obsoleteMedia.clear()
        clearSelection()
        inputGuard.reset()
        lockSession()
        onExit()
    }
    fun showError(message: String) = state.update { it.copy(errorMessage = message) }
    fun clearError() = state.update { it.copy(errorMessage = null) }

    private fun operation(message: String, action: suspend () -> Unit) {
        if (state.value.busy) return
        state.update { it.copy(busy = true, errorMessage = null) }
        viewModelScope.launch {
            try { action() }
            catch (error: IOException) { report(message, error) }
            catch (error: IllegalArgumentException) { report(error.message ?: message, error) }
            catch (error: IllegalStateException) { report(message, error) }
            catch (error: SecurityException) { report(message, error) }
            catch (error: android.database.SQLException) { report(message, error) }
            finally { state.update { it.copy(busy = false) } }
        }
    }
    private fun report(message: String, error: Throwable) {
        Logger.getLogger("EditViewModel").log(Level.WARNING, message, error)
        showError(message)
    }
}
