package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.settings

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.AacApplication
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.MainActivity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.*
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.edit.EditViewModel
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.usage.UsageViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Testaa asetusten välilehtiä ja pysyvää tallennusta aidon muokkausistunnon kautta. */
class SettingsScreenTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val usage get() = ViewModelProvider(compose.activity)[UsageViewModel::class.java]
    private val edit get() = ViewModelProvider(compose.activity)[EditViewModel::class.java]
    private val repository get() = (compose.activity.application as AacApplication).container.repository
    private lateinit var original: AppSettings

    @Before fun openSettingsThroughAdultConfirmation() {
        compose.waitUntil(10_000) { usage.uiState.value.isReady }
        original = usage.uiState.value.settings
        val initial = AppSettings(editProtectionType = EditProtectionType.NONE,
            speakOnCardTap = false, hapticFeedbackEnabled = false, enlargeSpeed = EnlargeSpeed.OFF)
        runBlocking { repository.updateSettings { initial } }
        compose.waitUntil(10_000) { usage.uiState.value.settings == initial }
        compose.onNodeWithContentDescription("Avaa aikuisen lukitus").performClick()
        compose.onNodeWithText("Siirrytäänkö muokkaustilaan?").assertIsDisplayed()
        compose.onNodeWithText("Avaa", substring = false).performClick()
        compose.onNodeWithText("Muokkaustila", substring = false).assertIsDisplayed()
        compose.onNodeWithContentDescription("Asetukset").performClick()
        compose.onNodeWithText("Ulkoasu").assertIsSelected().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("Näkymä ja asettelu").assertIsDisplayed()
    }

    @After fun restoreOriginalSettings() {
        if (::original.isInitialized) runBlocking { repository.updateSettings { original } }
    }

    @Test fun finnishSemanticsLargeTargetsAndControlsPersistThroughBack() {
        compose.onNodeWithText("Näkymä ja asettelu")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        compose.onAllNodesWithText("Takaisin", substring = false).assertCountEquals(1)
        compose.onNodeWithText("Takaisin", substring = false).assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(52.dp)
        compose.onNodeWithText("Näytä viestipalkki").performScrollTo()
            .assertIsToggleable().assertIsOn()
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Käytössä"))
            .performClick()
        compose.waitUntil(10_000) { !usage.uiState.value.settings.showMessageBar }
        compose.onNodeWithText("Näytä viestipalkki").assertIsOff()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Ei käytössä"))
        // Show the label and slider together before measuring the touch target.
        compose.onNodeWithText("Sarakkeita pystyasennossa: 3").performScrollTo().assertIsDisplayed()
        val slider = compose.onNodeWithContentDescription("Sarakkeita pystyasennossa")
        val sliderBounds = slider.getUnclippedBoundsInRoot()
        val sliderHeight = sliderBounds.bottom - sliderBounds.top
        assertTrue("Liukusäätimen todellinen korkeus: $sliderHeight", sliderHeight >= 48.dp)
        slider
            .assertHeightIsAtLeast(48.dp)
            .performSemanticsAction(SemanticsActions.SetProgress) { it(5f) }
        compose.waitUntil(10_000) { usage.uiState.value.settings.portraitColumns == 5 }
        compose.onNodeWithContentDescription("Sarakkeita rivillä (vaakataso)").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(7f) }
        compose.waitUntil(10_000) { usage.uiState.value.settings.landscapeColumns == 7 }
        assertEquals(300L, usage.uiState.value.settings.doubleTapBlockMs)
        compose.onNodeWithText("Yläreuna", substring = false).performScrollTo()
            .assertHeightIsAtLeast(48.dp).performClick()
        compose.waitUntil(10_000) { usage.uiState.value.settings.navBarPosition == NavBarPosition.TOP }
        backToEditor()
        assertTrue(edit.uiState.value.sessionUnlocked)
        compose.onNodeWithContentDescription("Asetukset").performClick()
        compose.onNodeWithText("Näytä viestipalkki").performScrollTo().assertIsOff()
    }

    @Test fun pinNeedsExplicitValidSaveAndDoneAndOutsideTouchDismissInput() {
        selectTab("Lukitus ja näyttö")
        compose.onNodeWithText("PIN-koodi", substring = false).performScrollTo().performClick()
        val pin = compose.onNodeWithText("Uusi PIN-koodi", substring = false)
        pin.performScrollTo().performClick()
        pin.performTextReplacement("12a4")
        pin.assertIsFocused()
        pin.performImeAction()
        pin.assertIsNotFocused()
        assertEquals(EditProtectionType.NONE, usage.uiState.value.settings.editProtectionType)
        compose.onNodeWithText("Tallenna PIN-koodi").performScrollTo().performClick()
        compose.onNodeWithText("Kirjoita neljä numeroa (0–9).").assertExists()
        assertEquals(EditProtectionType.NONE, usage.uiState.value.settings.editProtectionType)
        pin.performScrollTo().performClick()
        pin.performTextReplacement("9081")
        pin.assertIsFocused()
        compose.onNodeWithText("Tallenna PIN-koodi").performScrollTo().performTouchInput { click() }
        pin.assertIsNotFocused()
        compose.waitUntil(10_000) {
            usage.uiState.value.settings.editProtectionType == EditProtectionType.PIN &&
                usage.uiState.value.settings.editPinCode == "9081"
        }
        pin.assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
        compose.onNodeWithText("9081", substring = false).assertDoesNotExist()
        backToEditor()
        assertTrue(edit.uiState.value.sessionUnlocked)
    }

    @Test fun durationAndClockRejectInvalidNumbersAndBackupDisclosesUnencryptedPin() {
        selectTab("Lukitus ja näyttö")
        compose.onNodeWithText("Lepotilan esto pitää näytön päällä vähintään valitun ajan. " +
            "Jos puhelimen oma näytön aikakatkaisu on pidempi, puhelimen asetus on voimassa pidempään.")
            .performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Avaa puhelimen näyttöasetukset").performScrollTo()
            .assertHeightIsAtLeast(52.dp)
        compose.onNodeWithText("Aikajakso", substring = false).performScrollTo().performClick()
        val duration = compose.onNodeWithText("Aika minuutteina (1–1440)")
        replaceNumber(duration, "0")
        compose.onNodeWithText("Tallenna aika", substring = false).performScrollTo().performClick()
        compose.onNodeWithText("Anna aika väliltä 1–1440 minuuttia.").assertExists()
        assertEquals(30, usage.uiState.value.settings.keepScreenOnMinutes)
        replaceNumber(duration, "15")
        selectTab("Ulkoasu")
        duration.assertDoesNotExist()
        selectTab("Lukitus ja näyttö")
        duration.assertTextContains("15")
        compose.onNodeWithText("Tallenna aika", substring = false).performScrollTo().performClick()
        compose.waitUntil(10_000) { usage.uiState.value.settings.keepScreenOnMinutes == 15 }
        compose.onNodeWithText("Kellonaikaan asti", substring = false).performScrollTo().performClick()
        val hour = compose.onNodeWithText("Tunnit (0–23)")
        val minute = compose.onNodeWithText("Minuutit (0–59)")
        replaceNumber(hour, "24")
        replaceNumber(minute, "0")
        compose.onNodeWithText("Tallenna kellonaika").performScrollTo().performClick()
        compose.onNodeWithText("Anna tunnit väliltä 0–23 ja minuutit väliltä 0–59.").assertExists()
        replaceNumber(hour, "23")
        replaceNumber(minute, "59")
        compose.onNodeWithText("Tallenna kellonaika").performScrollTo().performClick()
        compose.waitUntil(10_000) {
            usage.uiState.value.settings.keepScreenOnUntilHour == 23 &&
                usage.uiState.value.settings.keepScreenOnUntilMinute == 59
        }
        selectTab("Varmuuskopio ja ohje")
        compose.onNodeWithText("Varmuuskopio sisältää kuvat, äänitteet ja asetukset, myös PIN-koodin. " +
            "Tiedostoa ei salata. Säilytä se turvallisessa paikassa.")
            .performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Tallenna varmuuskopio (ZIP)").performScrollTo()
            .assertHeightIsAtLeast(52.dp).assertWidthIsAtLeast(48.dp)
        compose.onNodeWithText("Takaisin", substring = false).assertIsDisplayed()
        compose.onAllNodesWithText("Takaisin", substring = false).assertCountEquals(1)
    }

    @Test fun vibrationSettingsButtonHasExactFinnishLabelAndLargeTarget() {
        selectTab("Kosketus ja skannaus")
        compose.onNodeWithText("Avaa laitteen värinäasetukset").performScrollTo()
            .assertIsDisplayed().assertHeightIsAtLeast(52.dp)
        compose.onNodeWithText("Takaisin", substring = false).assertIsDisplayed()
    }

    @Test fun quickGuideKeepsCloseVisibleWhileContentScrolls() {
        selectTab("Varmuuskopio ja ohje")
        compose.onNodeWithText("Pikaohje", substring = false).performScrollTo().performClick()
        compose.onNodeWithText("Symbon pikaohje").assertIsDisplayed()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        compose.onNodeWithText("Sulje ohje").assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        compose.onNodeWithText("Varmuuskopioi turvallisesti").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Sulje ohje").assertIsDisplayed().performClick()
        compose.onNodeWithText("Symbon pikaohje").assertDoesNotExist()
        compose.onNodeWithText("Takaisin", substring = false).assertIsDisplayed()
    }

    @Test fun practiceLimitSwitchPersistsAndResetIsAccessible() {
        selectTab("Ääni ja kieli")
        compose.onNodeWithText("Tavuta vain kolme ensimmäistä kertaa").performScrollTo()
            .assertIsOff().assertHeightIsAtLeast(48.dp).performClick()
        compose.waitUntil(10_000) { usage.uiState.value.settings.syllableLimitFirstThree }
        compose.onNodeWithText("Nollaa tavutuksen harjoittelukerrat").performScrollTo()
            .assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp).performClick()
        compose.onNodeWithText("Tavutuksen harjoittelukerrat nollattiin.").assertExists()
        assertTrue(usage.uiState.value.settings.syllableLimitFirstThree)
    }

    private fun selectTab(label: String) {
        compose.onNodeWithText(label).performScrollTo().assertHeightIsAtLeast(48.dp)
            .performClick().assertIsSelected()
        compose.onNodeWithText("Takaisin").assertIsDisplayed()
    }

    private fun backToEditor() {
        compose.onNodeWithText("Takaisin", substring = false).performClick()
        compose.onNodeWithText("Muokkaustila", substring = false).assertIsDisplayed()
    }

    private fun replaceNumber(field: SemanticsNodeInteraction, value: String) {
        field.performScrollTo().performClick()
        field.performTextReplacement(value)
        field.performImeAction()
    }
}
