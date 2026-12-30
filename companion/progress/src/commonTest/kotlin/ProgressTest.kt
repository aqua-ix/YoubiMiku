package companion.progress

import kotlin.test.*

class ProgressTest {
    @Test fun onlyTheRequestedGestureCompletesTheDailyGoal() {
        val today = Journey(day = "today", gesture = GestureGoal.STROKE_HEAD, timerMinutes = 15)
        val miss = today.record("today", Goal.TOUCH, reply = true, touch = "tap_head")
        assertFalse(Goal.TOUCH in miss.completed)
        assertEquals(1, miss.touches)
        val hit = miss.record("today", Goal.TOUCH, reply = true, touch = "stroke_hair")
        assertTrue(Goal.TOUCH in hit.completed)
        assertEquals(10, hit.bonus)
        assertEquals(GestureGoal.ANY, hit.today("tomorrow").gesture)
        assertNull(hit.today("tomorrow").timerMinutes)
    }

    @Test fun unlocksAndBeginnerMission() {
        for (level in 1..100) {
            val unlocked = Unlocks(level)
            assertEquals(level >= 3, unlocked.characters)
            assertEquals(level >= 5, unlocked.tap)
            assertEquals(level >= 7, unlocked.stroke)
        }
        var journey = Journey()
        repeat(4) { journey = journey.record("today", null, reply = true, beginner = true) }
        assertFalse(Goal.FIVE_REPLIES in journey.completed)
        journey = journey.record("today", null, reply = true, beginner = true)
        assertEquals(10, journey.bonus)
        assertEquals(0, journey.touches)
        assertEquals(goals("today", true).toSet(), journey.completed)
        assertEquals(10, journey.record("today", Goal.TOUCH, reply = true, beginner = true).bonus)
        assertTrue(journey.today("tomorrow").completed.isEmpty())
    }

    @Test fun logarithmicBondThresholds() {
        for ((level, total) in mapOf(2 to 100, 3 to 210, 4 to 326, 10 to 1085, 50 to 6987, 100 to 15082)) {
            assertEquals(level - 1, Bond(total - 1).level)
            assertEquals(level, Bond(total).level)
            assertEquals(0, Bond(total).progress)
        }
        assertEquals(166, Bond(14916).required)
        assertEquals(100, Bond(Int.MAX_VALUE).level)
        assertEquals(1f, Bond(15082).fraction)
        assertEquals(4, Bond(320).advance("today").progress)
    }

    @Test fun dailyRewardsAreIdempotentAndRotate() {
        val day = "2026-12-30"
        val tasks = goals(day)
        val first = Journey().record(day, tasks[1], true)
        assertEquals(10, first.bonus)
        val complete = first.record(day, tasks[1], true).record(day, null, true).record(day, tasks[2])
        assertEquals(10 + tasks[2].bonus, complete.bonus)
        assertEquals(complete.bonus, complete.record(day, tasks[2]).bonus)
        assertEquals(3, complete.completed.size)
        assertTrue(complete.today("tomorrow").completed.isEmpty())
        assertEquals(complete.bonus, complete.today("tomorrow").bonus)
        assertEquals(3, (1..30).flatMap { goals("2026-12-$it").drop(1) }.distinct().size)
    }

    @Test fun ranksAndStreaks() {
        assertEquals(Rank.FIRST, Rank.at(1))
        assertEquals(Rank.FRIEND, Rank.at(6))
        assertEquals(Rank.SOULMATE, Rank.at(100))
        val j = Journey().visit("a","z").visit("b","a").visit("b","a")
        assertEquals(2, j.streak)
        assertEquals(1, j.visit("d","c").streak)
    }
}
