package companion.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay

internal val LocalFullscreenPortrait = staticCompositionLocalOf { false }

internal const val displayPage = "display"
internal const val timerPage = "focus"

@Composable
internal fun DisplayScreen(
    avatar: @Composable () -> Unit,
    localTime: () -> String,
    close: () -> Unit,
    timer: () -> Unit,
) {
    val t = LocalStrings.current
    var controls by remember { mutableStateOf(true) }
    var showClock by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(controls, showClock) {
        if (controls) {
            delay(4500)
            controls = false
        }
    }
    Box(Modifier.fillMaxSize().background(ink)) {
        CompositionLocalProvider(LocalFullscreenPortrait provides true, content = avatar)
        if (controls || showClock) {
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                0f to Color.Transparent, .61f to Color.Transparent, 1f to ink.copy(.85f))))
        }
        Box(Modifier.matchParentSize().clickable(
            onClickLabel = if (controls) t.hideControls else t.showControls
        ) { controls = !controls })
        if (controls) {
            FullscreenButton(expanded = true, onClick = close)
        }
        Column(Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            if (showClock) {
                val time by produceState(localTime()) {
                    while (true) {
                        delay(1000)
                        value = localTime()
                    }
                }
                Text(time, color = Color.White, fontWeight = FontWeight.Black, fontSize = 56.sp)
            }
            if (controls) {
                Text(t.tap, color = Color.White, fontSize = 13.sp)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { showClock = !showClock },
                        colors = ButtonDefaults.buttonColors(containerColor = ink, contentColor = characterAccent)) {
                        Text(if (showClock) t.hideClock else t.showClock)
                    }
                    Button(onClick = timer, colors = ButtonDefaults.buttonColors(containerColor = gold, contentColor = ink)) {
                        Text(t.timer, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
