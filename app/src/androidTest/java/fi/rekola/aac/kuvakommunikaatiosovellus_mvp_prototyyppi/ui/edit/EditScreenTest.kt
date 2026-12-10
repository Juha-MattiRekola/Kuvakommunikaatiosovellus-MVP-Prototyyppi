package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.edit

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.AacApplication
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.MainActivity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.*
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.*
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.usage.UsageViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*

class EditScreenTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val usage get() = ViewModelProvider(compose.activity)[UsageViewModel::class.java]
    private val edit get() = ViewModelProvider(compose.activity)[EditViewModel::class.java]
    private val container get() = (compose.activity.application as AacApplication).container
    private val repository get() = container.repository
    private lateinit var settings: AppSettings
    private var folderId = 0L
    private var cardId = 0L

    @Before fun prepare() {
        compose.waitUntil(10_000) { usage.uiState.value.isReady }
        settings = usage.uiState.value.settings
        runBlocking {
            repository.updateSettings { settings.copy(editProtectionType = EditProtectionType.NONE,
                minPressDurationMs = 2000, doubleTapBlockMs = 2000) }
            folderId = repository.insertFolder(KansioEntity(parentId = 1, title = "Muokkaustestin kansio",
                bgColor = -1, textColor = 0xFF000000.toInt()))
            cardId = repository.insertCard(KuvakorttiEntity(folderId = folderId, label = "Testikortti",
                bgColor = -1, borderColor = 0xFF000000.toInt(), textColor = 0xFF000000.toInt()))
        }
        compose.waitUntil { usage.uiState.value.settings.editProtectionType == EditProtectionType.NONE }
        compose.runOnIdle { usage.openFolder(folderId) }
        compose.waitUntil { usage.uiState.value.isReady && usage.uiState.value.currentFolderId == folderId }
        compose.onNodeWithContentDescription("Avaa aikuisen lukitus").performClick()
        compose.onNodeWithText("Siirrytäänkö muokkaustilaan?").assertIsDisplayed()
        compose.onNodeWithText("Avaa", substring = false).performClick()
        compose.onNodeWithText("Muokkaustila", substring = false).assertIsDisplayed()
        compose.waitUntil { !edit.uiState.value.loading }
    }

    @After fun cleanup() {
        if (::settings.isInitialized) {
            compose.runOnIdle { usage.goHome() }
            runBlocking {
                if (folderId != 0L) container.mediaStorageManager.deleteFiles(repository.deleteFolder(folderId))
                repository.updateSettings { settings }
            }
        }
        compose.activityRule.scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }

    @Test fun doubleTapEditsWithoutUsageDelayAndBackSaves() {
        compose.onNodeWithContentDescription("Kuvakortti: Testikortti").performTouchInput { doubleClick() }
        compose.onNodeWithText("Tekstivastine").performTextReplacement("Tallennettu kortti")
        compose.onNodeWithText("Takaisin", substring = false).performClick()
        compose.waitUntil { edit.uiState.value.drafts.isEmpty() }
        assertEquals("Tallennettu kortti", runBlocking { repository.observeCard(cardId).first()!!.card.label })
        compose.onNodeWithContentDescription("Kuvakortti: Tallennettu kortti").assertIsDisplayed()
    }

    @Test fun cancelDoesNotChangeExistingCard() {
        compose.onNodeWithContentDescription("Kuvakortti: Testikortti").performTouchInput { doubleClick() }
        compose.onNodeWithText("Tekstivastine").performTextReplacement("Peruutettu")
        compose.onNodeWithText("Peruuta", substring = false).performClick()
        compose.waitUntil { edit.uiState.value.drafts.isEmpty() }
        assertEquals("Testikortti", runBlocking { repository.observeCard(cardId).first()!!.card.label })
    }

    @Test fun systemBackAutomaticallySavesNewFolder() {
        compose.onNodeWithContentDescription("Lisää sisältöä").performClick()
        compose.onNodeWithText("Uusi alikansio").performClick()
        compose.onNodeWithText("Tekstivastine").performTextInput("Tallennettu alikansio")
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitUntil { edit.uiState.value.drafts.isEmpty() }
        assertEquals("Tallennettu alikansio", runBlocking { repository.observeChildren(folderId).first().single().folder.title })
    }

    @Test fun bulkEditingArrowsKeepBothCardsUnsavedUntilBack() {
        val second = runBlocking {
            repository.insertCard(KuvakorttiEntity(folderId = folderId, label = "Toinen kortti",
                bgColor = -1, borderColor = 0xFF000000.toInt(), textColor = 0xFF000000.toInt()))
        }
        compose.waitUntil { edit.uiState.value.cards.size == 2 }
        compose.onNodeWithContentDescription("Kuvakortti: Testikortti").performTouchInput { longClick() }
        compose.waitUntil { edit.uiState.value.selectedCards.size == 1 }
        compose.onNodeWithContentDescription("Kuvakortti: Toinen kortti").performClick()
        compose.waitUntil { edit.uiState.value.selectedCards.size == 2 }
        compose.onNodeWithText("Muokkaa valittuja").performClick()
        compose.onNodeWithText("Tekstivastine").performTextReplacement("Ensimmäinen muutos")
        compose.onNodeWithContentDescription("Seuraava kuvakortti").performClick()
        compose.onNodeWithText("Tekstivastine").performTextReplacement("Toinen muutos")
        compose.onNodeWithContentDescription("Edellinen kuvakortti").performClick()
        compose.onNodeWithText("Tekstivastine").assertTextContains("Ensimmäinen muutos")
        assertEquals("Testikortti", runBlocking { repository.observeCard(cardId).first()!!.card.label })
        compose.onNodeWithText("Takaisin", substring = false).performClick()
        compose.waitUntil { edit.uiState.value.drafts.isEmpty() }
        assertEquals("Ensimmäinen muutos", runBlocking { repository.observeCard(cardId).first()!!.card.label })
        assertEquals("Toinen muutos", runBlocking { repository.observeCard(second).first()!!.card.label })
    }

    @Test fun longPressDeletesAndUndoRestoresBeforeExit() {
        compose.onNodeWithContentDescription("Kuvakortti: Testikortti").performTouchInput { longClick() }
        compose.onNodeWithText("Poista valitut").assertIsEnabled().performClick()
        compose.waitUntil { edit.uiState.value.undoCount == 1 }
        assertNull(runBlocking { repository.observeCard(cardId).first() })
        compose.onNodeWithText("Kumoa (1)").performClick()
        compose.waitUntil { edit.uiState.value.undoCount == 0 }
        compose.onNodeWithContentDescription("Kuvakortti: Testikortti").assertIsDisplayed()
        compose.onNodeWithText("Poistu muokkaustilasta").performClick()
        compose.onNodeWithContentDescription("Avaa aikuisen lukitus").assertIsDisplayed()
        assertFalse(edit.uiState.value.sessionUnlocked)
    }

    @Test fun newCardUsesSearchableSymbolLibraryAndAutomaticSave() {
        compose.onNodeWithContentDescription("Lisää sisältöä").performClick()
        compose.onNodeWithText("Lisää kansioon: Muokkaustestin kansio").assertIsDisplayed()
        compose.onNodeWithText("Uusi kuvakortti").performClick()
        compose.onNodeWithText("Symbolikirjasto").performScrollTo().performClick()
        compose.onNodeWithText("Hae symbolia").performTextInput("Omena")
        compose.onNode(hasText("Omena", substring = false) and !hasSetTextAction()).performClick()
        compose.onNodeWithText("Takaisin", substring = false).performClick()
        compose.waitUntil { edit.uiState.value.drafts.isEmpty() }
        val card = runBlocking { repository.observeFolderCards(folderId).first().first { it.card.label == "Omena" } }
        assertEquals("icon:nutrition", card.images.single().imagePath)
    }

    @Test fun rotationKeepsProtectionGrantAndUnsavedDraft() {
        compose.onNodeWithContentDescription("Kuvakortti: Testikortti").performTouchInput { doubleClick() }
        compose.onNodeWithText("Tekstivastine").performTextReplacement("Keskeneräinen")
        compose.activityRule.scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        compose.waitUntil(10_000) { compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE }
        assertTrue(edit.uiState.value.sessionUnlocked)
        compose.onNodeWithText("Tekstivastine").assertTextContains("Keskeneräinen")
        compose.onNodeWithText("Peruuta", substring = false).performClick()
        compose.waitUntil { edit.uiState.value.drafts.isEmpty() }
    }
}
