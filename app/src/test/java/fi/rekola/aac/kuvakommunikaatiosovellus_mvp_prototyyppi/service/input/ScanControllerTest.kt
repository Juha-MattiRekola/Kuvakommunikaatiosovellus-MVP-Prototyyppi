package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.input

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.ScanMethod
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ScanControllerTest {
    @Test fun automaticStepsAtExactIntervalWrapsAndSelectsCurrentTarget() = runTest {
        val selected = mutableListOf<String>()
        val controller = ScanController(backgroundScope, selected::add)
        controller.configure(1, listOf("a", "b", "c"), true, ScanMethod.AUTOMATIC, 1000)
        runCurrent()
        assertEquals("a", controller.state.value.currentKey)
        advanceTimeBy(999); runCurrent()
        assertEquals("a", controller.state.value.currentKey)
        advanceTimeBy(1); runCurrent()
        assertEquals("b", controller.state.value.currentKey)
        assertTrue(controller.command(ScanCommand.SELECT))
        assertEquals(listOf("b"), selected)
        advanceTimeBy(2000); runCurrent()
        assertEquals("a", controller.state.value.currentKey)
    }

    @Test fun manualTwoSwitchControlNeverUsesTimerAndWraps() = runTest {
        val selected = mutableListOf<String>()
        val controller = ScanController(backgroundScope, selected::add)
        controller.configure("page", listOf("a", "b"), true, ScanMethod.MANUAL, 1000)
        advanceTimeBy(15000)
        assertEquals("a", controller.state.value.currentKey)
        controller.command(ScanCommand.NEXT)
        assertEquals("b", controller.state.value.currentKey)
        controller.command(ScanCommand.SELECT)
        assertEquals(listOf("b"), selected)
        controller.command(ScanCommand.NEXT)
        assertEquals("a", controller.state.value.currentKey)
    }

    @Test fun pauseStopsTimerAndCommandsThenResumeWaitsFullInterval() = runTest {
        val selected = mutableListOf<String>()
        val controller = ScanController(backgroundScope, selected::add)
        controller.configure(1, listOf("a", "b"), true, ScanMethod.AUTOMATIC, 1000)
        runCurrent(); advanceTimeBy(500)
        controller.pause()
        assertNull(controller.state.value.currentKey)
        assertFalse(controller.command(ScanCommand.SELECT))
        advanceTimeBy(5000); runCurrent()
        assertEquals(0, controller.state.value.index)
        controller.configure(1, listOf("a", "b"), true, ScanMethod.AUTOMATIC, 1000)
        runCurrent(); advanceTimeBy(999); runCurrent()
        assertEquals("a", controller.state.value.currentKey)
        advanceTimeBy(1); runCurrent()
        assertEquals("b", controller.state.value.currentKey)
        assertTrue(selected.isEmpty())
    }

    @Test fun sceneChangeResetsIndexAndContentUpdatePreservesStableTarget() = runTest {
        val controller = ScanController(backgroundScope) { }
        controller.configure(1, listOf("a", "b", "c"), true, ScanMethod.MANUAL, 1000)
        controller.command(ScanCommand.NEXT)
        controller.configure(1, listOf("x", "a", "b"), true, ScanMethod.MANUAL, 1000)
        assertEquals("b", controller.state.value.currentKey)
        controller.configure(2, listOf("a", "b"), true, ScanMethod.MANUAL, 1000)
        assertEquals("a", controller.state.value.currentKey)
        controller.command(ScanCommand.NEXT)
        controller.configure(1, listOf("x", "a", "b"), true, ScanMethod.MANUAL, 1000)
        assertEquals("x", controller.state.value.currentKey)
    }

    @Test fun emptyListAndRemovedTargetRemainSafe() = runTest {
        val controller = ScanController(backgroundScope) { fail("Tyhjä lista aktivoitiin.") }
        controller.configure(1, emptyList(), true, ScanMethod.AUTOMATIC, 1000)
        assertFalse(controller.state.value.running)
        assertFalse(controller.command(ScanCommand.SELECT))
        controller.configure(1, listOf("a", "b"), true, ScanMethod.MANUAL, 1000)
        controller.command(ScanCommand.NEXT)
        controller.configure(1, listOf("a"), true, ScanMethod.MANUAL, 1000)
        assertEquals("a", controller.state.value.currentKey)
        controller.configure(1, emptyList(), true, ScanMethod.MANUAL, 1000)
        assertNull(controller.state.value.currentKey)
    }

    @Test fun unrelatedUpdatesDoNotRestartTimerAndSpeedChangeDoes() = runTest {
        val controller = ScanController(backgroundScope) { }
        controller.configure(1, listOf("a", "b"), true, ScanMethod.AUTOMATIC, 1000)
        runCurrent(); advanceTimeBy(500)
        controller.configure(1, listOf("a", "b"), true, ScanMethod.AUTOMATIC, 1000)
        advanceTimeBy(500); runCurrent()
        assertEquals("b", controller.state.value.currentKey)
        controller.configure(1, listOf("a", "b"), true, ScanMethod.AUTOMATIC, 2000)
        runCurrent(); advanceTimeBy(1999); runCurrent()
        assertEquals("b", controller.state.value.currentKey)
        advanceTimeBy(1); runCurrent()
        assertEquals("a", controller.state.value.currentKey)
    }
}
