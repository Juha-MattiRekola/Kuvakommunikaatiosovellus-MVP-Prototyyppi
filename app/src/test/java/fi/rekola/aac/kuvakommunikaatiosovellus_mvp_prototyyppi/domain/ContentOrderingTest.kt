package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain

import org.junit.Assert.*
import org.junit.Test

class ContentOrderingTest {
    @Test fun movesAdjacentItemsWithoutChangingMembership() {
        assertEquals(listOf(2L, 1L, 3L), ContentOrdering.move(listOf(1, 2, 3), 2, -1))
        assertEquals(listOf(1L, 3L, 2L), ContentOrdering.move(listOf(1, 2, 3), 2, 1))
    }

    @Test fun boundariesDoNotWrap() {
        val ids = listOf(1L, 2L, 3L)
        assertEquals(ids, ContentOrdering.move(ids, 1, -1))
        assertEquals(ids, ContentOrdering.move(ids, 3, 1))
        assertEquals(listOf(7L), ContentOrdering.move(listOf(7), 7, 1))
    }

    @Test fun rejectsMissingDuplicateAndInvalidMoves() {
        assertThrows(IllegalArgumentException::class.java) { ContentOrdering.move(listOf(1), 2, 1) }
        assertThrows(IllegalArgumentException::class.java) { ContentOrdering.move(listOf(1, 1), 1, 1) }
        assertThrows(IllegalArgumentException::class.java) { ContentOrdering.move(listOf(1), 1, 0) }
    }
}
