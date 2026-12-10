package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "kansio",
    foreignKeys = [ForeignKey(
        entity = KansioEntity::class, parentColumns = ["id"], childColumns = ["parent_id"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("parent_id")],
)
data class KansioEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "parent_id") val parentId: Long? = null,
    val title: String,
    @ColumnInfo(name = "audio_path") val audioPath: String? = null,
    @ColumnInfo(name = "audio_start_ms") val audioStartMs: Int = 0,
    @ColumnInfo(name = "audio_end_ms") val audioEndMs: Int = 0,
    @ColumnInfo(name = "bg_color") val bgColor: Int,
    @ColumnInfo(name = "text_color") val textColor: Int,
    @ColumnInfo(name = "page_type") val pageType: String = "GRID",
    @ColumnInfo(name = "vsd_bg_path") val vsdBgPath: String? = null,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    @ColumnInfo(name = "is_deleted") val isDeleted: Boolean = false,
) {
    init {
        require(pageType in setOf("GRID", "VSD")) { "Tuntematon sivutyyppi." }
        require(parentId == null || parentId != id) { "Kansio ei voi olla oma yläkansionsa." }
    }
}
