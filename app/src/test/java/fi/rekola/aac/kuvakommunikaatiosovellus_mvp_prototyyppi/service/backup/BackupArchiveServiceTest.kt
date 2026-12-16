package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.backup

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.*
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.*
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.repository.*
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.media.MediaStorageManager
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.VsdGeometry
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.VsdHotspotCoords
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.VsdPoint
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BackupArchiveServiceTest {
    @get:Rule val temporary = TemporaryFolder()
    private val green = 0xFF2E7D32.toInt()

    private val contents = BackupContents(
        // Järjestys on tarkoituksella päinvastainen kuin vierasavaimet edellyttävät.
        listOf(
            KansioEntity(30, 20, "Kolmas taso", audioPath = "audio/folder.m4a",
                audioStartMs = 10, audioEndMs = 500, bgColor = 0xFFFFEEAA.toInt(), textColor = green,
                pageType = "VSD", vsdBgPath = "images/background.jpg", sortOrder = 2),
            KansioEntity(20, 1, "Toinen taso", bgColor = 0xFFCCFFCC.toInt(), textColor = green),
            KansioEntity(1, title = "Aloitussivu", bgColor = -1, textColor = -16777216),
        ),
        listOf(KuvakorttiEntity(7, 30, "Vesi", "Haluan vettä", "audio/card.m4a", 20, 600,
            .6f, .8f, 1.2f, 0xFFFFDDDD.toInt(), green, -16777216, true, """{"syllables":"ve-si"}""", 4)),
        listOf(KuvaresurssiEntity(8, cardId = 7, imagePath = "images/card.png",
            scale = 1.5f, offsetX = .2f, offsetY = -.3f, sortOrder = 3),
            KuvaresurssiEntity(9, folderId = 20, imagePath = "icon:home")),
        listOf(VsdHotspotEntity(10, 30, 20, "Koti", "audio/hotspot.m4a",
            "RECT", "[0,0,1,1]", false, 5, wordForms = """{"syllables":"ko-ti","inflections":["kotiin","kotona"]}""")),
    )
    private val expectedSettings = AppSettings(
        portraitColumns = 5, landscapeColumns = 7, showMessageBar = false, showMessageBarArrows = true,
        navBarPosition = NavBarPosition.RIGHT, showGridScrollArrows = true, minPressDurationMs = 1200,
        doubleTapBlockMs = 750, enlargeSpeed = EnlargeSpeed.SLOW, hapticFeedbackEnabled = false,
        globalAudioVolume = .4f, globalSpeechRate = .7f, globalSpeechPitch = 1.3f,
        speakOnCardTap = false, wordSupportMode = WordSupportMode.INFLECTIONS,
        editProtectionType = EditProtectionType.PIN, editPinCode = "4567",
        keepScreenOnMode = KeepScreenOnMode.UNTIL_TIME, keepScreenOnMinutes = 42,
        keepScreenOnUntilHour = 22, keepScreenOnUntilMinute = 17, scanModeEnabled = true, scanIntervalMs = 1234,
        scanMethod = ScanMethod.MANUAL, scanIncludeNavigation = false, scanShowManualControls = false,
        syllableLimitFirstThree = true,
        shortenLongTileLabels = true,
        smartSentenceFormatting = true, hideSystemNavigationBar = false,
    )

    private class MemoryDatabase(var contents: BackupContents) : BackupRepository {
        var failBeforeCommit = false
        var replacements = 0
        override suspend fun exportContents() = contents
        override suspend fun replaceContents(contents: BackupContents, beforeCommit: suspend () -> Unit) {
            val inserted = mutableSetOf<Long>()
            contents.folders.forEach {
                check(it.parentId == null || it.parentId in inserted) { "Yläkansio puuttuu." }
                inserted += it.id
            }
            beforeCommit()
            if (failBeforeCommit) throw IOException("Tietokannan commit epäonnistui.")
            this.contents = contents
            replacements++
        }
    }

    private inner class Fixture(scope: TestScope) {
        val settings = SettingsDataStore(PreferenceDataStoreFactory.create(scope = scope.backgroundScope) {
            File(temporary.newFolder(), "settings.preferences_pb")
        })
        val storage = MediaStorageManager(temporary.newFolder()) { it.readText().startsWith("sisältö:") }
        val work = temporary.newFolder()
        val database = MemoryDatabase(contents)
        val service = BackupArchiveService(database, settings, storage, work, StandardTestDispatcher(scope.testScheduler))
        suspend fun populate() {
            settings.update { expectedSettings }
            contents.mediaPaths.forEach { path ->
                val file = storage.resolve(path)
                file.parentFile!!.mkdirs()
                file.writeText("sisältö:$path")
            }
        }
        suspend fun export(): ByteArray = ByteArrayOutputStream().also { service.exportArchive(it) }.toByteArray()
    }

    @Test fun fullExportClearAndRestoreIncludesAllTablesSettingsAndMedia() = runTest {
        val fixture = Fixture(this)
        fixture.populate()
        val extra = "images/library/unused.jpg"
        fixture.storage.resolve(extra).apply { parentFile!!.mkdirs(); writeText("sisältö:$extra") }
        val sixCoreWords = contents.cards + (100L..104L).map { id ->
            contents.cards.single().copy(id = id, label = "Ydinsana $id", sortOrder = id.toInt())
        }
        val complete = contents.copy(cards = sixCoreWords, images = contents.images +
            KuvaresurssiEntity(11, cardId = 7, imagePath = extra, scale = 2f, offsetX = -.15f, offsetY = .4f, sortOrder = 8))
        val unused = "images/library/unused2.png"
        fixture.storage.resolve(unused).writeText("sisältö:$unused")
        val originalLibrary = fixture.storage.listImages()
        fixture.database.contents = complete
        listOf("card_7", "folder_30", "hotspot_10", "hotspot_10").forEach { fixture.settings.consumeSyllablePractice(it) }
        val counts = JSONObject(fixture.settings.practiceCountsSnapshot())
        val zip = fixture.export()
        val entries = unzip(zip)
        assertEquals(complete.mediaPaths + setOf(unused, "backup_data.json", "settings.json"), entries.keys)
        assertEquals(1, JSONObject(entries.getValue("backup_data.json").decodeToString()).getInt("schema_version"))
        val exportedSettings = JSONObject(entries.getValue("settings.json").decodeToString())
        assertTrue(exportedSettings.getBoolean("smartSentenceFormatting"))
        assertFalse(exportedSettings.getBoolean("hideSystemNavigationBar"))
        assertEquals(contents.hotspots.single().wordForms,
            JSONObject(entries.getValue("backup_data.json").decodeToString())
                .getJSONArray("vsd_hotspot").getJSONObject(0).getString("word_forms"))
        fixture.database.contents = BackupContents(emptyList(), emptyList(), emptyList(), emptyList())
        fixture.settings.restoreSettings(AppSettings())
        fixture.storage.deleteFiles(complete.mediaPaths + unused)
        fixture.service.restoreArchive(ByteArrayInputStream(zip))
        val foreign = "images/library/not-in-backup.png"
        fixture.storage.resolve(foreign).writeText("sisältö:$foreign")
        fixture.service.restoreArchive(ByteArrayInputStream(zip))
        assertEquals(expectedSettings, fixture.settings.settings.first())
        val restoredCounts = JSONObject(fixture.settings.practiceCountsSnapshot())
        assertEquals(counts.keys().asSequence().associateWith(counts::getInt),
            restoredCounts.keys().asSequence().associateWith(restoredCounts::getInt))
        assertEquals(originalLibrary, fixture.storage.listImages() - fixture.settings.hiddenLibraryImages())
        assertEquals("sisältö:$unused", fixture.storage.resolve(unused).readText())
        assertTrue(fixture.storage.resolve(foreign).exists())
        val restored = fixture.database.contents
        assertEquals(6, restored.cards.count { it.isCoreWord })
        assertEquals(contents.hotspots.single().wordForms, restored.hotspots.single().wordForms)
        assertEquals(listOf(1L, 20L, 30L), restored.folders.map { it.id })
        val reversePaths = restored.mediaPaths.associateWith { restoredPath ->
            complete.mediaPaths.single { old -> fixture.storage.resolve(restoredPath).readText() == "sisältö:$old" }
        }
        assertEquals(BackupJson.validate(complete), restored.mapMedia(reversePaths))
        assertTrue(fixture.work.listFiles()!!.isEmpty())
    }

    @Test fun legacyZipWithoutNewFieldsOrLibraryStillRestores() = runTest {
        val fixture = Fixture(this)
        fixture.populate()
        fixture.settings.consumeSyllablePractice("card_7")
        val data = JSONObject(BackupJson.encode(contents)).apply {
            getJSONArray("vsd_hotspot").getJSONObject(0).remove("word_forms")
            getJSONArray("kansio").let { rows ->
                repeat(rows.length()) { rows.getJSONObject(it).remove("border_color") }
            }
        }
        val settings = JSONObject(BackupJson.encodeSettings(expectedSettings)).apply {
            listOf("syllableLimitFirstThree", "shortenLongTileLabels", "smartSentenceFormatting",
                "hideSystemNavigationBar", "scanModeEnabled", "scanIntervalMs",
                "scanMethod", "scanIncludeNavigation", "scanShowManualControls").forEach(::remove)
        }
        val entries = contents.mediaPaths.associateWith { fixture.storage.resolve(it).readBytes() } +
            mapOf("backup_data.json" to data.toString().toByteArray(), "settings.json" to settings.toString().toByteArray())
        fixture.service.restoreArchive(ByteArrayInputStream(archive(entries)))
        assertNull(fixture.database.contents.hotspots.single().wordForms)
        assertEquals(green, fixture.database.contents.folders.first { it.id == 30L }.textColor)
        val defaults = AppSettings()
        assertEquals(expectedSettings.copy(syllableLimitFirstThree = false, shortenLongTileLabels = false,
            smartSentenceFormatting = false, hideSystemNavigationBar = true,
            scanModeEnabled = defaults.scanModeEnabled, scanIntervalMs = defaults.scanIntervalMs,
            scanMethod = defaults.scanMethod, scanIncludeNavigation = defaults.scanIncludeNavigation,
            scanShowManualControls = defaults.scanShowManualControls), fixture.settings.settings.first())
        assertEquals("{}", fixture.settings.practiceCountsSnapshot())
    }

    @Test fun libraryCollisionDoesNotOverwriteOrDuplicateRestoredImages() = runTest {
        val fixture = Fixture(this)
        fixture.populate()
        val path = "images/unused.png"
        val libraryImage = fixture.storage.resolve(path).apply { writeText("sisältö:kirjaston kuva") }
        val zip = fixture.export()
        libraryImage.writeText("sisältö:eri kuva samalla nimellä")
        repeat(2) { fixture.service.restoreArchive(ByteArrayInputStream(zip)) }
        assertEquals("sisältö:eri kuva samalla nimellä", libraryImage.readText())
        val library = fixture.storage.listImages() - fixture.settings.hiddenLibraryImages()
        assertEquals(1, library.count { fixture.storage.resolve(it).readText() == "sisältö:kirjaston kuva" })
        assertEquals(1, fixture.storage.listImages().count {
            fixture.storage.resolve(it).readText() == "sisältö:kirjaston kuva"
        })
        assertFalse(path in library)
    }

    @Test fun invalidArchivesAndUnsafePathsNeverModifyExistingData() = runTest {
        val fixture = Fixture(this)
        fixture.populate()
        val valid = unzip(fixture.export())
        val data = valid.getValue("backup_data.json").decodeToString()
        val variants = listOf(
            "ei arkisto".toByteArray(),
            archive(valid - "settings.json"),
            archive(valid - "images/card.png"),
            archive(valid + ("backup_data.json" to "{}".toByteArray())),
            archive(valid + ("backup_data.json" to data.replace("\"schema_version\":1", "\"schema_version\":999").toByteArray())),
            archive(valid + ("../escaped.txt" to byteArrayOf(1))),
            archive(valid + ("images/../../escaped.txt" to byteArrayOf(1))),
            archive(valid + ("images\\escaped.txt" to byteArrayOf(1))),
            archive(valid + ("/images/escaped.txt" to byteArrayOf(1))),
            archive(valid + ("C:/escaped.txt" to byteArrayOf(1))),
            fixture.export().let { it.copyOf(it.size - 22) },
        )
        variants.forEach { zip ->
            expectFailure { fixture.service.restoreArchive(ByteArrayInputStream(zip)) }
            assertEquals(contents, fixture.database.contents)
            assertEquals(expectedSettings, fixture.settings.settings.first())
            contents.mediaPaths.forEach { assertEquals("sisältö:$it", fixture.storage.resolve(it).readText()) }
            assertEquals(0, fixture.database.replacements)
            assertTrue(fixture.work.listFiles()!!.isEmpty())
        }
    }

    @Test fun cyclesMissingParentsAndBrokenOwnershipAreRejectedBeforeWriting() = runTest {
        val fixture = Fixture(this)
        fixture.populate()
        val valid = unzip(fixture.export())
        val original = valid.getValue("backup_data.json").decodeToString()
        val badValues = listOf(
            JSONObject(original).apply {
                getJSONArray("kansio").getJSONObject(1).put("parent_id", 30)
            },
            JSONObject(original).apply {
                getJSONArray("kansio").getJSONObject(1).put("parent_id", 999)
            },
            JSONObject(original).apply {
                getJSONArray("kuvakortti").getJSONObject(0).put("folder_id", 999)
            },
            JSONObject(original).apply {
                getJSONArray("kuvaresurssi").getJSONObject(0).put("folder_id", 1)
            },
            JSONObject(original).apply {
                getJSONArray("vsd_hotspot").getJSONObject(0).put("target_id", 999)
            },
            JSONObject(original).apply {
                getJSONArray("kansio").put(getJSONArray("kansio").getJSONObject(0))
            },
        )
        badValues.forEach {
            expectFailure { fixture.service.restoreArchive(ByteArrayInputStream(
                archive(valid + ("backup_data.json" to it.toString().toByteArray())))) }
            assertEquals(contents, fixture.database.contents)
            assertEquals(expectedSettings, fixture.settings.settings.first())
        }
    }

    @Test fun failedDatabaseCommitRollsBackSettingsAndKeepsOriginalMedia() = runTest {
        val fixture = Fixture(this)
        fixture.populate()
        val zip = fixture.export()
        val previous = AppSettings(editPinCode = "9876")
        fixture.settings.update { previous }
        fixture.database.failBeforeCommit = true
        expectFailure { fixture.service.restoreArchive(ByteArrayInputStream(zip)) }
        assertEquals(contents, fixture.database.contents)
        assertEquals(previous, fixture.settings.settings.first())
        contents.mediaPaths.forEach { assertEquals("sisältö:$it", fixture.storage.resolve(it).readText()) }
    }

    @Test fun settingsAreStrictAndAllFieldsRoundTrip() {
        assertEquals(expectedSettings, BackupJson.decodeSettings(BackupJson.encodeSettings(expectedSettings)))
        val json = JSONObject(BackupJson.encodeSettings(expectedSettings)).apply { remove("portraitColumns") }
        try {
            BackupJson.decodeSettings(json.toString())
            fail("Puuttuva asetus hyväksyttiin.")
        } catch (_: org.json.JSONException) { }
    }

    @Test fun legacyZipWithoutLabelShorteningRestoresDefaultFalse() = runTest {
        val fixture = Fixture(this)
        fixture.populate()
        val entries = unzip(fixture.export())
        assertTrue(JSONObject(entries.getValue("settings.json").decodeToString()).getBoolean("shortenLongTileLabels"))
        val legacySettings = JSONObject(entries.getValue("settings.json").decodeToString()).apply {
            remove("shortenLongTileLabels")
        }
        fixture.service.restoreArchive(ByteArrayInputStream(archive(entries +
            ("settings.json" to legacySettings.toString().toByteArray()))))
        assertFalse(fixture.settings.settings.first().shortenLongTileLabels)
        assertEquals(expectedSettings.copy(shortenLongTileLabels = false), fixture.settings.settings.first())
    }

    @Test fun labelShorteningRejectsWrongJsonType() {
        for (invalid in listOf("true", 1, JSONObject.NULL)) {
            val settings = JSONObject(BackupJson.encodeSettings(expectedSettings)).put("shortenLongTileLabels", invalid)
            assertThrows(IllegalArgumentException::class.java) { BackupJson.decodeSettings(settings.toString()) }
        }
    }

    @Test fun sentenceFormattingAndNavigationBarSettingsRejectWrongJsonTypes() {
        for (key in listOf("smartSentenceFormatting", "hideSystemNavigationBar")) {
            for (invalid in listOf("true", 1, JSONObject.NULL)) {
                val settings = JSONObject(BackupJson.encodeSettings(expectedSettings)).put(key, invalid)
                assertThrows(IllegalArgumentException::class.java) { BackupJson.decodeSettings(settings.toString()) }
            }
        }
    }

    @Test fun practiceLimitAndChangedSiblingOrdersSurviveZipRestore() = runTest {
        val fixture = Fixture(this)
        fixture.populate()
        val reordered = contents.copy(
            folders = contents.folders.map { if (it.id == 30L) it.copy(sortOrder = 1) else it } +
                contents.folders.first().copy(id = 31, title = "Ensimmäinen", sortOrder = 0),
            cards = listOf(contents.cards.single().copy(sortOrder = 1),
                contents.cards.single().copy(id = 17, label = "Toinen", sortOrder = 0)),
        )
        fixture.database.contents = reordered
        repeat(3) { fixture.settings.consumeSyllablePractice("card_7") }
        val zip = fixture.export()
        assertTrue(JSONObject(unzip(zip).getValue("settings.json").decodeToString()).getBoolean("syllableLimitFirstThree"))
        fixture.settings.update { it.copy(syllableLimitFirstThree = false) }
        fixture.database.contents = contents
        fixture.service.restoreArchive(ByteArrayInputStream(zip))
        assertTrue(fixture.settings.settings.first().syllableLimitFirstThree)
        assertEquals(listOf(31L, 30L), fixture.database.contents.folders
            .filter { it.parentId == 20L }.sortedBy { it.sortOrder }.map { it.id })
        assertEquals(listOf(17L, 7L), fixture.database.contents.cards.sortedBy { it.sortOrder }.map { it.id })
        assertEquals(3, JSONObject(fixture.settings.practiceCountsSnapshot()).getInt("card_7"))
        assertFalse(fixture.settings.consumeSyllablePractice("card_7"))
    }

    @Test fun oldZipWithoutPracticeLimitDefaultsToFalse() = runTest {
        val fixture = Fixture(this)
        fixture.populate()
        val entries = unzip(fixture.export())
        val oldSettings = JSONObject(entries.getValue("settings.json").decodeToString()).apply {
            remove("syllableLimitFirstThree")
        }
        fixture.service.restoreArchive(ByteArrayInputStream(archive(entries +
            ("settings.json" to oldSettings.toString().toByteArray()))))
        assertFalse(fixture.settings.settings.first().syllableLimitFirstThree)
    }

    @Test fun failedRestorePreservesExistingPracticeCounters() = runTest {
        val fixture = Fixture(this)
        fixture.populate()
        val zip = fixture.export()
        repeat(3) { fixture.settings.consumeSyllablePractice("folder_20") }
        fixture.settings.consumeSyllablePractice("hotspot_10")
        val counts = fixture.settings.practiceCountsSnapshot()
        fixture.database.failBeforeCommit = true
        expectFailure { fixture.service.restoreArchive(ByteArrayInputStream(zip)) }
        assertEquals(counts, fixture.settings.practiceCountsSnapshot())
        assertFalse(fixture.settings.consumeSyllablePractice("folder_20"))
        assertTrue(fixture.settings.consumeSyllablePractice("hotspot_10"))
    }

    @Test fun olderSettingsUseNewScanDefaultsButRejectInvalidNewValues() {
        val old = JSONObject(BackupJson.encodeSettings(expectedSettings)).apply {
            remove("scanMethod"); remove("scanIncludeNavigation"); remove("scanShowManualControls")
        }
        assertEquals(expectedSettings.copy(scanMethod = ScanMethod.AUTOMATIC,
            scanIncludeNavigation = true, scanShowManualControls = true), BackupJson.decodeSettings(old.toString()))
        listOf("scanMethod" to "UNKNOWN", "scanIncludeNavigation" to "true",
            "scanShowManualControls" to 1).forEach { (key, value) ->
            try {
                BackupJson.decodeSettings(JSONObject(old.toString()).put(key, value).toString())
                fail("Virheellinen skannausasetus hyväksyttiin.")
            } catch (_: IllegalArgumentException) { }
        }
    }

    @Test fun allVsdShapesAndSymbolBackgroundRoundTrip() = runTest {
        val fixture = Fixture(this)
        fixture.populate()
        val geometry = listOf(
            VsdHotspotCoords.Rectangle(.1f, .2f, .3f, .4f),
            VsdHotspotCoords.Circle(.5f, .5f, .2f),
            VsdHotspotCoords.Freeform(listOf(VsdPoint(.1f, .1f), VsdPoint(.9f, .1f), VsdPoint(.5f, .8f))),
        )
        val original = contents.copy(
            folders = contents.folders.map { if (it.id == 30L) it.copy(vsdBgPath = "icon:home") else it },
            hotspots = geometry.mapIndexed { i, coords ->
                contents.hotspots.single().copy(id = 10L + i, shapeType = coords.shapeType,
                    coordsJson = VsdGeometry.encode(coords), scanIndex = i)
            },
        )
        fixture.database.contents = original
        val zip = fixture.export()
        assertFalse(unzip(zip).keys.any { it.startsWith("icon:") })
        fixture.service.restoreArchive(ByteArrayInputStream(zip))
        val restored = fixture.database.contents
        assertEquals("icon:home", restored.folders.first { it.id == 30L }.vsdBgPath)
        assertEquals(original.hotspots.map { it.coordsJson }, restored.hotspots.map { it.coordsJson })
        assertTrue(restored.hotspots.all { fixture.storage.resolve(it.audioPath!!).readText() == "sisältö:audio/hotspot.m4a" })
    }

    @Test fun malformedSettingsAndMediaReferencesAreRejectedWithoutChanges() = runTest {
        val fixture = Fixture(this)
        fixture.populate()
        val entries = unzip(fixture.export())
        val variants = listOf(
            entries + ("settings.json" to JSONObject(BackupJson.encodeSettings(expectedSettings))
                .put("editPinCode", "12").toString().toByteArray()),
            entries + ("settings.json" to JSONObject(BackupJson.encodeSettings(expectedSettings))
                .put("showMessageBar", "true").toString().toByteArray()),
            entries + ("settings.json" to JSONObject(BackupJson.encodeSettings(expectedSettings))
                .put("keepScreenOnUntilMinute", 60).toString().toByteArray()),
            entries + ("backup_data.json" to JSONObject(entries.getValue("backup_data.json").decodeToString()).apply {
                getJSONArray("kuvakortti").getJSONObject(0).put("audio_path", "audio/../../outside.m4a")
            }.toString().toByteArray()),
            entries + ("settings.json" to (BackupJson.encodeSettings(expectedSettings) + "{}").toByteArray()),
            entries + ("backup_data.json" to ("[".repeat(10_000) + "]".repeat(10_000)).toByteArray()),
        )
        variants.forEach {
            expectFailure { fixture.service.restoreArchive(ByteArrayInputStream(archive(it))) }
            assertEquals(contents, fixture.database.contents)
            assertEquals(expectedSettings, fixture.settings.settings.first())
            assertEquals(0, fixture.database.replacements)
        }
    }

    @Test fun veryDeepReversedFolderTreeUsesParentFirstOrderingWithoutRecursion() {
        val folders = (1L..5000L).map {
            KansioEntity(it, if (it == 1L) null else it - 1, "Kansio $it", bgColor = -1, textColor = -2)
        }.reversed()
        val sorted = BackupJson.validate(BackupContents(folders, emptyList(), emptyList(), emptyList()))
        assertEquals((1L..5000L).toList(), sorted.folders.map { it.id })
    }

    @Test fun missingExportMediaFailsExplicitly() = runTest {
        val fixture = Fixture(this)
        expectFailure { fixture.export() }
        assertEquals(contents, fixture.database.contents)
    }

    private suspend fun expectFailure(action: suspend () -> Unit) {
        try {
            action()
            fail("Virheellinen palautus hyväksyttiin.")
        } catch (error: IOException) {
            assertTrue(error.message!!.contains("Varmuuskopi"))
        }
    }

    private fun archive(entries: Map<String, ByteArray>): ByteArray = ByteArrayOutputStream().also { output ->
        ZipOutputStream(output).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name)); zip.write(bytes); zip.closeEntry()
            }
        }
    }.toByteArray()

    private fun unzip(bytes: ByteArray): Map<String, ByteArray> = buildMap {
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                put(entry.name, zip.readBytes())
            }
        }
    }
}
