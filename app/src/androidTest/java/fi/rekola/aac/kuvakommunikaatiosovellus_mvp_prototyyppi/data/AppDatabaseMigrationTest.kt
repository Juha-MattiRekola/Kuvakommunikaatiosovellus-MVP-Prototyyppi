package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data

import android.content.Context
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.AppDatabase
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class AppDatabaseMigrationTest {
    @Test fun migrationPreservesExistingRowsAndAddsNullableForms() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val name = "migration-${UUID.randomUUID()}.db"
        var room: AppDatabase? = null
        try {
            val schema = instrumentation.context.assets.open(
                "${AppDatabase::class.java.name}/1.json").bufferedReader().use { JSONObject(it.readText()) }
                .getJSONObject("database")
            context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { db ->
                val entities = schema.getJSONArray("entities")
                for (index in 0 until entities.length()) {
                    val entity = entities.getJSONObject(index)
                    val table = entity.getString("tableName")
                    db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                    val indices = entity.getJSONArray("indices")
                    for (i in 0 until indices.length()) {
                        db.execSQL(indices.getJSONObject(i).getString("createSql").replace("\${TABLE_NAME}", table))
                    }
                }
                db.execSQL("INSERT INTO kansio VALUES (1,NULL,'Tilanne',NULL,0,0,-1,-16777216,'VSD','images/scene.jpg',0,0)")
                db.execSQL("INSERT INTO vsd_hotspot VALUES (7,1,NULL,'Vesi','audio/water.m4a','RECT','[0.1,0.2,0.3,0.4]',1,2,0)")
                db.execSQL("INSERT INTO vsd_hotspot VALUES (8,1,NULL,'Poistettu',NULL,'CIRCLE','[0.5,0.5,0.2]',0,3,1)")
                db.version = 1
            }
            val database = Room.databaseBuilder(context, AppDatabase::class.java, name)
                .addMigrations(AppDatabase.MIGRATION_1_2).build()
            room = database
            val active = requireNotNull(database.vsdHotspotDao().getById(7))
            assertEquals("Vesi", active.label)
            assertEquals("audio/water.m4a", active.audioPath)
            assertEquals("[0.1,0.2,0.3,0.4]", active.coordsJson)
            assertEquals(2, active.scanIndex)
            assertNull(active.wordForms)
            assertTrue(requireNotNull(database.vsdHotspotDao().getById(8)).isDeleted)
            val forms = """{"inflections":["vettä"]}"""
            database.vsdHotspotDao().update(active.copy(wordForms = forms))
            assertEquals(forms, database.vsdHotspotDao().getById(7)?.wordForms)
            assertEquals("images/scene.jpg", database.kansioDao().getById(1)?.vsdBgPath)
            database.kansioDao().delete(requireNotNull(database.kansioDao().getById(1)))
            assertNull(database.vsdHotspotDao().getById(7))
        } finally {
            room?.close()
            check(context.deleteDatabase(name))
        }
    }
}
