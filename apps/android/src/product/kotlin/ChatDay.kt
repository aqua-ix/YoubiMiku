package com.aqua_ix.youbimiku

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private val japanZone = TimeZone.getTimeZone("Asia/Tokyo")

internal fun japanDate(offset: Int = 0) = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply {
    timeZone = japanZone
}.format(Date(System.currentTimeMillis() + offset * 86400000L))

internal fun nextChatReset(now: Long = System.currentTimeMillis()): Date =
    Calendar.getInstance(japanZone).apply {
        timeInMillis = now
        add(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.time
