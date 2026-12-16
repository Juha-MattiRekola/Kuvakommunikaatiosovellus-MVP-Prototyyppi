package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.input

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.ScanMethod
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class ScanState(
    val targets: List<String> = emptyList(),
    val index: Int = 0,
    val running: Boolean = false,
) {
    val currentKey: String? get() = targets.getOrNull(index).takeIf { running }
}

enum class ScanCommand { NEXT, SELECT }

/** Kutsutaan yhdestä (UI-)säikeestä. Ohjain ei tunne Androidia eikä käyttöliittymän toimintoja. */
class ScanController(private val scope: CoroutineScope, private val activate: (String) -> Unit) {
    private val mutableState = MutableStateFlow(ScanState())
    val state = mutableState.asStateFlow()
    private var scene: Any? = null
    private var method = ScanMethod.AUTOMATIC
    private var intervalMs = 2000L
    private var ticker: Job? = null

    /** Säilytä kohde tunnisteella: pelkkä uudelleenpiirto ei saa katkaista kytkimen käyttäjän valinta-aikaa. */
    fun configure(scene: Any, targets: List<String>, enabled: Boolean, method: ScanMethod, intervalMs: Long) {
        require(intervalMs > 0) { "Skannausvälin on oltava positiivinen." }
        require(targets.distinct().size == targets.size) { "Skannauskohteiden tunnisteiden on oltava yksilölliset." }
        val previous = state.value
        val reset = this.scene != scene
        val index = if (reset) 0 else previous.currentKey?.let { targets.indexOf(it).takeIf { i -> i >= 0 } }
            ?: previous.index.coerceAtMost(targets.lastIndex.coerceAtLeast(0))
        val updated = ScanState(targets.toList(), index, enabled && targets.isNotEmpty())
        val restart = reset || updated != previous || this.method != method || this.intervalMs != intervalMs
        this.scene = scene
        this.method = method
        this.intervalMs = intervalMs
        mutableState.value = updated
        if (restart) restartTimer()
    }

    fun command(command: ScanCommand): Boolean {
        if (!state.value.running) return false
        when (command) {
            ScanCommand.NEXT -> if (method == ScanMethod.MANUAL) next()
            ScanCommand.SELECT -> state.value.currentKey?.let(activate)
        }
        return true
    }

    private fun next() {
        val current = state.value
        if (current.running) mutableState.value = current.copy(index = (current.index + 1) % current.targets.size)
    }

    fun pause() {
        ticker?.cancel()
        ticker = null
        mutableState.value = state.value.copy(running = false)
    }

    private fun restartTimer() {
        ticker?.cancel()
        ticker = if (state.value.running && method == ScanMethod.AUTOMATIC) scope.launch {
            while (isActive) {
                delay(intervalMs)
                next()
            }
        } else null
    }
}
