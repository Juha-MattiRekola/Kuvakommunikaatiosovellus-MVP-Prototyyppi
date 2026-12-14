package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain

object ContentOrdering {
    fun moveTo(ids: List<Long>, id: Long, targetId: Long): List<Long> {
        require(ids.distinct().size == ids.size && id in ids && targetId in ids) {
            "Kohteiden järjestys on muuttunut."
        }
        val target = ids.indexOf(targetId)
        return ids.toMutableList().apply { add(target, removeAt(indexOf(id))) }
    }

    fun move(ids: List<Long>, id: Long, delta: Int): List<Long> {
        require(delta == -1 || delta == 1) { "Valitse siirto taaksepäin tai eteenpäin." }
        require(ids.distinct().size == ids.size && id in ids) { "Kohteiden järjestys on muuttunut." }
        val index = ids.indexOf(id)
        val target = (index + delta).coerceIn(0, ids.lastIndex)
        return ids.toMutableList().apply { add(target, removeAt(index)) }
    }
}
