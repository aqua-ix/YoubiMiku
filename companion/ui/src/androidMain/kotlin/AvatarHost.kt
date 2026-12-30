package companion.ui

import android.app.Activity
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import androidx.compose.runtime.*
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.ComposeView
import kotlin.math.roundToInt

internal val LocalAvatarHost = staticCompositionLocalOf<FrameLayout> {
    error("AvatarView requires setAvatarContent")
}

// Keep WebView on Android's native drawing path. Isolate the foreground so
// clearing a portrait slot only removes Compose backgrounds, never the WebView.
fun Activity.setAvatarContent(content: @Composable () -> Unit) {
    val host = FrameLayout(this)
    val foreground = ComposeView(this)
    host.addView(foreground)
    setContentView(host)
    foreground.setContent {
        val renderer = remember { AvatarRenderer() }
        CompositionLocalProvider(LocalAvatarHost provides host, LocalRenderer provides renderer) {
            renderer.Render()
            content()
        }
    }
}

internal fun FrameLayout.attachAvatar(view: View) {
    val foreground = getChildAt(childCount - 1)
    foreground.setLayerType(View.LAYER_TYPE_HARDWARE, null)
    addView(view, childCount - 1, FrameLayout.LayoutParams(0, 0))
}

internal fun FrameLayout.detachAvatar(view: View) {
    removeView(view)
    if (childCount == 1) getChildAt(0).setLayerType(View.LAYER_TYPE_NONE, null)
}

internal fun View.placeAvatar(slot: LayoutCoordinates) {
    val origin = slot.positionInRoot()
    val params = layoutParams as FrameLayout.LayoutParams
    val x = origin.x.roundToInt()
    val y = origin.y.roundToInt()
    if (params.width == slot.size.width && params.height == slot.size.height &&
        params.leftMargin == x && params.topMargin == y) return
    params.gravity = Gravity.TOP or Gravity.LEFT
    params.width = slot.size.width
    params.height = slot.size.height
    params.leftMargin = x
    params.topMargin = y
    layoutParams = params
}
