package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.dao.KansioDao
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.dao.KuvakorttiDao
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.dao.KuvaresurssiDao
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.dao.VsdHotspotDao
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KansioEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KuvakorttiEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KuvaresurssiEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.VsdHotspotEntity

/** Paikallinen sanasto on käyttäjän omaa sisältöä. Skeemamuutos vaatii tiedot säilyttävän migraation. */
@Database(
    entities = [KansioEntity::class, KuvakorttiEntity::class, KuvaresurssiEntity::class, VsdHotspotEntity::class],
    version = 2,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun kansioDao(): KansioDao
    abstract fun kuvakorttiDao(): KuvakorttiDao
    abstract fun kuvaresurssiDao(): KuvaresurssiDao
    abstract fun vsdHotspotDao(): VsdHotspotDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE vsd_hotspot ADD COLUMN word_forms TEXT DEFAULT NULL")
            }
        }
    }
}
