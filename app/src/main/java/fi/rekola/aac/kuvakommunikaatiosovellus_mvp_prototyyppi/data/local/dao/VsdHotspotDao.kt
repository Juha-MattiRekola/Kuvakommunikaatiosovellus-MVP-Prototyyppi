package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.VsdHotspotEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface VsdHotspotDao {
    @Query("UPDATE vsd_hotspot SET scan_index = :index WHERE id = :id AND is_deleted = 0")
    suspend fun updateScanIndex(id: Long, index: Int): Int
    @Query("SELECT * FROM vsd_hotspot WHERE is_deleted = 0")
    suspend fun exportActive(): List<VsdHotspotEntity>

    @Query("DELETE FROM vsd_hotspot")
    suspend fun deleteAll()

    @Query("SELECT * FROM vsd_hotspot WHERE folder_id = :folderId AND is_deleted = 0 ORDER BY scan_index ASC, id ASC")
    fun observeFolderHotspots(folderId: Long): Flow<List<VsdHotspotEntity>>

    @Query("SELECT * FROM vsd_hotspot WHERE id = :id")
    suspend fun getById(id: Long): VsdHotspotEntity?

    @Insert
    suspend fun insert(hotspot: VsdHotspotEntity): Long

    @Update
    suspend fun update(hotspot: VsdHotspotEntity): Int

    @Delete
    suspend fun delete(hotspot: VsdHotspotEntity): Int

    @Query("UPDATE vsd_hotspot SET is_deleted = 1 WHERE id = :id")
    suspend fun softDelete(id: Long): Int

    @Query("UPDATE vsd_hotspot SET is_deleted = 0 WHERE id = :id")
    suspend fun restore(id: Long): Int

    @Query("DELETE FROM vsd_hotspot WHERE is_deleted = 1")
    suspend fun purgeDeleted(): Int

    @Query("SELECT id FROM vsd_hotspot WHERE folder_id IN (:folderIds) AND is_deleted = 0")
    suspend fun activeIdsInFolders(folderIds: List<Long>): List<Long>
}
