package companion.ui

import companion.core.*
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.*
import kotlin.test.*

class SessionTest {
    @Test fun levelMessagesAreTransientAndPreferNewAbilities() = runTest {
        val session = Session(profile, demoProvider, DemoStore(), this)
        val comments = listOf("Great!")
        assertNull(session.takeLevelMessage(comments))
        for ((points, text) in listOf(100 to "Great!", 210 to JapaneseStrings.switchReady,
            446 to JapaneseStrings.tapReady, 695 to JapaneseStrings.strokeReady)) {
            session.syncChallenge("demo", points, 0, false, false, false)
            assertTrue(session.takeLevelMessage(comments)!!.endsWith(text))
            assertNull(session.takeLevelMessage(comments))
            assertTrue(session.history.isEmpty())
        }
    }

    @Test fun homeResumesLatestCharacterLineUntilHistoryIsCleared() = runTest {
        val store = DemoStore()
        store.append(listOf(Entry(true, "hello"), Entry(false, "hi"), Entry(false, "thanks"),
            Entry(true, "unanswered")), Bond())
        val session = Session(profile, demoProvider, store, this)
        assertEquals("thanks", session.homeMessage)
        session.clear()
        testScheduler.advanceUntilIdle()
        assertEquals(profile.greeting, session.homeMessage)
    }

    @Test fun beginnerDayStaysChatOnlyUntilRollover() = runTest {
        var day = "a"
        val session = Session(profile, demoProvider, DemoStore(), this, day = { day })
        session.syncChallenge(day, 526, 5, true, false, true, beginner = true)
        assertEquals(2, session.dailyGoals.size)
        assertEquals(session.dailyGoals.toSet(), session.challenge.completed)
        assertTrue(session.challengeRewarded)
        day = "b"
        assertEquals(3, session.dailyGoals.size)
        assertFalse(session.challengeRewarded)
    }

    @Test fun switchingStaysAvailableWithoutSharingTouchUnlocks() = runTest {
        val store = object : Store by DemoStore() {
            override fun otherCharacterLevel() = 3
        }
        val session = Session(profile, demoProvider, store, this)
        assertTrue(session.canSwitchCharacter)
        assertFalse(session.unlocks.tap)
        assertFalse(session.unlocks.stroke)
    }

    @Test fun allowanceAndUnlocksUseTheSameServerScore() = runTest {
        val store = DemoStore()
        store.append(emptyList(), Bond(190))
        val session = Session(profile, demoProvider, store, this)
        session.syncChallenge("demo", 20, 2, false, false, false)
        assertEquals(20, session.bond.points)
        assertEquals(1, session.bond.level)
        session.syncChallenge("demo", 100, 3, false, false, false)
        assertEquals(2, session.bond.level)
        session.syncChallenge("demo", 210, 5, true, true, true)
        assertTrue(session.canSwitchCharacter)
        assertFalse(session.unlocks.tap)
        session.syncChallenge("demo", 446, 5, true, true, true)
        assertTrue(session.unlocks.tap)
        session.syncChallenge("yesterday", 0, 0, false, false, false)
        assertEquals(446, session.bond.points)
    }

    @Test fun exhaustedChatsNeverShowThinkingEvenDuringTouch() = runTest {
        val session = Session(profile, { awaitCancellation() }, DemoStore(), this)
        session.updateRemaining(0)
        session.send("hello")
        assertFalse(session.busy)
        session.sendTouch(Touch(AvatarPart.HEAD, false), 0)
        testScheduler.runCurrent()
        assertTrue(session.touchPending)
        assertFalse(session.thinking)
        session.cancel()
    }

    @Test fun noThinkingWhileWaitingForServerAdmission() = runTest {
        val provider = object : ConversationProvider {
            override suspend fun reply(request: Request): String = error("unexpected")
            override suspend fun respond(request: Request, onAccepted: () -> Unit, onDelta: (String) -> Unit): Turn {
                kotlinx.coroutines.delay(100)
                throw DailyLimitReached()
            }
        }
        val session = Session(profile, provider, DemoStore(), this)
        session.send("hello")
        testScheduler.runCurrent()
        assertFalse(session.thinking)
        testScheduler.advanceUntilIdle()
        assertTrue(session.exhausted)
        assertFalse(session.thinking)
    }

    @Test fun limitExplainsLocalResetAndClearsAfterRecovery() = runTest {
        val session = Session(profile, ConversationProvider { throw DailyLimitReached() },
            DemoStore(), this, resetTime = { "16:00" })
        session.send("こんにちは")
        testScheduler.advanceUntilIdle()
        assertEquals(0, session.remainingChats)
        assertTrue(session.exhausted)
        assertTrue(session.error.orEmpty().contains("16:00"))
        assertEquals("こんにちは", session.failedInput)
        session.updateRemaining(2)
        assertFalse(session.exhausted)
        assertNull(session.error)
    }

