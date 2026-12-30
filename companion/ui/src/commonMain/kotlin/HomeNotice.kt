package companion.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*

internal class FallbackActions(val continueFlat: () -> Unit, val retry: () -> Unit)

internal val LocalFallback = staticCompositionLocalOf<MutableState<FallbackActions?>?> { null }

@Composable
internal fun ModelFallback(continueFlat: () -> Unit, retry: () -> Unit) {
    val actions = remember(continueFlat, retry) { FallbackActions(continueFlat, retry) }
    // Home places the action above the conversation, outside the portrait's dimming layer.
    val slot = LocalFallback.current
    if (slot == null) {
        Box(Modifier.padding(horizontal = 8.dp)) { FallbackNotice(actions) }
    } else {
        DisposableEffect(slot, actions) {
            slot.value = actions
            onDispose { slot.value = null }
        }
    }
}

@Composable
private fun Notice(accent: Color, content: @Composable RowScope.() -> Unit) {
    Surface(Modifier.padding(bottom = 10.dp).widthIn(max = 420.dp).fillMaxWidth(),
        shape = RoundedCornerShape(20.dp), color = ink, contentColor = Color.White,
        border = BorderStroke(1.dp, accent.copy(.55f))) {
        Row(Modifier.background(Brush.horizontalGradient(listOf(accent.copy(.12f), Color.Transparent)))
            .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            content = content)
    }
}

@Composable
internal fun LevelNotice(level: Int, message: String) {
    Notice(gold) {
        Box(Modifier.size(46.dp).background(gold, CircleShape), contentAlignment = Alignment.Center) {
            Text("Lv.$level", color = ink, fontSize = 13.sp, fontWeight = FontWeight.Black)
        }
        Column(Modifier.weight(1f)) {
            Text("★  " + LocalStrings.current.levelUp, color = gold, fontWeight = FontWeight.Black, fontSize = 16.sp)
            if (message.isNotBlank()) Text(message, fontSize = 13.sp, lineHeight = 18.sp)
        }
    }
}

@Composable
internal fun FallbackNotice(actions: FallbackActions) {
    val t = LocalStrings.current
    Notice(characterAccent) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(t.modelUnavailable, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 4.dp, bottom = 6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = actions.continueFlat, modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 6.dp),
                    border = BorderStroke(1.dp, Color.White.copy(.55f))) {
                    Text(t.continueFlat, color = Color.White, fontWeight = FontWeight.Bold)
                }
                Button(onClick = actions.retry, modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 6.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = characterAccent, contentColor = ink)) {
                    Text(t.retryModel, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
