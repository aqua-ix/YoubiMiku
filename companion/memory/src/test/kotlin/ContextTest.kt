package companion.memory

import companion.core.Message
import companion.core.Role
import org.junit.Assert.assertEquals
import org.junit.Test

class ContextTest {
    private val newest = Message(Role.ASSISTANT, "はい")
    private val previous = Message(Role.USER, "元気？")
    private val older = Message(Role.ASSISTANT, "！")
    private val history = listOf(newest, previous, older)

    @Test fun respectsExactBudgetAndRestoresOrder() {
        assertEquals(listOf(previous, newest), recentContext(history, 3, 5))
        assertEquals(listOf(newest), recentContext(history, 1, 10))
    }

    @Test fun stopsAtFirstOverflow() {
        assertEquals(listOf(newest), recentContext(history, 3, 3))
    }

    @Test fun blankRowsStillCountTowardRowLimit() {
        assertEquals(listOf(newest), recentContext(listOf(older.copy(text = " ")) + history, 2, 10))
    }

    @Test fun respectsDisabledContext() {
        assertEquals(emptyList<Message>(), recentContext(history, 0, 10))
        assertEquals(emptyList<Message>(), recentContext(history, 3, 0))
    }
}
