package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.edit

import androidx.lifecycle.ViewModelStore
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.*
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.*
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.*
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.repository.*
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.input.TouchInputGuard
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.VsdHotspotCoords
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.VsdGeometry
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.vision.VsdObjectDetector
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.vision.VsdSuggestion
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.ContentOrdering
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.FinnishInflectionSuggester
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.WordForms
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.WordFormsParser
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components.AacGridLayout
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.usage.UsageUiState
import androidx.compose.ui.unit.dp
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

@OptIn(ExperimentalCoroutinesApi::class)
class EditViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val store = ViewModelStore()
    private val repository = FakeEditRepository()
    private val deletedFiles = mutableSetOf<String>()
    private val libraryFiles = mutableListOf<String>()
    private var cleanupFails = false
    private lateinit var vm: EditViewModel

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        vm = EditViewModel(repository, repository::purge, { paths ->
            if (cleanupFails) throw IOException("Tiedoston poistaminen epäonnistui.")
            deletedFiles += paths
            libraryFiles.removeAll(paths)
        }, TouchInputGuard { 0L }, listLibraryImages = { libraryFiles.toList() })
        store.put("edit", vm)
    }
    @After fun tearDown() { store.clear(); Dispatchers.resetMain() }
    private fun start() { vm.startSession(2); }

    @Test fun `eri välilehtien muutokset säilyvät samassa luonnoksessa ja tallentuvat yhdessä`() = runTest(dispatcher) {
        start(); runCurrent()
        vm.editCards(listOf(10)); runCurrent()
        val original = repository.observeCard(10).first()!!.card
        val yellow = 0xFFFFF3CD.toInt()

        // Välilehden vaihto ei avaa uutta editoria eikä tallenna osittaista luonnosta.
        vm.updateDraft { it.withLabel("Omena") }
        vm.setSyllables("o-me-na")
        vm.setBackground(yellow)
        vm.setInflections("omenan, omenaa")
        runCurrent()
        val draft = vm.uiState.value.drafts.single().card!!
        assertEquals("Omena", draft.label)
        assertEquals(yellow, draft.bgColor)
        val forms = WordFormsParser.parse(draft.wordForms)
        assertEquals("o-me-na", forms.syllables)
        assertEquals(listOf("omenan", "omenaa"), forms.inflections)
        assertEquals(original, repository.observeCard(10).first()!!.card)

        vm.saveEditor(); runCurrent()
        val saved = repository.observeCard(10).first()!!.card
        assertEquals(draft.label, saved.label)
        assertEquals(draft.bgColor, saved.bgColor)
        assertEquals(forms, WordFormsParser.parse(saved.wordForms))
    }

    @Test fun `move picker navigates to root and shares undo with deletion`() = runTest(dispatcher) {
        start(); runCurrent()
        vm.toggleDeleting(); vm.selectCard(11); vm.deleteSelected(); runCurrent()
        vm.selectCard(10); vm.selectFolder(3); vm.beginMoveSelection()
        assertEquals(2L, vm.uiState.value.moveDestinationId)
        vm.browseMoveDestination(3)
        assertEquals(2L, vm.uiState.value.moveDestinationId)
        vm.confirmMoveSelection(); runCurrent()
        assertEquals(1, vm.uiState.value.undoCount)

        vm.browseMoveDestination(1); vm.cancelMoveSelection()
        assertEquals(setOf(10L), vm.uiState.value.selectedCards)
        vm.beginMoveSelection(); vm.browseMoveDestination(1); vm.confirmMoveSelection(); runCurrent()
        assertFalse(vm.uiState.value.selectionMode)
        assertNull(vm.uiState.value.moveDestinationId)
        assertTrue(vm.uiState.value.cards.isEmpty())
        assertTrue(vm.uiState.value.folders.isEmpty())
        assertEquals(2, vm.uiState.value.undoCount)
        assertEquals(1L, repository.observeCard(10).first()!!.card.folderId)
        assertEquals(1L, repository.observeFolder(3).first()!!.folder.parentId)

        vm.undoLastChange(); runCurrent()
        assertEquals(listOf(10L), vm.uiState.value.cards.map { it.card.id })
        assertEquals(listOf(3L), vm.uiState.value.folders.map { it.folder.id })
        vm.undoLastChange(); runCurrent()
        assertEquals(listOf(10L, 11L), vm.uiState.value.cards.map { it.card.id })
        assertEquals(0, vm.uiState.value.undoCount)
    }

    @Test fun `move picker blocks descendants and mixed VSD moves but allows hybrid cards`() = runTest(dispatcher) {
        val folder = repository.folders.value.last()
        repository.folders.update { rows -> rows + listOf(
            folder.copy(folder = folder.folder.copy(id = 4, parentId = 3, title = "Alempi")),
            folder.copy(folder = folder.folder.copy(id = 5, parentId = 1, title = "Tilannekuva", pageType = "VSD")),
        ) }
        start(); runCurrent()
        vm.selectFolder(3); vm.selectCard(10); vm.beginMoveSelection()
        assertTrue(vm.uiState.value.moveDestinationPath(4).isEmpty())
        vm.browseMoveDestination(5)
        assertNotNull(vm.uiState.value.moveDestinationIssue(5))
        vm.confirmMoveSelection(); runCurrent()
        assertEquals(0, vm.uiState.value.undoCount)
        assertTrue(vm.uiState.value.selectionMode)

        vm.cancelMoveSelection(); vm.selectFolder(3)
        vm.beginMoveSelection(); vm.browseMoveDestination(5)
        assertNull(vm.uiState.value.moveDestinationIssue(5))
        vm.confirmMoveSelection(); runCurrent()
        assertEquals(5L, repository.observeCard(10).first()!!.card.folderId)
        assertEquals(1, vm.uiState.value.undoCount)
    }

    @Test fun `typing and saving new card names does not suggest inflections`() = runTest(dispatcher) {
        start(); runCurrent()
        vm.newContent(false); vm.updateDraft { it.withLabel("Koti") }; runCurrent()
        advanceTimeBy(500); runCurrent()
        assertNull(vm.uiState.value.draft!!.card!!.wordForms)
        vm.updateDraft { it.withLabel("Vesi") }
        vm.saveEditor(); runCurrent()
        assertNull(repository.cards.value.last().card.wordForms)
    }

    @Test fun `manual inflections and deliberate empty field survive renaming and autosave`() = runTest(dispatcher) {
        start(); runCurrent()
        vm.newContent(false); vm.updateDraft { it.withLabel("Koti") }
        vm.setInflections("oma muoto, toinen")
        vm.updateDraft { it.withLabel("Maito") }; runCurrent(); advanceTimeBy(400); runCurrent()
        assertEquals(listOf("oma muoto", "toinen"),
            WordFormsParser.parse(vm.uiState.value.draft!!.card!!.wordForms).inflections)
        vm.setInflections(""); vm.updateDraft { it.withLabel("Leipä") }
        vm.saveEditor(); runCurrent()
        assertTrue(WordFormsParser.parse(repository.cards.value.last().card.wordForms).inflections.isEmpty())
        vm.newContent(false); vm.setInflections(""); vm.updateDraft { it.withLabel("Koti") }
        runCurrent(); advanceTimeBy(400); runCurrent()
        assertTrue(WordFormsParser.parse(vm.uiState.value.draft!!.card!!.wordForms).inflections.isEmpty())
    }

    @Test fun `existing cards including missing forms are never automatically overwritten`() = runTest(dispatcher) {
        val saved = WordFormsParser.format(WordForms("van-ha", listOf("oma muoto")))
        repository.cards.update { rows -> rows.map { if (it.card.id == 10L)
            it.copy(card = it.card.copy(wordForms = saved)) else it } }
        start(); runCurrent()
        vm.editCards(listOf(10)); runCurrent()
        vm.updateDraft { it.withLabel("Maito") }; runCurrent(); advanceTimeBy(400); runCurrent()
        assertEquals(saved, vm.uiState.value.draft!!.card!!.wordForms)
        vm.saveEditor(); runCurrent()
        assertEquals(saved, repository.cards.value.first { it.card.id == 10L }.card.wordForms)
        vm.editCards(listOf(11)); runCurrent()
        vm.updateDraft { it.withLabel("Koti") }; vm.saveEditor(); runCurrent()
        assertNull(repository.cards.value.first { it.card.id == 11L }.card.wordForms)
    }

    @Test fun `card suggestions append only missing forms without changing original forms or syllables`() = runTest(dispatcher) {
        start(); runCurrent()
        vm.newContent(false); vm.updateDraft { it.withLabel("Omena") }
        val manual = listOf("Oma muoto", "OMENAN", "omenan", "OMENAA")
        val expected = WordForms("O-me-na", manual + FinnishInflectionSuggester.suggest("omena").drop(2))
        vm.setInflections(manual.joinToString(", ")); vm.suggestSyllables()
        assertEquals(WordForms("O-me-na", manual),
            WordFormsParser.parse(vm.uiState.value.draft!!.card!!.wordForms))
        vm.suggestInflections()
        vm.suggestInflections()
        assertEquals(expected,
            WordFormsParser.parse(vm.uiState.value.draft!!.card!!.wordForms))
        vm.updateDraft { it.withLabel("Koti") }; runCurrent(); advanceTimeBy(400); runCurrent()
        vm.saveEditor(); runCurrent()
        assertEquals(expected, WordFormsParser.parse(repository.cards.value.last().card.wordForms))
    }

    @Test fun `hyväksytty kuvatunnistuksen ehdotus säilyttää nimen ja sijainnin luonnoksessa`() = runTest(dispatcher) {
        start(); runCurrent()
        val path = "images/puutarha.jpg"
        vm.newVsdPage()
        vm.setVsdBackground(path)
        val coords = VsdHotspotCoords.Rectangle(.1f, .2f, .3f, .4f)
        val detector = VsdObjectDetector { listOf(VsdSuggestion(1, "Kasvi", coords)) }
        val suggestion = detector.detect(path).single()
        assertTrue(vm.uiState.value.drafts.single().hotspots.isEmpty())

        val id = vm.addHotspot(suggestion.coords, suggestion.label)
        val hotspot = vm.uiState.value.drafts.single().hotspots.single()
        assertEquals(id, hotspot.id)
        assertEquals("Kasvi", hotspot.label)
        assertEquals(coords, VsdGeometry.decode(hotspot.shapeType, hotspot.coordsJson))
    }

    @Test fun `typing and saving new hotspot labels never suggests forms without pressing the button`() = runTest(dispatcher) {
        start(); runCurrent()
        vm.newVsdPage(); vm.updateDraft { it.withLabel("Sivu") }; vm.setVsdBackground("icon:home")
        val first = vm.addHotspot(VsdHotspotCoords.Rectangle(.1f, .1f, .3f, .3f))
        val second = vm.addHotspot(VsdHotspotCoords.Circle(.7f, .7f, .1f))
        vm.updateHotspot(first) { it.copy(label = "Koti") }
        vm.updateHotspot(second) { it.copy(label = "Maito") }
        runCurrent(); advanceTimeBy(500); runCurrent()
        assertTrue(vm.uiState.value.draft!!.hotspots.all { it.wordForms == null })
        vm.suggestInflections(first)
        assertTrue("kodin" in WordFormsParser.parse(vm.uiState.value.draft!!.hotspots.first().wordForms).inflections)
        assertNull(vm.uiState.value.draft!!.hotspots.last().wordForms)
        vm.clearWordForms(first)
        vm.updateHotspot(first) { it.copy(label = "Käsi") }
        vm.updateHotspot(second) { it.copy(label = "Leipä") }
        vm.saveEditor(); runCurrent()
        assertTrue(repository.hotspots.value.all { it.wordForms == null })
    }

    @Test fun `hotspot suggestions preserve original forms and syllables across saving and renaming`() = runTest(dispatcher) {
        start(); runCurrent()
        vm.newVsdPage(); vm.updateDraft { it.withLabel("Sivu") }; vm.setVsdBackground("icon:home")
        val id = vm.addHotspot(VsdHotspotCoords.Rectangle(.1f, .1f, .3f, .3f))
        vm.updateHotspot(id) { it.copy(label = "Vesi") }
        val manual = listOf("oma", "VETTA\u0308", "VEDEN")
        vm.setInflections(manual.joinToString(", "), id); vm.suggestSyllables(id)
        assertEquals(WordForms("Ve-si", manual),
            WordFormsParser.parse(vm.uiState.value.draft!!.hotspots.single().wordForms))
        vm.suggestInflections(id)
        vm.suggestInflections(id)
        val expected = WordForms("Ve-si", manual + FinnishInflectionSuggester.suggest("vesi").drop(2))
        assertEquals(expected, WordFormsParser.parse(vm.uiState.value.draft!!.hotspots.single().wordForms))
        vm.saveEditor(); runCurrent()
        val saved = repository.hotspots.value.single()
        vm.editFolder(saved.folderId); runCurrent()
        vm.updateHotspot(saved.id) { it.copy(label = "Maito") }; runCurrent(); advanceTimeBy(400); runCurrent()
        vm.saveEditor(); runCurrent()
        assertEquals(expected, WordFormsParser.parse(repository.hotspots.value.single().wordForms))
    }

    @Test fun `batch suggestions affect only the active draft and cancel discards them`() = runTest(dispatcher) {
        start(); runCurrent()
        vm.newContent(false); vm.updateDraft { it.withLabel("Omena") }
        vm.addImages(listOf("icon:home", "icon:water_drop"), separateCards = true)
        vm.setInflections("oma"); vm.moveDraft(1); vm.updateDraft { it.withLabel("Maito") }; vm.suggestInflections()
        vm.saveEditor(); runCurrent()
        assertEquals(listOf("oma"), WordFormsParser.parse(repository.cards.value.takeLast(2).first().card.wordForms).inflections)
        assertTrue("maidon" in WordFormsParser.parse(repository.cards.value.last().card.wordForms).inflections)
        vm.newContent(false); vm.updateDraft { it.withLabel("Koti") }; vm.suggestInflections()
        vm.cancelEditor(); runCurrent()
        vm.newContent(false); vm.updateDraft { it.withLabel("Vesi") }; vm.saveEditor(); runCurrent()
        assertTrue(vm.uiState.value.drafts.isEmpty())
        assertNull(repository.cards.value.last().card.wordForms)
    }

    @Test fun `edit grid reads the same live settings and layout policy as usage in both orientations`() = runTest(dispatcher) {
        start(); runCurrent()
        for (columns in 1..5) {
            val settings = AppSettings(portraitColumns = columns, landscapeColumns = columns + 2, shortenLongTileLabels = true)
            repository.settings.value = settings; runCurrent()
            val usage = UsageUiState(settings = settings)
            assertEquals(usage.settings, vm.uiState.value.settings)
            for (landscape in listOf(false, true)) {
                val width = if (landscape) 800.dp else 360.dp
                val editing = AacGridLayout(vm.uiState.value.settings, landscape, width)
                val using = AacGridLayout(usage.settings, landscape, width)
                assertEquals(if (landscape) columns + 2 else columns, editing.columns)
                assertEquals(using.columns, editing.columns)
                assertEquals(using.tileWidth, editing.tileWidth)
                assertTrue(editing.tileWidth >= 48.dp)
            }
        }
    }

    @Test fun `drag reorder moves across several cards and VSD folders and persists sequential sort orders`() = runTest(dispatcher) {
        repository.cards.update { rows -> rows + listOf(
            rows.first().copy(card = rows.first().card.copy(id = 13, sortOrder = 2)),
            rows.first().copy(card = rows.first().card.copy(id = 14, sortOrder = 3))) }
        repository.folders.update { rows -> rows + listOf(
            rows.last().copy(folder = rows.last().folder.copy(id = 4, sortOrder = 1, pageType = "VSD")),
            rows.last().copy(folder = rows.last().folder.copy(id = 5, sortOrder = 2))) }
        start(); runCurrent(); vm.toggleArranging()
        vm.reorderContent(10, 14, false); runCurrent()
        assertEquals(listOf(11L, 13L, 14L, 10L), vm.uiState.value.cards.map { it.card.id })
        assertEquals(listOf(0, 1, 2, 3), vm.uiState.value.cards.map { it.card.sortOrder })
        vm.reorderContent(5, 3, true); runCurrent()
        assertEquals(listOf(5L, 3L, 4L), vm.uiState.value.folders.map { it.folder.id })
        assertEquals(listOf(0, 1, 2), vm.uiState.value.folders.map { it.folder.sortOrder })
        vm.exit {}; runCurrent(); start(); runCurrent()
        assertEquals(listOf(11L, 13L, 14L, 10L), vm.uiState.value.cards.map { it.card.id })
        assertEquals(listOf(5L, 3L, 4L), vm.uiState.value.folders.map { it.folder.id })
        vm.reorderContent(10, 3, false); runCurrent()
        assertNotNull(vm.uiState.value.errorMessage)
        assertEquals(listOf(11L, 13L, 14L, 10L), vm.uiState.value.cards.map { it.card.id })
    }

    @Test fun `ordering cards and folders persists through reopening edit session`() = runTest(dispatcher) {
        start(); runCurrent()
        vm.moveContent(11, false, -1); runCurrent()
        assertEquals(listOf(11L, 10L), vm.uiState.value.cards.map { it.card.id })
        assertEquals(listOf(0, 1), vm.uiState.value.cards.map { it.card.sortOrder })
        vm.newContent(true); vm.updateDraft { it.withLabel("Toinen kansio") }; vm.saveEditor(); runCurrent()
        val second = vm.uiState.value.folders.last().folder.id
        vm.moveContent(second, true, -1); runCurrent()
        assertEquals(listOf(second, 3L), vm.uiState.value.folders.map { it.folder.id })
        vm.exit {}; runCurrent(); start(); runCurrent()
        assertEquals(listOf(11L, 10L), vm.uiState.value.cards.map { it.card.id })
        assertEquals(listOf(second, 3L), vm.uiState.value.folders.map { it.folder.id })
        vm.moveContent(12, false, -1); runCurrent()
        assertNotNull(vm.uiState.value.errorMessage)
        assertEquals(listOf(11L, 10L), vm.uiState.value.cards.map { it.card.id })
    }

    @Test fun `library deduplicates excludes drafts and preserves reused images on cancel`() = runTest(dispatcher) {
        libraryFiles += listOf("images/saved.jpg", "images/saved.jpg", "images/new.jpg")
        start(); runCurrent()
        vm.newContent(false); vm.addImages(listOf("images/new.jpg"))
        vm.loadLibrary(); runCurrent()
        assertEquals(listOf("images/saved.jpg"), vm.uiState.value.libraryImages)
        vm.addImages(listOf("images/saved.jpg"), newlyCreated = false)
        vm.cancelEditor(); runCurrent()
        assertTrue("images/new.jpg" in deletedFiles)
        assertFalse("images/saved.jpg" in deletedFiles)
        vm.newContent(false)
        vm.offerImages(listOf("images/saved.jpg", "images/another.jpg"), newlyCreated = false)
        vm.attachPendingImages(true); vm.cancelEditor(); runCurrent()
        assertFalse("images/saved.jpg" in deletedFiles)
        assertFalse("images/another.jpg" in deletedFiles)
    }

    @Test fun `library deletion rejects saved deleted and draft references and allows only unused images`() = runTest(dispatcher) {
        libraryFiles += listOf("images/shared.jpg", "images/free.jpg")
        repository.cards.update { rows -> rows.map { if (it.card.id == 10L)
            it.copy(images = listOf(KuvaresurssiEntity(cardId = 10, imagePath = "images/shared.jpg"))) else it } }
        start(); runCurrent(); vm.loadLibrary(); runCurrent()
        vm.deleteLibraryImages(setOf("images/shared.jpg", "images/free.jpg")); runCurrent()
        assertTrue(deletedFiles.isEmpty())
        assertNotNull(vm.uiState.value.errorMessage)
        vm.toggleDeleting(); vm.selectCard(10); vm.deleteSelected(); runCurrent()
        vm.deleteLibraryImages(setOf("images/shared.jpg")); runCurrent()
        assertTrue(deletedFiles.isEmpty())
        vm.newContent(false); vm.addImages(listOf("images/free.jpg"), newlyCreated = false)
        vm.deleteLibraryImages(setOf("images/free.jpg")); runCurrent()
        assertTrue(deletedFiles.isEmpty())
        vm.cancelEditor(); runCurrent()
        vm.deleteLibraryImages(setOf("images/free.jpg")); runCurrent()
        assertEquals(setOf("images/free.jpg"), deletedFiles)
        assertEquals(listOf("images/shared.jpg"), vm.uiState.value.libraryImages)
        vm.deleteLibraryImages(setOf("audio/not-image.m4a")); runCurrent()
        assertEquals(setOf("images/free.jpg"), deletedFiles)
    }

    @Test fun `saved images stay in library after last attachment is removed`() = runTest(dispatcher) {
        start(); runCurrent()
        vm.newContent(false); vm.updateDraft { it.withLabel("Oma") }
        vm.addImages(listOf("images/retained.jpg")); vm.saveEditor(); runCurrent()
        val id = repository.cards.value.last().card.id
        vm.editCards(listOf(id)); runCurrent()
        vm.removeSelectedImage(); vm.saveEditor(); runCurrent()
        vm.exit {}; runCurrent()
        assertFalse("images/retained.jpg" in deletedFiles)
    }

    @Test fun `delete mode excludes arranging and toggles only the chosen cards and folders`() = runTest(dispatcher) {
        start(); runCurrent()
        vm.toggleArranging()
        vm.toggleDeleting()
        assertTrue(vm.uiState.value.deleting)
        assertFalse(vm.uiState.value.arranging)
        vm.toggleArranging()
        assertFalse(vm.uiState.value.deleting)
        vm.toggleDeleting()
        vm.selectCard(10)
        vm.selectCard(11)
        vm.selectCard(11)
        vm.selectFolder(3)
        vm.deleteSelected(); runCurrent()
        assertFalse(vm.uiState.value.deleting)
        assertTrue(repository.cards.value.first { it.card.id == 10L }.card.isDeleted)
        assertFalse(repository.cards.value.first { it.card.id == 11L }.card.isDeleted)
        assertTrue(repository.folders.value.first { it.folder.id == 3L }.folder.isDeleted)
        assertEquals(1, vm.uiState.value.undoCount)
        vm.undoLastChange(); runCurrent()
        assertFalse(repository.folders.value.first { it.folder.id == 3L }.folder.isDeleted)
        assertTrue(repository.cards.value.none { it.card.isDeleted })
        assertTrue(deletedFiles.isEmpty())
    }

    @Test fun `rotating selected layer preserves others and cancel removes only new image`() = runTest(dispatcher) {
        start(); runCurrent()
        vm.newContent(false)
        vm.addImages(listOf("images/original.jpg", "icon:home"))
        val original = vm.uiState.value.draft!!.images
        vm.updateSelectedImage { it.copy(scale = 1.7f, offsetX = .2f, offsetY = -.3f) }
        vm.rotateSelectedImage("images/rotated.png")
        val draft = vm.uiState.value.draft!!
        assertEquals("images/rotated.png", draft.selectedImage?.imagePath)
        assertEquals(1.7f, draft.selectedImage!!.scale, .00001f)
        assertEquals(.3f, draft.selectedImage!!.offsetX, .00001f)
        assertEquals(.2f, draft.selectedImage!!.offsetY, .00001f)
        assertEquals(original[1], draft.images[1])
        vm.cancelEditor(); runCurrent()
        assertTrue("images/rotated.png" in deletedFiles)
        assertFalse("icon:home" in deletedFiles)
    }

    @Test fun `six core cards prevent a seventh but allow unpinning`() = runTest(dispatcher) {
        val template = repository.cards.value.last()
        repository.cards.value = repository.cards.value.filterNot { it.card.isCoreWord } +
            (100L..105L).map { template.copy(card = template.card.copy(id = it)) }
        start(); runCurrent()
        vm.editCards(listOf(10)); runCurrent()
        assertFalse(vm.uiState.value.canToggleCore)
        vm.updateDraft { it.copy(card = it.card!!.copy(isCoreWord = true)) }
        assertFalse(vm.uiState.value.draft!!.card!!.isCoreWord)
        vm.cancelEditor(); runCurrent()
        vm.editCards(listOf(100)); runCurrent()
        assertTrue(vm.uiState.value.canToggleCore)
        vm.updateDraft { it.copy(card = it.card!!.copy(isCoreWord = false)) }
        assertFalse(vm.uiState.value.draft!!.card!!.isCoreWord)
    }

    @Test fun `VSD creation saves background hotspots and order together`() = runTest(dispatcher) {
        start(); runCurrent()
        vm.newVsdPage()
        vm.updateDraft { it.withLabel("Keittiö") }
        vm.setVsdBackground("images/kitchen.jpg")
        val first = vm.addHotspot(VsdHotspotCoords.Rectangle(.1f, .1f, .3f, .4f))
        val second = vm.addHotspot(VsdHotspotCoords.Circle(.5f, .5f, .2f))
        vm.updateHotspot(first) { it.copy(label = "Vesi", targetId = 3, showOutline = false) }
        vm.updateHotspot(second) { it.copy(label = "Leipä") }
        vm.recordHotspot(first, "audio/water.m4a")
        vm.moveHotspot(second, -1)
        assertTrue(repository.hotspots.value.isEmpty())
        vm.saveEditor(); runCurrent()
        val folder = repository.folders.value.last().folder
        assertEquals("VSD", folder.pageType)
        assertEquals("images/kitchen.jpg", folder.vsdBgPath)
        val saved = repository.observeHotspots(folder.id).first()
        assertEquals(listOf("Leipä", "Vesi"), saved.map { it.label })
        assertEquals(listOf(0, 1), saved.map { it.scanIndex })
        assertEquals(3L, saved.last().targetId)
        assertEquals("audio/water.m4a", saved.last().audioPath)
        assertFalse(saved.last().showOutline)
        assertNull(vm.uiState.value.draft)
    }

    @Test fun `VSD deletes are local until save and support draft and session undo`() = runTest(dispatcher) {
        start(); runCurrent()
        vm.newVsdPage(); vm.updateDraft { it.withLabel("Tilanne") }; vm.setVsdBackground("icon:home")
        val coords = VsdHotspotCoords.Rectangle(.1f, .1f, .3f, .3f)
        val a = vm.addHotspot(coords)
        val b = vm.addHotspot(coords)
        vm.deleteHotspot(a)
        vm.updateHotspot(b) { it.copy(label = "Säilyvä muutos") }
        vm.undoHotspotDeletion()
        assertEquals("Säilyvä muutos", vm.uiState.value.draft!!.hotspots.first { it.id == b }.label)
        assertFalse(vm.uiState.value.draft!!.hotspots.first { it.id == a }.isDeleted)
        vm.saveEditor(); runCurrent()
        val id = repository.folders.value.last().folder.id
        vm.editFolder(id); runCurrent()
        val saved = vm.uiState.value.draft!!.hotspots
        vm.deleteHotspot(saved.first().id)
        assertTrue(repository.hotspots.value.none { it.isDeleted })
        vm.saveEditor(); runCurrent()
        assertEquals(1, vm.uiState.value.undoCount)
        assertEquals(1, repository.hotspots.value.count { it.isDeleted })
        vm.undoLastChange(); runCurrent()
        assertTrue(repository.hotspots.value.none { it.isDeleted })
        assertEquals(0, vm.uiState.value.undoCount)
    }

    @Test fun `VSD cancel preserves saved data and deletes only new media`() = runTest(dispatcher) {
        start(); runCurrent()
        vm.newVsdPage(); vm.updateDraft { it.withLabel("Ennen") }; vm.setVsdBackground("images/original-scene.jpg")
        vm.addHotspot(VsdHotspotCoords.Circle(.5f, .5f, .2f))
        vm.saveEditor(); runCurrent()
        val folder = repository.folders.value.last()
        val before = repository.hotspots.value
        vm.editFolder(folder.folder.id); runCurrent()
        vm.setVsdBackground("images/cancel-scene.jpg")
        vm.recordHotspot(before.single().id, "audio/cancel-hotspot.m4a")
        vm.deleteHotspot(before.single().id)
        vm.cancelEditor(); runCurrent()
        assertEquals(folder, repository.folders.value.last())
        assertEquals(before, repository.hotspots.value)
        assertTrue(deletedFiles.containsAll(listOf("images/cancel-scene.jpg", "audio/cancel-hotspot.m4a")))
        assertFalse(deletedFiles.contains("images/original-scene.jpg"))
    }

    @Test fun `VSD invalid save keeps draft and hybrid navigation saves first`() = runTest(dispatcher) {
        start(); runCurrent()
        vm.newVsdPage(); vm.updateDraft { it.withLabel("Tilanne") }
        vm.saveEditor(); runCurrent()
        assertNotNull(vm.uiState.value.draft)
        assertNotNull(vm.uiState.value.errorMessage)
        vm.setVsdBackground("icon:home")
        vm.addHotspot(VsdHotspotCoords.Circle(.5f, .5f, .2f))
        vm.saveAndOpenHybrid(); runCurrent()
        assertNull(vm.uiState.value.draft)
        assertEquals(repository.folders.value.last().folder.id, vm.uiState.value.currentFolderId)
        assertEquals("VSD", vm.uiState.value.currentFolder!!.folder.pageType)
        vm.newContent(false)
        assertEquals(vm.uiState.value.currentFolderId, vm.uiState.value.draft!!.card!!.folderId)
    }

    @Test fun `PIN and math protection reject invalid input`() {
        val math = MathChallenge(6, 7)
        val pin = AppSettings(editProtectionType = EditProtectionType.PIN, editPinCode = "0427")
        assertTrue(EditProtection.accepts(pin, "0427", math))
        listOf("", "427", "1234", "0427 ").forEach { assertFalse(EditProtection.accepts(pin, it, math)) }
        val settings = AppSettings(editProtectionType = EditProtectionType.MATH)
        assertTrue(EditProtection.accepts(settings, "42", math))
        listOf("", "41", "abc", "6", "999999999999").forEach {
            assertFalse(EditProtection.accepts(settings, it, math))
        }
        listOf(EditProtectionType.NONE, EditProtectionType.SWIPE).forEach {
            assertTrue(EditProtection.accepts(AppSettings(editProtectionType = it), "", math))
        }
        repeat(100) {
            val task = MathChallenge.random()
            assertTrue(task.first in 2..9 && task.second in 2..9)
            assertTrue(task.accepts((task.first * task.second).toString()))
        }
    }

    @Test fun `session follows repository and context back navigation`() = runTest(dispatcher) {
        runCurrent()
        assertFalse(vm.uiState.value.sessionUnlocked)
        start(); runCurrent()
        assertTrue(vm.uiState.value.sessionUnlocked)
        assertEquals(2L, vm.uiState.value.currentFolderId)
        assertEquals(2, vm.uiState.value.cards.size)
        vm.openFolder(3); runCurrent()
        assertEquals("Alikansio", vm.uiState.value.currentFolder?.folder?.title)
        vm.goBack(); runCurrent()
        assertEquals(2L, vm.uiState.value.currentFolderId)
        vm.goBack(); runCurrent()
        assertEquals(1L, vm.uiState.value.currentFolderId)
        assertEquals(1, vm.uiState.value.cards.size) // Myös ydinsanat ovat muokattavissa.
    }

    @Test fun `backup restore clears old undo and returns to a usable root without ending session`() = runTest(dispatcher) {
        start(); runCurrent()
        vm.toggleDeleting()
        vm.selectCard(10)
        vm.deleteSelected(); runCurrent()
        assertEquals(1, vm.uiState.value.undoCount)
        vm.onBackupRestored(); runCurrent()
        assertEquals(0, vm.uiState.value.undoCount)
        assertEquals(1L, vm.uiState.value.currentFolderId)
        assertTrue(vm.uiState.value.sessionUnlocked)
        assertFalse(vm.uiState.value.loading)
        assertNotNull(vm.uiState.value.currentFolder)
        vm.onBackupRestored(); runCurrent()
        assertNotNull(vm.uiState.value.currentFolder)
        assertFalse(vm.uiState.value.loading)
    }

    @Test fun `creation stays a draft until automatic save`() = runTest(dispatcher) {
        start(); runCurrent()
        vm.newContent(false)
        vm.updateDraft { it.copy(card = it.card?.copy(label = "Uusi kortti", speechText = "Haluan vettä",
            isCoreWord = true, audioVolume = .7f, speechRate = 1.2f, speechPitch = .8f)) }
        vm.addImages(listOf("icon:water_drop", "images/new.jpg"))
        vm.addRecording("audio/new.m4a", 2000)
        assertEquals(3, repository.cards.value.size)
        vm.saveEditor(); runCurrent()
        val saved = repository.cards.value.last()
        assertEquals("Uusi kortti", saved.card.label)
        assertEquals("Haluan vettä", saved.card.speechText)
        assertTrue(saved.card.isCoreWord)
        assertEquals(.7f, saved.card.audioVolume)
        assertEquals(2000, saved.card.audioEndMs)
        assertEquals(2, saved.images.size)
        assertTrue(saved.images.all { it.cardId == saved.card.id && it.folderId == null })
        assertTrue(vm.uiState.value.drafts.isEmpty())
        var exited = false
        vm.exit { exited = true }; runCurrent()
        assertTrue(exited)
        assertFalse(deletedFiles.contains("images/new.jpg"))
        assertFalse(deletedFiles.contains("audio/new.m4a"))
    }

    @Test fun `folder creation and editing preserve folder fields`() = runTest(dispatcher) {
        start(); runCurrent()
        vm.newContent(true)
        vm.updateDraft { it.withLabel("Vapaa-aika") }
        vm.addImages(listOf("icon:toys"))
        vm.saveEditor(); runCurrent()
        val folder = repository.folders.value.last()
        assertEquals(2L, folder.folder.parentId)
        assertEquals("Vapaa-aika", folder.folder.title)
        assertEquals(folder.folder.id, folder.images.single().folderId)
        vm.editFolder(folder.folder.id); runCurrent()
        vm.updateDraft { it.withLabel("Leikki").withAudio("audio/folder.m4a", 100, 900) }
        vm.saveEditor(); runCurrent()
        val edited = repository.folders.value.last()
        assertEquals("Leikki", edited.folder.title)
        assertEquals(100, edited.folder.audioStartMs)
        assertEquals("GRID", edited.folder.pageType)
    }

    @Test fun `cancel discards new content and only deletes newly imported media`() = runTest(dispatcher) {
        start(); runCurrent()
        vm.newContent(false)
        vm.updateDraft { it.withLabel("Peruutettu") }
        vm.addImages(listOf("images/discard.jpg"))
        vm.addRecording("audio/discard.m4a", 1000)
        vm.cancelEditor(); runCurrent()
        assertEquals(3, repository.cards.value.size)
        assertEquals(setOf("images/discard.jpg", "audio/discard.m4a"), deletedFiles)
        vm.editCards(listOf(10)); runCurrent()
        vm.updateDraft { it.withLabel("Ei tallenneta").withAudio(null) }
        vm.addRecording("audio/replacement.m4a", 2000)
        vm.cancelEditor(); runCurrent()
        assertEquals("Vesi", repository.cards.value.first().card.label)
        assertEquals("audio/original.m4a", repository.cards.value.first().card.audioPath)
        assertFalse(deletedFiles.contains("audio/original.m4a"))
        assertTrue(deletedFiles.contains("audio/replacement.m4a"))
    }

    @Test fun `bulk navigation retains every draft including transforms and trim`() = runTest(dispatcher) {
        start(); runCurrent()
        vm.editCards(listOf(10, 11)); runCurrent()
        vm.updateDraft { it.withLabel("Vettä").withAudio(it.audioPath, 150, 800).copy(
            images = it.images.map { image -> image.copy(scale = 2f, offsetX = .2f, offsetY = -.3f) }) }
        vm.moveDraft(1)
        vm.updateDraft { it.withLabel("Leipää") }
        vm.moveDraft(-1)
        assertEquals("Vettä", vm.uiState.value.draft?.label)
        assertEquals(150, vm.uiState.value.draft?.audioStartMs)
        assertEquals(.2f, vm.uiState.value.draft?.images?.single()?.offsetX)
        vm.moveDraft(100)
        assertEquals("Leipää", vm.uiState.value.draft?.label)
        vm.saveEditor(); runCurrent()
        assertEquals(listOf("Vettä", "Leipää"), repository.cards.value.take(2).map { it.card.label })
        assertEquals(2f, repository.cards.value.first().images.single().scale)
        assertEquals(800, repository.cards.value.first().card.audioEndMs)
        assertEquals(1, repository.saveCalls)
    }

    @Test fun `multiple gallery images can create separate cards or layer images`() = runTest(dispatcher) {
        start(); runCurrent()
        vm.newContent(false)
        vm.addImages(listOf("icon:home", "icon:school"))
        vm.selectImage(1)
        vm.addImages(listOf("images/a.jpg", "images/b.jpg"), separateCards = true)
        assertEquals(2, vm.uiState.value.drafts.size)
        assertTrue(vm.uiState.value.drafts.all { it.selectedImageIndex == 0 })
        assertEquals(listOf("images/a.jpg", "images/b.jpg"), vm.uiState.value.drafts.map { it.images.single().imagePath })
        vm.saveEditor(); runCurrent()
        assertEquals(5, repository.cards.value.size)
        vm.newContent(false)
        vm.updateDraft { it.withLabel("Kaksi kuvaa") }
        vm.addImages(listOf("images/c.jpg", "images/d.jpg"))
        assertEquals(1, vm.uiState.value.drafts.size)
        vm.saveEditor(); runCurrent()
        assertEquals(2, repository.cards.value.last().images.size)
    }

    @Test fun `image selection keeps transforms independent through reset save and reopen`() = runTest(dispatcher) {
        start(); runCurrent()
        listOf(false, true).forEach { folder ->
            vm.newContent(folder)
            vm.updateDraft { it.withLabel("Kaksi kohdistettua kuvaa") }
            vm.addImages(listOf("icon:water_drop", "icon:restaurant"))
            vm.updateSelectedImage { it.copy(scale = 1.8f, offsetX = .2f, offsetY = -.3f) }
            val first = vm.uiState.value.draft!!.selectedImage!!

            vm.selectImage(1)
            assertEquals(1f, vm.uiState.value.draft!!.selectedImage!!.scale)
            vm.updateSelectedImage { it.copy(scale = 2.4f, offsetX = -.4f, offsetY = .5f) }
            val second = vm.uiState.value.draft!!.selectedImage!!
            vm.selectImage(0)
            assertEquals(first, vm.uiState.value.draft!!.selectedImage)
            vm.selectImage(1)
            assertEquals(second, vm.uiState.value.draft!!.selectedImage)

            vm.resetImageTransform()
            val reset = vm.uiState.value.draft!!
            assertEquals(first, reset.images[0])
            assertEquals(second.copy(scale = 1f, offsetX = 0f, offsetY = 0f), reset.selectedImage)
            vm.updateSelectedImage { second }
            vm.saveEditor(); runCurrent()
            if (folder) vm.editFolder(repository.folders.value.last().folder.id)
            else vm.editCards(listOf(repository.cards.value.last().card.id))
            runCurrent()

            val reopened = vm.uiState.value.draft!!
            assertEquals(listOf(Triple(1.8f, .2f, -.3f), Triple(2.4f, -.4f, .5f)),
                reopened.images.map { Triple(it.scale, it.offsetX, it.offsetY) })
            assertEquals(listOf("icon:water_drop", "icon:restaurant"), reopened.images.map { it.imagePath })
            vm.cancelEditor(); runCurrent()
        }
    }

    @Test fun `bulk drafts retain selected image and removal selects an existing image`() = runTest(dispatcher) {
        start(); runCurrent()
        vm.editCards(listOf(10, 11)); runCurrent()
        vm.addImages(listOf("icon:restaurant"))
        vm.selectImage(1)
        vm.updateSelectedImage { it.copy(scale = 2f, offsetX = .3f, offsetY = -.2f) }
        val selected = vm.uiState.value.draft!!.selectedImage
        vm.moveDraft(1)
        assertEquals(0, vm.uiState.value.draft!!.selectedImageIndex)
        vm.moveDraft(-1)
        assertEquals(1, vm.uiState.value.draft!!.selectedImageIndex)
        assertEquals(selected, vm.uiState.value.draft!!.selectedImage)
        vm.removeSelectedImage()
        assertEquals(0, vm.uiState.value.draft!!.selectedImageIndex)
        assertEquals("icon:water_drop", vm.uiState.value.draft!!.selectedImage!!.imagePath)
        vm.removeSelectedImage()
        assertNull(vm.uiState.value.draft!!.selectedImage)
        vm.addImages(listOf("icon:home"))
        assertEquals("icon:home", vm.uiState.value.draft!!.selectedImage!!.imagePath)
    }

    @Test fun `pending gallery choice survives draft navigation and cancellation clears it`() = runTest(dispatcher) {
        start(); runCurrent()
        vm.newContent(false)
        vm.offerImages(listOf("images/pending-a.jpg", "images/pending-b.jpg"))
        assertEquals(2, vm.uiState.value.pendingImages.size)
        vm.saveEditor(); runCurrent()
        assertNotNull(vm.uiState.value.draft)
        assertTrue(vm.uiState.value.errorMessage!!.contains("liitetään"))
        vm.cancelEditor(); runCurrent()
        assertTrue(vm.uiState.value.pendingImages.isEmpty())
        assertTrue(deletedFiles.containsAll(listOf("images/pending-a.jpg", "images/pending-b.jpg")))
        vm.newContent(false)
        vm.offerImages(listOf("images/chosen-a.jpg", "images/chosen-b.jpg"))
        vm.attachPendingImages(separate = true)
        assertTrue(vm.uiState.value.pendingImages.isEmpty())
        assertEquals(2, vm.uiState.value.drafts.size)
        vm.moveDraft(1)
        assertEquals("images/chosen-b.jpg", vm.uiState.value.draft!!.images.single().imagePath)
        vm.saveEditor(); runCurrent()
        assertNull(vm.uiState.value.draft)
    }

    @Test fun `soft deletion and multi step undo restore batches in reverse order`() = runTest(dispatcher) {
        start(); runCurrent()
        vm.toggleDeleting(); vm.selectCard(10); vm.selectCard(11); vm.deleteSelected(); runCurrent()
        assertEquals(1, vm.uiState.value.undoCount)
        assertTrue(repository.cards.value.take(2).all { it.card.isDeleted })
        assertTrue(deletedFiles.isEmpty())
        vm.toggleDeleting(); vm.selectFolder(3); vm.deleteSelected(); runCurrent()
        assertEquals(2, vm.uiState.value.undoCount)
        vm.undoLastChange(); runCurrent()
        assertFalse(repository.folders.value.first { it.folder.id == 3L }.folder.isDeleted)
        assertTrue(repository.cards.value.first().card.isDeleted)
        vm.undoLastChange(); runCurrent()
        assertTrue(repository.cards.value.none { it.card.isDeleted })
        assertEquals(0, vm.uiState.value.undoCount)
    }

    @Test fun `permanent cleanup only happens when exiting edit mode`() = runTest(dispatcher) {
        start(); runCurrent()
        vm.toggleDeleting(); vm.selectCard(10); vm.deleteSelected(); runCurrent()
        assertEquals(0, repository.purges)
        var exited = false
        vm.exit { exited = true }; runCurrent()
        assertTrue(exited)
        assertEquals(1, repository.purges)
        assertTrue(repository.cards.value.none { it.card.id == 10L })
        assertEquals(0, vm.uiState.value.undoCount)
        assertFalse(vm.uiState.value.sessionUnlocked)
    }

    @Test fun `save failure preserves all drafts and cancel cleanup is retryable`() = runTest(dispatcher) {
        start(); runCurrent()
        vm.newContent(false)
        vm.saveEditor(); runCurrent()
        assertNotNull(vm.uiState.value.draft)
        assertTrue(vm.uiState.value.errorMessage!!.contains("nimi"))
        vm.updateDraft { it.withLabel("Valmis") }
        repository.saveFails = true
        vm.saveEditor(); runCurrent()
        assertEquals("Valmis", vm.uiState.value.draft?.label)
        assertEquals(3, repository.cards.value.size)
        vm.addRecording("audio/retry.m4a", 500)
        cleanupFails = true
        vm.cancelEditor(); runCurrent()
        assertNotNull(vm.uiState.value.draft)
        cleanupFails = false
        vm.cancelEditor(); runCurrent()
        assertNull(vm.uiState.value.draft)
        assertTrue(deletedFiles.contains("audio/retry.m4a"))
    }

    @Test fun `failed undo retains snapshot and exit failure does not unlock usage`() = runTest(dispatcher) {
        start(); runCurrent()
        vm.toggleDeleting(); vm.selectCard(10); vm.deleteSelected(); runCurrent()
        repository.restoreFails = true
        vm.undoLastChange(); runCurrent()
        assertEquals(1, vm.uiState.value.undoCount)
        repository.restoreFails = false
        vm.undoLastChange(); runCurrent()
        assertEquals(0, vm.uiState.value.undoCount)
        repository.purgeFails = true
        var exited = false
        vm.exit { exited = true }; runCurrent()
        assertFalse(exited)
        assertTrue(vm.uiState.value.sessionUnlocked)
        assertNotNull(vm.uiState.value.errorMessage)
        repository.purgeFails = false
        vm.exit { exited = true }; runCurrent()
        assertTrue(exited)
    }

    @Test fun `editing ignores hold debounce and overlapping activation delays`() = runTest(dispatcher) {
        repository.settings.value = AppSettings(minPressDurationMs = 5000, doubleTapBlockMs = 5000)
        runCurrent()
        var calls = 0
        repeat(5) { vm.activate { calls++ } }
        assertEquals(5, calls)
        assertFalse(vm.uiState.value.busy)
    }

    @Test fun `background change computes readable saved text color`() = runTest(dispatcher) {
        start(); runCurrent()
        vm.newContent(false)
        vm.updateDraft { it.withLabel("Kontrasti") }
        vm.setBackground(0xFF777777.toInt())
        vm.saveEditor(); runCurrent()
        val card = repository.cards.value.last().card
        val a = Color(card.bgColor).luminance()
        val b = Color(card.textColor).luminance()
        assertTrue((max(a, b) + .05f) / (min(a, b) + .05f) >= 3f)
    }

    @Test fun `save preparation stops recording before collecting drafts`() = runTest(dispatcher) {
        start(); runCurrent()
        vm.newContent(false); vm.updateDraft { it.withLabel("Ääni") }
        vm.saveEditor { vm.addRecording("audio/stopped.m4a", 3456) }; runCurrent()
        assertEquals("audio/stopped.m4a", repository.cards.value.last().card.audioPath)
        assertEquals(3456, repository.cards.value.last().card.audioEndMs)
    }

    @Test fun `card folder and scene borders survive creation background edits and reopening`() = runTest(dispatcher) {
        start(); runCurrent()
        val green = 0xFF2E7D32.toInt()
        val yellow = 0xFFFFF3CD.toInt()
        val white = 0xFFFFFFFF.toInt()

        vm.newContent(false)
        vm.updateDraft { it.withLabel("Reunakortti") }
        vm.setBorder(green)
        vm.setBackground(yellow)
        vm.saveEditor(); runCurrent()
        val cardId = repository.cards.value.last().card.id
        vm.editCards(listOf(cardId)); runCurrent()
        assertEquals(green, vm.uiState.value.drafts.single().card?.borderColor)
        vm.setBackground(white)
        vm.saveEditor(); runCurrent()
        vm.editCards(listOf(cardId)); runCurrent()
        assertEquals(green, vm.uiState.value.drafts.single().card?.borderColor)
        vm.cancelEditor(); runCurrent()

        listOf(false, true).forEach { scene ->
            if (scene) {
                vm.newVsdPage()
                vm.setVsdBackground("icon:home", newlyCreated = false)
            } else vm.newContent(true)
            vm.updateDraft { it.withLabel(if (scene) "Reunatilannekuva" else "Reunakansio") }
            vm.setBorder(green)
            vm.setBackground(yellow)
            vm.saveEditor(); runCurrent()
            val saved = repository.folders.value.last().folder
            assertEquals(if (scene) "VSD" else "GRID", saved.pageType)
            vm.editFolder(saved.id); runCurrent()
            assertEquals(green, vm.uiState.value.drafts.single().folder?.textColor)
            vm.setBackground(white)
            vm.saveEditor(); runCurrent()
            vm.editFolder(saved.id); runCurrent()
            assertEquals(green, vm.uiState.value.drafts.single().folder?.textColor)
            vm.cancelEditor(); runCurrent()
        }
    }

    @Test fun `unused rerecordings and removed imported images are cleaned on exit`() = runTest(dispatcher) {
        start(); runCurrent()
        vm.editCards(listOf(10)); runCurrent()
        vm.addRecording("audio/first.m4a", 1000)
        vm.addRecording("audio/second.m4a", 2000)
        vm.addImages(listOf("images/unused.jpg"))
        vm.updateDraft { it.copy(images = it.images.filterNot { image -> image.imagePath == "images/unused.jpg" }) }
        vm.saveEditor(); runCurrent()
        vm.exit {}; runCurrent()
        assertTrue(deletedFiles.containsAll(listOf("audio/first.m4a", "audio/original.m4a", "images/unused.jpg")))
        assertFalse(deletedFiles.contains("audio/second.m4a"))
    }
}

