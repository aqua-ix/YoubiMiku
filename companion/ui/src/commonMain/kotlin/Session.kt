package companion.ui

import androidx.compose.runtime.*
import companion.chat.Chat
import companion.core.*
import companion.progress.*
import kotlinx.coroutines.*

data class Entry(val mine: Boolean, val text: String, val expression: ReplyExpression = ReplyExpression.NOD,
                 val motion: ReplyMotion? = null)
private fun Turn.entries(includeInput: Boolean = true) = buildList {
    if (includeInput) add(Entry(true, input))
    val face = when {
        includeInput -> expression
        expression == ReplyExpression.CONCERN -> ReplyExpression.LISTEN
        else -> expression
    }
    add(Entry(false, reply, face, motion))
}

// The gateway accepts complete exchanges. Keep unmatched messages visible in history.
private fun List<Entry>.exchanges(): List<Turn> = asReversed().asSequence().zipWithNext()
    .filter { (reply, input) -> !reply.mine && input.mine &&
        input.text.isNotBlank() && reply.text.isNotBlank() }
    .take(6)
    .map { (reply, input) -> Turn(input.text.take(2000), reply.text.take(6000)) }
    .toList().asReversed()

data class Preferences(
    val name: String = "",
    val remember: Boolean = true,
    val notes: List<String> = emptyList(),
    val consent: Boolean = false,
    val nameSuggestion: String = "",
) {
    fun context(strings: UiStrings = JapaneseStrings) = buildList {
        if (name.isNotBlank()) add(strings.nameContext(name.trim()))
        if (remember) addAll(notes.take(7))
    }
}

interface Store {
    fun preferences(): Preferences
    fun save(value: Preferences)
    fun history(): List<Entry>
    fun journey(): Journey = Journey()
    fun saveJourney(journey: Journey) {}
    fun otherCharacterLevel(): Int = 1
    fun bond(): Bond
    suspend fun append(entries: List<Entry>, bond: Bond)
    suspend fun append(turn: Turn, bond: Bond) = append(turn.entries(), bond)
    fun historyCounts(activeId: String): Map<String, Int> = mapOf(activeId to history().size)
    suspend fun clear(characterId: String? = null)
    val importFailed: Boolean get() = false
    fun event(name: String) {}
}

class DemoStore : Store {
    private val turns = mutableListOf<Entry>()
    private var settings = Preferences(consent = true)
    override fun preferences() = settings
    override fun save(value: Preferences) { settings = value }
    override fun history() = turns.toList()
    private var score = Bond()
    override fun bond() = score
    override suspend fun append(entries: List<Entry>, bond: Bond) {
        turns.addAll(entries)
        score = bond
    }
    override suspend fun clear(characterId: String?) { turns.clear() }
}

fun offlineProvider(strings: UiStrings, greeting: String) = ConversationProvider { request ->
    delay(350)
    strings.demoReply(request, greeting)
}

val demoProvider = offlineProvider(JapaneseStrings, JapaneseStrings.hello)