    @Test fun topicsOnlyBelongToTheLatestSuccessfulReply() = runTest {
        val store = DemoStore()
        val provider = object : ConversationProvider {
            override suspend fun reply(request: Request) = "うん"
            override suspend fun respond(request: Request, onDelta: (String) -> Unit) =
                Turn(request.input, "うん", topics = listOf("好きな曲は？"))
        }
        val session = Session(profile, provider, store, this)
        assertTrue(session.topics.isEmpty())
        session.send("音楽の話をしよう")
        testScheduler.advanceUntilIdle()
        assertEquals(listOf("好きな曲は？"), session.topics)
        assertTrue(Session(profile, provider, store, this).topics.isEmpty())
        session.send(session.topics.single())
        assertTrue(session.topics.isEmpty())
        testScheduler.advanceUntilIdle()
        session.clear()
        testScheduler.advanceUntilIdle()
        assertTrue(session.topics.isEmpty())
    }

    @Test fun nameAndNotesAreIndependent() {
        val prefs = Preferences("ユウ", false, listOf("猫が好き"))
        assertEquals(listOf("呼び名は ユウ"), prefs.context())
        assertEquals(listOf("猫が好き"), prefs.copy(remember = true, name = "").context())
    }
    private val profile = CharacterProfile("test","hello")

    @Test fun consentIsPersistedAndWithdrawalStopsThinking() = runTest {
        val store = DemoStore().apply { save(Preferences()) }
        val session = Session(profile, { awaitCancellation() }, store, this)
        assertFalse(session.canTalk)
        session.setConsent(true)
        assertTrue(store.preferences().consent)
        session.send("こんにちは")
        testScheduler.runCurrent()
        assertTrue(session.thinking)
        session.setConsent(false)
        testScheduler.advanceUntilIdle()
        assertFalse(session.thinking)
        assertFalse(session.canTalk)
        assertFalse(store.preferences().consent)
        assertTrue(session.history.isEmpty())
    }

    @Test fun firstReplyTextEndsThinkingBeforeCompletion() = runTest {
        val provider = object : ConversationProvider {
            override suspend fun reply(request: Request) = error("expected streaming")
            override suspend fun reply(request: Request, onDelta: (String) -> Unit): String {
                onDelta("こんにちは")
                awaitCancellation()
            }
        }
        val session = Session(profile, provider, DemoStore(), this)
        session.send("やあ")
        assertFalse(session.thinking)
        testScheduler.runCurrent()
        assertFalse(session.thinking)
        assertEquals("こんにちは", session.partial)
        session.cancel()
    }

    @Test fun offlineReplyDoesNotGrantNetworkConsent() = runTest {
        val store = DemoStore().apply { save(Preferences(consent = false)) }
        val local = Session(profile, demoProvider, store, this, offline = true)
        local.send("こんにちは！")
        testScheduler.advanceUntilIdle()
        assertTrue(local.history.last().text.startsWith("こんにちは"))
        assertFalse(store.preferences().consent)
        val online = Session(profile, { error("Unexpected request") }, store, this)
        assertFalse(online.canTalk)
        online.send("hello")
        assertTrue(online.pending.isEmpty())
    }

    @Test fun unifiedHistoryUsesCompleteExchangesAndClearsUnpairedMessages() = runTest {
        val old = listOf(Entry(true, "単独"), Entry(true,"質問"), Entry(false,"返信"), Entry(false,"追記"))
        val store = object : Store by DemoStore() {
            override fun history() = old
        }
        val sent = mutableListOf<Request>()
        val chat = Session(profile, { sent += it; "ok" }, store, this)
        assertEquals(old, chat.history)
        chat.send("first")
        testScheduler.advanceUntilIdle()
        assertEquals(listOf(Turn("質問","返信")), sent.single().history)
        chat.clear()
        testScheduler.advanceUntilIdle()
        assertTrue(chat.history.isEmpty())
    }

    @Test fun savedConversationUsesConfiguredContext() = runTest {
        val store = DemoStore()
        val requests = mutableListOf<Request>()
        val chat = Session(profile, { requests += it; "ok" }, store, this)
        chat.update(Preferences("ユウ", true, listOf("猫が好き"), true))
        chat.send("こんにちは")
        chat.send("二重送信")
        testScheduler.advanceUntilIdle()
        assertEquals(listOf("呼び名は ユウ","猫が好き"),requests.single().memories)
        assertEquals("こんにちは",chat.history.first().text)
        assertEquals(chat.history, store.history())
        chat.clear()
        testScheduler.advanceUntilIdle()
        assertTrue(store.history().isEmpty())
    }

    @Test fun cancelledOrFailedTurnsAreNeverStored() = runTest {
        val store = DemoStore()
        val chat = Session(profile, {
            if (it.input == "wait") awaitCancellation()
            error("network")
        },store,this)
        chat.send("wait")
        testScheduler.runCurrent()
        chat.cancel()
        chat.send("fail")
        testScheduler.advanceUntilIdle()
        assertNotNull(chat.error)
        assertEquals("fail",chat.failedInput)
        assertTrue(store.history().isEmpty())
        assertEquals("",chat.pending)
    }