private class FakeEditRepository : EditRepository {
    override suspend fun moveSelection(
        sourceId: Long,
        destinationId: Long,
        folderIds: Set<Long>,
        cardIds: Set<Long>,
    ): ContentMoveSnapshot {
        val movingFolders = observeChildren(sourceId).first().filter { it.folder.id in folderIds }
        val movingCards = observeFolderCards(sourceId).first().filter { it.card.id in cardIds }
        val newFolderOrder = (observeChildren(destinationId).first() + movingFolders)
            .mapIndexed { index, row -> row.folder.id to index }.toMap()
        val newCardOrder = (observeFolderCards(destinationId).first() + movingCards)
            .mapIndexed { index, row -> row.card.id to index }.toMap()
        moveRows(destinationId, newFolderOrder, newCardOrder)
        return ContentMoveSnapshot(sourceId, destinationId, movingFolders.associate { it.folder.id to it.folder.sortOrder },
            movingCards.associate { it.card.id to it.card.sortOrder })
    }

    override suspend fun undoMove(snapshot: ContentMoveSnapshot) =
        moveRows(snapshot.sourceId, snapshot.folderPositions, snapshot.cardPositions)

    private fun moveRows(parentId: Long, folderOrder: Map<Long, Int>, cardOrder: Map<Long, Int>) {
        folders.update { rows -> rows.map { row -> folderOrder[row.folder.id]?.let {
            row.copy(folder = row.folder.copy(parentId = parentId, sortOrder = it))
        } ?: row } }
        cards.update { rows -> rows.map { row -> cardOrder[row.card.id]?.let {
            row.copy(card = row.card.copy(folderId = parentId, sortOrder = it))
        } ?: row } }
    }

