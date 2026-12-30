package companion.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.sin

@Composable
internal fun ThinkingDots() {
    val label = LocalStrings.current.thinking
    val transition = rememberInfiniteTransition()
    val phase by transition.animateFloat(0f, 6.283185f,
        infiniteRepeatable(tween(1200, easing = LinearEasing)))
    Row(Modifier.semantics { contentDescription = label }.height(44.dp).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(3) { index ->
            Spacer(Modifier.size(7.dp).graphicsLayer {
                val rise = sin(phase - index * .85f).coerceAtLeast(0f)
                translationY = -4.dp.toPx() * rise
                alpha = .4f + .6f * rise
            }.background(ink, CircleShape))
        }
    }
}
