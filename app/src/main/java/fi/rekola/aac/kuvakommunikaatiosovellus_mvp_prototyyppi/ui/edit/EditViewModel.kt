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
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.FinnishInflectionSuggester
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.FinnishSyllabifier
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.WordForms
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.WordFormsParser
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.VsdGeometry
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.VsdHotspotCoords

/**
 * Aikuisen muokkausistunnon tilanhaltija. Kansion sisältö luetaan Roomista,
 * mutta keskeneräinen muokkauserä elää vain tässä näkymämallissa. Välilehden
 * vaihto tai laitteen kääntö ei tallenna eikä hylkää luonnoksia.
 *
 * Kumoamispino kuuluu istuntoon, ei yksittäiseen kansioon. Asetuksissa käynti
 * säilyttää pinon, mutta varmuuskopion palautuksen jälkeen vanhat tunnisteet
 * voivat tarkoittaa eri kohteita, joten pino on silloin tyhjennettävä.
 */
class EditViewModel(
    private val repository: EditRepository,
    private val purgeDeleted: suspend () -> Unit,
    private val deleteFiles: suspend (Set<String>) -> Unit,
    private val inputGuard: TouchInputGuard = TouchInputGuard(),
    private val listLibraryImages: suspend () -> List<String> = { error("Kuvakirjastoa ei ole yhdistetty.") },
    private val deleteLibraryFiles: suspend (Set<String>) -> Unit = deleteFiles,
) : ViewModel() {
    private val state = MutableStateFlow(EditUiState())
    val uiState = state.asStateFlow()
    private val folderId = MutableStateFlow(StarterVocabulary.ROOT_ID)
    private sealed interface UndoAction {
        data class Deletion(val snapshot: DeletionSnapshot) : UndoAction
        data class Move(val snapshot: ContentMoveSnapshot) : UndoAction
    }
    private val undo = ArrayDeque<UndoAction>()
    private val draftMedia = linkedSetOf<String>()
    private val obsoleteMedia = linkedSetOf<String>()
    private var nextHotspotId = -1L

    init {
        viewModelScope.launch {
            repository.observeImageReferences().catch { report("Kuvien käyttökohteiden lukeminen epäonnistui.", it) }
                .collect { references -> state.update { it.copy(imageReferences = references) } }
        }
        viewModelScope.launch {
            repository.observeActiveFolders().catch { report("Kansioiden lukeminen epäonnistui.", it) }
                .collect { folders -> state.update { it.copy(allFolders = folders) } }
        }
        viewModelScope.launch {
            repository.settings.catch { report("Asetusten lukeminen epäonnistui.", it) }
                .collect { settings -> state.update { it.copy(settings = settings) } }
        }
        viewModelScope.launch {
            repository.observeCoreWords().catch { report("Ydinsanojen lukeminen epäonnistui.", it) }
                .collect { core -> state.update { it.copy(coreWords = core) } }
        }
        viewModelScope.launch {
            folderId.collectLatest { id ->
                combine(repository.observeFolder(id), repository.observeChildren(id),
                    repository.observeFolderCards(id), repository.observeCoreWords()) { folder, folders, cards, core ->
                    Triple(folder, folders, (cards + core.filter { it.card.folderId == id })
                        .sortedWith(compareBy({ it.card.sortOrder }, { it.card.id })))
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
        operation("Tilannekuvasivun avaaminen epäonnistui.") {
            val row = repository.observeFolder(id).first()
            if (row?.folder?.pageType == "VSD") loadFolderDraft(row)
        }
    }
    fun lockSession() = state.update { it.copy(sessionUnlocked = false, moveDestinationId = null) }

    fun onBackupRestored() {
        undo.clear()
        draftMedia.clear()
        obsoleteMedia.clear()
        inputGuard.reset()
        state.update {
            it.copy(drafts = emptyList(), draftIndex = 0, pendingImages = emptyList(),
                undoCount = 0, selectedFolders = emptySet(), selectedCards = emptySet(),
                selectionMode = false, arranging = false, deleting = false, moveDestinationId = null,
                libraryImages = emptyList(), errorMessage = null)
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

    fun openFolder(id: Long) = activate {
        if (state.value.folders.firstOrNull { it.folder.id == id }?.folder?.pageType == "VSD") editFolder(id)
        else navigate(id, state.value.history + state.value.currentFolderId)
    }
    fun goBack() {
        if (state.value.canGoBack) navigate(state.value.history.lastOrNull()
            ?: state.value.currentFolder?.folder?.parentId ?: StarterVocabulary.ROOT_ID, state.value.history.dropLast(1))
    }
    fun goHome() = navigate(StarterVocabulary.ROOT_ID, emptyList())
    private fun navigate(id: Long, history: List<Long>) {
        state.update { it.copy(currentFolderId = id, history = history, selectedCards = emptySet(),
            selectedFolders = emptySet(), selectionMode = false, deleting = false, moveDestinationId = null,
            loading = it.currentFolderId != id) }
        folderId.value = id
    }

    fun selectCard(id: Long) = state.update {
        if (it.busy || it.arranging || it.moveDestinationId != null) it
        else it.copy(selectionMode = !it.deleting, selectedCards = toggle(it.selectedCards, id))
    }
    fun selectFolder(id: Long) = state.update {
        if (it.busy || it.arranging || it.moveDestinationId != null) it
        else it.copy(selectionMode = !it.deleting, selectedFolders = toggle(it.selectedFolders, id))
    }
    private fun toggle(ids: Set<Long>, id: Long) = if (id in ids) ids - id else ids + id
    fun clearSelection() = state.update {
        it.copy(selectionMode = false, deleting = false, selectedCards = emptySet(), selectedFolders = emptySet(),
            moveDestinationId = null)
    }

    fun toggleArranging() = state.update {
        if (it.busy) it else it.copy(arranging = !it.arranging, deleting = false,
            selectionMode = false, selectedCards = emptySet(), selectedFolders = emptySet(), moveDestinationId = null)
    }

    fun toggleDeleting() = state.update {
        if (it.busy) it else it.copy(deleting = !it.deleting, arranging = false,
            selectionMode = false, selectedCards = emptySet(), selectedFolders = emptySet(), moveDestinationId = null)
    }

    fun beginMoveSelection() = state.update {
        if (!it.canChooseMoveDestination) it
        else it.copy(moveDestinationId = it.currentFolderId, errorMessage = null)
    }

    fun browseMoveDestination(id: Long) = state.update {
        if (it.busy || it.moveDestinationId == null || it.moveDestinationPath(id).isEmpty()) it
        else it.copy(moveDestinationId = id, errorMessage = null)
    }

    fun cancelMoveSelection() = state.update {
        if (it.busy || it.moveDestinationId == null) it
        else it.copy(moveDestinationId = null, errorMessage = null)
    }

    fun confirmMoveSelection() {
        val selected = state.value
        val destination = selected.moveDestinationId ?: return
        if (!selected.canChooseMoveDestination || selected.moveDestinationIssue(destination) != null) return
        operation("Siirtäminen epäonnistui. Valitse kohdekansio uudelleen.") {
            val snapshot = repository.moveSelection(selected.currentFolderId, destination,
                selected.selectedFolders, selected.selectedCards)
            undo.addLast(UndoAction.Move(snapshot))
            state.update { it.copy(undoCount = undo.size) }
            clearSelection()
        }
    }

    fun moveContent(id: Long, folder: Boolean, delta: Int) = operation("Järjestyksen tallentaminen epäonnistui.") {
        repository.moveContent(state.value.currentFolderId, id, folder, delta)
    }

    /** Raahaus ja esteettömät siirtonuolet käyttävät samoja tunnisteita, eivät vierityksessä vaihtuvia ruutupaikkoja. */
    fun reorderContent(id: Long, targetId: Long, folder: Boolean) {
        val ids = if (folder) state.value.folders.map { it.folder.id } else state.value.cards.map { it.card.id }
        val from = ids.indexOf(id)
        val to = ids.indexOf(targetId)
        if (from < 0 || to < 0) {
            showError("Siirrettävää kohdetta ei löydy tästä kansiosta.")
            return
        }
        if (from != to) {
            val parentId = state.value.currentFolderId
            operation("Järjestyksen tallentaminen epäonnistui.") {
                repository.reorderContent(parentId, id, targetId, folder)
            }
        }
    }

    fun loadLibrary() = operation("Kuvakirjaston lukeminen epäonnistui.") {
        refreshLibrary()
    }

    private suspend fun refreshLibrary() {
        val excluded = draftMedia + obsoleteMedia
        val paths = listLibraryImages().distinct().filterNot { it in excluded }
        state.update { it.copy(libraryImages = paths) }
    }

    fun deleteLibraryImages(paths: Set<String>) = operation("Kuvien poistaminen epäonnistui. Avaa kirjasto uudelleen ja yritä uudestaan.") {
        require(paths.isNotEmpty() && state.value.libraryImages.containsAll(paths)) { "Valitse kuvat kirjastosta." }
        require(paths.none(state.value::imageInUse)) {
            "Kuva on käytössä. Poista kuva ensin kortista, kansiosta tai tilannekuvan taustasta. Päätä sitten muokkausistunto."
        }
        repository.deleteUnusedLibraryImages(paths, deleteLibraryFiles)
        refreshLibrary()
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
        state.update { it.copy(drafts = listOf(draft), draftIndex = 0, requestedImageSource = null, errorMessage = null) }
    }

    fun newContentFrom(source: EditorImageSource) {
        newContent(false)
        state.update { it.copy(requestedImageSource = source) }
    }
    fun consumeImageSource() = state.update { it.copy(requestedImageSource = null) }

    fun editFolder(id: Long) = operation("Kansion avaaminen epäonnistui.") {
        val row = requireNotNull(repository.observeFolder(id).first()) { "Kansiota ei löydy." }
        loadFolderDraft(row)
    }
    private suspend fun loadFolderDraft(row: FolderWithImages) {
        val hotspots = if (row.folder.pageType == "VSD") repository.observeHotspots(row.folder.id).first() else emptyList()
        state.update { it.copy(drafts = listOf(ContentDraft(folder = row.folder, images = row.images, hotspots = hotspots)),
            draftIndex = 0, errorMessage = null) }
    }
    fun newVsdPage() {
        newContent(true)
        updateDraft { it.copy(folder = it.folder?.copy(pageType = "VSD")) }
    }
    fun setVsdBackground(path: String, newlyCreated: Boolean = true) {
        if (newlyCreated) trackMedia(listOf(path))
        updateDraft { it.copy(folder = it.folder?.copy(vsdBgPath = path)) }
    }
    /** Vaihtaa käännetyn taustakuvan ja kiertää alueet samalla, jotta ne osuvat samoihin kohtiin. */
    fun rotateVsdBackground(rotatedPath: String) {
        trackMedia(listOf(rotatedPath))
        updateDraft { draft ->
            draft.copy(
                folder = draft.folder?.copy(vsdBgPath = rotatedPath),
                hotspots = draft.hotspots.map { row ->
                    val rotated = VsdGeometry.rotateClockwise(VsdGeometry.decode(row.shapeType, row.coordsJson))
                    row.copy(shapeType = rotated.shapeType, coordsJson = VsdGeometry.encode(rotated))
                },
            )
        }
    }
    /** Negatiivinen tunniste erottaa luonnoksen uudet alueet tietokantaan jo tallennetuista alueista. */
    fun addHotspot(coords: VsdHotspotCoords, label: String = "Uusi alue"): Long {
        val id = nextHotspotId--
        updateDraft { draft ->
            draft.copy(hotspots = draft.hotspots + VsdHotspotEntity(
                id = id, folderId = checkNotNull(draft.folder).id, label = label,
                shapeType = coords.shapeType, coordsJson = VsdGeometry.encode(coords),
                scanIndex = (draft.hotspots.filterNot { it.isDeleted }.maxOfOrNull { it.scanIndex } ?: -1) + 1,
            ))
        }
        return id
    }
    fun updateHotspot(id: Long, transform: (VsdHotspotEntity) -> VsdHotspotEntity) = updateDraft { draft ->
        draft.copy(hotspots = draft.hotspots.map { if (it.id == id) transform(it) else it })
    }

    fun setSyllables(value: String, hotspotId: Long? = null) =
        changeWordForms(hotspotId) { it.copy(syllables = value) }

    fun setInflections(value: String, hotspotId: Long? = null) =
        changeWordForms(hotspotId) { it.copy(inflections = WordFormsParser.parseInflectionInput(value)) }

    fun suggestSyllables(hotspotId: Long? = null) {
        val draft = state.value.draft ?: return
        val label = if (hotspotId == null) draft.label else (draft.hotspots.firstOrNull { it.id == hotspotId } ?: return).label
        setSyllables(FinnishSyllabifier.display(FinnishSyllabifier.syllabify(label)), hotspotId)
    }

    fun suggestInflections(hotspotId: Long? = null) {
        val draft = state.value.draft ?: return
        val label = if (hotspotId == null) draft.card?.label else
            draft.hotspots.firstOrNull { it.id == hotspotId && !it.isDeleted }?.label
        val suggestions = FinnishInflectionSuggester.suggest(label ?: return)
        if (suggestions.isEmpty()) return
        changeWordForms(hotspotId) { it.withInflectionSuggestions(suggestions) }
    }

    fun clearWordForms(hotspotId: Long? = null) = updateDraft { draft ->
        if (hotspotId == null) draft.copy(card = draft.card?.copy(wordForms = null))
        else draft.copy(hotspots = draft.hotspots.map { if (it.id == hotspotId) it.copy(wordForms = null) else it })
    }

    private fun changeWordForms(hotspotId: Long?, change: (WordForms) -> WordForms) =
        updateDraft { draft ->
            fun updated(raw: String?): String? {
                val old = WordFormsParser.parse(raw)
                val new = change(old)
                return if (new == old) raw else WordFormsParser.format(new)
            }
            if (hotspotId == null) draft.copy(
                card = draft.card?.copy(wordForms = updated(draft.card.wordForms)),
            ) else draft.copy(
                hotspots = draft.hotspots.map { row -> if (row.id != hotspotId) row else
                    row.copy(wordForms = updated(row.wordForms)) },
            )
        }

    fun recordHotspot(id: Long, path: String) {
        trackMedia(listOf(path))
        updateHotspot(id) { it.copy(audioPath = path) }
    }
    fun moveHotspot(id: Long, delta: Int) = updateDraft { draft ->
        val active = draft.hotspots.filterNot { it.isDeleted }.sortedWith(compareBy({ it.scanIndex }, { it.id })).toMutableList()
        val index = active.indexOfFirst { it.id == id }
        if (index >= 0) {
            val moved = active.removeAt(index)
            active.add((index + delta).coerceIn(0, active.size), moved)
        }
        draft.copy(hotspots = active.mapIndexed { i, row -> row.copy(scanIndex = i) } + draft.hotspots.filter { it.isDeleted })
    }
    fun deleteHotspot(id: Long) = updateDraft { draft ->
        draft.copy(hotspotUndo = draft.hotspotUndo + listOf(draft.hotspots),
            hotspots = draft.hotspots.map { if (it.id == id) it.copy(isDeleted = true) else it })
    }
    fun undoHotspotDeletion() = updateDraft { draft ->
        val snapshot = draft.hotspotUndo.lastOrNull()
        if (snapshot == null) draft else {
            val restoredIds = snapshot.filterNot { it.isDeleted }.map { it.id }.toSet()
            val restored = draft.hotspots.map { if (it.id in restoredIds) it.copy(isDeleted = false) else it }
            draft.copy(hotspots = restored, hotspotUndo = draft.hotspotUndo.dropLast(1))
        }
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
            if (index == current.draftIndex) {
                val updated = transform(draft)
                val checked = if (draft.card?.isCoreWord == false && updated.card?.isCoreWord == true && !current.canToggleCore)
                    updated.copy(card = updated.card.copy(isCoreWord = false)) else updated
                checked
            } else draft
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
    fun rotateSelectedImage(rotatedPath: String) {
        trackMedia(listOf(rotatedPath))
        updateSelectedImage { it.copy(imagePath = rotatedPath, offsetX = -it.offsetY, offsetY = it.offsetX) }
    }
    fun removeSelectedImage() = updateDraft { draft ->
        val images = draft.images.filterIndexed { index, _ -> index != draft.selectedImageIndex }
        draft.copy(images = images, selectedImageIndex = draft.selectedImageIndex.coerceAtMost(images.lastIndex).coerceAtLeast(0))
    }
    fun setBackground(color: Int) = updateDraft {
        val text = contrastingColor(Color(color), Color(it.textColor)).toArgb()
        it.copy(card = it.card?.copy(bgColor = color, textColor = text),
            folder = it.folder?.copy(bgColor = color))
    }

    fun setBorder(color: Int) = updateDraft {
        // Kansiolle sama väriasetus on jo tallennettu text_color-kenttään.
        // Luettavan tekstivärin valinta tehdään piirrettäessä.
        it.copy(card = it.card?.copy(borderColor = color), folder = it.folder?.copy(textColor = color))
    }

    fun addImages(paths: List<String>, separateCards: Boolean = false, newlyCreated: Boolean = true) {
        if (newlyCreated) trackMedia(paths)
        val draft = state.value.draft ?: run {
            if (newlyCreated) obsoleteMedia += paths.filterNot { it.startsWith("icon:") }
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

    /** Kirjaa vain erää varten luodut tiedostot, jotta peruutus ei poista kirjastosta lainattua kuvaa. */
    fun trackMedia(paths: List<String>) { draftMedia += paths.filterNot { it.startsWith("icon:") } }
    fun offerImages(paths: List<String>, newlyCreated: Boolean = true) {
        if (newlyCreated) trackMedia(paths)
        state.update { it.copy(pendingImages = paths) }
    }
    fun attachPendingImages(separate: Boolean) {
        addImages(state.value.pendingImages, separate, newlyCreated = false)
        dismissPendingImages()
    }
    fun dismissPendingImages() = state.update { it.copy(pendingImages = emptyList()) }
    fun mediaAction(message: String, action: suspend () -> Unit) = operation(message, action)
    fun interruptMedia(message: String, action: suspend () -> Unit) {
        viewModelScope.launch {
            try { action() }
            catch (error: IOException) { report(message, error) }
            catch (error: IllegalStateException) { report(message, error) }
            catch (error: IllegalArgumentException) { report(message, error) }
            catch (error: SecurityException) { report(message, error) }
        }
    }

    fun saveEditor(beforeSave: suspend () -> Unit = {}) = saveDrafts(beforeSave, false)
    fun saveAndOpenHybrid(beforeSave: suspend () -> Unit = {}) = saveDrafts(beforeSave, true)
    private fun saveDrafts(beforeSave: suspend () -> Unit, openHybrid: Boolean) = operation("Tallentaminen epäonnistui. Muutokset ovat edelleen auki.") {
        beforeSave()
        require(state.value.pendingImages.isEmpty()) { "Valitse ensin, miten kuvat liitetään." }
        val drafts = state.value.drafts
        require(drafts.all { it.label.isNotBlank() }) { "Kirjoita jokaiselle kortille ja kansiolle nimi." }
        drafts.forEach {
            WordFormsParser.parse(it.card?.wordForms)
            it.hotspots.forEach { row -> WordFormsParser.parse(row.wordForms) }
        }
        val savedMedia = drafts.flatMap { draft ->
            draft.images.map { it.imagePath } + listOfNotNull(draft.audioPath, draft.folder?.vsdBgPath) +
                draft.hotspots.mapNotNull { it.audioPath }
        }.toSet()
        val vsd = drafts.singleOrNull()?.takeIf { it.folder?.pageType == "VSD" }
        val savedFolderId = if (vsd != null) {
            val result = repository.saveVsdPage(FolderWithImages(checkNotNull(vsd.folder), vsd.images), vsd.hotspots)
            obsoleteMedia += result.obsoletePaths.filterNot { it.startsWith("images/") }
            if (result.deletion.hotspotIds.isNotEmpty()) undo.addLast(UndoAction.Deletion(result.deletion))
            state.update { it.copy(undoCount = undo.size) }
            result.folderId
        } else {
            obsoleteMedia += repository.saveContents(
                drafts.mapNotNull { d -> d.card?.let { CardWithImages(it, d.images) } },
                drafts.mapNotNull { d -> d.folder?.let { FolderWithImages(it, d.images) } },
            ).filterNot { it.startsWith("images/") }
            null
        }
        obsoleteMedia += draftMedia - savedMedia
        draftMedia.clear()
        state.update { it.copy(drafts = emptyList(), draftIndex = 0, pendingImages = emptyList()) }
        clearSelection()
        if (openHybrid && savedFolderId != null) {
            val history = if (state.value.currentFolderId == savedFolderId) state.value.history
                else state.value.history + state.value.currentFolderId
            navigate(savedFolderId, history)
        }
    }
    fun cancelEditor(beforeCancel: suspend () -> Unit = {}) = operation("Keskeneräisen median poistaminen epäonnistui. Yritä uudelleen.") {
        beforeCancel()
        deleteFiles(repository.unreferencedPaths(draftMedia.toSet()))
        draftMedia.clear()
        state.update { it.copy(drafts = emptyList(), draftIndex = 0, pendingImages = emptyList()) }
    }
    fun deleteSelected() = operation("Poistaminen epäonnistui.") {
        val selected = state.value
        if (!selected.deleting) return@operation
        require(selected.selectedCards.isNotEmpty() || selected.selectedFolders.isNotEmpty()) { "Valitse poistettavat kuvat." }
        undo.addLast(UndoAction.Deletion(repository.softDeleteSelection(selected.selectedFolders, selected.selectedCards)))
        state.update { it.copy(undoCount = undo.size) }
        clearSelection()
    }
    fun undoLastChange() = operation("Muutoksen kumoaminen epäonnistui.") {
        when (val action = undo.lastOrNull() ?: return@operation) {
            is UndoAction.Deletion -> repository.restore(action.snapshot)
            is UndoAction.Move -> repository.undoMove(action.snapshot)
        }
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
