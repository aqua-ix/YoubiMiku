package companion.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

data class PrivacyPolicy(val label: String, val open: () -> Unit)
val LocalPrivacyPolicy = staticCompositionLocalOf<PrivacyPolicy?> { null }

@Composable
private fun PolicyLink() {
    val policy = LocalPrivacyPolicy.current ?: return
    val colors = MaterialTheme.colorScheme
    Surface(onClick = policy.open, modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp), color = colors.surfaceContainerHighest) {
        Row(Modifier.heightIn(min = 54.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(policy.label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold)
            Text("↗", Modifier.clearAndSetSemantics {}, color = colors.primary,
                style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
internal fun ChatConsent(name: String, badge: CharacterBadge?, dismiss: () -> Unit, accept: () -> Unit) {
    val t = LocalStrings.current
    val accent = badge?.color ?: characterAccent
    val type = MaterialTheme.typography
    ChatPanel(name, badge, t.before, t.plainBack, dismiss) {
        Text(t.consentInfo, style = type.bodyMedium)
        Spacer(Modifier.height(14.dp))
        PolicyLink()
        Spacer(Modifier.height(22.dp))
        Button(onClick = accept, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = ink)) {
            Text(t.agree, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
internal fun TopicPicker(name: String, badge: CharacterBadge?, topics: List<String>,
    dismiss: () -> Unit, select: (String) -> Unit) {
    val t = LocalStrings.current
    val accent = badge?.color ?: characterAccent
    val colors = MaterialTheme.colorScheme
    ChatPanel(name, badge, t.topics, t.close, dismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (topic in topics) {
                Surface(onClick = { select(topic) }, shape = RoundedCornerShape(18.dp),
                    color = colors.surfaceContainerHighest, border = BorderStroke(1.dp, accent.copy(alpha = .24f))) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(topic, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        Box(Modifier.size(28.dp).background(accent, CircleShape), contentAlignment = Alignment.Center) {
                            Text("›", Modifier.clearAndSetSemantics {}, color = ink, style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatPanel(name: String, badge: CharacterBadge?, title: String, cancel: String,
    dismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val accent = badge?.color ?: characterAccent
    val type = MaterialTheme.typography
    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(ink, lerp(ink, accent, .28f))))
                .padding(20.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                CharacterIcon(badge, name, Modifier.size(62.dp).border(2.dp, accent, CircleShape).padding(4.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(name, color = accent, style = type.labelLarge, fontWeight = FontWeight.Bold)
                    Text(title, Modifier.semantics { heading() }, color = Color.White,
                        style = type.titleMedium, fontWeight = FontWeight.Black)
                }
            }
            Column(Modifier.padding(horizontal = 20.dp).padding(top = 18.dp, bottom = 8.dp)) {
                content()
                TextButton(onClick = dismiss, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(cancel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
