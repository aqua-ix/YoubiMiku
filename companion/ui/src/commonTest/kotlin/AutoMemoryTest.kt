package companion.ui

import companion.core.*
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class AutoMemoryTest {
    @Test fun deleteOneOrAllWhileMemoryIsOff() = runTest {
        val store = DemoStore()
        val session = Session(CharacterProfile("test", "hello"), demoProvider, store, this)
        val prefs = session.preferences.copy(name = "A", remember = false, notes = listOf("猫", "犬", "花"))
        session.update(prefs)
        session.deleteMemory("犬")
        assertEquals(prefs.copy(notes = listOf("猫", "花")), store.preferences())
        assertEquals("2件", JapaneseStrings.memoryCount(session.preferences.notes.size))
        session.deleteMemory(null)
        assertEquals(prefs.copy(notes = emptyList()), store.preferences())
        assertEquals("0件", JapaneseStrings.memoryCount(session.preferences.notes.size))
    }

    @Test fun keepsLatestSevenDistinctDetails() {
        val topics = listOf("猫", "犬", "花", "海", "山", "春", "空", "月")
        var prefs = Preferences()
        for (topic in topics + "犬") {
            val input = "私は${topic}が好き"
            prefs = prefs.learn(input, MemoryCandidate("${topic}が好き", input))
        }
        assertEquals((topics.drop(2) + "犬").map { "${it}が好き" }, prefs.notes)
    }

    @Test fun acceptsShortAnswersAndSeparatesFollowupQuestions() {
        val fact = MemoryCandidate("猫が好き", "猫が好き")
        assertEquals(listOf(fact.fact), Preferences().learn("猫が好き。ミクは？", fact).notes)
        assertEquals(listOf(fact.fact), Preferences().learn("猫", fact.copy(evidence = "猫")).notes)
        assertTrue(Preferences().learn("猫が好き？", fact).notes.isEmpty())
        assertTrue(Preferences().learn("猫が好き？", fact.copy(evidence = "猫が好き？")).notes.isEmpty())
        assertTrue(Preferences().learn("猫が好き。保存しなくていいよ", fact).notes.isEmpty())
    }

    @Test fun ignoresUnsubstantiatedSensitiveOrUnwantedFacts() {
        val fact = MemoryCandidate("猫が好き", "猫が好き")
        for (text in listOf("今日は晴れ", "パスワードは猫が好き", "猫が好き。覚えないで")) {
            assertTrue(Preferences().learn(text, fact).notes.isEmpty())
        }
        assertTrue(Preferences().learn("猫が好き", null).notes.isEmpty())
        assertTrue(Preferences().learn("猫が好き", fact.copy(fact = "電話番号")).notes.isEmpty())
    }

    @Test fun usesModelDecisionOnlyForSuccessfulEnabledChat() = runTest {
        val store = DemoStore()
        val calls = mutableListOf<Request>()
        val provider = object : ConversationProvider {
            override suspend fun reply(request: Request) = error("Expected structured reply")
            override suspend fun respond(request: Request, onDelta: (String) -> Unit): Turn {
                calls.add(request)
                if (request.input == "失敗") error("network")
                return Turn(request.input, "うん", memory = when (request.input) {
                    "猫が好き" -> null
                    else -> MemoryCandidate("習慣は" + request.input, request.input)
                })
            }
        }
        val session = Session(CharacterProfile("test","hello"), provider, store, this)
        fun talk(text: String) {
            session.send(text)
            testScheduler.advanceUntilIdle()
        }
        session.send("毎朝散歩する")
        session.update(session.preferences.copy(remember = false))
        session.update(session.preferences.copy(remember = true))
        testScheduler.advanceUntilIdle()
        assertTrue(session.preferences.notes.isEmpty())
        talk("週末にギターを弾く")
        talk("猫が好き")
        talk("失敗")
        session.update(session.preferences.copy(remember = false))
        talk("毎朝走る")
        assertTrue(calls.first().memoryEnabled)
        assertFalse(calls.last().memoryEnabled)
        assertTrue(calls.last().memories.isEmpty())
        assertEquals(listOf("習慣は週末にギターを弾く"), store.preferences().notes)
    }
}
