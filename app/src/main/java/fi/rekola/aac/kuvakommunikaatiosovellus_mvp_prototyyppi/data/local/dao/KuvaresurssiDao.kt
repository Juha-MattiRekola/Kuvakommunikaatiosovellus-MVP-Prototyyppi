package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KuvaresurssiEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.ImageReference
import kotlinx.coroutines.flow.Flow

@Dao
interface KuvaresurssiDao {
    @Query("""
        SELECT i.image_path AS imagePath, f.title AS label, f.is_deleted AS isDeleted
        FROM kuvaresurssi i JOIN kansio f ON f.id = i.folder_id
        UNION ALL
        SELECT i.image_path, c.label, c.is_deleted
        FROM kuvaresurssi i JOIN kuvakortti c ON c.id = i.card_id
        UNION ALL
        SELECT vsd_bg_path, title, is_deleted FROM kansio WHERE vsd_bg_path IS NOT NULL
    """)
    fun observeImageReferences(): Flow<List<ImageReference>>

    @Query("""
        SELECT i.* FROM kuvaresurssi i
        LEFT JOIN kansio f ON f.id = i.folder_id
        LEFT JOIN kuvakortti c ON c.id = i.card_id
        WHERE f.is_deleted = 0 OR c.is_deleted = 0
    """)
    suspend fun exportActive(): List<KuvaresurssiEntity>

    @Query("DELETE FROM kuvaresurssi")
    suspend fun deleteAll()

    @Query("DELETE FROM kuvaresurssi WHERE card_id = :id")
    suspend fun deleteCardImages(id: Long)

    @Query("DELETE FROM kuvaresurssi WHERE folder_id = :id")
    suspend fun deleteFolderImages(id: Long)

    @Query("""
        SELECT i.* FROM kuvaresurssi i JOIN kansio k ON k.id = i.folder_id
        WHERE i.folder_id = :folderId AND k.is_deleted = 0 ORDER BY i.sort_order ASC, i.id ASC
    """)
    fun observeFolderImages(folderId: Long): Flow<List<KuvaresurssiEntity>>

    @Query("""
        SELECT i.* FROM kuvaresurssi i JOIN kuvakortti k ON k.id = i.card_id
        WHERE i.card_id = :cardId AND k.is_deleted = 0 ORDER BY i.sort_order ASC, i.id ASC
    """)
    fun observeCardImages(cardId: Long): Flow<List<KuvaresurssiEntity>>

    @Query("SELECT * FROM kuvaresurssi WHERE id = :id")
    suspend fun getById(id: Long): KuvaresurssiEntity?

    @Insert
    suspend fun insert(image: KuvaresurssiEntity): Long

    @Update
    suspend fun update(image: KuvaresurssiEntity): Int

    @Delete
    suspend fun delete(image: KuvaresurssiEntity): Int

    @Query("""
        SELECT image_path FROM kuvaresurssi
        UNION SELECT audio_path FROM kansio WHERE audio_path IS NOT NULL
        UNION SELECT vsd_bg_path FROM kansio WHERE vsd_bg_path IS NOT NULL
        UNION SELECT audio_path FROM kuvakortti WHERE audio_path IS NOT NULL
        UNION SELECT audio_path FROM vsd_hotspot WHERE audio_path IS NOT NULL
    """)
    suspend fun referencedMediaPaths(): List<String>
}
