package companion.chat

import companion.core.CharacterProfile
import companion.core.Turn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.test.runTest

class ChatTest {
    private val profile = CharacterProfile("demo", "こんにちは")
    private val turns = listOf(Turn("朝", "おはよう"), Turn("夜", "こんばんは"))

    @Test fun sendsRecentTurnsAndCurrentInputOnce() = runTest {
        val chat = Chat(profile, { request ->
            assertEquals("demo", request.characterId)
            assertEquals(listOf(turns.last()), request.history)
            assertEquals("続き", request.input)
            "はい"
        }, historyLimit = 1)
        assertEquals(Turn("続き", "はい"), chat.send(turns, " 続き "))
    }

    @Test fun historyCanBeDisabled() = runTest {
        Chat(profile, { request ->
            assertEquals(emptyList(), request.history)
            "ok"
        }, 0).send(turns, "hello")
        Unit
    }

    @Test fun rejectsBlankInputBeforeCallingProvider() = runTest {
        val chat = Chat(profile, { error("unexpected call") })
        assertFailsWith<IllegalArgumentException> { chat.send(turns, "  ") }
    }

    @Test fun emptyResponseCannotBecomeHistory() = runTest {
        val chat = Chat(profile, { " " })
        assertFailsWith<IllegalArgumentException> { chat.send(turns, "hello") }
    }
}
