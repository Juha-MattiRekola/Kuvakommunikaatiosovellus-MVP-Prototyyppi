package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.repository

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.CardWithImages
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.FolderWithImages
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.ImageReference
import kotlinx.coroutines.flow.Flow
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.VsdHotspotEntity

data class VsdSaveResult(val folderId: Long, val obsoletePaths: Set<String>, val deletion: DeletionSnapshot)

/** Muokkaus käyttää samaa Room-totuuslähdettä kuin käyttötila. Erät ovat atomisia. */
interface EditRepository : UsageRepository {
    fun observeImageReferences(): Flow<List<ImageReference>>
    suspend fun moveContent(parentId: Long, id: Long, folder: Boolean, delta: Int)
    suspend fun reorderContent(parentId: Long, id: Long, targetId: Long, folder: Boolean)
    suspend fun deleteUnusedLibraryImages(paths: Set<String>, delete: suspend (Set<String>) -> Unit)
    suspend fun saveVsdPage(folder: FolderWithImages, hotspots: List<VsdHotspotEntity>): VsdSaveResult
    fun observeCard(id: Long): Flow<CardWithImages?>
    suspend fun saveContents(cards: List<CardWithImages>, folders: List<FolderWithImages>): Set<String>
    suspend fun softDeleteSelection(folderIds: Set<Long>, cardIds: Set<Long>): DeletionSnapshot
    suspend fun restore(snapshot: DeletionSnapshot)
    suspend fun unreferencedPaths(candidates: Set<String>): Set<String>
}
