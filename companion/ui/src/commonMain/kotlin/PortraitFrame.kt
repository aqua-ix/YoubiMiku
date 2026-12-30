package companion.ui

import companion.core.ReplyMotion
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.animation.core.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.dp

@Composable
internal fun PortraitFrame(
    portrait: Painter, sleeve: Painter, tails: Painter?, head: Painter, fringe: Painter,
    thinking: Boolean, motion: ReplyMotion?, overlay: Painter, blink: Painter?, interaction: Modifier,
) {
    var closed by remember { mutableStateOf(false) }
    LaunchedEffect(blink) {
        closed = false
        while (blink != null) {
            kotlinx.coroutines.delay(kotlin.random.Random.nextLong(3200, 6200))
            closed = true
            kotlinx.coroutines.delay(105)
            closed = false
        }
    }
    val tilt = remember { Animatable(0f) }
    LaunchedEffect(thinking) {
        if (!thinking) {
            tilt.animateTo(0f, tween(280))
        } else {
            tilt.animateTo(1f, tween(550))
            tilt.animateTo(.35f, infiniteRepeatable(tween(1450), RepeatMode.Reverse))
        }
    }
    val gesture = remember { Animatable(0f) }
    LaunchedEffect(motion) {
        gesture.snapTo(0f)
        if (motion != null) {
            val beats = when (motion) {
                ReplyMotion.WAVE -> listOf(1f, .68f, 1f, .68f, 1f)
                ReplyMotion.CHEER, ReplyMotion.NOD -> listOf(1f, 0f, .8f)
                else -> listOf(1f)
            }
            val duration = when (motion) {
                ReplyMotion.BREATHE -> 1100
                ReplyMotion.BOW, ReplyMotion.WELCOME, ReplyMotion.LOOKUP -> 550
                else -> 320
            }
            for (beat in beats) gesture.animateTo(beat, tween(duration))
            if (beats.size == 1) kotlinx.coroutines.delay(if (motion == ReplyMotion.BREATHE) 180L else 850L)
            gesture.animateTo(0f, tween(maxOf(400, duration)))
        }
    }
    val sky = portraitBackground
    BoxWithConstraints(Modifier.fillMaxSize().background(sky), contentAlignment = Alignment.Center) {
        val compact = maxHeight < 200.dp || maxWidth < 180.dp
        val home = LocalHomePortrait.current
        val large = home || LocalFullscreenPortrait.current
        val width = when {
            compact -> maxWidth
            large -> maxWidth * 1.08f // The canvas includes transparent side margins.
            else -> maxWidth * .92f
        }
        val height = when {
            compact -> maxHeight
            large -> maxHeight * .96f
            else -> maxHeight * .82f
        }
        val frameWidth = minOf(width, height * 5f / 6f)
        val shift = if (home) minOf(maxHeight * .045f, (maxHeight - frameWidth * 6f / 5f) / 2f) else 0.dp
        Box(Modifier.offset(y = shift).requiredWidth(frameWidth).aspectRatio(5f / 6f).then(interaction)) {
            val full = Modifier.fillMaxSize()
            if (tails != null) Image(tails, null, full)
            for (side in listOf(-1, 1)) {
                // Mirror around the canvas center first. Only the rotation uses the shoulder pivot.
                Image(sleeve, null, full.graphicsLayer {
                    transformOrigin = TransformOrigin(.5f + side * .075f, .44f)
                    val angle = when (motion) {
                        ReplyMotion.WAVE -> if (side == 1) 91f else 0f
                        ReplyMotion.CHEER -> 53f
                        ReplyMotion.STRETCH -> 75f
                        ReplyMotion.WELCOME -> 66f
                        ReplyMotion.BREATHE -> 16f
                        ReplyMotion.BOW -> -9f
                        else -> 0f
                    }
                    rotationZ = -side * angle * gesture.value
                }.drawWithContent {
                    scale(side.toFloat(), 1f) { this@drawWithContent.drawContent() }
                })
            }
            Image(portrait, null, full)
            Box(full.graphicsLayer {
                transformOrigin = TransformOrigin(.5f, .405f)
                val amount = gesture.value
                rotationZ = -3f * tilt.value + amount * when (motion) {
                    ReplyMotion.CURIOUS -> 5f
                    ReplyMotion.LISTEN -> -3f
                    ReplyMotion.SHY -> -2f
                    ReplyMotion.WAVE -> 2f
                    else -> 0f
                }
                when (motion) {
                    ReplyMotion.NOD, ReplyMotion.SHY -> {
                        translationY = size.height * .014f * amount
                        scaleY = 1f - .035f * amount
                    }
                    ReplyMotion.BOW -> {
                        translationY = size.height * .036f * amount
                        scaleY = 1f - .115f * amount
                    }
                    ReplyMotion.LOOKUP -> {
                        translationY = -size.height * .014f * amount
                        translationX = size.width * .016f * amount
                        rotationZ += 4f * amount
                    }
                    ReplyMotion.BREATHE -> translationY = -size.height * .009f * amount
                    ReplyMotion.WELCOME -> rotationZ += 3f * amount
                    ReplyMotion.GLANCE -> translationX = size.width * .014f * amount
                    else -> Unit
                }
            }) {
                Image(head, null, full)
                Image(if (closed && blink != null) blink else overlay, null, full)
                Image(fringe, null, full)
            }
        }
    }
}
