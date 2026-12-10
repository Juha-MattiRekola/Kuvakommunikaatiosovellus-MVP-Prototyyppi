package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi

import android.os.Bundle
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
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.KeepScreenOnMode
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.navigation.AacNavHost
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.theme.KuvakommunikaatiosovellusMVPPrototyyppiTheme
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.usage.UsageViewModel
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.edit.EditViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.LocalDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private data class ScreenOnPolicy(
    val mode: KeepScreenOnMode,
    val minutes: Int,
    val hour: Int,
    val minute: Int,
)

class MainActivity : ComponentActivity() {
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
                    usageViewModel.uiState.map {
                        with(it.settings) {
                            ScreenOnPolicy(keepScreenOnMode, keepScreenOnMinutes,
                                keepScreenOnUntilHour, keepScreenOnUntilMinute)
                        }
                    }.distinctUntilChanged().collectLatest { policy ->
                        val mode = policy.mode
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        val now = LocalDateTime.now()
                        val durationMs = when (mode) {
                            KeepScreenOnMode.OFF -> 0L
                            KeepScreenOnMode.ALWAYS -> Long.MAX_VALUE
                            KeepScreenOnMode.DURATION -> policy.minutes * 60_000L
                            KeepScreenOnMode.UNTIL_TIME -> Duration.between(
                                now, now.withHour(policy.hour).withMinute(policy.minute).withSecond(0).withNano(0),
                            ).toMillis().coerceAtLeast(0L)
                        }
                        if (durationMs > 0) {
                            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                            if (mode != KeepScreenOnMode.ALWAYS) {
                                delay(durationMs)
                                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                            }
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

    override fun onStop() {
        super.onStop()
        val container = (application as AacApplication).container
        container.touchInputGuard.reset()
        lifecycleScope.launch { container.audioFeedbackService.stop() }
    }
}