class Session(
    val profile: CharacterProfile,
    provider: ConversationProvider,
    private val store: Store,
    private val scope: CoroutineScope,
    val offline: Boolean = false,
    val available: Boolean = true,
    private val strings: UiStrings = JapaneseStrings,
    private val reportActivity: suspend (String) -> Boolean = { false },
    private val resetTime: () -> String? = { null },
    private val day: () -> String = { "demo" },
) {
    private var base by mutableStateOf(store.bond())
    var journey by mutableStateOf(store.journey())
        private set
    val bond get() = base.copy(points = journey.serverPoints ?: (base.points + journey.bonus))
    private val otherCharactersUnlocked = Unlocks(store.otherCharacterLevel()).characters
    val canSwitchCharacter get() = otherCharactersUnlocked || unlocks.characters
    val unlocks get() = Unlocks(bond.level)
    private var announcedLevel = bond.level
    internal fun takeLevelMessage(comments: List<String>): String? {
        val before = Unlocks(announcedLevel)
        val now = unlocks
        announcedLevel = now.level
        if (now.level <= before.level) return null
        val message = when {
            now.stroke && !before.stroke -> strings.strokeReady
            now.tap && !before.tap -> strings.tapReady
            now.characters && !before.characters && !otherCharactersUnlocked -> strings.switchReady
            else -> comments.randomOrNull().orEmpty()
        }
        return message
    }

    val today get() = day()
    val dailyLimitMessage get() = strings.dailyLimit(resetTime())

    fun updateJourney(value: Journey) {
        if (journey == value) return
        store.saveJourney(value)
        journey = value
    }

    fun timerEvent(goal: Goal, start: Boolean, eligible: Boolean = true) {
        val date = day()
        val report = eligible && !offline && canTalk && goal in dailyGoals && goal !in challenge.completed
        if (!start && goal == Goal.FOCUS) updateJourney(journey.copy(sessions = journey.sessions + 1))
        if (report) scope.launch {
            try {
                val earned = reportActivity((if (start) "start_" else "") + goal.name.lowercase())
                if (earned && day() == date) updateJourney(journey.record(date, goal))
                if (!start) allowanceRevision++
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { /* Local timers continue offline. */ }
        }
    }

    val challenge get() = journey.today(day())
    val displayMinutes get() = if (Goal.DISPLAY in dailyGoals) challenge.timerMinutes ?: 3 else 3
    val focusMinutes get() = if (Goal.FOCUS in dailyGoals) challenge.timerMinutes ?: 5 else 5
    val dailyGoals get() = goals(day(), challenge.beginnerDay ?: !unlocks.tap)
    private var rewardedDay by mutableStateOf("")
    val challengeRewarded get() = rewardedDay == day()

    fun syncChallenge(date: String, points: Int, replies: Int, touched: Boolean, timed: Boolean, rewarded: Boolean, beginner: Boolean = !Unlocks(Bond(points).level).tap,
                      gesture: GestureGoal = GestureGoal.ANY, timerMinutes: Int? = null) {
        if (date != day() || points < 0) return
        val done = buildSet {
            if (replies >= 3) add(Goal.REPLIES)
            if (beginner && replies >= 5) add(Goal.FIVE_REPLIES)
            if (!beginner && touched) add(Goal.TOUCH)
            if (!beginner && timed) add(goals(date).last())
        }
        updateJourney(challenge.copy(gesture = gesture, timerMinutes = timerMinutes, beginnerDay = beginner, serverPoints = points, completed = done, dailyReplies = replies.coerceIn(0, 5)))
        rewardedDay = if (rewarded) date else ""
    }
    private val chat = Chat(profile, provider)
    var preferences by mutableStateOf(store.preferences())
        private set
    var historyCounts by mutableStateOf(store.historyCounts(profile.id))
        private set
    var history by mutableStateOf(store.history())
        private set
    var topics by mutableStateOf(emptyList<String>())
        private set
    var pending by mutableStateOf("")
        private set
    var partial by mutableStateOf("")
        private set
    var failedInput by mutableStateOf("")
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var clearing by mutableStateOf(false)
        private set
    private var job: Job? = null
    internal val homeMessage: String
        get() = error ?: partial.takeIf { it.isNotEmpty() }
            ?: history.lastOrNull { !it.mine && it.text.isNotBlank() }?.text
            ?: preferences.name.takeIf { it.isNotBlank() }?.let { strings.welcome(it, profile.greeting) }
            ?: profile.greeting

    private var generation = 0

    val importFailed get() = store.importFailed

    private var memoryRevision = 0

    fun update(value: Preferences) {
        if (preferences.remember != value.remember || preferences.notes != value.notes) memoryRevision++
        require(value.notes.size <= 7 && value.notes.all { it.isNotBlank() && it.length <= 160 })
        store.save(value)
        preferences = value
    }

    internal fun deleteMemory(note: String?) {
        val remaining = if (note == null) emptyList() else preferences.notes - note
        update(preferences.copy(notes = remaining))
    }

    fun clear(characterId: String? = null) {
        if (clearing) return
        cancel()
        clearing = true
        scope.launch {
            try {
                store.clear(characterId)
                historyCounts = store.historyCounts(profile.id)
                if (characterId == null || characterId == profile.id) history = emptyList()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = strings.clearError
            } finally {
                clearing = false
            }
        }
    }

    fun cancel() {
        generation++
        topics = emptyList()
        job?.cancel()
        touchPending = false
        pending = ""
        partial = ""
        error = null
        failedInput = ""
    }

    val busy get() = pending.isNotEmpty() || touchPending
    private var accepted by mutableStateOf(false)
    val thinking get() = accepted && pending.isNotEmpty() && partial.isBlank() && error == null && remainingChats != 0

    fun setConsent(granted: Boolean) {
        if (offline || !available || preferences.consent == granted) return
        if (!granted) cancel()
        update(preferences.copy(consent = granted))
    }

    val canTalk get() = available && (offline || preferences.consent)

    var remainingChats by mutableStateOf<Int?>(null)
        private set
    var exhausted by mutableStateOf(false)
        private set
    var allowanceRevision by mutableIntStateOf(0)
        private set

    fun updateRemaining(count: Int?) {
        remainingChats = count
        if (exhausted && count != null && count > 0) {
            exhausted = false
            error = null
        }
    }

    private var nextTouch = 0L
    internal var touchPending by mutableStateOf(false)
        private set

    internal fun sendTouch(event: Touch, now: Long = monotonicMillis()) {
        if (!canTalk || offline || clearing || busy || now < nextTouch) return
        nextTouch = now + 15_000
        send("", event.code)
    }

    fun send(input: String, topic: Boolean = false) {
        if (touchPending && input.trim().length in 1..2000) cancel()
        send(input, null, topic)
    }

    private fun send(input: String, touch: String?, topic: Boolean = false) {
        val text = touch ?: input.trim()
        if (clearing || !canTalk || busy ||
            text.length !in 1..2000) return
        if (touch == null && (remainingChats == 0 || exhausted)) return
        val id = ++generation
        accepted = false
        touchPending = touch != null
        topics = emptyList()
        pending = if (touch == null) text else ""
        partial = ""
        error = null
        failedInput = ""
        val memory = preferences.context(strings)
        val revision = memoryRevision
        val learn = preferences.remember && touch == null && !offline
        if (touch == null) store.event("message_sent")
        job = scope.launch {
            try {
                val turn = withTimeoutOrNull(60_000) {
                    chat.send(history.exchanges(), text, memory, touch, learn, topic,
                        onAccepted = { if (generation == id) accepted = true },
                        onDelta = { if (generation == id) partial += it })
                } ?: error("Timed out")
                ensureActive()
                if (id != generation) return@launch
                val date = day()
                val next = base.advance(date, journey.today(date).dailyReplies)
                val entries = turn.entries(includeInput = touch == null)
                store.append(entries, next)
                if (touch == null) exhausted = false
                base = next
                updateJourney(journey.record(next.date, if (touch != null) Goal.TOUCH else null,
                    reply = true, touch = touch, beginner = challenge.beginnerDay ?: !unlocks.tap))
                allowanceRevision++
                history = history + entries
                if (id == generation) topics = turn.topics
                historyCounts = store.historyCounts(profile.id)
                if (generation == id && learn && revision == memoryRevision) {
                    val learned = preferences.learn(text, turn.memory)
                    if (learned != preferences) update(learned)
                }
                store.event("response_completed")
            } catch (e: CancellationException) {
                throw e
            } catch (_: DailyLimitReached) {
                if (id == generation && touch == null) {
                    failedInput = text
                    error = dailyLimitMessage
                    remainingChats = 0
                    exhausted = true
                }
            } catch (_: Exception) {
                if (id == generation && touch == null) {
                    failedInput = text
                    error = strings.replyError
                    store.event("response_failed")
                }
            } finally {
                if (id == generation) {
                    touchPending = false
                    pending = ""
                    partial = ""
                }
            }
        }
    }
}
