package com.aqua_ix.youbimiku

import java.util.Calendar
import java.util.TimeZone
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class ReminderTest {
    private fun morning() = Calendar.getInstance(TimeZone.getTimeZone("America/New_York")).apply {
        clear()
        set(2026, Calendar.MARCH, 7, 7, 0)
    }

    @Test fun frequencyAndLocalWindowsSurviveDst() {
        for (mode in Frequency.entries) {
            val now = morning()
            val random = Random(42)
            val seed = 321L
            val counts = mutableSetOf<Int>()
            var delivered = 0
            var last = 0L
            val expected = morning()
            repeat(60) {
                val count = mode.dailyCount(expected, seed)
                counts.add(count)
                repeat(count) { index ->
                    val next = nextReminder(now, mode, last, delivered, seed, random)
                    assertTrue(next - last >= 2 * 3600000L)
                    now.timeInMillis = next
                    assertEquals(expected.get(Calendar.DAY_OF_YEAR), now.get(Calendar.DAY_OF_YEAR))
                    assertTrue(now.get(Calendar.HOUR_OF_DAY) in 8..19)
                    assertEquals(count, mode.dailyCount(now, seed))
                    delivered = index + 1
                    last = next
                }
                expected.add(Calendar.DATE, 1)
            }
            assertEquals(mode.range.toSet(), counts)
        }
    }

    @Test fun lateEnableWaitsUntilMorning() {
        val now = morning().apply { set(Calendar.HOUR_OF_DAY, 23) }
        for (mode in Frequency.entries) {
            val next = morning().apply { timeInMillis = nextReminder(now, mode, 0, 0, 321L) }
            assertEquals(8, next.get(Calendar.DAY_OF_MONTH))
            assertTrue(next.get(Calendar.HOUR_OF_DAY) in 8..19)
        }
    }
}
