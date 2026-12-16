package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.edit

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.*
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

    @Test fun landscapeToolbarStaysOnOneRowAndModesKeepCardsTall() {
        compose.activityRule.scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        compose.waitUntil(10_000) { compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE }
        val tops = listOf("Poistu muokkaustilasta", "Muokkaa ydinsanoja", "Järjestä", "Poista", "Kumoa (0)", "Asetukset")
            .map { label ->
                compose.onNodeWithContentDescription(label).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
                    .getUnclippedBoundsInRoot().top
            }
        assertEquals(1, tops.distinct().size)
        compose.onNodeWithContentDescription("Kumoa (0)").assertIsNotEnabled()
        val arrange = compose.onNodeWithContentDescription("Järjestä")
        val delete = compose.onNodeWithContentDescription("Poista")
        val tile = compose.onNodeWithContentDescription("Kuvakortti: Testikortti")
        arrange.performClick().assertIsSelected()
        val size = tile.getUnclippedBoundsInRoot()
        assertTrue(size.height >= size.width || size.height >= 96.dp)
        compose.onNodeWithContentDescription("Raahauskahva: Testikortti").performClick()
        compose.onNodeWithText("Valittu kohde: 1 / 1").assertExists()
        delete.performClick().assertIsSelected()
        arrange.assertIsNotSelected()
        tile.assertHeightIsEqualTo(size.height).performTouchInput { click() }
        compose.onNodeWithText("Poista valitut (1)").assertIsEnabled()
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

    @Test fun symbolRotationWorksInEditorAndPositioningDialogWithoutChangingOriginal() {
        compose.onNodeWithContentDescription("Kuvakortti: Testikortti").performTouchInput { doubleClick() }
        compose.runOnIdle { edit.addImages(listOf("icon:home")) }
        compose.onNodeWithText("Käännä kuvaa 90°").performScrollTo()
            .assertHeightIsAtLeast(48.dp).performClick()
        compose.waitUntil(10_000) { !edit.uiState.value.busy && edit.uiState.value.draft?.selectedImage?.imagePath != "icon:home" }
        val first = requireNotNull(edit.uiState.value.draft?.selectedImage?.imagePath)
        assertTrue(first.startsWith("images/"))
        assertTrue(container.mediaStorageManager.resolve(first).isFile)
        compose.onNodeWithText("Kohdista kuva").performScrollTo().performClick()
        compose.onNode(hasText("Käännä kuvaa 90°") and hasAnyAncestor(isDialog()))
            .performScrollTo().performClick()
        compose.waitUntil(10_000) { !edit.uiState.value.busy && edit.uiState.value.draft?.selectedImage?.imagePath != first }
        val second = requireNotNull(edit.uiState.value.draft?.selectedImage?.imagePath)
        compose.onNodeWithText("OK", substring = false).performClick()
        assertEquals(second, edit.uiState.value.draft?.selectedImage?.imagePath)
        compose.onNodeWithText("Peruuta", substring = false).performClick()
        compose.waitUntil { edit.uiState.value.drafts.isEmpty() }
        assertFalse(container.mediaStorageManager.resolve(first).exists())
        assertFalse(container.mediaStorageManager.resolve(second).exists())
        assertTrue(runBlocking { repository.observeCard(cardId).first()!!.images.isEmpty() })
    }

    @Test fun systemBackAutomaticallySavesNewFolder() {
        compose.onNodeWithContentDescription("Lisää sisältöä").performClick()
        compose.onNodeWithText("Uusi alikansio").performScrollTo().performClick()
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

    @Test fun deleteModeSelectsWithOneTapAndUndoRestoresBeforeExit() {
        compose.onNodeWithContentDescription("Poista").performClick()
        compose.onNodeWithContentDescription("Kuvakortti: Testikortti").performTouchInput { click() }
        compose.onNodeWithText("Poista valitut (1)").assertIsEnabled().performClick()
        compose.waitUntil { edit.uiState.value.undoCount == 1 }
        assertNull(runBlocking { repository.observeCard(cardId).first() })
        compose.onNodeWithContentDescription("Kumoa (1)").performClick()
        compose.waitUntil { edit.uiState.value.undoCount == 0 }
        compose.onNodeWithContentDescription("Kuvakortti: Testikortti").assertIsDisplayed()
        compose.onNodeWithContentDescription("Poistu muokkaustilasta").performClick()
        compose.onNodeWithContentDescription("Avaa aikuisen lukitus").assertIsDisplayed()
        assertFalse(edit.uiState.value.sessionUnlocked)
    }

    @Test fun moveDialogAppendsCardToChildAndUndoReturnsItToTheGrid() {
        val childId = runBlocking {
            repository.insertFolder(KansioEntity(parentId = folderId, title = "Siirtokohde",
                bgColor = -1, textColor = 0xFF000000.toInt()))
        }
        compose.waitUntil { edit.uiState.value.allFolders.any { it.folder.id == childId } }
        val tile = compose.onNodeWithContentDescription("Kuvakortti: Testikortti")
        tile.performTouchInput { longClick(durationMillis = 750) }
        compose.onNodeWithText("Siirrä...").assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText("Siirrä kansioon ”Muokkaustestin kansio”").assertIsNotEnabled()
        compose.onNode(hasText("Siirtokohde") and hasAnyAncestor(isDialog())).performClick()
        compose.onNodeWithText("Aloitussivu > Muokkaustestin kansio > Siirtokohde").assertExists()
        compose.onNodeWithText("Siirrä kansioon ”Siirtokohde”").assertIsEnabled().performClick()
        compose.waitUntil { !edit.uiState.value.selectionMode && edit.uiState.value.cards.isEmpty() }
        tile.assertDoesNotExist()
        assertEquals(childId, runBlocking { repository.observeCard(cardId).first()!!.card.folderId })
        compose.onNodeWithContentDescription("Kumoa (1)").performClick()
        compose.waitUntil { edit.uiState.value.cards.any { it.card.id == cardId } }
        tile.assertIsDisplayed()
        assertEquals(folderId, runBlocking { repository.observeCard(cardId).first()!!.card.folderId })
    }

    @Test fun longPressEntersEditSelectionWithoutDeleting() {
        val tile = compose.onNodeWithContentDescription("Kuvakortti: Testikortti")
        tile.performTouchInput { longClick() }
        compose.waitUntil { edit.uiState.value.selectionMode }
        compose.onNodeWithContentDescription("Roskakori").assertDoesNotExist()
        assertEquals(0, edit.uiState.value.undoCount)
        assertNotNull(runBlocking { repository.observeCard(cardId).first() })
    }

    @Test fun newCardUsesSearchableSymbolLibraryAndAutomaticSave() {
        compose.onNodeWithContentDescription("Lisää sisältöä").performClick()
        compose.onNodeWithText("Lisää kansioon: Muokkaustestin kansio").assertIsDisplayed()
        compose.onNodeWithText("Uusi kuvakortti").performScrollTo().performClick()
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

    @Test fun tabChangesKeepNameAndSyllablesInTheSameDraft() {
        compose.onNodeWithContentDescription("Kuvakortti: Testikortti").performTouchInput { doubleClick() }
        compose.onNodeWithText("Tekstivastine").performScrollTo().performTextReplacement("Omena")
        compose.onNodeWithText("Ääni ja kieli").performClick()
        compose.onNodeWithText("Tavutus").performScrollTo().performTextReplacement("o-me-na")
        compose.onNodeWithText("Ulkoasu").performClick()
        compose.onNodeWithText("Kuva ja nimi").performClick()
        compose.onNodeWithText("Tekstivastine").assertTextContains("Omena")
        compose.onNodeWithText("Ääni ja kieli").performClick()
        compose.onNodeWithText("Tavutus").assertTextContains("o-me-na")
        compose.onNodeWithText("Peruuta").performClick()
    }

    @Test fun outsideTouchAndImeDoneClearTextFieldFocus() {
        compose.onNodeWithContentDescription("Kuvakortti: Testikortti").performTouchInput { doubleClick() }
        val name = compose.onNodeWithText("Tekstivastine")
        name.performClick().assertIsFocused()
        name.performImeAction()
        name.assertIsNotFocused()
        name.performClick().assertIsFocused()
        compose.onNodeWithText("Ääni ja kieli").performClick()
        compose.onNodeWithText("Äänivastine", substring = false).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Ulkoasu").performClick()
        compose.onNodeWithText("Kuva ja nimi").performClick()
        name.assertIsNotFocused()

        name.performScrollTo().performClick().assertIsFocused()
        compose.onNodeWithText("Symbolikirjasto").performScrollTo().performClick()
        val search = compose.onNodeWithText("Hae symbolia")
        search.performClick().assertIsFocused()
        compose.onNodeWithText("Valitse symboli").performTouchInput { click() }
        search.assertIsNotFocused()
        search.performClick().performImeAction()
        search.assertIsNotFocused()
        compose.onNode(hasText("Peruuta", substring = false) and hasAnyAncestor(isDialog())).performClick()
        name.assertIsNotFocused()
        compose.onNodeWithText("Peruuta", substring = false).performClick()
    }

    @Test fun cropDialogSelectsImagesWithoutClosingAndOnlyResetsSelectedImage() {
        compose.onNodeWithContentDescription("Kuvakortti: Testikortti").performTouchInput { doubleClick() }
        compose.runOnIdle { edit.addImages(listOf("icon:water_drop", "icon:restaurant")) }
        compose.onNodeWithText("Kohdista kuva").performScrollTo().performClick()
        val inDialog = hasAnyAncestor(isDialog())
        fun image(number: Int) = compose.onNode(hasContentDescription("Kuva $number / 2") and inDialog)
        fun adjust(label: String, value: Float) {
            compose.onNode(hasContentDescription(label) and inDialog).performScrollTo()
                .performSemanticsAction(SemanticsActions.SetProgress) { it(value) }
        }
        image(1).assertIsSelected().assertWidthIsEqualTo(72.dp).assertHeightIsAtLeast(48.dp)
        adjust("Kuvan suurennus", 1.8f)
        adjust("Vaakakohdistus", .2f)
        adjust("Pystykohdistus", -.3f)
        val first = compose.runOnIdle { edit.uiState.value.draft!!.selectedImage!! }
        compose.onNode(hasTestTag("editor-image-selector") and inDialog).performScrollTo()
        image(2).performTouchInput { click() }
        image(2).assertIsSelected()
        adjust("Kuvan suurennus", 2.4f)
        adjust("Vaakakohdistus", -.4f)
        adjust("Pystykohdistus", .5f)
        val second = compose.runOnIdle { edit.uiState.value.draft!!.selectedImage!! }

        compose.onNode(hasTestTag("editor-image-selector") and inDialog).performScrollTo()
        image(1).performClick().assertIsSelected()
        compose.runOnIdle { assertEquals(first, edit.uiState.value.draft!!.selectedImage) }
        compose.onNode(hasText("Nollaa kohdistus") and inDialog).performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(first.copy(scale = 1f, offsetX = 0f, offsetY = 0f), edit.uiState.value.draft!!.selectedImage)
            assertEquals(second, edit.uiState.value.draft!!.images[1])
        }
        compose.onNodeWithText("Kuvan kohdistus", substring = false).assertIsDisplayed()
        compose.onNodeWithText("OK", substring = false).performClick()
        compose.onNodeWithTag("editor-image-selector").performScrollTo()
        compose.onNodeWithContentDescription("Kuva 1 / 2").assertIsSelected()
        compose.onNodeWithContentDescription("Kuva 2 / 2").performClick().assertIsSelected()
        compose.onNodeWithText("Kohdista kuva").performScrollTo().performClick()
        image(2).assertIsSelected()
        compose.onNodeWithText("OK", substring = false).performClick()
        compose.onNodeWithText("Peruuta", substring = false).performClick()
    }

    @Test fun creationButtonsHaveMatchingWidthsAndAccessibleHeightAndSpacing() {
        compose.onNodeWithContentDescription("Lisää sisältöä").performClick()
        val card = compose.onNodeWithText("Uusi kuvakortti")
        val folder = compose.onNodeWithText("Uusi alikansio")
        card.assertHeightIsAtLeast(56.dp)
        folder.assertHeightIsAtLeast(56.dp).assertWidthIsEqualTo(card.getUnclippedBoundsInRoot().width)
        assertTrue(folder.getUnclippedBoundsInRoot().top - card.getUnclippedBoundsInRoot().bottom >= 12.dp)
        card.performClick()

        val symbol = compose.onNodeWithText("Symbolikirjasto").performScrollTo()
        symbol.assertHeightIsAtLeast(56.dp)
        val width = symbol.getUnclippedBoundsInRoot().width
        val height = symbol.getUnclippedBoundsInRoot().height
        listOf("Galleria", "Kamera", "Kohdista kuva").forEach { label ->
            compose.onNodeWithText(label).performScrollTo()
                .assertWidthIsEqualTo(width).assertHeightIsEqualTo(height).assertHeightIsAtLeast(56.dp)
        }
        val cancel = compose.onNodeWithText("Peruuta", substring = false)
        val back = compose.onNodeWithText("Takaisin", substring = false)
        cancel.assertHeightIsAtLeast(56.dp)
        back.assertHeightIsAtLeast(56.dp).assertWidthIsEqualTo(cancel.getUnclippedBoundsInRoot().width)
        assertTrue(back.getUnclippedBoundsInRoot().left - cancel.getUnclippedBoundsInRoot().right >= 12.dp)
        cancel.performClick()
    }

    @Test fun protectionDialogClearsItsOwnFocusOnOutsideTouchAndDone() {
        compose.onNodeWithContentDescription("Poistu muokkaustilasta").performClick()
        runBlocking {
            repository.updateSettings { it.copy(editProtectionType = EditProtectionType.PIN, editPinCode = "0427") }
        }
        compose.waitUntil { usage.uiState.value.settings.editProtectionType == EditProtectionType.PIN }
        compose.onNodeWithContentDescription("Avaa aikuisen lukitus").performClick()
        val pin = compose.onNodeWithText("PIN-koodi", substring = false)
        pin.performClick().assertIsFocused()
        compose.onNodeWithText("Vain aikuiselle").performTouchInput { click() }
        pin.assertIsNotFocused()
        pin.performClick().performTextInput("042")
        pin.performImeAction()
        pin.assertIsNotFocused()
        compose.onNodeWithText("Vastaus ei ole oikein.", substring = true).assertIsDisplayed()
        pin.performClick().performTextReplacement("0427")
        compose.onNodeWithText("Vain aikuiselle").assertIsDisplayed()
        compose.onNodeWithText("Avaa", substring = false).performClick()
        compose.onNodeWithText("Muokkaustila", substring = false).assertIsDisplayed()
    }
}
