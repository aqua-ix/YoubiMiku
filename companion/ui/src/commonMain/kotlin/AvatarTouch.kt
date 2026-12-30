package companion.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

internal enum class AvatarPart { HEAD, FACE, HAIR, SHOULDER, ARM, HAND, CHEST, BELLY, LEG, FOOT, BODY }
// Coordinates in the shared 300 × 360 vector viewport, after alpha testing.
internal fun vectorPart(x: Int, y: Int): AvatarPart {
    val side = kotlin.math.abs(x - 150)
    return when {
        y < 91 -> AvatarPart.HEAD
        y < 150 -> if (side <= 58) AvatarPart.FACE else AvatarPart.HAIR
        side > 66 || (side > 56 && y > 255) || (side > 42 && y < 185) -> AvatarPart.HAIR
        side >= 45 && y >= 237 -> AvatarPart.HAND
        side >= 23 && y < 187 -> AvatarPart.SHOULDER
        side >= 38 && y < 247 -> AvatarPart.ARM
        y < 202 -> AvatarPart.CHEST
        y < 231 -> AvatarPart.BELLY
        y < 257 -> AvatarPart.BODY
        y < 321 -> AvatarPart.LEG
        else -> AvatarPart.FOOT
    }
}

internal data class Touch(val part: AvatarPart, val stroke: Boolean) {
    val code get() = (if (stroke) "stroke_" else "tap_") + part.name.lowercase()
    val reaction get() = when (part) {
        AvatarPart.HEAD, AvatarPart.HAIR -> if (stroke) Reaction.DELIGHT else Reaction.NOD
        AvatarPart.FACE -> if (stroke) Reaction.NOD else Reaction.CURIOUS
        AvatarPart.HAND -> if (stroke) Reaction.NOD else Reaction.DELIGHT
        AvatarPart.SHOULDER, AvatarPart.CHEST -> Reaction.LISTEN
        AvatarPart.ARM -> Reaction.NOD
        AvatarPart.BELLY -> Reaction.CURIOUS
        AvatarPart.LEG, AvatarPart.FOOT -> Reaction.LISTEN
        AvatarPart.BODY -> if (stroke) Reaction.LISTEN else Reaction.CURIOUS
    }
}

internal val LocalUnlocks = staticCompositionLocalOf { companion.progress.Unlocks(1) }
internal val LocalTouch = staticCompositionLocalOf<((Touch) -> Unit)?> { null }
internal val LocalTouchReaction = compositionLocalOf<Reaction?> { null }

@Composable
internal fun InteractiveAvatar(session: Session, content: @Composable () -> Unit) {
    var touch by remember(session, session.canTalk, session.history.size) { mutableStateOf<Touch?>(null) }
    val handler: (Touch) -> Unit = remember(session, session.canTalk, session.history.size) {
        { event -> if (!session.busy && !session.clearing) touch = event }
    }
    LaunchedEffect(touch, session.canTalk, session.busy, session.clearing) {
        val event = touch ?: return@LaunchedEffect
        if (session.busy || session.clearing) {
            touch = null
            return@LaunchedEffect
        }
        val allowed = session.canTalk
        delay(650)
        if (allowed) session.sendTouch(event)
        delay(700)
        touch = null
    }
    CompositionLocalProvider(LocalTouch provides handler, LocalTouchReaction provides touch?.reaction, content = content)
    if (touch != null && session.bond.level >= 20) BondSparkles(session.bond.level)
}

@Composable
internal fun Modifier.avatarGestures(key: Any, hit: (Float, Float, Boolean) -> Unit): Modifier {
    val unlocks = LocalUnlocks.current
    if (!unlocks.tap) return this
    val latest by rememberUpdatedState(hit)
    return pointerInput(key, unlocks.stroke) {
        var nextHit = 0L
        awaitEachGesture {
            val down = awaitFirstDown()
            if (down.uptimeMillis < nextHit) return@awaitEachGesture
            var distance = 0f
            while (true) {
                val change = awaitPointerEvent().changes.singleOrNull() ?: break
                if (change.id != down.id || change.isConsumed) break
                distance += (change.position - change.previousPosition).getDistance()
                if (!change.pressed) {
                    val duration = change.uptimeMillis - down.uptimeMillis
                    val stroke = distance >= 24.dp.toPx() && duration >= 140
                    if (stroke && !unlocks.stroke) break
                    if (!stroke && (distance > viewConfiguration.touchSlop || duration > 550)) break
                    nextHit = change.uptimeMillis + 400
                    latest(down.position.x / size.width, down.position.y / size.height, stroke)
                    break
                }
            }
        }
    }
}

@Composable
private fun BondSparkles(level: Int) {
    val amount = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { amount.animateTo(1f, androidx.compose.animation.core.tween(600)) }
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
        val fraction = amount.value
        val count = if (level >= 50) 16 else 6
        repeat(count) { i ->
            val angle = i * 2 * kotlin.math.PI / count
            val x = size.width * (.5f + (.23f + fraction * .18f) * kotlin.math.cos(angle).toFloat())
            val y = size.height * (.4f + (.12f + fraction * .09f) * kotlin.math.sin(angle).toFloat() - .08f*fraction)
            val length = (if (i % 2 == 0) 9.dp else 5.dp).toPx() * (1f - fraction)
            val color = if (i % 3 == 0) gold else androidx.compose.ui.graphics.Color.White
            drawLine(color, Offset(x-length,y), Offset(x+length,y), 2.dp.toPx())
            drawLine(color, Offset(x,y-length), Offset(x,y+length), 2.dp.toPx())
        }
    }
}
