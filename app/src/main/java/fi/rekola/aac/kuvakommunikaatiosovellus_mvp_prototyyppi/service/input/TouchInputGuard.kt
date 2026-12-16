package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.input

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.AppSettings

data class InputPolicy(
    val minPressDurationMs: Long = 0,
    val doubleTapBlockMs: Long = 300,
    val isEditMode: Boolean = false,
) {
    init {
        require(minPressDurationMs >= 0 && doubleTapBlockMs >= 0) {
            "Painallusviive ei saa olla negatiivinen."
        }
    }

    companion object {
        fun from(settings: AppSettings, isEditMode: Boolean = false) = InputPolicy(
            settings.minPressDurationMs, settings.doubleTapBlockMs, isEditMode,
        )
    }
}

/**
 * Yhteinen vartija estää tahattomat kaksoisvalinnat myös sormen siirtyessä kortista toiseen.
 * Pitoaika suodattaa hipaisut, estoaika toistot. Monotoniseen kelloon ei vaikuta kellonajan vaihto.
 * Hyväksytyn onHold- tai onRelease-kutsun jälkeen kutsu finishActivation (try/finally).
 * onHold säilyttää kosketuslukon nostoon tai peruutukseen asti.
 * Peruuntunut ele vapautetaan cancelPress-kutsulla. Asetukset lukitaan painalluksen alussa.
 */
class TouchInputGuard(private val clockMs: () -> Long = { System.nanoTime() / 1_000_000 }) {
    private data class Press(val startedAt: Long, val policy: InputPolicy, var activated: Boolean = false)

    private val presses = mutableMapOf<Long, Press>()
    private var activePointer: Long? = null
    private var inFlight = false
    private var lastActivation: Long? = null

    @Synchronized
    fun onPress(pointerId: Long, policy: InputPolicy): Boolean {
        if (pointerId in presses) return false
        val now = clockMs()
        if (!policy.isEditMode) {
            if (activePointer != null || inFlight || isBlocked(now, policy)) return false
            activePointer = pointerId
        }
        presses[pointerId] = Press(now, policy)
        return true
    }

    @Synchronized
    fun onRelease(pointerId: Long): Boolean {
        val press = presses.remove(pointerId) ?: return false
        if (activePointer == pointerId) activePointer = null
        return activate(press)
    }

    @Synchronized
    fun onHold(pointerId: Long): Boolean {
        val press = presses[pointerId] ?: return false
        return activate(press)
    }

    private fun activate(press: Press): Boolean {
        if (press.activated) return false
        val now = clockMs()
        if (!press.policy.isEditMode &&
            (now - press.startedAt < press.policy.minPressDurationMs || isBlocked(now, press.policy))
        ) {
            return false
        }
        press.activated = true
        if (press.policy.isEditMode) return true
        lastActivation = now
        inFlight = true
        return true
    }

    @Synchronized
    fun finishActivation() {
        inFlight = false
    }

    @Synchronized
    fun cancelPress(pointerId: Long) {
        presses.remove(pointerId)
        if (activePointer == pointerId) activePointer = null
    }

    /** Kutsu tilaa vaihdettaessa tai eleiden omistajan poistuessa. */
    @Synchronized
    fun reset() {
        presses.clear()
        activePointer = null
        inFlight = false
        lastActivation = null
    }

    private fun isBlocked(now: Long, policy: InputPolicy): Boolean =
        lastActivation?.let { now - it < policy.doubleTapBlockMs } ?: false
}
