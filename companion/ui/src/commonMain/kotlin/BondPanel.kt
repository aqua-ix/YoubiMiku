package companion.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import companion.progress.Rank

@Composable
internal fun BondPanel(session: Session, badge: CharacterBadge?, close: () -> Unit) {
    val t = LocalStrings.current
    val bond = session.bond
    val rank = Rank.at(bond.level)
    val accent = badge?.color ?: characterAccent
    val name = session.profile.displayName
    val type = MaterialTheme.typography
    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.fillMaxWidth().background(
                Brush.linearGradient(listOf(ink, lerp(ink, accent, .28f))), RoundedCornerShape(20.dp)
            ).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    CharacterIcon(badge, name, Modifier.size(72.dp).border(2.dp, accent, CircleShape).padding(5.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(name, color = Color.White, style = type.labelLarge)
                        Text(t.ranks[rank.ordinal], color = gold, style = type.titleLarge, fontWeight = FontWeight.Black)
                        Text(t.level(bond.level), Modifier.background(accent, CircleShape).padding(horizontal = 10.dp, vertical = 2.dp),
                            color = ink, style = type.labelLarge, fontWeight = FontWeight.Bold)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (bond.maxed) t.bond("MAX") else t.nextLevel(bond.required - bond.progress),
                        color = Color.White, style = type.labelMedium)
                    Box(Modifier.fillMaxWidth().height(9.dp).clip(CircleShape).background(Color.White.copy(.18f))) {
                        Spacer(Modifier.fillMaxHeight().fillMaxWidth(bond.fraction)
                            .background(Brush.horizontalGradient(listOf(accent, Color.White.copy(.85f))), CircleShape))
                    }
                }
            }
            Rank.entries.getOrNull(rank.ordinal + 1)?.let { next ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(t.nextRank, style = type.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(t.ranks[next.ordinal], Modifier.weight(1f), style = type.titleSmall, fontWeight = FontWeight.Bold)
                    Text("Lv.${next.level}", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
            }
            val nextUnlock = when {
                !session.canSwitchCharacter -> t.characterUnlock
                !session.unlocks.tap -> t.tapUnlock
                !session.unlocks.stroke -> t.strokeUnlock
                else -> null
            }
            if (nextUnlock != null) Text(nextUnlock, Modifier.padding(horizontal = 6.dp),
                color = MaterialTheme.colorScheme.primary, style = type.bodyMedium)
            LocalRewards.current(session)
            Button(onClick = close, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = ink)) {
                Text(t.close, fontWeight = FontWeight.Bold)
            }
        }
    }
}
