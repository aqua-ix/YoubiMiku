package companion.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import companion.progress.*

val LocalRewards = staticCompositionLocalOf<@Composable (Session) -> Unit> { {} }

@Composable
internal fun DailyPanel(session: Session) {
    val t = LocalStrings.current
    val day = session.today
    var expanded by remember(day) { mutableStateOf<Goal?>(null) }
    val daily = session.dailyGoals
    val completed = session.challenge.completed
    val count = daily.count { it in completed }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.fillMaxWidth().background(
            Brush.linearGradient(listOf(ink, characterShade)), RoundedCornerShape(18.dp)
        ).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (count == daily.size) t.done else "$count / ${daily.size}", Modifier.weight(1f),
                    color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
                Text(if (session.challengeRewarded) t.challengeGranted else t.missionBonus, color = gold, fontWeight = FontWeight.Bold)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(daily.size) { index ->
                    Spacer(Modifier.weight(1f).height(6.dp).background(
                        if (index < count) characterAccent else Color.White.copy(alpha = .22f), CircleShape))
                }
            }
        }
        daily.forEachIndexed { index, goal ->
            val done = goal in completed
            val selected = expanded == goal
            val minutes = if (goal == Goal.FOCUS) session.focusMinutes else session.displayMinutes
            fun label(detail: Boolean = false) = t.goalText(goal, session.challenge.gesture, minutes, detail)
            Surface(onClick = { expanded = if (selected) null else goal },
                shape = RoundedCornerShape(16.dp), color = if (done) colors.primaryContainer else colors.surface) {
                Column {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Box(Modifier.size(30.dp).background(if (done) characterAccent else ink, CircleShape),
                            contentAlignment = Alignment.Center) {
                            Text(if (done) "✓" else "${index+1}", color = if (done) ink else Color.White, fontWeight = FontWeight.Bold)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(label(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            if (!done && goal.replyTarget != null) {
                                Text("${session.challenge.dailyReplies} / ${goal.replyTarget}", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        Text("♥ +${goal.bonus}", color = colors.primary, fontWeight = FontWeight.Bold)
                    }
                    if (selected) Text(label(true),
                        Modifier.padding(start = 12.dp, end = 12.dp, bottom = 14.dp),
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
