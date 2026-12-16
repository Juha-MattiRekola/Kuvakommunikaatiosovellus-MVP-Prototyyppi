package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components

import androidx.compose.ui.unit.dp
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.AppSettings
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.backup.BackupJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AacGridLayoutTest {
    @Test fun landscapeUsesConfiguredColumnsAndSquareTilesOnWideScreens() {
        for (count in 3..7) {
            val layout = AacGridLayout(AppSettings(landscapeColumns = count), true, 960.dp)
            assertEquals(count, layout.columns)
            assertEquals(layout.tileWidth, layout.tileHeight)
        }
    }

    @Test fun narrowWindowsReduceColumnsAndKeepSpaceForImageAndLabel() {
        val settings = AppSettings(landscapeColumns = 7)
        val narrow = AacGridLayout(settings, true, 287.dp)
        assertEquals(4, narrow.columns)
        assertTrue(narrow.tileWidth >= 48.dp)
        assertEquals(96.dp, narrow.tileHeight)
        assertEquals(5, AacGridLayout(settings, true, 288.dp).columns)
        assertTrue(AacGridLayout(settings, false, 288.dp).tileHeight >= 144.dp)
    }

    @Test fun legacyArchiveExtremesSurviveRoundTripButAreBoundedForDisplay() {
        for ((stored, displayed) in listOf(2 to 3, 8 to 7)) {
            val original = AppSettings(landscapeColumns = stored)
            val restored = BackupJson.decodeSettings(BackupJson.encodeSettings(original))
            assertEquals(original, restored)
            assertEquals(displayed, AacGridLayout(restored, true, 800.dp).columns)
        }
    }
}
