package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.backup

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.*
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.StarterVocabulary
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.*
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.repository.BackupContents
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.repository.CoreWordPolicy
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.WordFormsParser
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.VsdGeometry
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

internal object BackupJson {
    const val SCHEMA_VERSION = 1

    private fun obj(vararg values: Pair<String, Any?>) = JSONObject().apply {
        values.forEach { (key, value) -> put(key, value ?: JSONObject.NULL) }
    }

    private const val LIBRARY_IMAGES = "library_images"
    private const val PRACTICE_COUNTS = "syllable_practice_counts_json"
    private val practiceKey = Regex("(card|folder|hotspot)_[0-9]+")

    fun encode(data: BackupContents, libraryImages: Set<String>? = null): String = obj(
        "schema_version" to SCHEMA_VERSION,
        "kansio" to JSONArray(data.folders.map {
            obj("id" to it.id, "parent_id" to it.parentId, "title" to it.title,
                "audio_path" to it.audioPath, "audio_start_ms" to it.audioStartMs, "audio_end_ms" to it.audioEndMs,
                "bg_color" to it.bgColor, "text_color" to it.textColor, "border_color" to it.textColor,
                "page_type" to it.pageType,
                "vsd_bg_path" to it.vsdBgPath, "sort_order" to it.sortOrder, "is_deleted" to false)
        }),
        "kuvakortti" to JSONArray(data.cards.map {
            obj("id" to it.id, "folder_id" to it.folderId, "label" to it.label, "speech_text" to it.speechText,
                "audio_path" to it.audioPath, "audio_start_ms" to it.audioStartMs, "audio_end_ms" to it.audioEndMs,
                "audio_volume" to it.audioVolume, "speech_rate" to it.speechRate, "speech_pitch" to it.speechPitch,
                "bg_color" to it.bgColor, "border_color" to it.borderColor, "text_color" to it.textColor,
                "is_core_word" to it.isCoreWord, "word_forms" to it.wordForms,
                "sort_order" to it.sortOrder, "is_deleted" to false)
        }),
        "kuvaresurssi" to JSONArray(data.images.map {
            obj("id" to it.id, "folder_id" to it.folderId, "card_id" to it.cardId, "image_path" to it.imagePath,
                "scale" to it.scale, "offset_x" to it.offsetX, "offset_y" to it.offsetY, "sort_order" to it.sortOrder)
        }),
        "vsd_hotspot" to JSONArray(data.hotspots.map {
            obj("id" to it.id, "folder_id" to it.folderId, "target_id" to it.targetId, "label" to it.label,
                "audio_path" to it.audioPath, "shape_type" to it.shapeType, "coords_json" to it.coordsJson,
                "show_outline" to it.showOutline, "scan_index" to it.scanIndex, "is_deleted" to false,
                "word_forms" to it.wordForms)
        }),
    ).apply {
        if (libraryImages != null) put(LIBRARY_IMAGES, JSONArray(libraryImages.sorted()))
    }.toString()

    fun decodeLibraryImages(text: String): Set<String>? = parseObject(text).run {
        if (!has(LIBRARY_IMAGES)) return null
        val array = getJSONArray(LIBRARY_IMAGES)
        buildSet {
            for (index in 0 until array.length()) {
                val path = array.get(index)
                require(path is String && add(path)) { "Kuvakirjaston tiedostolista on virheellinen." }
            }
        }
    }