    override fun observeImageReferences() = combine(cards, folders) { cards, folders ->
        cards.flatMap { row -> row.images.map { ImageReference(it.imagePath, row.card.label, row.card.isDeleted) } } +
            folders.flatMap { row -> row.images.map { ImageReference(it.imagePath, row.folder.title, row.folder.isDeleted) } +
                listOfNotNull(row.folder.vsdBgPath?.let { ImageReference(it, row.folder.title, row.folder.isDeleted) }) }
    }
    override suspend fun deleteUnusedLibraryImages(paths: Set<String>, delete: suspend (Set<String>) -> Unit) {
        require(paths.all { it.startsWith("images/") } && paths.intersect(references()).isEmpty())
        delete(paths)
    }
    override suspend fun moveContent(parentId: Long, id: Long, folder: Boolean, delta: Int) {
        persistOrder(parentId, folder) { ContentOrdering.move(it, id, delta) }
    }
    override suspend fun reorderContent(parentId: Long, id: Long, targetId: Long, folder: Boolean) {
        persistOrder(parentId, folder) { ContentOrdering.moveTo(it, id, targetId) }
    }
    private suspend fun persistOrder(parentId: Long, folder: Boolean, order: (List<Long>) -> List<Long>) {
        val ids = if (folder) observeChildren(parentId).first().map { it.folder.id }
            else cards.value.filter { it.card.folderId == parentId && !it.card.isDeleted }
                .sortedWith(compareBy({ it.card.sortOrder }, { it.card.id })).map { it.card.id }
        val positions = order(ids).withIndex().associate { it.value to it.index }
        if (folder) folders.update { rows -> rows.map { row -> positions[row.folder.id]?.let {
            row.copy(folder = row.folder.copy(sortOrder = it))
        } ?: row } }
        else cards.update { rows -> rows.map { row -> positions[row.card.id]?.let {
            row.copy(card = row.card.copy(sortOrder = it))
        } ?: row } }
    }
    val hotspots = MutableStateFlow(emptyList<VsdHotspotEntity>())
    override fun observeHotspots(folderId: Long) = hotspots.map { rows ->
        rows.filter { it.folderId == folderId && !it.isDeleted }.sortedWith(compareBy({ it.scanIndex }, { it.id }))
    }
    override suspend fun saveVsdPage(folder: FolderWithImages, hotspots: List<VsdHotspotEntity>): VsdSaveResult {
        require(!folder.folder.vsdBgPath.isNullOrBlank()) { "Valitse tilannekuvasivun taustakuva." }
        require(hotspots.filterNot { it.isDeleted }.all { it.label.isNotBlank() })
        val before = references()
        val removed = hotspots.filter { it.id > 0 && it.isDeleted }.map { it.id }
        saveContents(emptyList(), listOf(folder))
        val id = folder.folder.id.takeUnless { it == 0L } ?: folders.value.last().folder.id
        val saved = hotspots.filterNot { it.id < 0 && it.isDeleted }.map { row ->
            row.copy(id = row.id.takeIf { it > 0 } ?: nextId++, folderId = id)
        }
        this.hotspots.update { rows -> rows.filterNot { it.folderId == id } + saved }
        return VsdSaveResult(id, before - references(), DeletionSnapshot(hotspotIds = removed))
    }
    override val settings = MutableStateFlow(AppSettings())
    val folders = MutableStateFlow(listOf(
        FolderWithImages(KansioEntity(id = 1, title = "Koti", bgColor = -1, textColor = 0xFF000000.toInt()), emptyList()),
        FolderWithImages(KansioEntity(id = 2, parentId = 1, title = "Ruoka", bgColor = -1, textColor = 0xFF000000.toInt()), emptyList()),
        FolderWithImages(KansioEntity(id = 3, parentId = 2, title = "Alikansio", bgColor = -1, textColor = 0xFF000000.toInt()), emptyList()),
    ))
    val cards = MutableStateFlow(listOf(
        CardWithImages(KuvakorttiEntity(id = 10, folderId = 2, label = "Vesi",
            audioPath = "audio/original.m4a", bgColor = -1, borderColor = 0xFF000000.toInt(), textColor = 0xFF000000.toInt()),
            listOf(KuvaresurssiEntity(id = 1, cardId = 10, imagePath = "icon:water_drop"))),
        CardWithImages(KuvakorttiEntity(id = 11, folderId = 2, label = "Leipä",
            bgColor = -1, borderColor = 0xFF000000.toInt(), textColor = 0xFF000000.toInt()), emptyList()),
        CardWithImages(KuvakorttiEntity(id = 12, folderId = 1, label = "Kyllä", isCoreWord = true,
            bgColor = -1, borderColor = 0xFF000000.toInt(), textColor = 0xFF000000.toInt()), emptyList()),
    ))
    var saveCalls = 0
    var purges = 0
    var saveFails = false
    var restoreFails = false
    var purgeFails = false
    private var nextId = 20L
    override suspend fun initialize() = Unit
    override fun observeChildren(parentId: Long?) = folders.map { rows ->
        rows.filter { !it.folder.isDeleted && it.folder.parentId == parentId }
            .sortedWith(compareBy({ it.folder.sortOrder }, { it.folder.id }))
    }
    override fun observeActiveFolders() = folders.map { rows -> rows.filterNot { it.folder.isDeleted } }
    override fun observeFolder(id: Long) = folders.map { rows -> rows.firstOrNull { it.folder.id == id && !it.folder.isDeleted } }
    override fun observeFolderCards(folderId: Long) = cards.map { rows ->
        rows.filter { it.card.folderId == folderId && !it.card.isDeleted && !it.card.isCoreWord }
            .sortedWith(compareBy({ it.card.sortOrder }, { it.card.id }))
    }
    override fun observeCoreWords() = cards.map { rows -> rows.filter { it.card.isCoreWord && !it.card.isDeleted } }
    override fun observeCard(id: Long) = cards.map { rows -> rows.firstOrNull { it.card.id == id && !it.card.isDeleted } }
    override suspend fun saveContents(cards: List<CardWithImages>, folders: List<FolderWithImages>): Set<String> {
        if (saveFails) throw IOException("Tallennus ei onnistunut.")
        val before = references()
        cards.forEach { row ->
            val id = row.card.id.takeUnless { it == 0L } ?: nextId++
            val saved = row.copy(card = row.card.copy(id = id), images = row.images.map {
                it.copy(cardId = id, folderId = null)
            })
            this.cards.update { existing -> if (row.card.id == 0L) existing + saved
                else existing.map { if (it.card.id == id) saved else it } }
        }
        folders.forEach { row ->
            val id = row.folder.id.takeUnless { it == 0L } ?: nextId++
            val saved = row.copy(folder = row.folder.copy(id = id), images = row.images.map {
                it.copy(folderId = id, cardId = null)
            })
            this.folders.update { existing -> if (row.folder.id == 0L) existing + saved
                else existing.map { if (it.folder.id == id) saved else it } }
        }
        saveCalls++
        return before - references()
    }
    override suspend fun softDeleteSelection(folderIds: Set<Long>, cardIds: Set<Long>): DeletionSnapshot {
        val descendants = folderIds.toMutableSet()
        do {
            val previous = descendants.size
            descendants += folders.value.filter { it.folder.parentId in descendants }.map { it.folder.id }
        } while (previous != descendants.size)
        val f = folders.value.filter { !it.folder.isDeleted && it.folder.id in descendants }.map { it.folder.id }
        val c = cards.value.filter { !it.card.isDeleted && (it.card.id in cardIds || it.card.folderId in descendants) }.map { it.card.id }
        folders.update { rows -> rows.map { if (it.folder.id in f) it.copy(folder = it.folder.copy(isDeleted = true)) else it } }
        cards.update { rows -> rows.map { if (it.card.id in c) it.copy(card = it.card.copy(isDeleted = true)) else it } }
        return DeletionSnapshot(folderIds = f, cardIds = c)
    }
    override suspend fun restore(snapshot: DeletionSnapshot) {
        if (restoreFails) throw IOException("Palautus ei onnistunut.")
        folders.update { rows -> rows.map { if (it.folder.id in snapshot.folderIds) it.copy(folder = it.folder.copy(isDeleted = false)) else it } }
        cards.update { rows -> rows.map { if (it.card.id in snapshot.cardIds) it.copy(card = it.card.copy(isDeleted = false)) else it } }
        hotspots.update { rows -> rows.map { if (it.id in snapshot.hotspotIds) it.copy(isDeleted = false) else it } }
    }
    suspend fun purge() {
        if (purgeFails) throw IOException("Siivous ei onnistunut.")
        cards.update { rows -> rows.filterNot { it.card.isDeleted } }
        folders.update { rows -> rows.filterNot { it.folder.isDeleted } }
        purges++
    }
    private fun references(): Set<String> = (cards.value.flatMap { row -> row.images.map { it.imagePath } +
        listOfNotNull(row.card.audioPath) } + folders.value.flatMap { row -> row.images.map { it.imagePath } +
        listOfNotNull(row.folder.audioPath, row.folder.vsdBgPath) } +
        hotspots.value.mapNotNull { it.audioPath }).filterNot { it.startsWith("icon:") }.toSet()
    override suspend fun unreferencedPaths(candidates: Set<String>) = candidates - references()
}
