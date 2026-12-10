package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model

import androidx.room.Embedded
import androidx.room.Relation
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KansioEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KuvaresurssiEntity

data class FolderWithImages(
    @Embedded val folder: KansioEntity,
    @Relation(parentColumn = "id", entityColumn = "folder_id")
    val images: List<KuvaresurssiEntity>,
) {
    val sortedImages: List<KuvaresurssiEntity>
        get() = images.sortedWith(compareBy({ it.sortOrder }, { it.id }))
}