    fun decode(text: String): BackupContents {
        val root = parseObject(text)
        require(root.int("schema_version") == SCHEMA_VERSION) { "Varmuuskopion versiota ei tueta." }
        return validate(BackupContents(
            root.rows("kansio") {
                require(!bool("is_deleted"))
                KansioEntity(long("id"), nullableLong("parent_id"), string("title"), nullableString("audio_path"),
                    int("audio_start_ms"), int("audio_end_ms"), int("bg_color"),
                    if (has("border_color")) int("border_color") else int("text_color"),
                    string("page_type"), nullableString("vsd_bg_path"), int("sort_order"))
            },
            root.rows("kuvakortti") {
                require(!bool("is_deleted"))
                KuvakorttiEntity(long("id"), long("folder_id"), string("label"), nullableString("speech_text"),
                    nullableString("audio_path"), int("audio_start_ms"), int("audio_end_ms"), float("audio_volume"),
                    float("speech_rate"), float("speech_pitch"), int("bg_color"), int("border_color"),
                    int("text_color"), bool("is_core_word"), nullableString("word_forms"), int("sort_order"))
            },
            root.rows("kuvaresurssi") {
                KuvaresurssiEntity(long("id"), nullableLong("folder_id"), nullableLong("card_id"), string("image_path"),
                    float("scale"), float("offset_x"), float("offset_y"), int("sort_order"))
            },
            root.rows("vsd_hotspot") {
                require(!bool("is_deleted"))
                VsdHotspotEntity(long("id"), long("folder_id"), nullableLong("target_id"), string("label"),
                    nullableString("audio_path"), string("shape_type"), string("coords_json"),
                    bool("show_outline"), int("scan_index"),
                    wordForms = if (has("word_forms")) nullableString("word_forms") else null)
            },
        ))
    }

    fun validate(data: BackupContents): BackupContents {
        fun ids(values: List<Long>): Set<Long> {
            require(values.all { it > 0 } && values.toSet().size == values.size) {
                "Varmuuskopiossa on virheellisiä tai toistuvia tunnisteita."
            }
            return values.toSet()
        }
        val folders = ids(data.folders.map { it.id })
        val cards = ids(data.cards.map { it.id })
        ids(data.images.map { it.id })
        ids(data.hotspots.map { it.id })
        require(data.folders.any { it.id == StarterVocabulary.ROOT_ID && it.parentId == null }) {
            "Varmuuskopiosta puuttuu aloitussivu."
        }
        fun trim(start: Int, end: Int) {
            require(start >= 0 && end >= 0 && (end == 0 || end > start)) { "Äänitteen rajaus on virheellinen." }
        }
        data.folders.forEach {
            require(!it.isDeleted && it.title.isNotBlank() && (it.parentId == null || it.parentId in folders))
            trim(it.audioStartMs, it.audioEndMs)
        }
        data.cards.forEach {
            require(!it.isDeleted && it.folderId in folders && it.label.isNotBlank())
            require(it.audioVolume in 0f..1f && it.speechRate.isFinite() && it.speechRate > 0 &&
                it.speechPitch.isFinite() && it.speechPitch > 0)
            trim(it.audioStartMs, it.audioEndMs)
            WordFormsParser.parse(it.wordForms)
        }
        require(data.cards.count { it.isCoreWord } <= CoreWordPolicy.LIMIT) { CoreWordPolicy.LIMIT_MESSAGE }
        data.images.forEach {
            require((it.folderId == null) != (it.cardId == null)) { "Kuvalla pitää olla yksi omistaja." }
            require((it.folderId == null || it.folderId in folders) && (it.cardId == null || it.cardId in cards))
            require(it.scale.isFinite() && it.scale > 0 && it.offsetX.isFinite() && it.offsetY.isFinite())
            require(it.imagePath.isNotBlank() && it.imagePath != "icon:")
        }
        data.hotspots.forEach {
            WordFormsParser.parse(it.wordForms)
            require(!it.isDeleted && it.folderId in folders && (it.targetId == null || it.targetId in folders))
            parse(it.coordsJson)
            VsdGeometry.decode(it.shapeType, it.coordsJson)
            require(it.scanIndex >= 0) { "Skannausjärjestys on virheellinen." }
        }

        return data.copy(folders = data.parentFirstFolders())
    }

