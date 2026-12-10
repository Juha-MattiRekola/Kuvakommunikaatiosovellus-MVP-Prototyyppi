package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "kuvakortti",
    foreignKeys = [ForeignKey(
        entity = KansioEntity::class, parentColumns = ["id"], childColumns = ["folder_id"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("folder_id")],
)
data class KuvakorttiEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "folder_id") val folderId: Long,
    val label: String,
    @ColumnInfo(name = "speech_text") val speechText: String? = null,
    @ColumnInfo(name = "audio_path") val audioPath: String? = null,
    @ColumnInfo(name = "audio_start_ms") val audioStartMs: Int = 0,
    @ColumnInfo(name = "audio_end_ms") val audioEndMs: Int = 0,
    @ColumnInfo(name = "audio_volume") val audioVolume: Float = 1.0f,
    @ColumnInfo(name = "speech_rate") val speechRate: Float = 1.0f,
    @ColumnInfo(name = "speech_pitch") val speechPitch: Float = 1.0f,
    @ColumnInfo(name = "bg_color") val bgColor: Int,
    @ColumnInfo(name = "border_color") val borderColor: Int,
    @ColumnInfo(name = "text_color") val textColor: Int,
    @ColumnInfo(name = "is_core_word") val isCoreWord: Boolean = false,
    @ColumnInfo(name = "word_forms") val wordForms: String? = null,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    @ColumnInfo(name = "is_deleted") val isDeleted: Boolean = false,
)
