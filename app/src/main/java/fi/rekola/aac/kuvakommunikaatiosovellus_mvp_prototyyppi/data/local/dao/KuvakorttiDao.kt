package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KuvakorttiEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.CardWithImages
import kotlinx.coroutines.flow.Flow

@Dao
interface KuvakorttiDao {
    @Query("SELECT * FROM kuvakortti WHERE folder_id = :folderId AND is_deleted = 0 ORDER BY sort_order, id")
    suspend fun orderedCards(folderId: Long): List<KuvakorttiEntity>

    @Query("UPDATE kuvakortti SET sort_order = :order WHERE id = :id AND is_deleted = 0")
    suspend fun updateSortOrder(id: Long, order: Int): Int

    @Query("SELECT * FROM kuvakortti WHERE is_deleted = 0")
    suspend fun exportActive(): List<KuvakorttiEntity>

    @Query("DELETE FROM kuvakortti")
    suspend fun deleteAll()

    @Transaction
    @Query("""
        SELECT * FROM kuvakortti WHERE folder_id = :folderId
        AND is_core_word = 0 AND is_deleted = 0 ORDER BY sort_order ASC, id ASC
    """)
    fun observeFolderCards(folderId: Long): Flow<List<CardWithImages>>

    @Transaction
    @Query("SELECT * FROM kuvakortti WHERE is_core_word = 1 AND is_deleted = 0 ORDER BY sort_order ASC, id ASC")
    fun observeCoreWords(): Flow<List<CardWithImages>>

    @Transaction
    @Query("SELECT * FROM kuvakortti WHERE id = :id AND is_deleted = 0")
    fun observeById(id: Long): Flow<CardWithImages?>

    @Query("SELECT * FROM kuvakortti WHERE id = :id")
    suspend fun getById(id: Long): KuvakorttiEntity?

    @Insert
    suspend fun insert(card: KuvakorttiEntity): Long

    @Update
    suspend fun update(card: KuvakorttiEntity): Int

    @Delete
    suspend fun delete(card: KuvakorttiEntity): Int

    @Query("UPDATE kuvakortti SET is_deleted = 1 WHERE id = :id")
    suspend fun softDelete(id: Long): Int

    @Query("UPDATE kuvakortti SET is_deleted = 0 WHERE id = :id")
    suspend fun restore(id: Long): Int

    @Query("DELETE FROM kuvakortti WHERE is_deleted = 1")
    suspend fun purgeDeleted(): Int

    @Query("SELECT id FROM kuvakortti WHERE folder_id IN (:folderIds) AND is_deleted = 0")
    suspend fun activeIdsInFolders(folderIds: List<Long>): List<Long>
}
