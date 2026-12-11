package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.repository

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.*

data class BackupContents(
    val folders: List<KansioEntity>,
    val cards: List<KuvakorttiEntity>,
    val images: List<KuvaresurssiEntity>,
    val hotspots: List<VsdHotspotEntity>,
) {
    /** Iteratiivinen järjestys ei kuluta kutsupinoa syvissäkään kansiopuissa. */
    fun parentFirstFolders(): List<KansioEntity> {
        val ids = folders.map { it.id }.toSet()
        require(ids.size == folders.size && folders.all { it.parentId == null || it.parentId in ids }) {
            "Kansioiden tunnisteet tai yläkansiot ovat virheelliset."
        }
        val children = folders.groupBy { it.parentId }
        val queue = ArrayDeque(children[null].orEmpty())
        val ordered = mutableListOf<KansioEntity>()
        while (queue.isNotEmpty()) {
            val folder = queue.removeFirst()
            ordered += folder
            queue.addAll(children[folder.id].orEmpty())
        }
        require(ordered.size == folders.size) { "Kansioiden välisissä suhteissa on silmukka." }
        return ordered
    }

    val mediaPaths: Set<String> get() = buildSet {
        folders.forEach {
            it.audioPath?.let(::add)
            it.vsdBgPath?.takeUnless { path -> path.startsWith("icon:") }?.let(::add)
        }
        cards.forEach { it.audioPath?.let(::add) }
        images.forEach { if (!it.imagePath.startsWith("icon:")) add(it.imagePath) }
        hotspots.forEach { it.audioPath?.let(::add) }
    }

    fun mapMedia(paths: Map<String, String>) = copy(
        folders = folders.map { it.copy(audioPath = it.audioPath?.let(paths::getValue),
            vsdBgPath = it.vsdBgPath?.let { path -> if (path.startsWith("icon:")) path else paths.getValue(path) }) },
        cards = cards.map { it.copy(audioPath = it.audioPath?.let(paths::getValue)) },
        images = images.map { it.copy(imagePath = paths[it.imagePath] ?: it.imagePath) },
        hotspots = hotspots.map { it.copy(audioPath = it.audioPath?.let(paths::getValue)) },
    )
}

interface BackupRepository {
    suspend fun exportContents(): BackupContents

    /** beforeCommit kuuluu transaktioon: sen virhe peruuttaa kaikki tietokantamuutokset. */
    suspend fun replaceContents(contents: BackupContents, beforeCommit: suspend () -> Unit)
}
