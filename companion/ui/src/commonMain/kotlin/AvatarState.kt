package companion.ui

import companion.core.ReplyMotion
import androidx.compose.runtime.*
import kotlinx.coroutines.delay

enum class Reaction { IDLE, DELIGHT, SHY, CURIOUS, LISTEN, NOD, CONCERN }

data class AvatarState(val expression: Reaction = Reaction.IDLE, val cue: String = expression.name,
                       val motion: ReplyMotion? = null)

internal fun avatarState(stage: FocusStage?, reaction: Reaction): AvatarState = when (stage) {
    null -> AvatarState(reaction)
    FocusStage.COMPLETE -> AvatarState(Reaction.DELIGHT, stage.name)
    FocusStage.FINAL_MINUTE -> AvatarState(Reaction.CURIOUS, stage.name)
    else -> AvatarState(Reaction.IDLE, stage.name)
}

internal fun waitingAvatar(stage: FocusStage?, touch: Boolean, thinking: Boolean): AvatarState = when {
    stage != null || touch -> avatarState(stage, Reaction.IDLE)
    thinking -> AvatarState(cue = "THINKING")
    else -> AvatarState(Reaction.LISTEN)
}

internal fun touchState(reaction: Reaction, level: Int, stage: FocusStage?): AvatarState {
    val motion = when (reaction) {
        Reaction.DELIGHT -> if (stage != null || level >= 3) ReplyMotion.CHEER else ReplyMotion.NOD
        Reaction.NOD -> if (stage != null || level >= 20) ReplyMotion.WAVE else ReplyMotion.NOD
        Reaction.SHY -> ReplyMotion.SHY
        Reaction.CURIOUS -> ReplyMotion.CURIOUS
        Reaction.LISTEN -> ReplyMotion.LISTEN
        else -> ReplyMotion.GLANCE
    }
    val face = if (motion == ReplyMotion.WAVE) Reaction.DELIGHT else reaction
    return AvatarState(face, stage?.name ?: face.name, motion = motion)
}

private val focusGestures = listOf(ReplyMotion.NOD, ReplyMotion.GLANCE, ReplyMotion.WAVE,
    ReplyMotion.LISTEN, ReplyMotion.STRETCH, ReplyMotion.CHEER, ReplyMotion.CURIOUS,
    ReplyMotion.LOOKUP, ReplyMotion.BREATHE, ReplyMotion.WELCOME)

internal fun FocusStage?.running() = when (this) {
    null, FocusStage.READY, FocusStage.PAUSED, FocusStage.COMPLETE -> false
    else -> true
}

private val idleGestures = listOf(ReplyMotion.GLANCE, ReplyMotion.LOOKUP, ReplyMotion.BREATHE, ReplyMotion.NOD)

// The VRM viewer has its own idle scheduler. Only flat portraits use this loop.
@Composable
internal fun flatGesture(state: AvatarState): ReplyMotion? {
    val stage = LocalFocusStage.current
    val pool = when {
        state.motion != null -> return state.motion
        stage.running() -> focusGestures
        stage == null && state.cue == "IDLE" && LocalHomePortrait.current -> idleGestures
        else -> return null
    }
    var gesture by remember(pool) { mutableStateOf<ReplyMotion?>(null) }
    LaunchedEffect(pool) {
        while (true) {
            for (next in pool.shuffled()) {
                delay(kotlin.random.Random.nextLong(7000, 12001))
                gesture = next
                delay(2600)
                gesture = null
            }
        }
    }
    return gesture
}

/** Only new replies trigger a timed expression. Opening saved history keeps the avatar idle. */
@Composable
fun rememberAvatarState(session: Session): AvatarState {
    val latest = session.history.lastOrNull()
    val size = session.history.size
    var initial by remember(session) { mutableIntStateOf(size) }
    if (size < initial) SideEffect { initial = size }
    var active by remember(session, size, latest) { mutableStateOf(size > initial && latest?.mine == false) }
    val stage = LocalFocusStage.current
    val touch = LocalTouchReaction.current
    if (touch != null) return touchState(touch, session.bond.level, stage)
    if (session.busy) return waitingAvatar(stage, session.touchPending, session.thinking)
    if (session.error != null) return avatarState(stage, Reaction.CONCERN)
    if (active && latest != null && stage == null) {
        // Count only time when the reply can actually animate.
        LaunchedEffect(session, size, latest) {
            delay(3600)
            active = false
        }
        return latest.replyAvatar()
    }
    return avatarState(stage, Reaction.IDLE)
}

internal fun Entry.replyAvatar() = AvatarState(Reaction.valueOf(expression.name), motion = motion)
