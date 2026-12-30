package com.aqua_ix.youbimiku

import companion.progress.*
import org.json.JSONObject

internal fun Journey.encode() = JSONObject().put("day", day).put("dailyReplies", dailyReplies)
    .put("serverPoints", serverPoints).put("beginnerDay", beginnerDay)
    .put("gesture", gesture.code).put("timerMinutes", timerMinutes)
    .put("done", completed.joinToString(",") { it.name }).put("bonus", bonus)
    .put("replies", replies).put("sessions", sessions).put("touches", touches)
    .put("streak", streak).put("lastVisit", lastVisit).toString()

internal fun decodeJourney(json: String?): Journey {
    if (json.isNullOrBlank()) return Journey()
    val data = JSONObject(json)
    val done = data.optString("done").split(',')
    return Journey(data.optString("day"), Goal.entries.filter { it.name in done }.toSet(),
        data.optInt("bonus"), data.optInt("replies"), data.optInt("sessions"),
        data.optInt("touches"), data.optInt("streak"), data.optString("lastVisit"), data.optInt("dailyReplies"),
        if (data.isNull("beginnerDay")) null else data.getBoolean("beginnerDay"),
        if (data.isNull("serverPoints")) null else data.getInt("serverPoints"),
        GestureGoal.entries.firstOrNull { it.code == data.optString("gesture") } ?: GestureGoal.ANY,
        data.optInt("timerMinutes").takeIf { it > 0 })
}
