package companion.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import companion.core.CharacterProfile

data class TutorialOffer(val step: TutorialStep, val accept: String, val action: () -> Unit)

data class TutorialStep(val title: String, val description: String)

@Composable
fun WelcomeTutorial(characters: List<CharacterProfile>, badges: Map<String, CharacterBadge>, offer: TutorialOffer? = null, finish: () -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    Dialog(onDismissRequest = { if (page > 0) page-- else finish() },
        properties = DialogProperties(dismissOnClickOutside = false)) {
        TutorialCard(characters, badges, page, { page++ }, finish, offer)
    }
}

@Composable
internal fun TutorialCard(
    characters: List<CharacterProfile>, badges: Map<String, CharacterBadge>,
    page: Int, next: () -> Unit, finish: () -> Unit, offer: TutorialOffer? = null,
) {
    val t = LocalStrings.current
    val steps = if (offer == null) t.tutorial else t.tutorial + offer.step
    val step = steps[page]
    val last = page == steps.lastIndex
    val type = MaterialTheme.typography
    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(ink, Color(0xff145965))))
                .padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    for (character in characters.take(3)) {
                        val badge = badges[character.id]
                        CharacterIcon(badge, character.displayName, Modifier.weight(1f, fill = false)
                            .widthIn(max = 76.dp).aspectRatio(1f).border(2.dp, badge?.color ?: characterAccent, CircleShape).padding(5.dp))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    steps.indices.forEach { index ->
                        Spacer(Modifier.size(if (index == page) 26.dp else 8.dp, 8.dp)
                            .background(if (index == page) gold else Color.White.copy(.35f), CircleShape))
                    }
                }
            }
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(step.title, Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite },
                    style = type.titleLarge, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                Text(step.description, style = type.bodyLarge)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!last || offer != null) TextButton(onClick = finish) { Text(t.skipTutorial) }
                    Button(onClick = if (last) ({ offer?.action?.invoke(); finish() }) else next, modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = characterAccent, contentColor = ink)) {
                        Text(if (last) offer?.accept ?: t.finishTutorial else t.nextStep, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
