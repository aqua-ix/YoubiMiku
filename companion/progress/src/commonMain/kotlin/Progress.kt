package companion.progress

import kotlin.math.log2
import kotlin.math.roundToInt

private const val MAX_LEVEL = 100
private val thresholds = (1 until MAX_LEVEL).runningFold(0) { total, level ->
    total + (100 + 10 * log2(level.toDouble())).roundToInt()
}

data class Bond(val points: Int = 0, val date: String = "", val talks: Int = 0) {
    val level = thresholds.binarySearch(points.coerceAtLeast(0)).let { if (it < 0) -it - 1 else it + 1 }
    val maxed get() = level == MAX_LEVEL
    val required get() = if (maxed) 0 else thresholds[level] - thresholds[level - 1]
    val progress get() = if (maxed) 0 else points - thresholds[level - 1]
    val fraction get() = if (maxed) 1f else progress.toFloat() / required
    fun today(day: String) = if (date == day) talks else 0

    fun advance(day: String, dailyReplies: Int = today(day)): Bond {
        val count = today(day) + 1
        return Bond(points + 10 + if (dailyReplies == 2) 20 else 0, day, count)
    }
}

data class Unlocks(val level: Int) {
    val characters get() = level >= 3
    val tap get() = level >= 5
    val stroke get() = level >= 7
}

enum class Goal(val bonus: Int, val replyTarget: Int? = null) {
    REPLIES(20, 3), TOUCH(10), DISPLAY(10), FOCUS(30), FIVE_REPLIES(10, 5)
}

fun goals(day: String, beginner: Boolean = false): List<Goal> {
    if (beginner) return listOf(Goal.REPLIES, Goal.FIVE_REPLIES)
    return listOf(Goal.REPLIES, Goal.TOUCH,
        if (day.hashCode() % 2 == 0) Goal.DISPLAY else Goal.FOCUS)
}

enum class GestureGoal(val code: String) {
    ANY("any"), TAP("tap"), STROKE("stroke"), HEAD("head"), STROKE_HEAD("strokeHead");

    fun accepts(touch: String) = when (this) {
        ANY -> true
        TAP -> touch.startsWith("tap_")
        STROKE -> touch.startsWith("stroke_")
        HEAD -> touch == "tap_head" || touch == "tap_hair"
        STROKE_HEAD -> touch == "stroke_head" || touch == "stroke_hair"
    }
}

data class Journey(
    val day: String = "",
    val completed: Set<Goal> = emptySet(),
    val bonus: Int = 0,
    val replies: Int = 0,
    val sessions: Int = 0,
    val touches: Int = 0,
    val streak: Int = 0,
    val lastVisit: String = "",
    val dailyReplies: Int = 0,
    val beginnerDay: Boolean? = null,
    val serverPoints: Int? = null,
    val gesture: GestureGoal = GestureGoal.ANY,
    val timerMinutes: Int? = null,
) {
    fun today(date: String) = if (day == date) this else copy(day = date, completed = emptySet(), dailyReplies = 0, beginnerDay = null, gesture = GestureGoal.ANY, timerMinutes = null)

    fun visit(date: String, yesterday: String): Journey {
        val current = today(date)
        if (lastVisit == date) return current
        return current.copy(lastVisit = date, streak = if (lastVisit == yesterday) streak + 1 else 1)
    }

    fun record(date: String, goal: Goal?, reply: Boolean = false, beginner: Boolean = false, touch: String? = null): Journey {
        val current = today(date)
        val daily = goals(date, beginner)
        val done = current.completed.toMutableSet()
        var extra = 0
        val count = (current.dailyReplies + if (reply) 1 else 0).coerceAtMost(5)
        if (count == 3) done.add(Goal.REPLIES) // Awarded in Bond.advance
        if (beginner && count == 5 && done.add(Goal.FIVE_REPLIES)) extra += Goal.FIVE_REPLIES.bonus
        val matches = goal != Goal.TOUCH || touch == null || current.gesture.accepts(touch)
        if (matches && goal != null && goal != Goal.REPLIES && goal in daily && done.add(goal)) extra += goal.bonus
        return current.copy(completed = done, dailyReplies = count, bonus = bonus + extra,
            replies = replies + if (reply) 1 else 0,
            touches = touches + if (goal == Goal.TOUCH) 1 else 0)
    }
}

enum class Rank(val level: Int) {
    FIRST(1), FAMILIAR(3), FRIEND(5), CLOSE(10), BEST(20), PARTNER(30), SOULMATE(50);
    companion object {
        fun at(level: Int) = entries.last { it.level <= level }
    }
}
