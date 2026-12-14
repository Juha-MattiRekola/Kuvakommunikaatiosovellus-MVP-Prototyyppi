package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KansioEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.FolderWithImages
import kotlinx.coroutines.flow.Flow

@Dao
interface KansioDao {
    @Query("SELECT * FROM kansio WHERE parent_id = :parentId AND is_deleted = 0 ORDER BY sort_order, id")
    suspend fun orderedChildren(parentId: Long): List<KansioEntity>

    @Query("UPDATE kansio SET sort_order = :order WHERE id = :id AND is_deleted = 0")
    suspend fun updateSortOrder(id: Long, order: Int): Int

    @Query("SELECT * FROM kansio WHERE is_deleted = 0")
    suspend fun exportActive(): List<KansioEntity>

    @Query("DELETE FROM kansio")
    suspend fun deleteAll()

    @Query("UPDATE kansio SET parent_id = NULL")
    suspend fun detachParents()

    @Transaction
    @Query("SELECT * FROM kansio WHERE parent_id IS :parentId AND is_deleted = 0 ORDER BY sort_order ASC, id ASC")
    fun observeChildren(parentId: Long?): Flow<List<FolderWithImages>>

    @Transaction
    @Query("SELECT * FROM kansio WHERE is_deleted = 0 ORDER BY sort_order ASC, id ASC")
    fun observeActive(): Flow<List<FolderWithImages>>

    @Transaction
    @Query("SELECT * FROM kansio WHERE id = :id AND is_deleted = 0")
    fun observeById(id: Long): Flow<FolderWithImages?>

    @Query("SELECT * FROM kansio WHERE id = :id")
    suspend fun getById(id: Long): KansioEntity?

    @Query("SELECT COUNT(*) FROM kansio")
    suspend fun count(): Int

    @Insert
    suspend fun insert(folder: KansioEntity): Long

    @Update
    suspend fun update(folder: KansioEntity): Int

    @Delete
    suspend fun delete(folder: KansioEntity): Int

    @Query("UPDATE kansio SET is_deleted = 1 WHERE id = :id")
    suspend fun softDelete(id: Long): Int

    @Query("UPDATE kansio SET is_deleted = 0 WHERE id = :id")
    suspend fun restore(id: Long): Int

    @Query("DELETE FROM kansio WHERE is_deleted = 1")
    suspend fun purgeDeleted(): Int

    @Query("""
        WITH RECURSIVE subtree(id) AS (
            SELECT id FROM kansio WHERE id = :id
            UNION
            SELECT k.id FROM kansio k JOIN subtree s ON k.parent_id = s.id
        )
        SELECT id FROM subtree
    """)
    suspend fun subtreeIds(id: Long): List<Long>

    @Query("SELECT id FROM kansio WHERE id IN (:ids) AND is_deleted = 0")
    suspend fun activeIds(ids: List<Long>): List<Long>
}
