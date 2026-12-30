package companion.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

val LocalReplyAction = staticCompositionLocalOf<(@Composable (String, String) -> Unit)?> { null }

@Composable
private fun TalkBubble(mine: Boolean, body: String, thinking: Boolean = false, action: (@Composable () -> Unit)? = null) {
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.TopEnd else Alignment.TopStart) {
        val bubbleWidth = if (action == null) maxWidth * .86f else minOf(maxWidth * .86f, (maxWidth - 48.dp).coerceAtLeast(0.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Surface(Modifier.widthIn(max = bubbleWidth),
                shape = RoundedCornerShape(if (mine) 21.dp else 3.dp, if (mine) 3.dp else 21.dp,21.dp,21.dp),
                color = if (mine) characterAccent else Color.White, contentColor = ink, shadowElevation = 3.dp) {
                if (thinking) ThinkingDots() else Text(body, Modifier.padding(horizontal = 17.dp, vertical = 13.dp), lineHeight = 23.sp)
            }
            if (action != null) Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { action() }
        }
    }
}

@Composable
internal fun History(s: Session, badge: CharacterBadge?, home: () -> Unit) {
    val t = LocalStrings.current
    val list = rememberLazyListState()
    val busy = s.pending.isNotEmpty()
    val showReply = busy && (s.thinking || s.partial.isNotEmpty())
    LaunchedEffect(s.history.size, busy, showReply) {
        val extra = if (showReply) 2 else if (busy) 1 else 0
        list.scrollToItem((s.history.size + extra - 1).coerceAtLeast(0))
    }
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(
        listOf(ink, Color(0xff284570), characterShade, ink)
    )).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().background(ink).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(onClick = home) { Text(t.back, color = characterAccent) }
            CharacterIcon(badge, s.profile.displayName, Modifier.size(40.dp))
            Column(Modifier.weight(1f)) {
                Text(s.profile.displayName, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Black)
                Text(when {
                    s.offline -> t.offline
                    else -> t.historyTitle
                }, color = characterAccent, fontSize = 12.sp)
            }

        }
        if (s.importFailed) Text(t.importError, color = Color.White)
        Box(Modifier.fillMaxWidth().height(2.dp).background(Brush.horizontalGradient(listOf(characterAccent, Color(0xff7284ff), gold))))
        Box(Modifier.weight(1f)) {
            val stripe = characterAccent.copy(.12f)
            Canvas(Modifier.matchParentSize()) {
                for (i in 1..46) {
                    val x = size.width * ((i * 37) % 97) / 97
                    val y = size.height * ((i * 61) % 103) / 103
                    drawCircle(Color.White.copy(.26f), (1 + i % 3) * .55.dp.toPx(), androidx.compose.ui.geometry.Offset(x,y))
                }
                val step = size.width / 54
                for (i in 0..53) {
                    val h = (6 + (i * 31 % 47)).dp.toPx()
                    drawRoundRect(stripe, androidx.compose.ui.geometry.Offset(i * step, size.height - h),
                        androidx.compose.ui.geometry.Size(step * .54f, h), androidx.compose.ui.geometry.CornerRadius(step))
                }
            }

            LazyColumn(Modifier.fillMaxSize(), list, verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 22.dp)) {
                if (s.history.isEmpty() && !busy) item {
                    Text(t.emptyHistory, color = Color.White)
                }
                items(s.history) { entry ->
                    val report = LocalReplyAction.current
                    if (!entry.mine && s.available && !s.offline && report != null) {
                        TalkBubble(false, entry.text) { report(s.profile.id, entry.text) }
                    } else TalkBubble(entry.mine, entry.text)
                }
                if (busy) {
                    item { TalkBubble(true,s.pending) }
                    if (showReply) item { TalkBubble(false, s.partial, s.thinking) }
                }
            }
        }
    }
}
