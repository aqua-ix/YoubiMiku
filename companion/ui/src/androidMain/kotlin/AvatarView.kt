package companion.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import java.io.InputStream
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import android.graphics.Bitmap
import android.graphics.Canvas

class AvatarArt(
    val body: Int, val sleeve: Int, val head: Int, val fringe: Int,
    val tails: Int?, val blink: Int, val face: (Reaction) -> Int,
)
class AvatarModel(val key: String, val open: () -> InputStream)

@Composable
fun VectorAvatar(art: AvatarArt, state: AvatarState = AvatarState()) {
    val expression = state.expression
    val touch = LocalTouch.current
    val context = LocalContext.current
    val interaction = if (touch == null) Modifier else {
        val mask = remember(context, art.body) {
            val bitmap = Bitmap.createBitmap(300, 360, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            fun layer(id: Int) = requireNotNull(context.getDrawable(id)).apply {
                setBounds(0, 0, bitmap.width, bitmap.height)
                draw(canvas)
            }
            listOfNotNull(art.tails, art.sleeve, art.body, art.head, art.fringe).forEach { layer(it) }
            canvas.scale(-1f, 1f, bitmap.width / 2f, 0f)
            layer(art.sleeve)
            bitmap
        }
        Modifier.avatarGestures(touch) { x, y, stroke ->
            val px = (x * mask.width).toInt()
            val py = (y * mask.height).toInt()
            if (px in 0 until mask.width && py in 0 until mask.height && mask.getPixel(px, py) ushr 24 > 40) {
                touch(Touch(vectorPart(px, py), stroke))
            }
        }
    }
    PortraitFrame(
        interaction = interaction,
        motion = flatGesture(state),
        portrait = painterResource(art.body),
        sleeve = painterResource(art.sleeve),
        tails = art.tails?.let { painterResource(it) },
        head = painterResource(art.head),
        fringe = painterResource(art.fringe),
        blink = if (expression == Reaction.IDLE) painterResource(art.blink) else null,
        thinking = state.cue == "THINKING",
        overlay = painterResource(art.face(expression)),
    )
}

@Composable
fun AvatarView(
    art: AvatarArt,
    state: AvatarState,
    model: AvatarModel?,
    modifier: Modifier = Modifier,
    continueFlat: () -> Unit,
) {
    if (model == null) {
        Box(modifier.fillMaxSize()) { VectorAvatar(art, state) }
        return
    }
    WebAvatar(model, state, modifier) { _, retry ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            VectorAvatar(art, state)
            ModelFallback(continueFlat, retry)
        }
    }
}
