package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.dao.KansioDao
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.dao.KuvakorttiDao
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.dao.KuvaresurssiDao
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.dao.VsdHotspotDao
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KansioEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KuvakorttiEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KuvaresurssiEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.VsdHotspotEntity

@Database(
    entities = [KansioEntity::class, KuvakorttiEntity::class, KuvaresurssiEntity::class, VsdHotspotEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun kansioDao(): KansioDao
    abstract fun kuvakorttiDao(): KuvakorttiDao
    abstract fun kuvaresurssiDao(): KuvaresurssiDao
    abstract fun vsdHotspotDao(): VsdHotspotDao
}
