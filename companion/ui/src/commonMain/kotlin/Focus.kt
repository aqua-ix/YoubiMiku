package companion.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import kotlin.time.TimeSource

private val origin = TimeSource.Monotonic.markNow()
internal fun monotonicMillis() = origin.elapsedNow().inWholeMilliseconds

internal fun MutableState<Focus>.finishIfDue(timer: Focus, now: Long): Boolean {
    if (value != timer || timer.end == 0L || timer.left(now) != 0L) return false
    value = timer.copy(end = 0, held = 0)
    return true
}

internal data class Focus(val minutes: Int = 25, val held: Long = minutes * 60000L, val end: Long = 0) {
    fun left(now: Long) = if (end == 0L) held else (end - now).coerceIn(0L, minutes * 60000L)
    fun active(now: Long) = end != 0L && left(now) > 0
    fun toggle(now: Long) = when {
        active(now) -> copy(held = left(now), end = 0)
        left(now) == 0L -> Focus(minutes)
        else -> copy(end = now + held)
    }
    fun clock(now: Long): String {
        val seconds = (left(now) + 999) / 1000
        return (seconds / 60).toString().padStart(2,'0') + ":" + (seconds % 60).toString().padStart(2,'0')
    }
    companion object {
        val saver = listSaver<Focus,Long>(
            save = { listOf(it.minutes.toLong(), it.held, it.end) },
            restore = { Focus(it[0].toInt(), it[1], it[2]) }
        )
    }
}

enum class FocusStage { READY, START, QUARTER, HALF, THREE_QUARTERS, FINAL_MINUTE, PAUSED, COMPLETE }
val LocalFocusStage = compositionLocalOf<FocusStage?> { null }

@Composable
internal fun FocusScreen(
    focusState: MutableState<Focus>, avatar: @Composable () -> Unit, previous: String, clock: () -> Long,
    expanded: Boolean, toggle: () -> Unit,
    onRunning: @Composable (Boolean) -> Unit, close: () -> Unit
) {
    val t = LocalStrings.current
    var focus by focusState
    var now by remember { mutableLongStateOf(clock()) }
    LaunchedEffect(focus) {
        now = clock()
        while (focus.active(now)) {
            delay(minOf(1000L, focus.left(now)))
            now = clock()
        }
    }
    val running = focus.active(now)
    val left = focus.left(now)
    val done = left == 0L
    val ready = focus.end == 0L && focus.held == focus.minutes * 60000L
    val progress = 1f - left / (focus.minutes * 60000f)
    onRunning(running)
    val stage = when {
        done -> FocusStage.COMPLETE
        ready -> FocusStage.READY
        !running -> FocusStage.PAUSED
        left <= 60000 -> FocusStage.FINAL_MINUTE
        progress >= .75f -> FocusStage.THREE_QUARTERS
        progress >= .5f -> FocusStage.HALF
        progress >= .25f -> FocusStage.QUARTER
        else -> FocusStage.START
    }
    val message = when (stage) {
        FocusStage.COMPLETE -> t.focusDone
        FocusStage.READY -> t.focusReady
        FocusStage.PAUSED -> t.focusPause
        FocusStage.FINAL_MINUTE -> t.focusFinal
        FocusStage.THREE_QUARTERS -> t.focusThree
        FocusStage.HALF -> t.focusHalf
        FocusStage.QUARTER -> t.focusQuarter
        FocusStage.START -> t.focusStart
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(ink)) {
        val height = maxHeight
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth().height(if (expanded) height else (height - 244.dp).coerceAtLeast(220.dp))) {
                FocusAvatar(stage, expanded, avatar)
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                    0f to ink.copy(.36f), .3f to Color.Transparent, .7f to Color.Transparent, 1f to ink)))
                FullscreenButton(expanded, toggle)
                if (expanded) {
                    Text(focus.clock(now), Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(26.dp),
                        color = if (done) gold else Color.White, fontSize = 54.sp, fontWeight = FontWeight.Black)
                } else Surface(onClick = close, modifier = Modifier.statusBarsPadding().padding(14.dp),
                    shape = CircleShape, color = ink, contentColor = characterAccent) {
                    Text("‹  $previous", Modifier.padding(horizontal = 18.dp, vertical = 12.dp), fontWeight = FontWeight.Bold)
                }
            }
            if (!expanded) Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(message, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(focus.clock(now), color = if (done) gold else characterAccent,
                    fontSize = 54.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                Box(Modifier.fillMaxWidth().height(7.dp).background(Color(0xff39517c), CircleShape)) {
                    Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(characterAccent,CircleShape))
                }
                Row(Modifier.padding(vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (ready) {
                        DurationChoices(focus.minutes) { focus = Focus(it) }
                    } else Text(if (done) t.completed(focus.minutes) else t.duration(focus.minutes),
                        Modifier.padding(vertical = 10.dp), color = Color.White)
                }
                Row(Modifier.padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!ready && !done) TextButton(onClick = { focus = Focus(focus.minutes) }) {
                        Text(t.reset, color = Color.White)
                    }
                    Button(onClick = { now = clock(); focus = focus.toggle(now) },
                        modifier = Modifier.weight(1f).heightIn(min = 50.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = gold, contentColor = ink)) {
                        Text(when { done -> t.repeatTimer; running -> t.pause; ready -> t.start; else -> t.resume },
                            fontWeight = FontWeight.Black)
                    }
                }
            }
        }
    }
}

