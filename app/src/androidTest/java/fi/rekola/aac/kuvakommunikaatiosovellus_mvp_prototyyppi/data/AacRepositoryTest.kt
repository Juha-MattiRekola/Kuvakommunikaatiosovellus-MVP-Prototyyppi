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
        repository = AacRepository(database, SettingsDataStore(preferences))
    }

    @After
    fun tearDown() = runBlocking {
        settingsJob.cancelAndJoin()
        database.close()
        if (settingsFile.exists()) check(settingsFile.delete())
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

    private fun folder(parent: Long, order: Int = 0) = KansioEntity(
        parentId = parent, title = "Testikansio", bgColor = -1, textColor = 0xFF000000.toInt(), sortOrder = order,
    )

    private fun hotspot(folder: Long, scan: Int = 0) = VsdHotspotEntity(
        folderId = folder, label = "Testialue", coordsJson = """{"x":0.1,"y":0.2,"width":0.3,"height":0.4}""",
        scanIndex = scan,
    )
}