    fun encodeSettings(s: AppSettings, practiceCounts: String? = null): String = obj(
        "portraitColumns" to s.portraitColumns, "landscapeColumns" to s.landscapeColumns,
        "shortenLongTileLabels" to s.shortenLongTileLabels,
        "showMessageBar" to s.showMessageBar, "showMessageBarArrows" to s.showMessageBarArrows,
        "smartSentenceFormatting" to s.smartSentenceFormatting,
        "hideSystemNavigationBar" to s.hideSystemNavigationBar,
        "navBarPosition" to s.navBarPosition.name, "showGridScrollArrows" to s.showGridScrollArrows,
        "minPressDurationMs" to s.minPressDurationMs, "doubleTapBlockMs" to s.doubleTapBlockMs,
        "enlargeSpeed" to s.enlargeSpeed.name, "hapticFeedbackEnabled" to s.hapticFeedbackEnabled,
        "globalAudioVolume" to s.globalAudioVolume, "globalSpeechRate" to s.globalSpeechRate,
        "globalSpeechPitch" to s.globalSpeechPitch, "speakOnCardTap" to s.speakOnCardTap,
        "wordSupportMode" to s.wordSupportMode.name, "editProtectionType" to s.editProtectionType.name,
        "syllableLimitFirstThree" to s.syllableLimitFirstThree,
        "editPinCode" to s.editPinCode, "keepScreenOnMode" to s.keepScreenOnMode.name,
        "keepScreenOnMinutes" to s.keepScreenOnMinutes, "keepScreenOnUntilHour" to s.keepScreenOnUntilHour,
        "keepScreenOnUntilMinute" to s.keepScreenOnUntilMinute, "scanModeEnabled" to s.scanModeEnabled,
        "scanIntervalMs" to s.scanIntervalMs,
        "scanMethod" to s.scanMethod.name, "scanIncludeNavigation" to s.scanIncludeNavigation,
        "scanShowManualControls" to s.scanShowManualControls,
    ).apply {
        if (practiceCounts != null) put(PRACTICE_COUNTS, validatedPracticeCounts(parseObject(practiceCounts)))
    }.toString()

    fun decodePracticeCounts(text: String): String = parseObject(text).run {
        if (!has(PRACTICE_COUNTS)) "{}" else validatedPracticeCounts(getJSONObject(PRACTICE_COUNTS)).toString()
    }

    private fun validatedPracticeCounts(counts: JSONObject): JSONObject = counts.apply {
        keys().forEach { key ->
            require(practiceKey.matches(key) && long(key) in 0L..3L) { "Harjoittelulaskuri on virheellinen." }
        }
    }

    fun decodeSettings(text: String): AppSettings = parseObject(text).run {
        val defaults = AppSettings()
        AppSettings(
            portraitColumns = int("portraitColumns"), landscapeColumns = int("landscapeColumns"),
            shortenLongTileLabels = if (has("shortenLongTileLabels")) bool("shortenLongTileLabels") else false,
            showMessageBar = bool("showMessageBar"), showMessageBarArrows = bool("showMessageBarArrows"),
            smartSentenceFormatting = if (has("smartSentenceFormatting")) bool("smartSentenceFormatting")
                else defaults.smartSentenceFormatting,
            hideSystemNavigationBar = if (has("hideSystemNavigationBar")) bool("hideSystemNavigationBar")
                else defaults.hideSystemNavigationBar,
            navBarPosition = enumValueOf(string("navBarPosition")), showGridScrollArrows = bool("showGridScrollArrows"),
            minPressDurationMs = long("minPressDurationMs"), doubleTapBlockMs = long("doubleTapBlockMs"),
            enlargeSpeed = enumValueOf(string("enlargeSpeed")), hapticFeedbackEnabled = bool("hapticFeedbackEnabled"),
            globalAudioVolume = float("globalAudioVolume"), globalSpeechRate = float("globalSpeechRate"),
            globalSpeechPitch = float("globalSpeechPitch"), speakOnCardTap = bool("speakOnCardTap"),
            wordSupportMode = enumValueOf(string("wordSupportMode")),
            syllableLimitFirstThree = if (has("syllableLimitFirstThree")) bool("syllableLimitFirstThree") else false,
            editProtectionType = enumValueOf(string("editProtectionType")), editPinCode = string("editPinCode"),
            keepScreenOnMode = enumValueOf(string("keepScreenOnMode")), keepScreenOnMinutes = int("keepScreenOnMinutes"),
            keepScreenOnUntilHour = int("keepScreenOnUntilHour"), keepScreenOnUntilMinute = int("keepScreenOnUntilMinute"),
            scanModeEnabled = if (has("scanModeEnabled")) bool("scanModeEnabled") else AppSettings().scanModeEnabled,
            scanIntervalMs = if (has("scanIntervalMs")) long("scanIntervalMs") else AppSettings().scanIntervalMs,
            scanMethod = if (has("scanMethod")) enumValueOf(string("scanMethod")) else ScanMethod.AUTOMATIC,
            scanIncludeNavigation = if (has("scanIncludeNavigation")) bool("scanIncludeNavigation") else true,
            scanShowManualControls = if (has("scanShowManualControls")) bool("scanShowManualControls") else true,
        ).also {
            // ZIP v1 hyväksyy edelleen 2 ja 8. Näkymä käyttää rajattua landscapeGridColumns-arvoa.
            require(it.portraitColumns in 1..5 && it.landscapeColumns in 2..8 &&
                it.minPressDurationMs in 0..1500 && it.doubleTapBlockMs in 0..4000 &&
                it.globalSpeechRate in 0.5f..2f && it.globalSpeechPitch in 0.5f..2f &&
                it.globalAudioVolume in 0f..1f && it.editPinCode.matches(Regex("[0-9]{4}")) &&
                it.keepScreenOnMinutes in 1..1440 && it.keepScreenOnUntilHour in 0..23 &&
                it.keepScreenOnUntilMinute in 0..59 && it.scanIntervalMs in 1000..5000) {
                "Varmuuskopion asetukset ovat virheelliset."
            }
        }
    }

