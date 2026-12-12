package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "vsd_hotspot",
    foreignKeys = [
        ForeignKey(
            entity = KansioEntity::class, parentColumns = ["id"], childColumns = ["folder_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = KansioEntity::class, parentColumns = ["id"], childColumns = ["target_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("folder_id"), Index("target_id")],
)
data class VsdHotspotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "folder_id") val folderId: Long,
    @ColumnInfo(name = "target_id") val targetId: Long? = null,
    val label: String,
    @ColumnInfo(name = "audio_path") val audioPath: String? = null,
    @ColumnInfo(name = "shape_type") val shapeType: String = "RECT",
    @ColumnInfo(name = "coords_json") val coordsJson: String,
    @ColumnInfo(name = "show_outline") val showOutline: Boolean = true,
    @ColumnInfo(name = "scan_index") val scanIndex: Int = 0,
    @ColumnInfo(name = "is_deleted") val isDeleted: Boolean = false,
    @ColumnInfo(name = "word_forms", defaultValue = "NULL") val wordForms: String? = null,
) {
    init {
        require(shapeType in setOf("RECT", "RECTANGLE", "CIRCLE", "POLYGON", "FREEFORM")) { "Tuntematon alueen muoto." }
    }
}
