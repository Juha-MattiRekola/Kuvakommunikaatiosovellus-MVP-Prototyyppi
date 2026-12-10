package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.input

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchInputGuardTest {
    private var now = 0L
    private val guard = TouchInputGuard { now }
    private val policy = InputPolicy(minPressDurationMs = 100, doubleTapBlockMs = 300)

    @Test fun holdActivatesAtExactThresholdOnceAndKeepsPointerLockedUntilLift() {
        assertTrue(guard.onPress(1, policy))
        now = 99
        assertFalse(guard.onHold(1))
        now = 100
        assertTrue(guard.onHold(1))
        guard.finishActivation()
        now = 1000
        assertFalse(guard.onHold(1))
        assertFalse(guard.onPress(2, policy))
        assertFalse(guard.onRelease(1))
        assertFalse(guard.onRelease(1))
        assertTrue(guard.onPress(2, policy))
    }

    @Test fun holdDebounceStartsAtActivationNotAtLift() {
        assertTrue(guard.onPress(1, policy))
        now = 100
        assertTrue(guard.onHold(1))
        guard.finishActivation()
        now = 200
        assertFalse(guard.onRelease(1))
        now = 399
        assertFalse(guard.onPress(2, policy))
        now = 400
        assertTrue(guard.onPress(2, policy))
    }

    @Test fun cancelledOrLiftedHoldCannotActivateLaterAndDoesNotStartDebounce() {
        assertTrue(guard.onPress(1, policy))
        now = 99
        assertFalse(guard.onRelease(1))
        assertTrue(guard.onPress(2, policy))
        guard.cancelPress(2)
        now = 500
        assertFalse(guard.onHold(1))
        assertFalse(guard.onHold(2))
        assertTrue(guard.onPress(3, policy))
    }

    @Test fun holdSnapshotsPolicyAndWrongPointerCannotActivateOrCancelOwner() {
        assertTrue(guard.onPress(1, policy))
        assertFalse(guard.onPress(1, InputPolicy(0, 0)))
        now = 99
        assertFalse(guard.onHold(1))
        assertFalse(guard.onHold(2))
        guard.cancelPress(2)
        now = 100
        assertTrue(guard.onHold(1))
        guard.cancelPress(1)
        now = 1000
        assertFalse(guard.onPress(3, policy))
        guard.finishActivation()
        assertTrue(guard.onPress(3, policy))
    }

    @Test
    fun rejectsShortPressAndAcceptsExactMinimumWithoutPenalizingRejection() {
        assertTrue(guard.onPress(1, policy))
        now = 99
        assertFalse(guard.onRelease(1))
        assertTrue(guard.onPress(2, policy))
        now = 199
        assertTrue(guard.onRelease(2))
        guard.finishActivation()
    }

    @Test
    fun debounceStartsAtAcceptedReleaseAndAcceptsExactBoundary() {
        assertTrue(guard.onPress(1, policy))
        now = 100
        assertTrue(guard.onRelease(1))
        guard.finishActivation()
        now = 399
        assertFalse(guard.onPress(2, policy))
        assertFalse(guard.onRelease(2))
        now = 400
        assertTrue(guard.onPress(3, policy))
        now = 500
        assertTrue(guard.onRelease(3))
    }

    @Test
    fun blocksOtherPointersAndWrongReleaseDoesNotUnlockOwner() {
        assertTrue(guard.onPress(1, policy))
        assertFalse(guard.onPress(2, policy))
        assertFalse(guard.onRelease(2))
        assertFalse(guard.onPress(3, policy))
        now = 100
        assertTrue(guard.onRelease(1))
        assertFalse(guard.onRelease(1))
    }

    @Test
    fun activationLockOutlivesDebounceUntilExplicitlyFinished() {
        assertTrue(guard.onPress(1, InputPolicy(0, 0)))
        assertTrue(guard.onRelease(1))
        now = 10_000
        assertFalse(guard.onPress(2, policy))
        guard.finishActivation()
        assertTrue(guard.onPress(2, policy))
    }

    @Test
    fun cancellationReleasesOnlyItsOwnPointerAndDoesNotStartDebounce() {
        assertTrue(guard.onPress(1, policy))
        guard.cancelPress(2)
        assertFalse(guard.onPress(2, policy))
        guard.cancelPress(1)
        assertFalse(guard.onRelease(1))
        assertTrue(guard.onPress(2, policy))
        now = 100
        assertTrue(guard.onRelease(2))
    }

    @Test
    fun editModeBypassesMinimumDebouncePointersAndInFlightLock() {
        assertTrue(guard.onPress(1, InputPolicy(0, 300)))
        assertTrue(guard.onRelease(1))
        val edit = policy.copy(isEditMode = true)
        assertTrue(guard.onPress(2, edit))
        assertTrue(guard.onPress(3, edit))
        assertTrue(guard.onRelease(2))
        assertTrue(guard.onRelease(3))
        assertTrue(guard.onPress(4, edit))
        assertTrue(guard.onRelease(4))
        assertFalse(guard.onPress(5, policy))
    }

    @Test
    fun editPressDoesNotDelayNextUseModePress() {
        assertTrue(guard.onPress(1, policy.copy(isEditMode = true)))
        assertTrue(guard.onRelease(1))
        assertTrue(guard.onPress(2, policy))
    }

    @Test
    fun resetClearsPointersLockAndDebounce() {
        assertTrue(guard.onPress(1, InputPolicy(0, 300)))
        assertTrue(guard.onRelease(1))
        guard.reset()
        assertTrue(guard.onPress(2, policy))
        guard.reset()
        assertFalse(guard.onRelease(2))
        assertTrue(guard.onPress(3, policy))
    }

    @Test
    fun duplicateDownDoesNotRestartMinimumDuration() {
        assertTrue(guard.onPress(1, policy))
        now = 99
        assertFalse(guard.onPress(1, policy))
        now = 100
        assertTrue(guard.onRelease(1))
    }

    @Test
    fun mapsSettingsAndRejectsNegativeDurations() {
        assertEquals(InputPolicy(250, 600, true), InputPolicy.from(
            AppSettings(minPressDurationMs = 250, doubleTapBlockMs = 600), isEditMode = true,
        ))
        assertThrows(IllegalArgumentException::class.java) { InputPolicy(-1, 0) }
        assertThrows(IllegalArgumentException::class.java) { InputPolicy(0, -1) }
    }
}
