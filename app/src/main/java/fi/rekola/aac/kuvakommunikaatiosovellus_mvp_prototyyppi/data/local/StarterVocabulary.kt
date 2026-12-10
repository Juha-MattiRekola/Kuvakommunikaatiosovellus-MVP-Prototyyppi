package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KansioEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KuvakorttiEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KuvaresurssiEntity

object StarterVocabulary {
    const val ROOT_ID = 1L
    private const val TEXT = 0xFF202124.toInt()
    private const val BORDER = 0xFF455A64.toInt()
    private const val NEUTRAL = 0xFFF1F3F4.toInt()
    private const val FOOD = 0xFFFFE0B2.toInt()
    private const val ACTION = 0xFFC8E6C9.toInt()
    private const val FEELING = 0xFFE1D5E7.toInt()
    private const val HOME = 0xFFCFDFEF.toInt()

    val folders: List<KansioEntity> = listOf(
        KansioEntity(id = ROOT_ID, title = "Aloitussivu", bgColor = NEUTRAL, textColor = TEXT),
        KansioEntity(id = 2, parentId = ROOT_ID, title = "Ruoka ja juoma", bgColor = FOOD, textColor = TEXT),
        KansioEntity(id = 3, parentId = ROOT_ID, title = "Toiminta", bgColor = ACTION, textColor = TEXT, sortOrder = 1),
        KansioEntity(id = 4, parentId = ROOT_ID, title = "Tunteet", bgColor = FEELING, textColor = TEXT, sortOrder = 2),
        KansioEntity(id = 5, parentId = ROOT_ID, title = "Koti ja koulu", bgColor = HOME, textColor = TEXT, sortOrder = 3),
    )

    private data class Word(val label: String, val icon: String, val syllables: String, val forms: List<String>)

    private val core = listOf(
        Word("Kyllä", "check", "kyl-lä", listOf("kyllä")),
        Word("Ei", "close", "ei", listOf("ei")),
        Word("Tein virheen", "undo", "tein vir-heen", listOf("teen virheen", "tein virheen")),
        Word("Toistaisitko uudelleen", "replay", "tois-tai-sit-ko uu-del-leen", listOf("toista", "toistaisitko")),
        Word("Tarvitsen apua", "sos", "tar-vit-sen a-pu-a", listOf("tarvitsen apua", "tarvitsin apua")),
    )
    private val categories = listOf(
        listOf(
            Word("Vesi", "water_drop", "ve-si", listOf("vesi", "vettä", "veden")),
            Word("Leipä", "bakery_dining", "lei-pä", listOf("leipä", "leipää", "leivän")),
            Word("Omena", "nutrition", "o-me-na", listOf("omena", "omenaa", "omenan")),
            Word("Maito", "local_drink", "mai-to", listOf("maito", "maitoa", "maidon")),
            Word("Ruoka", "restaurant", "ruo-ka", listOf("ruoka", "ruokaa", "ruoan")),
        ),
        listOf(
            Word("Leikkiä", "toys", "leik-ki-ä", listOf("leikkiä", "leikin", "leikitään")),
            Word("Mennä", "directions_run", "men-nä", listOf("mennä", "menen", "mennään")),
            Word("Nukkua", "bedtime", "nuk-ku-a", listOf("nukkua", "nukun", "nukutaan")),
            Word("Syödä", "restaurant", "syö-dä", listOf("syödä", "syön", "syödään")),
            Word("Juoda", "local_drink", "juo-da", listOf("juoda", "juon", "juodaan")),
        ),
        listOf(
            Word("Iloinen", "sentiment_satisfied", "i-loi-nen", listOf("iloinen", "iloista", "iloisen")),
            Word("Surullinen", "sentiment_dissatisfied", "su-rul-li-nen", listOf("surullinen", "surullista", "surullisen")),
            Word("Vihainen", "mood_bad", "vi-hai-nen", listOf("vihainen", "vihaista", "vihaisen")),
            Word("Väsynyt", "bedtime", "vä-sy-nyt", listOf("väsynyt", "väsynyttä", "väsyneen")),
            Word("Pelottaa", "sentiment_very_dissatisfied", "pe-lot-taa", listOf("pelottaa", "pelotti", "pelottava")),
        ),
        listOf(
            Word("Koti", "home", "ko-ti", listOf("koti", "kotona", "kotiin")),
            Word("Koulu", "school", "kou-lu", listOf("koulu", "koulussa", "kouluun")),
            Word("Vessa", "wc", "ves-sa", listOf("vessa", "vessassa", "vessaan")),
            Word("Kirja", "menu_book", "kir-ja", listOf("kirja", "kirjaa", "kirjan")),
            Word("Kaveri", "people", "ka-ve-ri", listOf("kaveri", "kaverin", "kaverille")),
        ),
    )

    // wordForms on JSON: syllables sisältää tavutuksen, inflections taivutusmuotojen listan.
    private fun card(id: Long, folder: KansioEntity, word: Word, order: Int, coreWord: Boolean) =
        KuvakorttiEntity(
            id = id, folderId = folder.id, label = word.label, speechText = word.label,
            bgColor = folder.bgColor, borderColor = BORDER, textColor = TEXT,
            isCoreWord = coreWord, sortOrder = order,
            wordForms = """{"syllables":"${word.syllables}","inflections":[${word.forms.joinToString(",") { "\"$it\"" }}]}""",
        )

    val cards: List<KuvakorttiEntity> = buildList {
        core.forEachIndexed { index, word -> add(card(index + 1L, folders.first(), word, index, true)) }
        categories.forEachIndexed { category, words ->
            words.forEachIndexed { index, word ->
                add(card(6L + category * 5 + index, folders[category + 1], word, index, false))
            }
        }
    }

    val images: List<KuvaresurssiEntity> = buildList {
        val folderIcons = listOf("home", "restaurant", "directions_run", "sentiment_satisfied", "school")
        folders.forEachIndexed { index, folder ->
            add(KuvaresurssiEntity(id = index + 1L, folderId = folder.id, imagePath = "icon:${folderIcons[index]}"))
        }
        val words = core + categories.flatten()
        cards.forEachIndexed { index, card ->
            add(KuvaresurssiEntity(id = index + 6L, cardId = card.id, imagePath = "icon:${words[index].icon}"))
        }
    }
}
