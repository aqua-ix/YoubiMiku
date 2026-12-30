package companion.ui

import companion.progress.Goal
import companion.progress.GestureGoal
import kotlin.test.*

class MissionTextTest {
    @Test fun everyMissionHasAnExplanationInBothLanguages() {
        for (strings in listOf(JapaneseStrings, EnglishStrings)) {
            for (goal in Goal.entries) for (gesture in GestureGoal.entries) {
                val detail = strings.goalText(goal, gesture, 5, true)
                assertTrue(detail.isNotBlank())
                assertNotEquals(strings.goalText(goal, gesture, 5), detail)
            }
        }
    }
    @Test fun replyMilestonesUseTheSameWording() {
        for (strings in listOf(JapaneseStrings, EnglishStrings)) {
            for (detail in listOf(false, true)) {
                val first = strings.goalText(Goal.REPLIES, GestureGoal.ANY, 5, detail)
                assertTrue("3" in first)
                assertEquals(first.replace("3", "5"), strings.goalText(Goal.FIVE_REPLIES, GestureGoal.ANY, 5, detail))
            }
        }
    }
}
