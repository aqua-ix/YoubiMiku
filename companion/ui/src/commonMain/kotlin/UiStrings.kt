package companion.ui

import androidx.compose.runtime.staticCompositionLocalOf

val LocalStrings = staticCompositionLocalOf<UiStrings> { JapaneseStrings }

interface UiStrings {
    val characterUnlock: String
    val tapUnlock: String
    val strokeUnlock: String
    val tutorial: List<TutorialStep>
    val skipTutorial: String
    val nextStep: String
    val finishTutorial: String
    val back: String
    val home: String
    val settings: String
    val notes: String
    fun memoryCount(value: Int): String
    val emptyMemory: String
    val deleteAllMemory: String
    val allMemories: String
    val thisMemory: String
    val nickname: String
    val nicknameHint: String
    val nameHint: String
    val rememberUse: String
    val noteHint: String
    val sharing: String
    val allowed: String
    val notAllowed: String
    val everyHistory: String
    val manageData: String
    fun messageCount(value: Int): String
    val privacy: String
    val appearance: String
    fun level(value: Int): String
    val change: String
    val consentInfo: String
    val withdraw: String
    fun allHistory(value: String): String
    fun confirmDelete(value: String): String
    val irreversible: String
    val deleteWarning: String
    val delete: String
    val cancel: String
    val emptyHistory: String
    val clearing: String
    val history: String
    val historyTitle: String
    val importError: String
    val clearError: String
    val replyError: String
    fun bond(value: String): String
    val done: String
    val offline: String
    val thinking: String
    val dataHint: String
    val grant: String
    fun welcome(value: String, greeting: String): String
    val startChat: String
    val unavailable: String
    val stop: String
    val input: String
    val topics: String
    val close: String
    val before: String
    val agree: String
    val mission: String
    val challengeShort: String
    val challengeGranted: String
    val challengeHint: String
    fun goalText(goal: companion.progress.Goal, gesture: companion.progress.GestureGoal, minutes: Int, detail: Boolean = false): String
    fun nextLevel(points: Int): String
    val nextRank: String
    val ranks: List<String>
    val modelUnavailable: String
    val continueFlat: String
    val retryModel: String
    val levelUp: String
    val switchReady: String
    val tapReady: String
    val strokeReady: String
    val missionBonus: String
    fun dailyLimit(resetTime: String?): String
    val picker: String
    val current: String
    val wait: String
    val confirmSwitch: String
    val plainBack: String
    val fullscreen: String
    val timer: String
    val restore: String
    val switchCharacter: String
    val send: String
    val hideControls: String
    val showControls: String
    val tap: String
    val hideClock: String
    val showClock: String
    val focusDone: String
    val focusReady: String
    val focusPause: String
    val focusFinal: String
    val focusThree: String
    val focusHalf: String
    val focusQuarter: String
    val focusStart: String
    val customTime: String
    val minuteRange: String
    val setTime: String
    fun minutes(value: Int): String
    fun completed(value: Int): String
    fun duration(value: Int): String
    val reset: String
    val repeatTimer: String
    val pause: String
    val start: String
    val resume: String
    val hello: String
    fun nameContext(name: String): String
    fun demoReply(request: companion.core.Request, greeting: String): String
}
