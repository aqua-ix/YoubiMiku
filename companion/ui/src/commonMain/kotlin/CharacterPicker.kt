package companion.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import companion.core.CharacterProfile

data class CharacterBadge(
    val color: Color,
    val icon: (@Composable () -> ImageBitmap)? = null,
    val levelComments: (@Composable () -> List<String>)? = null,
    val pickerGreeting: (@Composable () -> String)? = null,
)

@Composable
internal fun CharacterPicker(session: Session, profiles: List<CharacterProfile>, badges: Map<String, CharacterBadge>,
                             close: () -> Unit, select: (CharacterProfile) -> Unit) {
    val t = LocalStrings.current
    var id by rememberSaveable(session.profile.id) { mutableStateOf(session.profile.id) }
    val candidate = profiles.firstOrNull { it.id == id } ?: session.profile
    val accent = badges[candidate.id]?.color ?: characterAccent
    val lines = profiles.associate { profile ->
        profile.id to key(profile.id) { badges[profile.id]?.pickerGreeting?.invoke() }
    }
    val busy = session.pending.isNotEmpty() || session.clearing
    val muted = Color(0xffc8d5ed)
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
        accent.copy(alpha = .19f).compositeOver(ink), ink, Color(0xff101931)
    ))), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 680.dp).fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = close) { Text(t.back, color = Color.White) }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
                Spacer(Modifier.height(12.dp))
                Text(t.picker, fontSize = 27.sp, lineHeight = 40.sp, fontWeight = FontWeight.Black, color = Color.White)
                Spacer(Modifier.height(20.dp))
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    profiles.forEach { profile ->
                        val badge = badges[profile.id]
                        val tint = badge?.color ?: characterAccent
                        val chosen = candidate.id == profile.id
                        val shape = RoundedCornerShape(22.dp)
                        Row(Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(
                            tint.copy(alpha = if (chosen) .29f else .13f).compositeOver(ink), Color(0xff202e50)
                        )), shape).border(if (chosen) 2.dp else 1.dp, if (chosen) tint else tint.copy(alpha = .28f), shape)
                            .selectable(chosen, role = Role.RadioButton) { id = profile.id }
                            .padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            CharacterIcon(badge, profile.displayName, Modifier.size(76.dp))
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(profile.displayName, fontSize = 20.sp, fontWeight = FontWeight.Black, color = Color.White)
                                if (profile.id == session.profile.id) Text(t.current,
                                    color = tint, fontSize = 12.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Bold)
                            }
                            Box(Modifier.size(26.dp).background(if (chosen) tint else Color.Transparent, CircleShape)
                                .border(1.dp, tint, CircleShape), contentAlignment = Alignment.Center) {
                                if (chosen) Text("✓", color = ink, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                Surface(Modifier.padding(vertical = 18.dp).fillMaxWidth(), color = Color.White.copy(alpha = .08f),
                    shape = RoundedCornerShape(4.dp, 18.dp, 18.dp, 18.dp)) {
                    Text(lines[candidate.id] ?: candidate.greeting, Modifier.padding(16.dp), color = Color.White, lineHeight = 24.sp)
                }
            }
            val changed = candidate.id != session.profile.id
            if (busy) Text(if (session.clearing) t.clearing else t.wait, color = muted)
            Button(onClick = { if (changed) select(candidate) else close() }, enabled = !changed || !busy,
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = ink),
                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp).heightIn(min = 56.dp)) {
                Text(if (changed) t.confirmSwitch else t.plainBack, fontWeight = FontWeight.Black, fontSize = 17.sp)
            }
        }
    }
}

@Composable
fun CharacterIcon(badge: CharacterBadge?, name: String, modifier: Modifier) {
    val image = badge?.icon?.invoke()
    Box(modifier.clip(CircleShape).background(badge?.color ?: characterAccent), contentAlignment = Alignment.Center) {
        if (image != null) Image(image, null, Modifier.fillMaxSize())
        else Text(name.take(1), color = ink, fontWeight = FontWeight.Bold)
    }
}
