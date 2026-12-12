package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.edit

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KuvakorttiEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.CardWithImages
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.repository.CoreWordPolicy
import org.junit.Assert.*
import org.junit.Test

class CoreWordPolicyTest {
    private fun card(id: Long, pinned: Boolean = true) =
        KuvakorttiEntity(id, 1, "Kortti", bgColor = -1, borderColor = -1, textColor = -2, isCoreWord = pinned)

    @Test fun sixthIsAllowedButSeventhIsDisabledAndExistingCanUnpin() {
        assertEquals(6, CoreWordPolicy.LIMIT)
        assertTrue(CoreWordPolicy.canToggle(false, 5))
        assertFalse(CoreWordPolicy.canToggle(false, 6))
        assertTrue(CoreWordPolicy.canToggle(true, 6))
    }

    @Test fun sixOtherCardsDisableUncheckedSwitch() {
        val state = EditUiState(coreWords = (1L..6L).map { CardWithImages(card(it), emptyList()) },
            drafts = listOf(ContentDraft(card = card(7, false))))
        assertFalse(state.canToggleCore)
        assertTrue(state.copy(drafts = listOf(ContentDraft(card = card(1)))).canToggleCore)
    }

    @Test fun draftUnpinReleasesSlotAndNewDraftPinsConsumeSlots() {
        val state = EditUiState(coreWords = (1L..6L).map { CardWithImages(card(it), emptyList()) },
            drafts = listOf(ContentDraft(card = card(1, false)), ContentDraft(card = card(7, false))), draftIndex = 1)
        assertTrue(state.canToggleCore)
        assertFalse(state.copy(drafts = state.drafts + ContentDraft(card = card(0))).canToggleCore)
    }
}
