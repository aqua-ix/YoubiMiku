package companion.ui

import kotlin.test.*

class FocusTest {
    @Test fun completionOnlyFiresOnceForTheActiveTimer() {
        val timer = Focus(1).toggle(1000)
        val state = androidx.compose.runtime.mutableStateOf(timer)
        assertFalse(state.finishIfDue(timer, 60999))
        state.value = timer.toggle(30000)
        assertFalse(state.finishIfDue(timer, 61000))
        state.value = Focus(1)
        assertFalse(state.finishIfDue(timer, 61000))
        val resumed = state.value.toggle(62000)
        state.value = resumed
        assertFalse(state.finishIfDue(timer, 122000))
        assertTrue(state.finishIfDue(resumed, 122000))
        assertFalse(state.finishIfDue(resumed, 122000))
        assertFalse(state.finishIfDue(state.value, 122000))
    }

    @Test fun customMinutes() {
        for (invalid in listOf("", "0", "-1", "1.5", "1441", "999999999999")) assertNull(parseMinutes(invalid))
        for (valid in listOf(1, 7, 45, 90, 1440)) {
            val timer = Focus(requireNotNull(parseMinutes(valid.toString()))).toggle(1000)
            assertEquals(valid * 60000L, timer.left(1000))
            assertEquals(0L, timer.left(1000 + valid * 60000L))
        }
    }

    @Test fun deadlineSurvivesLeavingTheScreen() {
        val started = Focus(5).toggle(1000)
        assertEquals("05:00", started.clock(1001))
        assertEquals("00:01", started.clock(300999))
        assertEquals("00:00", started.clock(501000))
        assertFalse(started.active(301000))
        assertEquals(Focus(5), started.toggle(301000))
    }

    @Test fun pauseAndResumePreserveRemainingTime() {
        val paused = Focus(15).toggle(500).toggle(60500)
        assertFalse(paused.active(90000))
        assertEquals("14:00", paused.clock(90000))
        assertEquals("13:59", paused.toggle(90000).clock(91000))
    }
}
