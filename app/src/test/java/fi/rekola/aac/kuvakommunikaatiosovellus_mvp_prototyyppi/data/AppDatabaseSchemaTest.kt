package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data

import java.io.File
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class AppDatabaseSchemaTest {
    @Test fun versionTwoAddsOnlyNullableHotspotFormsAndKeepsOldSchema() {
        fun schema(version: Int) = JSONObject(File(
            "schemas/fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.AppDatabase/$version.json"
        ).readText()).getJSONObject("database")
        val old = schema(1)
        val current = schema(2)
        assertEquals(1, old.getInt("version"))
        assertEquals(2, current.getInt("version"))
        val oldEntities = old.getJSONArray("entities")
        val entities = current.getJSONArray("entities")
        assertEquals(4, entities.length())
        for (i in 0 until entities.length()) {
            val before = oldEntities.getJSONObject(i)
            val after = entities.getJSONObject(i)
            assertEquals(before.getJSONArray("foreignKeys").toString(), after.getJSONArray("foreignKeys").toString())
            assertEquals(before.getJSONArray("indices").toString(), after.getJSONArray("indices").toString())
            if (after.getString("tableName") == "vsd_hotspot") {
                val fields = after.getJSONArray("fields")
                val form = (0 until fields.length()).map { fields.getJSONObject(it) }
                    .single { it.getString("columnName") == "word_forms" }
                assertFalse(form.optBoolean("notNull", false))
                assertEquals("TEXT", form.getString("affinity"))
                assertEquals("NULL", form.getString("defaultValue"))
                assertEquals(before.getJSONArray("fields").length() + 1, fields.length())
                assertFalse(before.getString("createSql").contains("word_forms"))
            } else assertEquals(before.toString(), after.toString())
        }
    }
}
