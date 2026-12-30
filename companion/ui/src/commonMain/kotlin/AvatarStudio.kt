package companion.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*

@Composable
fun AvatarStudio(
    name: String, accent: Color, flat: Boolean, hasModel: Boolean,
    selectFlat: (Boolean) -> Unit, portrait: @Composable (AvatarState, Modifier) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(24.dp)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(12.dp).background(accent, CircleShape))
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (hasModel) Row(Modifier.background(colors.surfaceVariant, CircleShape).padding(4.dp)) {
            for (isFlat in listOf(true, false)) {
                StudioOption(if (isFlat) "2D" else "3D", isFlat == flat, accent, Modifier.width(60.dp)) {
                    if (flat != isFlat) selectFlat(isFlat)
                }
            }
        }
    }
    Box(Modifier.fillMaxWidth().heightIn(min = 224.dp, max = 340.dp).aspectRatio(1.16f)
        .clip(shape).background(colors.surfaceVariant).border(2.dp, accent.copy(.6f), shape)) {
        portrait(AvatarState(), Modifier.fillMaxSize())
    }
}

@Composable
private fun StudioOption(text: String, active: Boolean, accent: Color, modifier: Modifier, click: () -> Unit) {
    Surface(onClick = click, modifier = modifier.semantics { selected = active }, shape = CircleShape,
        color = if (active) accent else Color.Transparent, contentColor = if (active) ink else MaterialTheme.colorScheme.onSurfaceVariant) {
        Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
            Text(text, fontWeight = FontWeight.Bold)
        }
    }
}
