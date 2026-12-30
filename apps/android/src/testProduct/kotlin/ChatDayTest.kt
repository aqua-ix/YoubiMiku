package com.aqua_ix.youbimiku

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test

class ChatDayTest {
    private fun reset(now: String, zone: String): String {
        val format = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT)
        format.timeZone = TimeZone.getTimeZone("UTC")
        val instant = nextChatReset(requireNotNull(format.parse(now)).time)
        format.timeZone = TimeZone.getTimeZone(zone)
        return format.format(instant)
    }

    @Test fun rolloverAtTokyoMidnight() {
        assertEquals("2027-01-01 00:00:00", reset("2026-12-31 14:59:59", "Asia/Tokyo"))
        assertEquals("2027-01-02 00:00:00", reset("2026-12-31 15:00:00", "Asia/Tokyo"))
        assertEquals("2026-12-31 20:45:00", reset("2026-12-31 14:59:59", "Asia/Kathmandu"))
    }

    @Test fun daylightSavingUsesOffsetAtReset() {
        assertEquals("2026-03-08 11:00:00", reset("2026-03-08 01:00:00", "America/New_York"))
        assertEquals("2026-11-01 10:00:00", reset("2026-11-01 01:00:00", "America/New_York"))
    }
}
