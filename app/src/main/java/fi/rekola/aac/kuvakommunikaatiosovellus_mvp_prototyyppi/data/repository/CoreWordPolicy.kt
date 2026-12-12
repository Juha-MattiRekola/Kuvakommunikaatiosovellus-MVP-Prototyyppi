package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.repository

object CoreWordPolicy {
    const val LIMIT = 6
    const val LIMIT_MESSAGE = "Ydinsanojen enimmäismäärä on 6 kappaletta. Jos haluat lisätä tämän kortin ydinsanoihin, poista ensin vähintään yksi nykyisistä ydinsanoista."

    fun canToggle(isPinned: Boolean, otherPinnedCount: Int): Boolean =
        isPinned || otherPinnedCount < LIMIT
}