    private fun parseObject(text: String): JSONObject = parse(text) as? JSONObject
        ?: throw IllegalArgumentException("Varmuuskopion rakenne on virheellinen.")

    private fun parse(text: String): Any {
        var depth = 0
        var quoted = false
        var escaped = false
        // Rajaa sisäkkäisyys ennen org.json-jäsennystä, jotta viallinen tiedosto ei täytä kutsupinoa.
        text.forEach { char ->
            if (quoted) {
                if (escaped) escaped = false
                else if (char == '\\') escaped = true
                else if (char == '"') quoted = false
            } else when (char) {
                '"' -> quoted = true
                '\'' -> throw IllegalArgumentException("Varmuuskopion tekstin lainausmerkit ovat virheelliset.")
                '{', '[' -> { depth++; require(depth <= 64) { "Varmuuskopion rakenne on liian syvä." } }
                '}', ']' -> { depth--; require(depth >= 0) { "Varmuuskopion rakenne on virheellinen." } }
            }
        }
        require(!quoted && depth == 0) { "Varmuuskopion rakenne on kesken." }
        val reader = JSONTokener(text)
        val value = reader.nextValue()
        require(reader.nextClean() == '\u0000') { "Varmuuskopion lopussa on ylimääräistä tietoa." }
        return value
    }

    private fun JSONObject.string(key: String) = (get(key) as? String)
        ?: throw IllegalArgumentException("Varmuuskopion tekstikenttä on virheellinen: $key")
    private fun JSONObject.bool(key: String) = (get(key) as? Boolean)
        ?: throw IllegalArgumentException("Varmuuskopion valinta on virheellinen: $key")
    private fun JSONObject.long(key: String): Long {
        val number = get(key)
        require(number is Int || number is Long) { "Varmuuskopion kokonaisluku on virheellinen: $key" }
        return (number as Number).toLong()
    }
    private fun JSONObject.int(key: String): Int = long(key).also {
        require(it in Int.MIN_VALUE..Int.MAX_VALUE)
    }.toInt()
    private fun JSONObject.float(key: String): Float {
        val number = get(key) as? Number ?: throw IllegalArgumentException("Virheellinen luku: $key")
        return number.toFloat().also { require(it.isFinite()) }
    }
    private fun JSONObject.nullableLong(key: String): Long? = if (get(key) == JSONObject.NULL) null else long(key)
    private fun JSONObject.nullableString(key: String): String? = if (get(key) == JSONObject.NULL) null else string(key)
    private fun <T> JSONObject.rows(key: String, read: JSONObject.() -> T): List<T> {
        val array = getJSONArray(key)
        return List(array.length()) { array.getJSONObject(it).read() }
    }
}
