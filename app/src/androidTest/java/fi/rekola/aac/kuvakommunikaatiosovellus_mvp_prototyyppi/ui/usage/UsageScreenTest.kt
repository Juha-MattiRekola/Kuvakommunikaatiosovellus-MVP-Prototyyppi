package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.usage

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.view.WindowManager
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.AacApplication
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.MainActivity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class UsageScreenTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val vm: UsageViewModel get() = ViewModelProvider(compose.activity)[UsageViewModel::class.java]
    private val repository get() = (compose.activity.application as AacApplication).container.repository
    private lateinit var originalSettings: AppSettings
    private val testSettings = AppSettings(
        doubleTapBlockMs = 0, speakOnCardTap = false, hapticFeedbackEnabled = false,
        enlargeSpeed = EnlargeSpeed.OFF,
    )

    @Before fun prepare() {
        compose.waitUntil(10_000) { vm.uiState.value.isReady }
        originalSettings = vm.uiState.value.settings
        settings(testSettings)
        vm.goHome()
        compose.waitUntil { vm.uiState.value.isReady }
    }

    @After fun restore() {
        if (::originalSettings.isInitialized) settings(originalSettings)
        compose.activityRule.scenario.onActivity {
            it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    @Test fun physicalTapOpensFolderAndAddsCardToMessage() {
        compose.onNodeWithContentDescription("Kansio: Ruoka ja juoma").performTouchInput { click() }
        compose.onNodeWithContentDescription("Kuvakortti: Vesi").assertIsDisplayed()
            .performTouchInput { click() }
        compose.onNodeWithContentDescription("Toista lause: Vesi").assertIsDisplayed()
        compose.onNodeWithContentDescription("Käännä viesti keskustelukumppanille").performClick()
        assertEquals(true, vm.uiState.value.isMessageFlipped)
        compose.onNodeWithContentDescription("Poista viimeinen kuva").performClick()
        compose.onNodeWithContentDescription("Viestipalkki on tyhjä").assertExists()
        compose.onNodeWithContentDescription("Takaisin edelliseen kansioon").performClick()
        compose.onNodeWithContentDescription("Kansio: Ruoka ja juoma").assertIsDisplayed()
    }

    @Test fun categorySheetOffersOnePressJumpToFolder() {
        compose.onNodeWithText("Kansiot").assertDoesNotExist()
        compose.onNodeWithContentDescription("Kansiot")
            .assertWidthIsAtLeast(52.dp).assertHeightIsAtLeast(52.dp).performClick()
        compose.onNodeWithText("Valitse kansio").assertIsDisplayed()
        compose.onAllNodesWithContentDescription("Kansio: Ruoka ja juoma").onLast().performClick()
        compose.onNodeWithContentDescription("Kuvakortti: Vesi").assertIsDisplayed()
        compose.onNodeWithContentDescription("Koti").performClick()
        compose.onNodeWithContentDescription("Kansio: Ruoka ja juoma").assertIsDisplayed()
    }

    @Test fun hiddenMessageBarKeepsLockAndLargeTouchTargetsWithHighColumnCount() {
        settings(testSettings.copy(showMessageBar = false, portraitColumns = 30, landscapeColumns = 30))
        compose.onNodeWithContentDescription("Viestipalkki on tyhjä").assertDoesNotExist()
        compose.onNodeWithContentDescription("Avaa aikuisen lukitus").assertIsDisplayed()
        compose.onNodeWithContentDescription("Kansio: Ruoka ja juoma")
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
            .performTouchInput { click() }
        compose.onNodeWithContentDescription("Kuvakortti: Vesi")
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
            .performTouchInput { click() }
        assertEquals(0, vm.uiState.value.messageBarCards.size)
    }

    @Test fun keepScreenOnFlagFollowsAlwaysAndOffSettings() {
        settings(testSettings.copy(keepScreenOnMode = KeepScreenOnMode.ALWAYS))
        compose.waitUntil {
            compose.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0
        }
        settings(testSettings.copy(keepScreenOnMode = KeepScreenOnMode.OFF))
        compose.waitUntil {
            compose.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON == 0
        }
    }

    @Test fun wordSupportAndBackButtonFitWithLandscapeScrollArrows() {
        settings(testSettings.copy(wordSupportMode = WordSupportMode.INFLECTIONS, showGridScrollArrows = true))
        compose.onNodeWithContentDescription("Kansio: Ruoka ja juoma").performClick()
        compose.onNodeWithContentDescription("Kuvakortti: Vesi").performClick()
        compose.onNodeWithContentDescription("Kuvakortti: vettä").performClick()
        compose.onNodeWithContentDescription("Toista lause: vettä").assertExists()
        compose.activityRule.scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        compose.waitUntil(10_000) {
            compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        }
        compose.onNodeWithContentDescription("Kuvakortti: Vesi")
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        val back = compose.onNodeWithContentDescription("Takaisin edelliseen kansioon").fetchSemanticsNode().boundsInRoot
        val arrow = compose.onNodeWithContentDescription("Selaa kuvia alaspäin").fetchSemanticsNode().boundsInRoot
        assertFalse(back.overlaps(arrow))
        settings(testSettings.copy(wordSupportMode = WordSupportMode.SYLLABLES))
        compose.onNodeWithText("Tavutus: ve-si").assertIsDisplayed()
    }

    @Test fun adultChallengeProtectsEditingAndSettingsRoutes() {
        compose.onNodeWithContentDescription("Avaa aikuisen lukitus").performClick()
        val question = compose.onNodeWithText("Laske ", substring = true).fetchSemanticsNode()
            .config[SemanticsProperties.Text].joinToString("") { it.text }
        val numbers = Regex("\\d+").findAll(question).map { it.value.toInt() }.toList()
        val answer = (numbers[0] * numbers[1]).toString()
        val input = compose.onNodeWithText("Vastaus")
        input.performTextInput(answer.dropLast(1).ifEmpty { "0" })
        compose.onNodeWithText("Vain aikuiselle").assertIsDisplayed()
        compose.onNodeWithText("Vastaus ei ole oikein.", substring = true).assertDoesNotExist()
        input.performTextReplacement(answer)
        compose.onNodeWithText("Vain aikuiselle").assertDoesNotExist()
        compose.onNodeWithText("Muokkaustila", substring = false).assertIsDisplayed()
        compose.onNodeWithContentDescription("Asetukset").performClick()
        compose.onNodeWithText("Näkymä ja asettelu").assertIsDisplayed()
        compose.onAllNodesWithText("Takaisin", substring = false).onFirst().performClick()
        compose.onNodeWithText("Muokkaustila", substring = false).assertIsDisplayed()
        compose.onNodeWithContentDescription("Poistu muokkaustilasta").performClick()
        compose.onNodeWithContentDescription("Avaa aikuisen lukitus").assertIsDisplayed()
    }

    @Test fun allNavigationPositionsWorkInBothOrientations() {
        for (orientation in listOf(Configuration.ORIENTATION_PORTRAIT, Configuration.ORIENTATION_LANDSCAPE)) {
            compose.activityRule.scenario.onActivity {
                it.requestedOrientation = if (orientation == Configuration.ORIENTATION_PORTRAIT)
                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            }
            compose.waitUntil(10_000) { compose.activity.resources.configuration.orientation == orientation }
            for (position in NavBarPosition.entries) {
                settings(testSettings.copy(navBarPosition = position, showGridScrollArrows = true))
                compose.onNodeWithText("Koti").assertDoesNotExist()
                compose.onNodeWithContentDescription("Koti").assertIsDisplayed()
                    .assertWidthIsAtLeast(52.dp).assertHeightIsAtLeast(52.dp)
                if (position == NavBarPosition.LEFT || position == NavBarPosition.RIGHT) {
                    compose.onNodeWithContentDescription("Muut ydinsanat").performScrollTo()
                }
                compose.onNodeWithText("Muut").assertDoesNotExist()
                compose.onNodeWithContentDescription("Muut ydinsanat")
                    .assertWidthIsAtLeast(52.dp).assertHeightIsAtLeast(52.dp).performClick()
                compose.onNodeWithContentDescription("Kuvakortti: Tarvitsen apua").assertIsDisplayed()
                compose.onNodeWithContentDescription("Kuvakortti: Tarvitsen apua").performClick()
                compose.onNodeWithContentDescription("Toista lause: Tarvitsen apua").assertExists()
                compose.onNodeWithContentDescription("Tyhjennä viesti").performClick()
                compose.onNodeWithContentDescription("Kansio: Ruoka ja juoma").assertIsDisplayed()
            }
        }
    }

    private fun settings(value: AppSettings) {
        runBlocking { repository.updateSettings { value } }
        compose.waitUntil(10_000) { vm.uiState.value.settings == value }
        compose.waitForIdle()
    }
}