@Composable
private fun FocusAvatar(stage: FocusStage, expanded: Boolean, avatar: @Composable () -> Unit) {
    var reaction by remember(stage) { mutableStateOf<Reaction?>(null) }
    val onTouch: (Touch) -> Unit = remember(stage) {
        { event -> if (reaction == null) reaction = event.reaction }
    }
    LaunchedEffect(stage, reaction) {
        if (reaction != null) {
            delay(2600)
            reaction = null
        }
    }
    CompositionLocalProvider(
        LocalFocusStage provides stage,
        LocalFullscreenPortrait provides expanded,
        LocalTouch provides onTouch,
        LocalTouchReaction provides reaction,
        content = avatar,
    )
}

private val presets = listOf(5, 15, 25)
internal fun parseMinutes(text: String): Int? =
    text.takeIf { it.all(Char::isDigit) }?.toIntOrNull()?.takeIf { it in 1..1440 }

@Composable
private fun RowScope.DurationChoices(minutes: Int, select: (Int) -> Unit) {
    val t = LocalStrings.current
    var input by rememberSaveable { mutableStateOf<String?>(null) }
    for (preset in presets + listOf(null)) {
        val selected = if (preset == null) minutes !in presets else minutes == preset
        Surface(onClick = {
            if (preset != null) select(preset)
            else input = if (selected) minutes.toString() else ""
        }, modifier = Modifier.weight(1f).heightIn(min = 44.dp), shape = CircleShape,
            color = if (selected) characterAccent else Color(0xff30466c),
            contentColor = if (selected) ink else Color.White) {
            Box(contentAlignment = Alignment.Center) {
                Text(if (preset == null) t.customTime else t.minutes(preset), fontSize = 14.sp)
            }
        }
    }
    val text = input ?: return
    val value = parseMinutes(text)
    fun applyTime() {
        if (value != null) {
            select(value)
            input = null
        }
    }
    AlertDialog(onDismissRequest = { input = null }, title = { Text(t.timer) },
        text = {
            OutlinedTextField(value = text, onValueChange = { input = it }, singleLine = true,
                label = { Text(t.minuteRange) }, isError = text.isNotEmpty() && value == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { applyTime() }))
        },
        confirmButton = { Button(onClick = { applyTime() }, enabled = value != null) { Text(t.setTime) } },
        dismissButton = { TextButton(onClick = { input = null }) { Text(t.cancel) } })
}
