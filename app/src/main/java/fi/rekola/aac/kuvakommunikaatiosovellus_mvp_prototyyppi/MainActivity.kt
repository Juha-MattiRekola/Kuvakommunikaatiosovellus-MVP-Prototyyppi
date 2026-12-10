package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi

import android.os.Bundle
import android.view.MotionEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.KeepScreenOnEvaluator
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

class MainActivity : ComponentActivity() {
    private var lastActivity = LocalDateTime.now()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as AacApplication).container
        val factory = viewModelFactory {
            initializer {
                EditViewModel(container.repository, { container.purgeDeletedMedia() },
                    { paths -> withContext(Dispatchers.IO) { container.mediaStorageManager.deleteFiles(paths) } })
            }
            initializer {
                UsageViewModel(container.repository, container.audioFeedbackService,
                    container.touchInputGuard, container.hapticFeedbackHelper::perform, container.wordFormsParser)
            }
        }
        val usageViewModel = ViewModelProvider(this, factory)[UsageViewModel::class.java]
        val editViewModel = ViewModelProvider(this, factory)[EditViewModel::class.java]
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
                AacNavHost(usageViewModel, editViewModel, container, Modifier.safeDrawingPadding())
            }
        }
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        lastActivity = LocalDateTime.now()
        return super.dispatchTouchEvent(event)
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        lastActivity = LocalDateTime.now()
    }

    override fun onStop() {
        super.onStop()
        val container = (application as AacApplication).container
        container.touchInputGuard.reset()
        lifecycleScope.launch { container.audioFeedbackService.stop() }
    }
}