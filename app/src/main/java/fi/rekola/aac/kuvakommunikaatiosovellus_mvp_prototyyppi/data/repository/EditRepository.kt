package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.repository

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.CardWithImages
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.FolderWithImages
import kotlinx.coroutines.flow.Flow
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.VsdHotspotEntity

data class VsdSaveResult(val folderId: Long, val obsoletePaths: Set<String>, val deletion: DeletionSnapshot)

/** Muokkaus käyttää samaa Room-totuuslähdettä kuin käyttötila. Erät ovat atomisia. */
interface EditRepository : UsageRepository {
    suspend fun saveVsdPage(folder: FolderWithImages, hotspots: List<VsdHotspotEntity>): VsdSaveResult
    fun observeCard(id: Long): Flow<CardWithImages?>
    suspend fun saveContents(cards: List<CardWithImages>, folders: List<FolderWithImages>): Set<String>
    suspend fun softDeleteSelection(folderIds: Set<Long>, cardIds: Set<Long>): DeletionSnapshot
    suspend fun restore(snapshot: DeletionSnapshot)
    suspend fun unreferencedPaths(candidates: Set<String>): Set<String>
}
