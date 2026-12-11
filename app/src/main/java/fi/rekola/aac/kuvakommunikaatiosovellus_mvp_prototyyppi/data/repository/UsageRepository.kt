package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.repository

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.AppSettings
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.VsdHotspotEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.CardWithImages
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.FolderWithImages
import kotlinx.coroutines.flow.Flow

/** Käyttötilan vain luku -rajapinta. Tuotannossa tietolähteenä on AacRepository. */
interface UsageRepository {
    fun observeHotspots(folderId: Long): Flow<List<VsdHotspotEntity>>
    val settings: Flow<AppSettings>
    suspend fun initialize()
    fun observeChildren(parentId: Long?): Flow<List<FolderWithImages>>
    fun observeActiveFolders(): Flow<List<FolderWithImages>>
    fun observeFolder(id: Long): Flow<FolderWithImages?>
    fun observeFolderCards(folderId: Long): Flow<List<CardWithImages>>
    fun observeCoreWords(): Flow<List<CardWithImages>>
}
