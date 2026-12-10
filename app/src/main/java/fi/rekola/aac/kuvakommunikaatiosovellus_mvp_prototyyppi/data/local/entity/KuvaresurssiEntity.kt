package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "kuvaresurssi",
    foreignKeys = [
        ForeignKey(
            entity = KansioEntity::class, parentColumns = ["id"], childColumns = ["folder_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = KuvakorttiEntity::class, parentColumns = ["id"], childColumns = ["card_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("folder_id"), Index("card_id")],
)
data class KuvaresurssiEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "folder_id") val folderId: Long? = null,
    @ColumnInfo(name = "card_id") val cardId: Long? = null,
    @ColumnInfo(name = "image_path") val imagePath: String,
    val scale: Float = 1.0f,
    @ColumnInfo(name = "offset_x") val offsetX: Float = 0f,
    @ColumnInfo(name = "offset_y") val offsetY: Float = 0f,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
) {
    init {
        require((folderId == null) != (cardId == null)) {
            "Kuvan on kuuluttava joko kansioon tai kuvakorttiin."
        }
    }
}
