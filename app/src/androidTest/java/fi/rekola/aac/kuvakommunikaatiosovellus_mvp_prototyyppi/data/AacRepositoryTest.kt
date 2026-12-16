package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.SettingsDataStore
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.AppDatabase
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.DatabaseSeeder
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KansioEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KuvaresurssiEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.VsdHotspotEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KuvakorttiEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.CardWithImages
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.FolderWithImages
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.repository.AacRepository
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.repository.BackupContents
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.AppSettings
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.backup.BackupArchiveService
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.media.MediaStorageManager
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AacRepositoryTest {
    private lateinit var database: AppDatabase
    private lateinit var repository: AacRepository
    private lateinit var settingsJob: Job
    private lateinit var settingsFile: File
    private lateinit var settings: SettingsDataStore

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        settingsJob = Job()
        settingsFile = File(context.cacheDir, "${UUID.randomUUID()}.preferences_pb")
        val preferences = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(settingsJob + Dispatchers.IO),
            produceFile = { settingsFile },
        )
        settings = SettingsDataStore(preferences)
        repository = AacRepository(database, settings)
    }

    @After
    fun tearDown() = runBlocking {
        settingsJob.cancelAndJoin()
        database.close()
        if (settingsFile.exists()) check(settingsFile.delete())
    }

    @Test
    fun orderingUsesAtomicDensePositionsAndRejectsOtherParents() = runBlocking {
        repository.initialize()
        val before = repository.observeFolderCards(2).first()
        repository.moveContent(2, before[1].card.id, false, -1)
        val after = repository.observeFolderCards(2).first()
        assertEquals(listOf(before[1].card.id, before[0].card.id) + before.drop(2).map { it.card.id },
            after.map { it.card.id })
        assertEquals(after.indices.toList(), after.map { it.card.sortOrder })
        val children = repository.observeChildren(1).first()
        repository.moveContent(1, children[1].folder.id, true, -1)
        assertEquals(children[1].folder.id, repository.observeChildren(1).first().first().folder.id)
        val reopened = AacRepository(database, settings)
        assertEquals(after, reopened.observeFolderCards(2).first())
        val exported = repository.exportContents()
        assertEquals(after.map { it.card }, exported.cards.filter { it.folderId == 2L }.sortedBy { it.sortOrder })
        try {
            repository.moveContent(3, before[0].card.id, false, 1)
            fail("Väärän kansion kohde siirrettiin.")
        } catch (_: IllegalArgumentException) {
            assertEquals(after, repository.observeFolderCards(2).first())
        }
    }

    @Test
    fun dragOrderingMovesToTargetAtomicallyAndExportsTheSameOrder() = runBlocking {
        repository.initialize()
        val before = repository.observeFolderCards(2).first()
        val source = before.first().card.id
        val target = before.last().card.id
        repository.reorderContent(2, source, target, false)
        val expected = before.drop(1).map { it.card.id } + source
        val saved = repository.observeFolderCards(2).first()
        assertEquals(expected, saved.map { it.card.id })
        assertEquals(saved.indices.toList(), saved.map { it.card.sortOrder })
        assertEquals(expected, repository.exportContents().cards.filter { it.folderId == 2L }
            .sortedBy { it.sortOrder }.map { it.id })
        val snapshot = repository.exportContents()
        try {
            repository.reorderContent(2, source, Long.MAX_VALUE, false)
            fail("Puuttuva kohde hyväksyttiin.")
        } catch (_: IllegalArgumentException) {
            assertEquals(snapshot, repository.exportContents())
        }
        val folders = repository.observeChildren(1).first()
        repository.reorderContent(1, folders.last().folder.id, folders.first().folder.id, true)
        assertEquals(folders.last().folder.id, repository.observeChildren(1).first().first().folder.id)
    }

    @Test
    fun mixedMovePreservesMediaSubtreesAndSourceOrderAcrossDestinationsAndUndo() = runBlocking {
        repository.initialize()
        val source = 2L
        val destination = 3L
        val existingFolder = repository.insertFolder(folder(destination, Int.MAX_VALUE))
        val ordinary = repository.insertFolder(folder(source, 8))
        val scene = repository.insertFolder(folder(source, -2).copy(pageType = "VSD", vsdBgPath = "images/scene.jpg"))
        val descendant = repository.insertFolder(folder(ordinary))
        repository.insertHotspot(hotspot(scene).copy(targetId = descendant))
        val movingCards = repository.observeFolderCards(source).first().take(2)
        val movingCardIds = movingCards.map { it.card.id }.reversed().toSet()
        val destinationCards = repository.observeFolderCards(destination).first()
        val rootCards = database.kuvakorttiDao().orderedCards(1)
        val rootFolders = repository.observeChildren(1).first()
        val before = repository.exportContents()

        val firstMove = repository.moveSelection(source, destination, setOf(ordinary, scene), movingCardIds)
        val movedFolders = repository.observeChildren(destination).first().map { it.folder }
        assertEquals(listOf(existingFolder, scene, ordinary), movedFolders.map { it.id })
        assertEquals(listOf(0, 1, 2), movedFolders.map { it.sortOrder })
        assertTrue(movedFolders.all { it.parentId == destination })
        val movedCards = repository.observeFolderCards(destination).first().map { it.card }
        assertEquals((destinationCards + movingCards).map { it.card.id }, movedCards.map { it.id })
        assertEquals(movedCards.indices.toList(), movedCards.map { it.sortOrder })
        assertTrue(movedCards.all { it.folderId == destination })
        assertTrue(repository.observeChildren(source).first().isEmpty())
        assertTrue(repository.observeFolderCards(source).first().none { it.card.id in movingCardIds })

        val secondMove = repository.moveSelection(destination, 1, setOf(ordinary, scene), movingCardIds)
        val foldersAtRoot = repository.observeChildren(1).first().map { it.folder }
        val cardsAtRoot = database.kuvakorttiDao().orderedCards(1)
        assertEquals(rootFolders.map { it.folder.id } + listOf(scene, ordinary), foldersAtRoot.map { it.id })
        assertEquals(foldersAtRoot.indices.toList(), foldersAtRoot.map { it.sortOrder })
        assertEquals(rootCards.map { it.id } + movingCards.map { it.card.id }, cardsAtRoot.map { it.id })
        assertEquals(cardsAtRoot.indices.toList(), cardsAtRoot.map { it.sortOrder })
        assertEquals(1L, repository.observeFolder(scene).first()!!.folder.parentId)
        assertEquals(1L, repository.observeCard(movingCards.first().card.id).first()!!.card.folderId)
        assertEquals(ordinary, repository.observeFolder(descendant).first()!!.folder.parentId)
        val after = repository.exportContents()
        assertEquals(before.hotspots, after.hotspots)
        assertEquals(before.images, after.images)
        assertEquals("images/scene.jpg", repository.observeFolder(scene).first()!!.folder.vsdBgPath)

        repository.undoMove(secondMove)
        assertEquals(movedFolders, repository.observeChildren(destination).first().map { it.folder })
        assertEquals(movedCards, repository.observeFolderCards(destination).first().map { it.card })
        repository.undoMove(firstMove)
        assertEquals(listOf(scene to -2, ordinary to 8), repository.observeChildren(source).first()
            .map { it.folder.id to it.folder.sortOrder })
        assertEquals(movingCards, repository.observeFolderCards(source).first().take(2))
        assertEquals(before, repository.exportContents())
    }

    @Test
    fun invalidMixedMovesAreAtomicAndVsdAcceptsOnlyCards() = runBlocking {
        repository.initialize()
        val selected = repository.insertFolder(folder(2))
        val descendant = repository.insertFolder(folder(selected))
        val scene = repository.insertFolder(folder(3).copy(pageType = "VSD", vsdBgPath = "images/scene.jpg"))
        val deleted = repository.insertFolder(folder(3))
        repository.softDeleteFolder(deleted)
        val cardId = repository.observeFolderCards(2).first().first().card.id
        val before = repository.exportContents()
        suspend fun assertRejected(source: Long, destination: Long, selectedFolders: Set<Long>, selectedCards: Set<Long>) {
            try {
                repository.moveSelection(source, destination, selectedFolders, selectedCards)
                fail("Virheellinen siirto hyväksyttiin.")
            } catch (_: IllegalArgumentException) {
                assertEquals(before, repository.exportContents())
            }
        }

        assertRejected(2, selected, setOf(selected), setOf(cardId))
        assertRejected(2, descendant, setOf(selected), setOf(cardId))
        assertRejected(2, scene, setOf(selected), setOf(cardId))
        assertRejected(2, deleted, setOf(selected), setOf(cardId))
        assertRejected(2, 3, setOf(selected), setOf(cardId, Long.MAX_VALUE))
        assertRejected(2, 3, setOf(1), emptySet())
        assertRejected(2, 2, emptySet(), setOf(cardId))

        val snapshot = repository.moveSelection(2, scene, emptySet(), setOf(cardId))
        assertEquals(listOf(cardId to 0), repository.observeFolderCards(scene).first().map { it.card.id to it.card.sortOrder })
        repository.undoMove(snapshot)
        assertEquals(before, repository.exportContents())
    }

    @Test
    fun libraryDeletionProtectsSharedAndUndoableImagesAndVsdBackgrounds() = runBlocking {
        repository.initialize()
        val path = "images/library-shared.jpg"
        repository.insertImage(KuvaresurssiEntity(cardId = 6, imagePath = path))
        repository.insertImage(KuvaresurssiEntity(cardId = 7, imagePath = path))
        val scene = repository.insertFolder(folder(parent = 1).copy(pageType = "VSD", vsdBgPath = path))
        val refs = repository.observeImageReferences().first().filter { it.imagePath == path }
        assertEquals(3, refs.size)
        val deleted = mutableSetOf<String>()
        suspend fun assertProtected() {
            try {
                repository.deleteUnusedLibraryImages(setOf(path)) { deleted += it }
                fail("Käytössä oleva kuva poistettiin.")
            } catch (_: IllegalArgumentException) { assertTrue(deleted.isEmpty()) }
        }
        assertProtected()
        repository.softDeleteSelection(setOf(scene), setOf(6, 7))
        assertProtected()
        repository.purgeDeleted()
        repository.deleteUnusedLibraryImages(setOf(path)) { deleted += it }
        assertEquals(setOf(path), deleted)
    }

    @Test
    fun coreLimitAllowsSixAndAtomicExchangeButRejectsSeventh() = runBlocking {
        repository.initialize()
        val template = repository.observeCoreWords().first().first().card.copy(id = 0)
        while (repository.observeCoreWords().first().size < 6) repository.insertCard(template)
        assertEquals(6, repository.observeCoreWords().first().size)
        try {
            repository.insertCard(template)
            fail("Seitsemäs ydinsana tallennettiin.")
        } catch (_: IllegalArgumentException) {
            assertEquals(6, repository.observeCoreWords().first().size)
        }
        val old = repository.observeCoreWords().first().first()
        repository.saveContents(listOf(CardWithImages(template.copy(label = "Uusi"), emptyList()),
            old.copy(card = old.card.copy(isCoreWord = false))), emptyList())
        assertEquals(6, repository.observeCoreWords().first().size)
        assertFalse(repository.observeCard(old.card.id).first()!!.card.isCoreWord)
        try {
            repository.updateCard(old.card)
            fail("Seitsemäs ydinsana kiinnitettiin.")
        } catch (_: IllegalArgumentException) {
            assertFalse(repository.observeCard(old.card.id).first()!!.card.isCoreWord)
        }
    }

    @Test
    fun vsdPageAndHotspotsAreAtomicOrderedAndUndoable() = runBlocking {
        val scene = FolderWithImages(folder(parent = 1).copy(pageType = "VSD", vsdBgPath = "images/scene.jpg"), emptyList())
        val result = repository.saveVsdPage(scene, listOf(
            hotspot(0).copy(id = -1, label = "Ensimmäinen", shapeType = "RECTANGLE"),
            hotspot(0).copy(id = -2, label = "Toinen", shapeType = "CIRCLE",
                coordsJson = """{"cx":0.5,"cy":0.5,"radius":0.2}""", scanIndex = 1),
        ))
        val savedFolder = repository.observeFolder(result.folderId).first()!!
        val saved = repository.observeHotspots(result.folderId).first()
        assertEquals(listOf("Ensimmäinen", "Toinen"), saved.map { it.label })
        assertTrue(saved.all { it.folderId == result.folderId && it.id > 0 })
        try {
            repository.saveVsdPage(savedFolder.copy(folder = savedFolder.folder.copy(title = "Ei tallennu")),
                listOf(saved[0].copy(label = "Ei tallennu"), saved[1].copy(targetId = 999999)))
            fail("Virheellinen kohdekansio hyväksyttiin.")
        } catch (_: IllegalArgumentException) {
            assertEquals(savedFolder, repository.observeFolder(result.folderId).first())
            assertEquals(saved, repository.observeHotspots(result.folderId).first())
        }
        repository.reorderHotspots(result.folderId, saved.reversed().map { it.id })
        val reordered = repository.observeHotspots(result.folderId).first()
        assertEquals(saved.reversed().map { it.id }, reordered.map { it.id })
        val deletion = repository.saveVsdPage(savedFolder, reordered.mapIndexed { i, row ->
            if (i == 0) row.copy(label = "Muokattu ennen poistoa", isDeleted = true) else row
        }).deletion
        assertEquals(1, repository.observeHotspots(result.folderId).first().size)
        repository.restore(deletion)
        assertEquals(2, repository.observeHotspots(result.folderId).first().size)
        assertEquals("Muokattu ennen poistoa", repository.observeHotspots(result.folderId).first().first().label)
    }

    @Test
    fun purgingVsdMediaPreservesEverySharedReference() = runBlocking {
        val first = repository.insertFolder(folder(parent = 1).copy(pageType = "VSD", vsdBgPath = "images/shared-scene.jpg"))
        val second = repository.insertFolder(folder(parent = 1).copy(pageType = "VSD", vsdBgPath = "images/shared-scene.jpg"))
        repository.insertHotspot(hotspot(first).copy(audioPath = "audio/shared-hotspot.m4a"))
        repository.insertHotspot(hotspot(first).copy(audioPath = "audio/unique-hotspot.m4a"))
        repository.insertHotspot(hotspot(second).copy(audioPath = "audio/shared-hotspot.m4a"))
        repository.softDeleteFolder(first)
        assertEquals(setOf("audio/unique-hotspot.m4a"), repository.purgeDeleted())
        repository.softDeleteFolder(second)
        assertEquals(setOf("images/shared-scene.jpg", "audio/shared-hotspot.m4a"), repository.purgeDeleted())
    }

    @Test
    fun editBatchSavesNewOwnersAndRollsBackEveryChangeOnInvalidCard() = runBlocking {
        repository.initialize()
        val original = repository.observeCard(6).first()!!
        val invalid = original.copy(card = original.card.copy(id = 0, folderId = 999999, label = "Virhe"))
        try {
            repository.saveContents(listOf(original.copy(card = original.card.copy(label = "Ei saa tallentua")), invalid), emptyList())
            fail("Virheellinen erä hyväksyttiin.")
        } catch (_: IllegalArgumentException) {
            assertEquals(original, repository.observeCard(6).first())
        }
        val newCard = KuvakorttiEntity(folderId = 2, label = "Uusi", bgColor = -1,
            borderColor = 0xFF000000.toInt(), textColor = 0xFF000000.toInt())
        repository.saveContents(listOf(CardWithImages(newCard,
            listOf(KuvaresurssiEntity(cardId = 0, imagePath = "images/new.jpg")))),
            listOf(FolderWithImages(folder(2), listOf(KuvaresurssiEntity(folderId = 0, imagePath = "icon:home")))))
        val saved = repository.observeFolderCards(2).first().first { it.card.label == "Uusi" }
        assertEquals(saved.card.id, saved.images.single().cardId)
        assertNull(saved.images.single().folderId)
        val savedFolder = repository.observeChildren(2).first().single()
        assertEquals(savedFolder.folder.id, savedFolder.images.single().folderId)
    }

    @Test
    fun imageReplacementPreservesSharedMediaAndReturnsOnlyUnusedPaths() = runBlocking {
        repository.initialize()
        val original = repository.observeCard(6).first()!!
        repository.updateCard(original.card.copy(audioPath = "audio/old.m4a"))
        repository.updateCard(repository.observeCard(7).first()!!.card.copy(audioPath = "audio/shared.m4a"))
        val changed = repository.observeCard(6).first()!!.copy(
            card = original.card.copy(audioPath = "audio/shared.m4a"),
            images = listOf(KuvaresurssiEntity(cardId = 6, imagePath = "images/replaced.jpg", scale = 2f, offsetX = .4f)),
        )
        assertEquals(setOf("audio/old.m4a"), repository.saveContents(listOf(changed), emptyList()))
        assertEquals(2f, repository.observeCard(6).first()!!.images.single().scale)
        assertEquals(.4f, repository.observeCard(6).first()!!.images.single().offsetX)
        assertEquals(setOf("audio/unused.m4a"), repository.unreferencedPaths(setOf("audio/shared.m4a", "audio/unused.m4a")))
        assertTrue(repository.saveContents(listOf(changed), emptyList()).isEmpty())
    }

    @Test
    fun overlappingSelectionDeletesSubtreeOnceAndRestoresEntireBatch() = runBlocking {
        repository.initialize()
        val child = repository.insertFolder(folder(2))
        val snapshot = repository.softDeleteSelection(setOf(child, 2), setOf(6, 7))
        assertEquals(setOf(2L, child), snapshot.folderIds.toSet())
        assertEquals(5, snapshot.cardIds.size)
        assertEquals(snapshot.cardIds.distinct(), snapshot.cardIds)
        assertNull(repository.observeFolder(2).first())
        repository.restore(snapshot)
        assertEquals(5, repository.observeFolderCards(2).first().size)
        assertEquals(child, repository.observeChildren(2).first().single().folder.id)
    }

    @Test
    fun concurrentSeedersAreIdempotentAndFirstEmissionIsReady() = runBlocking {
        List(12) { async(Dispatchers.IO) { DatabaseSeeder(database).ensureSeeded() } }.awaitAll()
        assertEquals(5, database.kansioDao().count())
        assertEquals(5, repository.observeCoreWords().first().size)
        assertEquals(4, repository.observeChildren(1).first().size)
        assertEquals(5, repository.observeFolderCards(2).first().size)
        assertTrue(repository.observeFolderCards(1).first().isEmpty())
        assertEquals(1L, repository.observeChildren(null).first().single().folder.id)
        repeat(3) { repository.initialize() }
        assertEquals(5, database.kansioDao().count())
    }

    @Test
    fun firstRepositoryReadSeedsWithoutStartupJob() = runBlocking {
        val folders = repository.observeActiveFolders().first()
        assertEquals(5, folders.size)
        assertTrue(folders.all { it.images.size == 1 })
        assertEquals(5, repository.observeCoreWords().first().size)
    }

    @Test
    fun listsUseStableOrderingAndHideDeletedRows() = runBlocking {
        repository.initialize()
        val first = repository.insertFolder(folder(parent = 1, order = -1))
        val second = repository.insertFolder(folder(parent = 1, order = -1))
        assertEquals(listOf(first, second), repository.observeChildren(1).first().take(2).map { it.folder.id })
        repository.softDeleteFolder(first)
        assertEquals(second, repository.observeChildren(1).first().first().folder.id)
        val imageLast = repository.insertImage(KuvaresurssiEntity(cardId = 6, imagePath = "icon:home", sortOrder = 8))
        val imageFirst = repository.insertImage(KuvaresurssiEntity(cardId = 6, imagePath = "icon:check", sortOrder = -1))
        val imageMiddle = repository.insertImage(KuvaresurssiEntity(cardId = 6, imagePath = "icon:close", sortOrder = -1))
        assertEquals(
            listOf(imageFirst, imageMiddle, 11L, imageLast),
            repository.observeCard(6).first()!!.images.map { it.id },
        )
        val last = repository.insertHotspot(hotspot(folder = 2, scan = 9))
        val earlier = repository.insertHotspot(hotspot(folder = 2, scan = 1))
        val tied = repository.insertHotspot(hotspot(folder = 2, scan = 1))
        assertEquals(listOf(earlier, tied, last), repository.observeHotspots(2).first().map { it.id })
        val removed = repository.softDeleteHotspot(earlier)
        assertEquals(listOf(tied, last), repository.observeHotspots(2).first().map { it.id })
        repository.restore(removed)
        assertEquals(listOf(earlier, tied, last), repository.observeHotspots(2).first().map { it.id })
    }

    @Test
    fun folderUndoRestoresSubtreeButNotPreviouslyDeletedCards() = runBlocking {
        repository.initialize()
        val nested = repository.insertFolder(folder(parent = 2))
        val hotspot = repository.insertHotspot(hotspot(folder = nested))
        val cardDeletion = repository.softDeleteCard(6)
        val folderDeletion = repository.softDeleteFolder(2)
        assertNull(repository.observeFolder(nested).first())
        assertTrue(repository.observeFolderCards(2).first().isEmpty())
        assertTrue(repository.observeHotspots(nested).first().isEmpty())
        assertTrue(repository.observeFolderImages(2).first().isEmpty())
        assertTrue(repository.observeCardImages(7).first().isEmpty())
        repository.restore(folderDeletion)
        assertFalse(repository.observeActiveFolders().first().none { it.folder.id == nested })
        assertEquals(4, repository.observeFolderCards(2).first().size)
        assertEquals(hotspot, repository.observeHotspots(nested).first().single().id)
        repository.restore(cardDeletion)
        assertEquals(5, repository.observeFolderCards(2).first().size)
    }

    @Test
    fun purgeCascadesAndReturnsOnlyUnreferencedMediaPaths() = runBlocking {
        repository.initialize()
        val folder = database.kansioDao().getById(2)!!
        repository.updateFolder(folder.copy(audioPath = "audio/folder.ogg", vsdBgPath = "images/scene.jpg"))
        repository.updateImage(database.kuvaresurssiDao().getById(2)!!.copy(imagePath = "images/folder.jpg"))
        repository.updateCard(database.kuvakorttiDao().getById(6)!!.copy(audioPath = "audio/shared.ogg"))
        repository.updateCard(database.kuvakorttiDao().getById(7)!!.copy(audioPath = "audio/card.ogg"))
        repository.updateCard(database.kuvakorttiDao().getById(11)!!.copy(audioPath = "audio/shared.ogg"))
        repository.insertHotspot(hotspot(folder = 2).copy(audioPath = "audio/hotspot.ogg"))
        val link = repository.insertHotspot(hotspot(folder = 3).copy(targetId = 2))
        repository.softDeleteFolder(2)
        assertTrue(database.kuvaresurssiDao().getById(2) != null)
        assertEquals(
            setOf("audio/folder.ogg", "images/scene.jpg", "images/folder.jpg", "audio/card.ogg", "audio/hotspot.ogg"),
            repository.purgeDeleted(),
        )
        assertNull(database.kansioDao().getById(2))
        assertNull(database.kuvakorttiDao().getById(6))
        assertNull(database.kuvaresurssiDao().getById(2))
        assertNull(database.vsdHotspotDao().getById(link)!!.targetId)
        assertTrue(database.kuvaresurssiDao().referencedMediaPaths().contains("audio/shared.ogg"))
        assertTrue(repository.purgeDeleted().isEmpty())
    }

    @Test
    fun hardDeletesCascadeAndFolderCyclesAreRejected() = runBlocking {
        repository.initialize()
        val nested = repository.insertFolder(folder(parent = 2))
        try {
            repository.updateFolder(database.kansioDao().getById(2)!!.copy(parentId = nested))
            fail("Kansiosykli hyväksyttiin.")
        } catch (_: IllegalArgumentException) {
            assertEquals(1L, database.kansioDao().getById(2)!!.parentId)
        }
        assertTrue(repository.deleteFolder(2).isEmpty())
        assertNull(database.kansioDao().getById(nested))
        assertNull(database.kuvakorttiDao().getById(6))
        assertNull(database.kuvaresurssiDao().getById(2))
    }

    @Test
    fun archiveRoundTripReplacesRealRoomTablesSettingsAndMedia() = runBlocking {
        repository.initialize()
        val nested = repository.insertFolder(folder(2))
        val deep = repository.insertFolder(folder(nested))
        repository.updateFolder(database.kansioDao().getById(deep)!!.copy(
            pageType = "VSD", vsdBgPath = "images/scene.jpg", audioPath = "audio/folder.m4a"))
        repository.updateCard(database.kuvakorttiDao().getById(6)!!.copy(audioPath = "audio/card.m4a"))
        repository.insertImage(KuvaresurssiEntity(cardId = 6, imagePath = "images/card.jpg", scale = 1.5f))
        repository.insertHotspot(hotspot(deep).copy(targetId = nested, audioPath = "audio/hotspot.m4a"))
        repository.softDeleteCard(7)
        val expected = repository.exportContents()
        assertFalse(expected.cards.any { it.id == 7L })
        assertFalse(expected.images.any { it.cardId == 7L })
        val savedSettings = AppSettings(portraitColumns = 4, editPinCode = "5678")
        settings.update { savedSettings }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val temporary = File(context.cacheDir, "backup_test_${UUID.randomUUID()}")
        check(temporary.mkdir())
        val storage = MediaStorageManager(File(temporary, "media"))
        try {
            expected.mediaPaths.forEach {
                storage.resolve(it).apply { parentFile!!.mkdirs(); writeText("media:$it") }
            }
            val service = BackupArchiveService(repository, settings, storage, File(temporary, "work"))
            val archive = ByteArrayOutputStream().also { service.exportArchive(it) }.toByteArray()
            repository.replaceContents(BackupContents(emptyList(), emptyList(), emptyList(), emptyList())) {}
            settings.update { AppSettings() }
            storage.deleteFiles(expected.mediaPaths)
            service.restoreArchive(ByteArrayInputStream(archive))
            val restored = repository.exportContents()
            val reverse = restored.mediaPaths.associateWith { path ->
                expected.mediaPaths.single { storage.resolve(path).readText() == "media:$it" }
            }
            val normalized = restored.mapMedia(reverse)
            assertEquals(expected.folders.sortedBy { it.id }, normalized.folders.sortedBy { it.id })
            assertEquals(expected.cards, normalized.cards)
            assertEquals(expected.images, normalized.images)
            assertEquals(expected.hotspots, normalized.hotspots)
            assertEquals(savedSettings, settings.settings.first())
        } finally {
            check(temporary.deleteRecursively())
        }
    }

    @Test
    fun replacementOrdersParentsBeforeChildrenAndRollsBackOnFailure() = runBlocking {
        repository.initialize()
        val child = repository.insertFolder(folder(2))
        repository.insertFolder(folder(child))
        val original = repository.exportContents()
        val reversed = original.copy(folders = original.folders.reversed())
        repository.replaceContents(reversed) {}
        assertEquals(original, repository.exportContents())
        try {
            repository.replaceContents(original.copy(cards = emptyList(),
                images = original.images.filter { it.cardId == null })) {
                throw IOException("Asetusten tallentaminen epäonnistui.")
            }
            fail("Virheellisen erän muutokset tallennettiin.")
        } catch (_: IOException) {
            assertEquals(original, repository.exportContents())
        }
    }

    @Test
    fun replacingVeryDeepTreeDoesNotExceedSqliteCascadeDepth() = runBlocking {
        repository.initialize()
        val original = repository.exportContents()
        val deepTree = BackupContents((1L..1500L).map {
            KansioEntity(it, if (it == 1L) null else it - 1, "Kansio $it", bgColor = -1, textColor = -2)
        }.reversed(), emptyList(), emptyList(), emptyList())
        repository.replaceContents(deepTree) {}
        assertEquals(1500, repository.exportContents().folders.size)
        repository.replaceContents(original) {}
        assertEquals(original, repository.exportContents())
    }

    private fun folder(parent: Long, order: Int = 0) = KansioEntity(
        parentId = parent, title = "Testikansio", bgColor = -1, textColor = 0xFF000000.toInt(), sortOrder = order,
    )

    private fun hotspot(folder: Long, scan: Int = 0) = VsdHotspotEntity(
        folderId = folder, label = "Testialue", coordsJson = """{"x":0.1,"y":0.2,"width":0.3,"height":0.4}""",
        scanIndex = scan,
    )
}
