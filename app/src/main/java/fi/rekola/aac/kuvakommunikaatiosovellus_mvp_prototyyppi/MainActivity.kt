package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi

import android.os.Bundle
import android.view.MotionEvent
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.KeepScreenOnEvaluator
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.ScanMethod
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.input.ScanCommand
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.navigation.AacNavHost
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.theme.KuvakommunikaatiosovellusMVPPrototyyppiTheme
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.usage.UsageViewModel
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.edit.EditViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** Sovelluksen ainoa aktiviteetti sovittaa järjestelmäpalkit ja laitteistokytkimet näkyvään käyttötilaan. */
class MainActivity : ComponentActivity() {
    private var lastActivity = LocalDateTime.now()
    private var usage: UsageViewModel? = null
    private val scanKeysDown = mutableSetOf<Int>()
    private var hideSystemNavigationBar: Boolean? = null

    @OptIn(ExperimentalLayoutApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as AacApplication).container
        val factory = viewModelFactory {
            initializer {
                EditViewModel(container.repository, { container.purgeDeletedMedia() },
                    { paths -> withContext(Dispatchers.IO) { container.mediaStorageManager.deleteFiles(paths) } },
                    listLibraryImages = { withContext(Dispatchers.IO) {
                        container.mediaStorageManager.listImages() - container.settingsDataStore.hiddenLibraryImages()
                    } },
                    deleteLibraryFiles = { paths ->
                        withContext(Dispatchers.IO) { container.mediaStorageManager.deleteLibraryImages(paths) }
                    })
            }
            initializer {
                UsageViewModel(container.repository, container.audioFeedbackService,
                    container.touchInputGuard, container.hapticFeedbackHelper::perform, container.wordFormsParser,
                    consumeSyllablePractice = container.settingsDataStore::consumeSyllablePractice)
            }
        }
        val usageViewModel = ViewModelProvider(this, factory)[UsageViewModel::class.java]
        usage = usageViewModel
        val editViewModel = ViewModelProvider(this, factory)[EditViewModel::class.java]
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                container.settingsDataStore.settings.map { it.hideSystemNavigationBar }
                    .distinctUntilChanged().collectLatest { hide ->
                        hideSystemNavigationBar = hide
                        updateSystemNavigationBar()
                    }
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                try {
                    usageViewModel.uiState.map { it.settings }.distinctUntilChanged().collectLatest { settings ->
                        while (true) {
                            if (KeepScreenOnEvaluator.shouldKeepScreenOn(settings, LocalDateTime.now(), lastActivity))
                                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                            delay(250L)
                        }
                    }
                } finally {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
        }
        setContent {
            KuvakommunikaatiosovellusMVPPrototyyppiTheme {
                // Pidä osumakohteet paikallaan, vaikka pyyhkäisy tuo järjestelmäpalkin hetkeksi näkyviin.
                val insets = WindowInsets.safeDrawing.union(WindowInsets.navigationBarsIgnoringVisibility)
                AacNavHost(usageViewModel, editViewModel, container, Modifier.windowInsetsPadding(insets))
            }
        }
    }

    override fun onResume() {
        super.onResume()
        updateSystemNavigationBar()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) updateSystemNavigationBar()
    }

    private fun updateSystemNavigationBar() {
        val hide = hideSystemNavigationBar ?: return
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        val navigationBars = WindowInsetsCompat.Type.navigationBars()
        if (hide) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(navigationBars)
        } else {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
            controller.show(navigationBars)
        }
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        lastActivity = LocalDateTime.now()
        return super.dispatchTouchEvent(event)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_UP && scanKeysDown.remove(event.keyCode)) return true
        val vm = usage
        if (vm != null && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) &&
            vm.scanController.state.value.running) {
            val manual = vm.uiState.value.settings.scanMethod == ScanMethod.MANUAL
            val command = when (event.keyCode) {
                KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_VOLUME_UP -> ScanCommand.SELECT
                KeyEvent.KEYCODE_SPACE -> if (manual)
                    ScanCommand.NEXT else ScanCommand.SELECT
                KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_VOLUME_DOWN -> if (manual)
                    ScanCommand.NEXT else null
                else -> null
            }
            if (command != null) {
                lastActivity = LocalDateTime.now()
                if (event.action == KeyEvent.ACTION_DOWN) {
                    scanKeysDown += event.keyCode
                    if (event.repeatCount == 0) vm.scanController.command(command)
                }
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        lastActivity = LocalDateTime.now()
    }

    override fun onStop() {
        super.onStop()
        scanKeysDown.clear()
        val container = (application as AacApplication).container
        container.touchInputGuard.reset()
        lifecycleScope.launch { container.audioFeedbackService.stop() }
    }
}