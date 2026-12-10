package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.usage

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.MainActivity
import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UsageExitTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun rootNeedsTwoBackPressesButSubfolderReturnsNormally() {
        val scenario = compose.activityRule.scenario
        compose.waitUntil(10_000) {
            ViewModelProvider(compose.activity)[UsageViewModel::class.java].uiState.value.isReady
        }
        scenario.onActivity {
            val vm = ViewModelProvider(it)[UsageViewModel::class.java]
            vm.goHome()
            it.onBackPressedDispatcher.onBackPressed()
            assertFalse(it.isFinishing)
            vm.openFolder(2)
        }
        compose.waitForIdle()
        scenario.onActivity {
            val vm = ViewModelProvider(it)[UsageViewModel::class.java]
            assertTrue(vm.uiState.value.canGoBack)
            it.onBackPressedDispatcher.onBackPressed()
            assertEquals(1L, vm.uiState.value.currentFolderId)
            assertFalse(it.isFinishing)
        }
        compose.waitForIdle()
        scenario.onActivity {
            it.onBackPressedDispatcher.onBackPressed()
            assertFalse(it.isFinishing)
            it.onBackPressedDispatcher.onBackPressed()
            assertTrue(it.isFinishing)
        }
        compose.waitUntil(5_000) { scenario.state == Lifecycle.State.DESTROYED }
    }
}
