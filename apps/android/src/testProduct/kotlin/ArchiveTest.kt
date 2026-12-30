package com.aqua_ix.youbimiku

import android.content.Context
import companion.ui.Entry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class ArchiveTest {
    @Test fun journeyRoundTripsWithoutMessages() {
        val j = companion.progress.Journey("2026-12-12", setOf(companion.progress.Goal.TOUCH), 10, 3, 1, 2, 5, "2026-12-12", serverPoints = 520,
            gesture = companion.progress.GestureGoal.STROKE_HEAD, timerMinutes = 15)
        assertEquals(j, decodeJourney(j.encode()))
    }
    @Test fun standaloneReplyAndBondPersistTogether() = kotlinx.coroutines.runBlocking {
        val ctx = RuntimeEnvironment.getApplication() as Context
        val first = AndroidStore.open(ctx)
        val next = first.bond().advance("2026-01-01")
        val response = listOf(Entry(false, "こんにちは"))
        try { first.append(response, next) } finally { first.close() }
        val reopened = AndroidStore.open(ctx)
        try {
            assertEquals(response, reopened.history())
            assertEquals(next, reopened.bond())
        } finally { reopened.close() }
    }

    @Test fun dailyChallengesAndBondRewardsStayWithTheirCharacter() = kotlinx.coroutines.runBlocking {
        val ctx = RuntimeEnvironment.getApplication() as Context
        val day = "2026-12-12"
        val first = AndroidStore.open(ctx, Singer.RIN)
        try {
            first.saveJourney(first.journey().record(day, companion.progress.Goal.TOUCH, reply = true))
        } finally { first.close() }
        val second = AndroidStore.open(ctx, Singer.LEN)
        try {
            val daily = second.journey()
            assertEquals(0, daily.dailyReplies)
            assertEquals(0, daily.bonus)
            assertTrue(daily.completed.isEmpty())
            assertEquals(10, daily.record(day, companion.progress.Goal.TOUCH, reply = true).bonus)
            assertEquals(0, daily.today("2026-12-13").dailyReplies)
        } finally { second.close() }
    }

    @Test fun settingsAreSharedAcrossCharacters() = kotlinx.coroutines.runBlocking {
        val ctx = RuntimeEnvironment.getApplication() as Context
        val first = AndroidStore.open(ctx, Singer.RIN)
        try {
            val shared = first.preferences()
            assertFalse(shared.consent)
            assertTrue(shared.remember)
            assertTrue(shared.notes.isEmpty())
            first.save(shared.copy(consent = true, remember = false, name = "ゆう", notes = listOf("猫が好き")))
        } finally { first.close() }
        val second = AndroidStore.open(ctx, Singer.LEN)
        try {
            val shared = second.preferences()
            assertTrue(shared.consent)
            assertFalse(shared.remember)
            assertEquals("ゆう", shared.name)
            assertEquals(listOf("呼び名は ゆう"), shared.context())
            assertEquals(listOf("猫が好き"), shared.notes)
            second.save(shared.copy(consent = false, name = "", notes = emptyList()))
        } finally { second.close() }
        val third = AndroidStore.open(ctx, Singer.MIKU)
        try {
            assertFalse(third.preferences().consent)
            assertEquals("", third.preferences().name)
            assertTrue(third.preferences().notes.isEmpty())
        } finally { third.close() }
    }

    @Test fun clearAllFromAnyCharacterPreservesBondsAndMemory() = kotlinx.coroutines.runBlocking {
        val ctx = RuntimeEnvironment.getApplication() as Context
        for (singer in Singer.entries) {
            ctx.getSharedPreferences("companion" + singer.suffix, 0).edit().putBoolean("first_chat", true).commit()
            val store = AndroidStore.open(ctx, singer)
            try {
                store.save(store.preferences().copy(notes = listOf("猫が好き")))
                store.append(companion.core.Turn("hello", "hi"), companion.ui.Bond(30))
            } finally { store.close() }
        }
        val rin = AndroidStore.open(ctx, Singer.RIN)
        try {
            assertEquals(6, rin.historyCounts("rin").values.sum())
            rin.clear()
            assertTrue(rin.historyCounts("rin").isEmpty())
        } finally { rin.close() }
        for (singer in Singer.entries) {
            val store = AndroidStore.open(ctx, singer)
            try {
                assertTrue(store.history().isEmpty())
                assertEquals(30, store.bond().points)
                assertEquals(listOf("猫が好き"), store.preferences().notes)
            } finally { store.close() }
        }
    }

    @Test fun interruptedCleanupResumesWithoutDuplicatingMessages() = kotlinx.coroutines.runBlocking {
        val ctx = RuntimeEnvironment.getApplication() as Context
        ctx.openOrCreateDatabase("youbimiku", 0, null).use { db ->
            db.execSQL("CREATE TABLE MessageEntity(id INTEGER PRIMARY KEY, userId INTEGER, text TEXT)")
            db.execSQL("INSERT INTO MessageEntity VALUES(1,0,'once')")
            db.execSQL("CREATE TRIGGER stop BEFORE DELETE ON MessageEntity BEGIN SELECT RAISE(ABORT, 'stop'); END")
            db.version = 1
        }
        val first = AndroidStore.open(ctx)
        try {
            assertTrue(first.importFailed)
            assertEquals("once", first.history().single().text)
        } finally { first.close() }
        ctx.openOrCreateDatabase("youbimiku", 0, null).use { db ->
            assertEquals(1L, db.compileStatement("SELECT count(*) FROM MessageEntity").simpleQueryForLong())
            db.execSQL("DROP TRIGGER stop")
        }
        val next = AndroidStore.open(ctx)
        try {
            assertFalse(next.importFailed)
            assertEquals("once", next.history().single().text)
        } finally { next.close() }
        ctx.openOrCreateDatabase("companion-history.db", 0, null).use { db ->
            assertEquals(0L, db.compileStatement("SELECT count(*) FROM PendingCleanup").simpleQueryForLong())
        }
    }

    @Test fun clearingOneCharacterLeavesOtherCharactersIntact() = kotlinx.coroutines.runBlocking {
        val ctx = RuntimeEnvironment.getApplication() as Context
        for (singer in Singer.entries) {
            ctx.getSharedPreferences("companion" + singer.suffix, 0).edit().putBoolean("first_chat", true).commit()
            val store = AndroidStore.open(ctx, singer)
            try { store.append(companion.core.Turn(singer.name, "reply"), companion.ui.Bond(10)) }
            finally { store.close() }
        }
        val rin = AndroidStore.open(ctx, Singer.RIN)
        try { rin.clear(Singer.RIN.id) } finally { rin.close() }
        for (singer in Singer.entries) {
            val store = AndroidStore.open(ctx, singer)
            try {
                if (singer == Singer.RIN) assertTrue(store.history().isEmpty())
                else assertEquals(singer.name, store.history().first().text)
                assertEquals(10, store.bond().points)
            } finally { store.close() }
        }
    }
    @Test fun importBeforeTimestamps() = verifyImport(1)
    @Test fun importWithTimestamps() = verifyImport(2)

    private fun verifyImport(version: Int) = kotlinx.coroutines.runBlocking {
        val ctx = RuntimeEnvironment.getApplication() as Context
        ctx.getSharedPreferences(ctx.packageName + "_preferences",0).edit().putString("USER_NAME","あお").commit()
        ctx.openOrCreateDatabase("youbimiku",0,null).use { db ->
            val extra = if (version == 2) ", sendTime INTEGER NOT NULL DEFAULT 0" else ""
            db.execSQL("CREATE TABLE MessageEntity (id INTEGER PRIMARY KEY, userId INTEGER NOT NULL, isRightMessage INTEGER NOT NULL, text TEXT NOT NULL, hideIcon INTEGER NOT NULL$extra)")
            db.execSQL("INSERT INTO MessageEntity(id,userId,isRightMessage,text,hideIcon) VALUES (1,0,1,'昨日',0),(2,2,0,'元気？',0)")
            if (version == 2) db.execSQL("UPDATE MessageEntity SET sendTime=2 WHERE id=1")
            db.version = version
        }
        val first = AndroidStore.open(ctx)
        val expected = listOf(Entry(true,"昨日"),Entry(false,"元気？"))
        assertEquals(if (version == 2) expected.reversed() else expected, first.history())
        assertEquals("あお", first.preferences().nameSuggestion)
        assertEquals("", first.preferences().name)
        assertTrue(first.preferences().context().isEmpty())
        first.save(first.preferences().copy(name = "新しい名前"))
        ctx.openOrCreateDatabase("youbimiku",0,null).use { db ->
            assertEquals(version, db.version)
            assertEquals(0L,db.compileStatement("SELECT count(*) FROM MessageEntity").simpleQueryForLong())
        }
        first.close()
        val next = AndroidStore.open(ctx)
        assertEquals(first.history(),next.history())
        assertEquals("新しい名前",next.preferences().name)
        next.clear()
        next.close()
        ctx.openOrCreateDatabase("youbimiku",0,null).use { db ->
            assertEquals(0L,db.compileStatement("SELECT count(*) FROM MessageEntity").simpleQueryForLong())
        }
        val reopened = AndroidStore.open(ctx)
        try { assertTrue(reopened.history().isEmpty()) } finally { reopened.close() }
    }

    @Test fun sharedPreferencesKeepHistoryAndBondSeparate() = kotlinx.coroutines.runBlocking {
        val ctx = RuntimeEnvironment.getApplication() as Context
        ctx.getSharedPreferences(ctx.packageName + "_preferences", 0).edit()
            .putString("USER_NAME", "旧ユーザー").commit()
        assertEquals(listOf("models/miku.vrm", "models/rin.vrm", "models/len.vrm"), Singer.entries.map { it.modelAsset })
        for (singer in Singer.entries) {
            ctx.getSharedPreferences("companion" + singer.suffix, 0).edit().putBoolean("first_chat", true).commit()
            val store = AndroidStore.open(ctx, singer)
            try {
                if (singer == Singer.MIKU) assertEquals("旧ユーザー", store.preferences().nameSuggestion)
                assertTrue(store.history().isEmpty())
                assertEquals(0, store.bond().points)
                store.save(store.preferences().copy(name = singer.name, nameSuggestion = "", consent = true, notes = listOf(singer.name)))
                store.append(companion.core.Turn(singer.name, "ok"), companion.ui.Bond(10 + singer.ordinal))
            } finally { store.close() }
        }
        for (singer in Singer.entries.reversed()) {
            val store = AndroidStore.open(ctx, singer)
            try {
                assertEquals(listOf(Singer.entries.last().name), store.preferences().notes)
                assertEquals(Singer.entries.last().name, store.preferences().name)
                assertTrue(store.preferences().consent)
                assertEquals(singer.name, store.history().first().text)
                assertEquals(10 + singer.ordinal, store.bond().points)
            } finally { store.close() }
        }
    }
}