    @Test fun optOutPreventsMemorySharing() {
        assertTrue(Preferences("   ",false,listOf("メモ")).context().isEmpty())
    }
    @Test fun touchReplyKeepsShyExpression() = runTest {
        val provider = object : ConversationProvider {
            override suspend fun reply(request: Request) = "ありがとう"
            override suspend fun respond(request: Request, onDelta: (String) -> Unit) =
                Turn(request.input, "ありがとう", ReplyExpression.SHY, motion = ReplyMotion.GLANCE)
        }
        val session = Session(profile, provider, DemoStore(), this)
        session.sendTouch(Touch(AvatarPart.HEAD, true), 0)
        testScheduler.advanceUntilIdle()
        assertEquals(AvatarState(Reaction.SHY, motion = ReplyMotion.GLANCE), session.history.single().replyAvatar())
    }

    @Test fun concernedReplyIsGentleOnlyForTouch() = runTest {
        val provider = object : ConversationProvider {
            override suspend fun reply(request: Request) = "うん"
            override suspend fun respond(request: Request, onDelta: (String) -> Unit) =
                Turn(request.input, "うん", ReplyExpression.CONCERN, motion = ReplyMotion.WAVE)
        }
        val session = Session(profile, provider, DemoStore(), this)
        session.sendTouch(Touch(AvatarPart.HEAD, false), 0)
        testScheduler.advanceUntilIdle()
        assertEquals(ReplyExpression.LISTEN, session.history.last().expression)
        assertEquals(AvatarState(Reaction.LISTEN, motion = ReplyMotion.WAVE), session.history.last().replyAvatar())
        session.send("悩んでいる")
        testScheduler.advanceUntilIdle()
        assertEquals(ReplyExpression.CONCERN, session.history.last().expression)
    }

    @Test fun touchInputStaysHiddenAndTypingTakesPriority() = runTest {
        val store = DemoStore()
        val session = Session(profile, { if (it.touch != null) awaitCancellation() else "Hello" }, store, this)
        session.sendTouch(Touch(AvatarPart.ARM, false), 0)
        testScheduler.runCurrent()
        assertFalse(session.thinking)
        assertEquals("", session.pending)
        session.send("Hi")
        testScheduler.advanceUntilIdle()
        assertEquals(listOf("Hi", "Hello"), store.history().map { it.text })
        assertFalse(session.busy)
    }

    @Test fun touchNeedsConsentAndCoalescesWhileBusyOrCoolingDown() = runTest {
        val requests = mutableListOf<Request>()
        val store = DemoStore().apply { save(Preferences()) }
        store.append(emptyList(), Bond(446))
        val session = Session(profile, { requests.add(it); "ありがとう" }, store, this)
        val event = Touch(AvatarPart.HEAD, true)
        session.sendTouch(event, 0)
        assertEquals("", session.pending)
        session.setConsent(true)
        session.sendTouch(event, 0)
        session.sendTouch(event, 20000)
        testScheduler.advanceUntilIdle()
        repeat(20) { session.sendTouch(event, 14000) }
        testScheduler.advanceUntilIdle()
        assertEquals("stroke_head", requests.single().touch)
        assertEquals(listOf(Entry(false, "ありがとう")), session.history)
        assertEquals(1, session.challenge.dailyReplies)
        assertEquals(466, session.bond.points)
        session.sendTouch(Touch(AvatarPart.HAND, false), 15000)
        testScheduler.advanceUntilIdle()
        assertEquals(listOf("stroke_head","tap_hand"), requests.map { it.touch })
        assertTrue(requests.last().history.isEmpty())
        assertEquals(2, session.challenge.dailyReplies)
        assertTrue(session.history.none { it.mine })
        session.setConsent(false)
        session.sendTouch(event, 30000)
        testScheduler.advanceUntilIdle()
        assertEquals(2, requests.size)
        assertEquals(476, session.bond.points)
        assertEquals(10, session.journey.bonus)
    }

    @Test fun touchAndChatShareOneDailyBonusAndFailuresEarnNothing() = runTest {
        val store = DemoStore()
        val session = Session(profile, { if (it.touch == "tap_hand") error("network") else "うん" }, store, this)
        session.send("こんにちは")
        testScheduler.advanceUntilIdle()
        session.sendTouch(Touch(AvatarPart.HAND, false), 0)
        testScheduler.advanceUntilIdle()
        assertEquals(10, session.bond.points)
        session.sendTouch(Touch(AvatarPart.HEAD, false), 15000)
        testScheduler.advanceUntilIdle()
        session.sendTouch(Touch(AvatarPart.HEAD, true), 30000)
        testScheduler.advanceUntilIdle()
        assertEquals(3, session.challenge.dailyReplies)
        assertEquals(50, store.bond().points)
    }

}

class BondTest {
    @Test fun awardsBonusOncePerDayAndPreservesLevel() {
        val firstDay = (1..4).fold(Bond()) { b,_ -> b.advance("today") }
        assertEquals(60, firstDay.points)
        assertEquals(0, firstDay.today("tomorrow"))
        val next = (1..3).fold(firstDay) { b,_ -> b.advance("tomorrow") }
        assertEquals(2,next.level)
        assertEquals(10,next.progress)
    }
}
