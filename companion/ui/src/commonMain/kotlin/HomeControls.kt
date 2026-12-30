package companion.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.semantics.*
import kotlin.math.*

internal enum class HomeAction { Restore, Settings, Expand, Timer, Switch, History }

@Composable
internal fun HomeIcon(action: HomeAction) {
    val t = LocalStrings.current
    val label = when (action) {
        HomeAction.Restore -> t.restore
        HomeAction.Settings -> t.settings
        HomeAction.Expand -> t.fullscreen
        HomeAction.Timer -> t.timer
        HomeAction.History -> t.history
        HomeAction.Switch -> t.switchCharacter
    }
    val accent = characterAccent
    val small = action == HomeAction.Switch || action == HomeAction.History
    Canvas(Modifier.size(if (small) 18.dp else 22.dp).semantics { if (action != HomeAction.History) contentDescription = label }) {
        scale(size.width / 24f, pivot = Offset.Zero) {
            val tint = when (action) {
                HomeAction.Switch -> ink
                HomeAction.History -> accent
                else -> Color.White
            }
            val stroke = Stroke(2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            fun line(vararg coords: Int) = drawPath(Path().apply {
                moveTo(coords[0].toFloat(), coords[1].toFloat())
                for (i in 2 until coords.size step 2) lineTo(coords[i].toFloat(), coords[i + 1].toFloat())
            }, tint, style = stroke)
            when (action) {
                HomeAction.Settings -> {
                    val mid = Offset(12f, 12f)
                    drawCircle(tint, 7.6f, mid, style = stroke)
                    drawCircle(tint, 3f, mid, style = stroke)
                    repeat(8) {
                        val angle = (it * PI / 4).toFloat()
                        val direction = Offset(cos(angle), sin(angle))
                        drawLine(tint, mid + direction * 7f, mid + direction * 10.5f, 3f)
                    }
                }
                HomeAction.Restore -> repeat(4) { rotate(90f * it, Offset(12f, 12f)) { line(3,9,9,9,9,3) } }
                HomeAction.Expand -> repeat(4) { rotate(90f * it, Offset(12f, 12f)) { line(3,9,3,3,9,3) } }
                HomeAction.Timer -> {
                    drawCircle(tint, 8f, Offset(12f, 14f), style = stroke)
                    line(9,2,15,2)
                    line(12,6,12,2)
                    line(18,8,20,6)
                    line(12,14,15,11)
                }
                HomeAction.History -> {
                    drawArc(tint, 180f, 322f, false, Offset(3f, 3f), Size(18f, 18f), style = stroke)
                    line(3,6,3,12,9,12)
                    line(12,7,12,12,16,14)
                }
                HomeAction.Switch -> {
                    line(3,8,20,8,16,4)
                    line(21,16,4,16,8,20)
                }
            }
        }
    }
}

internal enum class TalkAction { Send, Topics, Stop }

@Composable
internal fun TalkButton(action: TalkAction, onClick: () -> Unit) {
    val t = LocalStrings.current
    val label = when (action) {
        TalkAction.Send -> t.send
        TalkAction.Topics -> t.topics
        TalkAction.Stop -> t.stop
    }
    androidx.compose.material3.Surface(onClick = onClick, shape = CircleShape, color = gold,
        modifier = Modifier.size(50.dp).semantics { contentDescription = label; role = Role.Button }) {
        Box(contentAlignment = Alignment.Center) {
            if (action == TalkAction.Stop) {
                androidx.compose.material3.CircularProgressIndicator(
                    modifier = Modifier.size(40.dp).clearAndSetSemantics {},
                    color = ink, strokeWidth = 2.5.dp, trackColor = ink.copy(alpha = .14f)
                )
            }
            Canvas(Modifier.size(24.dp)) {
                scale(size.width / 24f, pivot = Offset.Zero) {
                    when (action) {
                        TalkAction.Stop -> drawRoundRect(ink, Offset(4f, 4f), Size(16f, 16f), CornerRadius(3f))
                        TalkAction.Send -> drawPath(Path().apply {
                            moveTo(2f, 2f); lineTo(23f, 12f); lineTo(2f, 22f)
                            lineTo(2f, 14f); lineTo(16f, 12f); lineTo(2f, 10f); close()
                        }, ink)
                        TalkAction.Topics -> {
                            drawPath(Path().apply {
                                moveTo(6f, 3f); lineTo(18f, 3f); quadraticTo(22f, 3f, 22f, 7f)
                                lineTo(22f, 14f); quadraticTo(22f, 18f, 18f, 18f)
                                lineTo(11f, 18f); lineTo(5f, 22f); lineTo(5f, 18f)
                                quadraticTo(2f, 17f, 2f, 14f); lineTo(2f, 7f); quadraticTo(2f, 3f, 6f, 3f)
                            }, ink, style = Stroke(1.9f, join = StrokeJoin.Round))
                            for (x in 7..17 step 5) drawCircle(ink, 1.15f, Offset(x.toFloat(), 10.5f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun BoxScope.FullscreenButton(expanded: Boolean, onClick: () -> Unit) {
    HomeButton(if (expanded) HomeAction.Restore else HomeAction.Expand,
        Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(16.dp), onClick)
}

@Composable
internal fun HomeButton(action: HomeAction, modifier: Modifier = Modifier, onClick: () -> Unit) {
    androidx.compose.material3.Surface(
        onClick = onClick, shape = CircleShape, modifier = modifier.size(48.dp),
        color = ink.copy(.84f), border = BorderStroke(1.dp, Color.White.copy(.32f))
    ) {
        Box(contentAlignment = Alignment.Center) { HomeIcon(action) }
    }
}

@Composable
internal fun HistoryButton(
    label: String, modifier: Modifier,
    compact: Boolean, onClick: () -> Unit,
) {
    androidx.compose.material3.Surface(
        onClick = onClick, shape = CircleShape, color = ink.copy(.92f),
        border = BorderStroke(1.dp, Color.White.copy(.35f)),
        modifier = modifier.height(48.dp).semantics { if (compact) contentDescription = label }
    ) {
        Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
            HomeIcon(HomeAction.History)
            if (!compact) Text(label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
    }
}
