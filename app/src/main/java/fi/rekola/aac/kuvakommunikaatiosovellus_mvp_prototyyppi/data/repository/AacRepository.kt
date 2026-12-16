package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.repository

import androidx.room.withTransaction
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.AppSettings
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.SettingsDataStore
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.AppDatabase
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.DatabaseSeeder
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.StarterVocabulary
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KansioEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KuvakorttiEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KuvaresurssiEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.VsdHotspotEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.CardWithImages
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.FolderWithImages
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.VsdGeometry
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.WordFormsParser
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.ContentOrdering

/** Säilytä poistot muokkausistunnon pinossa ja palauta ne käänteisessä järjestyksessä. */
data class DeletionSnapshot(
    val folderIds: List<Long> = emptyList(),
    val cardIds: List<Long> = emptyList(),
    val hotspotIds: List<Long> = emptyList(),
)

/**
 * UI käyttää vain tätä rajapintaa: Room on sisältöjen ja DataStore asetusten totuuslähde.
 * Sisältövirrat odottavat esitäytön valmistumista ennen ensimmäistä arvoaan.
 */
class AacRepository(
    private val database: AppDatabase,
    private val settingsDataStore: SettingsDataStore,
    private val seeder: DatabaseSeeder = DatabaseSeeder(database),
) : EditRepository, BackupRepository {
    private val folders = database.kansioDao()
    private val cards = database.kuvakorttiDao()
    private val images = database.kuvaresurssiDao()
    private val hotspots = database.vsdHotspotDao()

    override val settings: Flow<AppSettings> = settingsDataStore.settings

    override fun observeImageReferences() = seededFlow { images.observeImageReferences() }

    override suspend fun moveContent(parentId: Long, id: Long, folder: Boolean, delta: Int) =
        persistOrder(parentId, folder) { ContentOrdering.move(it, id, delta) }

    override suspend fun reorderContent(parentId: Long, id: Long, targetId: Long, folder: Boolean) =
        persistOrder(parentId, folder) { ContentOrdering.moveTo(it, id, targetId) }

    private suspend fun persistOrder(parentId: Long, folder: Boolean, order: (List<Long>) -> List<Long>) = transaction {
        requireActiveFolder(parentId)
        val ids = if (folder) folders.orderedChildren(parentId).map { it.id }
            else cards.orderedCards(parentId).map { it.id }
        order(ids).forEachIndexed { index, itemId ->
            val changed = if (folder) folders.updateSortOrder(itemId, index) else cards.updateSortOrder(itemId, index)
            check(changed == 1) { "Järjestyksen tallentaminen epäonnistui." }
        }
    }

    override suspend fun moveSelection(
        sourceId: Long,
        destinationId: Long,
        folderIds: Set<Long>,
        cardIds: Set<Long>,
    ): ContentMoveSnapshot = transaction {
        require(folderIds.isNotEmpty() || cardIds.isNotEmpty()) { "Valitse siirrettävät kohteet." }
        require(sourceId != destinationId) { "Valitse toinen kansio." }
        require(StarterVocabulary.ROOT_ID !in folderIds) { "Aloitussivua ei voi siirtää." }
        requireMovePath(sourceId)
        val destination = requireMovePath(destinationId, folderIds)
        require(destination.pageType == "GRID" || (destination.pageType == "VSD" && folderIds.isEmpty())) {
            "Tilannekuvasivulle voi siirtää vain kuvakortteja."
        }

        val movingFolders = if (folderIds.isEmpty()) emptyList() else
            folders.orderedChildren(sourceId).filter { it.id in folderIds }
        val movingCards = if (cardIds.isEmpty()) emptyList() else
            cards.orderedCards(sourceId).filter { it.id in cardIds }
        require(movingFolders.size == folderIds.size && movingCards.size == cardIds.size) {
            "Kaikki valitut kohteet eivät enää ole tässä kansiossa."
        }

        val destinationFolders = if (movingFolders.isEmpty()) emptyList() else folders.orderedChildren(destinationId)
        val destinationCards = if (movingCards.isEmpty()) emptyList() else cards.orderedCards(destinationId)
        (destinationFolders + movingFolders).forEachIndexed { index, row ->
            if (row.parentId != destinationId || row.sortOrder != index) {
                check(folders.update(row.copy(parentId = destinationId, sortOrder = index)) == 1)
            }
        }
        (destinationCards + movingCards).forEachIndexed { index, row ->
            if (row.folderId != destinationId || row.sortOrder != index) {
                check(cards.update(row.copy(folderId = destinationId, sortOrder = index)) == 1)
            }
        }
        ContentMoveSnapshot(sourceId, destinationId, movingFolders.associate { it.id to it.sortOrder },
            movingCards.associate { it.id to it.sortOrder },
            destinationFolders.map { it.id to it.sortOrder }, destinationCards.map { it.id to it.sortOrder })
    }

    override suspend fun undoMove(snapshot: ContentMoveSnapshot) = transaction {
        requireMovePath(snapshot.sourceId, snapshot.folderPositions.keys)
        requireMovePath(snapshot.destinationId)
        val movedFolders = snapshot.folderPositions.map { (id, order) ->
            val row = folders.getById(id)
            require(row != null && !row.isDeleted && row.parentId == snapshot.destinationId) {
                "Siirretty kansio ei enää ole kohdekansiossa."
            }
            row.copy(parentId = snapshot.sourceId, sortOrder = order)
        }
        val movedCards = snapshot.cardPositions.map { (id, order) ->
            val row = cards.getById(id)
            require(row != null && !row.isDeleted && row.folderId == snapshot.destinationId) {
                "Siirretty kuvakortti ei enää ole kohdekansiossa."
            }
            row.copy(folderId = snapshot.sourceId, sortOrder = order)
        }
        // Palauta myös ennen siirtoa mahdollinen alikansio VSD-hybridisivulle.
        movedFolders.forEach { check(folders.update(it) == 1) }
        movedCards.forEach { check(cards.update(it) == 1) }
        // Palauta kohdekansion vanhat järjestysluvut vain, jos jäljelle jäänyttä ryhmää ei ole muutettu.
        restoreMoveOrder(snapshot.previousDestinationFolders,
            { folders.orderedChildren(snapshot.destinationId).map { it.id to it.sortOrder } }, folders::updateSortOrder)
        restoreMoveOrder(snapshot.previousDestinationCards,
            { cards.orderedCards(snapshot.destinationId).map { it.id to it.sortOrder } }, cards::updateSortOrder)
    }

    private suspend fun restoreMoveOrder(
        previous: List<Pair<Long, Int>>,
        readCurrent: suspend () -> List<Pair<Long, Int>>,
        update: suspend (Long, Int) -> Int,
    ) {
        if (previous.indices.all { previous[it].second == it }) return
        if (readCurrent() != previous.mapIndexed { index, (id, _) -> id to index }) return
        previous.forEachIndexed { index, (id, order) -> if (index != order) check(update(id, order) == 1) }
    }

    private suspend fun requireMovePath(id: Long, forbiddenIds: Set<Long> = emptySet()): KansioEntity {
        val destination = requireNotNull(folders.getById(id)) { "Kansiota ei löydy." }
        val visited = mutableSetOf<Long>()
        var current = destination
        while (true) {
            require(current.id !in forbiddenIds) { "Kansiota ei voi siirtää itseensä tai omaan alikansioonsa." }
            require(!current.isDeleted && visited.add(current.id)) { "Kansion polku ei ole käytettävissä." }
            if (current.id == StarterVocabulary.ROOT_ID && current.parentId == null) return destination
            val parentId = current.parentId
            current = requireNotNull(parentId?.let { folders.getById(it) }) { "Kansion polku ei ole käytettävissä." }
        }
    }

    override suspend fun deleteUnusedLibraryImages(paths: Set<String>, delete: suspend (Set<String>) -> Unit) = transaction {
        require(paths.isNotEmpty() && paths.all { it.startsWith("images/") }) { "Valitse kirjastosta poistettavat kuvat." }
        require(paths.intersect(images.referencedMediaPaths().toSet()).isEmpty()) {
            "Kuva on käytössä tai sen poiston voi vielä kumota. Poista kuva ensin käyttökohteista ja päätä muokkausistunto."
        }
        // Viitteiden tarkistus ja poisto estävät rinnakkaisen Room-tallennuksen väliintulon.
        delete(paths)
    }

    override suspend fun initialize() = seeder.ensureSeeded()

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) = settingsDataStore.update(transform)

    override suspend fun exportContents(): BackupContents = transaction {
        val activeFolders = folders.exportActive()
        val ids = activeFolders.map { it.id }.toSet()
        BackupContents(activeFolders, cards.exportActive(), images.exportActive(),
            hotspots.exportActive().map { it.copy(targetId = it.targetId?.takeIf(ids::contains)) })
    }

    override suspend fun replaceContents(contents: BackupContents, beforeCommit: suspend () -> Unit) {
        require(contents.cards.count { it.isCoreWord && !it.isDeleted } <= CoreWordPolicy.LIMIT) {
            CoreWordPolicy.LIMIT_MESSAGE
        }
        val orderedFolders = contents.parentFirstFolders()
        transaction {
            hotspots.deleteAll()
            images.deleteAll()
            cards.deleteAll()
            // Katkaise vanhan puun linkit saman transaktion sisällä, jotta SQLite ei
            // joudu tekemään syvän puun kaskadipoistoa rekursiivisilla laukaisimilla.
            folders.detachParents()
            folders.deleteAll()
            orderedFolders.forEach { folders.insert(it) }
            contents.cards.forEach { cards.insert(it) }
            contents.images.forEach { images.insert(it) }
            contents.hotspots.forEach { hotspots.insert(it) }
            beforeCommit()
        }
    }

    override fun observeChildren(parentId: Long?): Flow<List<FolderWithImages>> = seededFlow {
        folders.observeChildren(parentId).map { rows -> rows.map { it.copy(images = it.sortedImages) } }
    }

    override fun observeActiveFolders(): Flow<List<FolderWithImages>> = seededFlow {
        folders.observeActive().map { rows -> rows.map { it.copy(images = it.sortedImages) } }
    }

    override fun observeFolder(id: Long): Flow<FolderWithImages?> = seededFlow {
        folders.observeById(id).map { it?.copy(images = it.sortedImages) }
    }

    /** Ydinsanat kuuluvat juurikansioon, mutta näkyvät vain observeCoreWords-virran palkissa. */
    override fun observeFolderCards(folderId: Long): Flow<List<CardWithImages>> = seededFlow {
        cards.observeFolderCards(folderId).map { rows -> rows.map { it.copy(images = it.sortedImages) } }
    }

    override fun observeCoreWords(): Flow<List<CardWithImages>> = seededFlow {
        cards.observeCoreWords().map { rows -> rows.map { it.copy(images = it.sortedImages) } }
    }

    override fun observeCard(id: Long): Flow<CardWithImages?> = seededFlow {
        cards.observeById(id).map { it?.copy(images = it.sortedImages) }
    }

    override fun observeHotspots(folderId: Long): Flow<List<VsdHotspotEntity>> =
        seededFlow { hotspots.observeFolderHotspots(folderId) }

    fun observeFolderImages(folderId: Long): Flow<List<KuvaresurssiEntity>> =
        seededFlow { images.observeFolderImages(folderId) }

    fun observeCardImages(cardId: Long): Flow<List<KuvaresurssiEntity>> =
        seededFlow { images.observeCardImages(cardId) }

    suspend fun insertFolder(folder: KansioEntity): Long = transaction {
        require(!folder.isDeleted) { "Uusi kansio ei voi olla poistettu." }
        folder.parentId?.let { requireActiveFolder(it) }
        folders.insert(folder)
    }

    suspend fun updateFolder(folder: KansioEntity) = transaction {
        val previous = requireNotNull(folders.getById(folder.id)) { "Kansiota ei löydy." }
        require(previous.isDeleted == folder.isDeleted) { "Käytä poistamiseen ja palauttamiseen omia toimintoja." }
        folder.parentId?.let { parentId ->
            requireActiveFolder(parentId)
            require(parentId !in folders.subtreeIds(folder.id)) { "Kansiota ei voi siirtää oman alikansionsa sisään." }
        }
        check(folders.update(folder) == 1) { "Kansion tallentaminen epäonnistui." }
    }

    suspend fun insertCard(card: KuvakorttiEntity): Long = transaction {
        require(!card.isDeleted) { "Uusi kuvakortti ei voi olla poistettu." }
        requireActiveFolder(card.folderId)
        requireCoreCapacity(card)
        cards.insert(card)
    }

    suspend fun updateCard(card: KuvakorttiEntity) = transaction {
        val previous = requireNotNull(cards.getById(card.id)) { "Kuvakorttia ei löydy." }
        require(previous.isDeleted == card.isDeleted) { "Käytä poistamiseen ja palauttamiseen omia toimintoja." }
        requireActiveFolder(card.folderId)
        requireCoreCapacity(card)
        check(cards.update(card) == 1) { "Kuvakortin tallentaminen epäonnistui." }
    }

    suspend fun insertImage(image: KuvaresurssiEntity): Long = transaction {
        requireActiveImageOwner(image)
        images.insert(image)
    }

    suspend fun updateImage(image: KuvaresurssiEntity) = transaction {
        requireActiveImageOwner(image)
        check(images.update(image) == 1) { "Kuvan tallentaminen epäonnistui." }
    }

    suspend fun insertHotspot(hotspot: VsdHotspotEntity): Long = transaction {
        WordFormsParser.parse(hotspot.wordForms)
        VsdGeometry.decode(hotspot.shapeType, hotspot.coordsJson)
        require(hotspot.scanIndex >= 0) { "Skannausjärjestys on virheellinen." }
        require(!hotspot.isDeleted) { "Uusi alue ei voi olla poistettu." }
        requireActiveFolder(hotspot.folderId)
        hotspot.targetId?.let { requireActiveFolder(it) }
        hotspots.insert(hotspot)
    }

    suspend fun updateHotspot(hotspot: VsdHotspotEntity) = transaction {
        WordFormsParser.parse(hotspot.wordForms)
        VsdGeometry.decode(hotspot.shapeType, hotspot.coordsJson)
        require(hotspot.scanIndex >= 0) { "Skannausjärjestys on virheellinen." }
        val previous = requireNotNull(hotspots.getById(hotspot.id)) { "Aluetta ei löydy." }
        require(previous.isDeleted == hotspot.isDeleted) { "Käytä poistamiseen ja palauttamiseen omia toimintoja." }
        requireActiveFolder(hotspot.folderId)
        hotspot.targetId?.let { requireActiveFolder(it) }
        check(hotspots.update(hotspot) == 1) { "Alueen tallentaminen epäonnistui." }
    }

    suspend fun softDeleteFolder(id: Long): DeletionSnapshot = transaction {
        requireActiveFolder(id)
        val subtree = folders.subtreeIds(id)
        val snapshot = DeletionSnapshot(
            folderIds = folders.activeIds(subtree),
            cardIds = cards.activeIdsInFolders(subtree),
            hotspotIds = hotspots.activeIdsInFolders(subtree),
        )
        snapshot.folderIds.forEach { folders.softDelete(it) }
        snapshot.cardIds.forEach { cards.softDelete(it) }
        snapshot.hotspotIds.forEach { hotspots.softDelete(it) }
        snapshot
    }

    suspend fun softDeleteCard(id: Long): DeletionSnapshot = transaction {
        requireActiveCard(id)
        check(cards.softDelete(id) == 1) { "Kuvakortin poistaminen epäonnistui." }
        DeletionSnapshot(cardIds = listOf(id))
    }

    suspend fun softDeleteHotspot(id: Long): DeletionSnapshot = transaction {
        val hotspot = requireNotNull(hotspots.getById(id)) { "Aluetta ei löydy." }
        require(!hotspot.isDeleted) { "Alue on jo poistettu." }
        check(hotspots.softDelete(id) == 1) { "Alueen poistaminen epäonnistui." }
        DeletionSnapshot(hotspotIds = listOf(id))
    }

    override suspend fun restore(snapshot: DeletionSnapshot) = transaction {
        snapshot.folderIds.forEach { id ->
            val folder = requireNotNull(folders.getById(id)) { "Palautettavaa kansiota ei löydy." }
            folder.parentId?.let { parent ->
                if (parent !in snapshot.folderIds) requireActiveFolder(parent)
            }

            check(folders.restore(id) == 1) { "Kansion palauttaminen epäonnistui." }
        }
        snapshot.cardIds.forEach { id ->
            val card = requireNotNull(cards.getById(id)) { "Palautettavaa kuvakorttia ei löydy." }
            requireActiveFolder(card.folderId)
            requireCoreCapacity(card.copy(isDeleted = false))
            check(cards.restore(id) == 1) { "Kuvakortin palauttaminen epäonnistui." }
        }
        snapshot.hotspotIds.forEach { id ->
            val hotspot = requireNotNull(hotspots.getById(id)) { "Palautettavaa aluetta ei löydy." }
            requireActiveFolder(hotspot.folderId)
            check(hotspots.restore(id) == 1) { "Alueen palauttaminen epäonnistui." }
        }
    }

    suspend fun reorderHotspots(folderId: Long, ids: List<Long>) = transaction {
        requireActiveFolder(folderId)
        val active = hotspots.observeFolderHotspots(folderId).first().map { it.id }
        require(ids.size == ids.distinct().size && ids.toSet() == active.toSet()) { "Alueiden järjestys on muuttunut." }
        ids.forEachIndexed { index, id ->
            check(hotspots.updateScanIndex(id, index) == 1) { "Alueen järjestäminen epäonnistui." }
        }
    }

    override suspend fun saveVsdPage(folder: FolderWithImages, hotspots: List<VsdHotspotEntity>): VsdSaveResult = transaction {
        require(folder.folder.pageType == "VSD" && !folder.folder.vsdBgPath.isNullOrBlank()) {
            "Valitse tilannekuvasivun taustakuva."
        }
        val before = images.referencedMediaPaths().toSet()
        val id = if (folder.folder.id == 0L) insertFolder(folder.folder) else folder.folder.id
        val current = this.hotspots.observeFolderHotspots(id).first()
        val existingIds = hotspots.filter { it.id > 0 }.map { it.id }
        require(existingIds.distinct().size == existingIds.size) { "Sama alue on tallennuserässä useammin kuin kerran." }
        require(hotspots.filter { it.id > 0 }.all { row -> current.any { it.id == row.id } }) { "Alueita on muutettu muualla." }
        require(current.all { row -> hotspots.any { it.id == row.id } }) { "Alueita on muutettu muualla." }
        saveContents(emptyList(), listOf(folder.copy(folder = folder.folder.copy(id = id))))
        val deleted = mutableListOf<Long>()
        hotspots.forEach { row ->
            require(row.id <= 0 || row.folderId == id) { "Alue kuuluu toiseen kansioon." }
            if (row.isDeleted) {
                if (row.id > 0) {
                    check(this.hotspots.update(row.copy(isDeleted = false)) == 1) { "Alueen tallentaminen epäonnistui." }
                    deleted += softDeleteHotspot(row.id).hotspotIds
                }
            } else {
                VsdGeometry.decode(row.shapeType, row.coordsJson)
                require(row.label.isNotBlank()) { "Kirjoita aktiivisuuskentän tekstivastine." }
                require(row.scanIndex >= 0) { "Skannausjärjestys on virheellinen." }
                val saved = row.copy(id = row.id.coerceAtLeast(0), folderId = id)
                if (saved.id == 0L) insertHotspot(saved) else updateHotspot(saved)
            }
        }
        VsdSaveResult(id, (before - images.referencedMediaPaths().toSet()).filterNot { it.startsWith("icon:") }.toSet(),
            DeletionSnapshot(hotspotIds = deleted))
    }

    suspend fun deleteFolder(id: Long): Set<String> = removingMedia {
        check(folders.delete(requireNotNull(folders.getById(id)) { "Kansiota ei löydy." }) == 1) {
            "Kansion poistaminen epäonnistui."
        }
    }

    suspend fun deleteCard(id: Long): Set<String> = removingMedia {
        check(cards.delete(requireNotNull(cards.getById(id)) { "Kuvakorttia ei löydy." }) == 1) {
            "Kuvakortin poistaminen epäonnistui."
        }
    }

    /** Kuvilla ei ole omaa soft delete -kenttää; omistajan poisto ja kumoaminen säilyttävät kuvat. */
    suspend fun deleteImage(id: Long): Set<String> = removingMedia {
        check(images.delete(requireNotNull(images.getById(id)) { "Kuvaa ei löydy." }) == 1) {
            "Kuvan poistaminen epäonnistui."
        }
    }

    suspend fun deleteHotspot(id: Long): Set<String> = removingMedia {
        check(hotspots.delete(requireNotNull(hotspots.getById(id)) { "Aluetta ei löydy." }) == 1) {
            "Alueen poistaminen epäonnistui."
        }
    }

    /**
     * Kutsu muokkaustilasta poistuttaessa ja tyhjennä sitten kumoamispino.
     * Palauttaa transaktion jälkeen poistettavien, enää viittaamattomien tiedostojen suhteelliset
     * polut (ei icon:-tunnisteita). Kutsuja siivoaa tiedostot filesDir-hakemistosta.
     * Myös kaskadipoistot huomioidaan; muualla käytettyä mediaa ei palauteta.
     */
    suspend fun purgeDeleted(): Set<String> = removingMedia {
        hotspots.purgeDeleted()
        cards.purgeDeleted()
        folders.purgeDeleted()
    }

    override suspend fun saveContents(
        cards: List<CardWithImages>,
        folders: List<FolderWithImages>,
    ): Set<String> = removingMedia {
        val editedIds = cards.map { it.card.id }.filter { it != 0L }.toSet()
        val existingCore = this.cards.exportActive().count { it.isCoreWord && it.id !in editedIds }
        require(existingCore + cards.count { it.card.isCoreWord && !it.card.isDeleted } <= CoreWordPolicy.LIMIT) {
            CoreWordPolicy.LIMIT_MESSAGE
        }
        // Vapauta paikat ensin, jotta täyden ydinsanapalkin kortit voi vaihtaa yhdessä transaktiossa.
        cards.filter { it.card.id != 0L && !it.card.isCoreWord }.forEach { updateCard(it.card) }
        folders.forEach { row ->
            require(row.folder.title.isNotBlank()) { "Kirjoita kansion nimi." }
            val id = if (row.folder.id == 0L) insertFolder(row.folder) else {
                updateFolder(row.folder)
                row.folder.id
            }
            images.deleteFolderImages(id)
            row.images.forEachIndexed { index, image ->
                insertImage(image.copy(id = 0, folderId = id, cardId = null, sortOrder = index))
            }
        }
        cards.forEach { row ->
            require(row.card.label.isNotBlank()) { "Kirjoita kuvakortin nimi." }
            val id = if (row.card.id == 0L) insertCard(row.card) else {
                updateCard(row.card)
                row.card.id
            }
            images.deleteCardImages(id)
            row.images.forEachIndexed { index, image ->
                insertImage(image.copy(id = 0, folderId = null, cardId = id, sortOrder = index))
            }
        }
    }

    override suspend fun softDeleteSelection(
        folderIds: Set<Long>,
        cardIds: Set<Long>,
    ): DeletionSnapshot = transaction {
        val removedFolders = linkedSetOf<Long>()
        val removedCards = linkedSetOf<Long>()
        val removedHotspots = linkedSetOf<Long>()
        folderIds.forEach { id ->
            if (id !in removedFolders) {
                val snapshot = softDeleteFolder(id)
                removedFolders += snapshot.folderIds
                removedCards += snapshot.cardIds
                removedHotspots += snapshot.hotspotIds
            }
        }
        cardIds.filterNot { it in removedCards }.forEach { id ->
            removedCards += softDeleteCard(id).cardIds
        }
        DeletionSnapshot(removedFolders.toList(), removedCards.toList(), removedHotspots.toList())
    }

    override suspend fun unreferencedPaths(candidates: Set<String>): Set<String> = transaction {
        (candidates - images.referencedMediaPaths().toSet()).filterNot { it.startsWith("icon:") }.toSet()
    }

    private suspend fun requireActiveFolder(id: Long) {
        val folder = requireNotNull(folders.getById(id)) { "Kansiota ei löydy." }
        require(!folder.isDeleted) { "Kansio on poistettu." }
    }

    private suspend fun requireActiveCard(id: Long) {
        val card = requireNotNull(cards.getById(id)) { "Kuvakorttia ei löydy." }
        require(!card.isDeleted) { "Kuvakortti on poistettu." }
        requireActiveFolder(card.folderId)
    }

    private suspend fun requireCoreCapacity(card: KuvakorttiEntity) {
        if (card.isCoreWord && !card.isDeleted) {
            val others = cards.exportActive().count { it.isCoreWord && it.id != card.id }
            require(CoreWordPolicy.canToggle(false, others)) { CoreWordPolicy.LIMIT_MESSAGE }
        }
    }

    private suspend fun requireActiveImageOwner(image: KuvaresurssiEntity) {
        image.folderId?.let { requireActiveFolder(it) }
        image.cardId?.let { requireActiveCard(it) }
    }

    private fun <T> seededFlow(source: () -> Flow<T>): Flow<T> = flow {
        initialize()
        emitAll(source())
    }

    private suspend fun <T> transaction(action: suspend () -> T): T {
        initialize()
        return database.withTransaction { action() }
    }

    private suspend fun removingMedia(action: suspend () -> Unit): Set<String> = transaction {
        val before = images.referencedMediaPaths().toSet()
        action()
        (before - images.referencedMediaPaths().toSet()).filterNot { it.startsWith("icon:") }.toSet()
    }
}
