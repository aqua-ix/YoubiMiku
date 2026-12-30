package companion.ui

import android.annotation.SuppressLint
import android.webkit.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import companion.ui.AvatarAssets.Companion.PAGE
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.*
import kotlin.coroutines.resume
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import org.json.JSONObject
import android.view.View

private suspend fun WebView.evaluate(script: String) = suspendCancellableCoroutine<String> { result ->
    evaluateJavascript(script) { if (result.isActive) result.resume(it ?: "null") }
}

internal val LocalRenderer = staticCompositionLocalOf<AvatarRenderer> { error("Missing avatar host") }

internal class AvatarSlot(val model: AvatarModel)

// Attached to the Activity, outside NavHost. During transitions only the latest slot
// positions the native surface. Keep one loaded model while no slot is visible.
internal class AvatarRenderer {
    private val slots = mutableStateListOf<AvatarSlot>()
    val active get() = slots.lastOrNull()
    private var retained by mutableStateOf<AvatarModel?>(null)
    var attempt by mutableIntStateOf(0)
    var web by mutableStateOf<WebView?>(null)
    var ready by mutableStateOf(false)
    var failure by mutableStateOf<String?>(null)

    fun attach(slot: AvatarSlot) {
        slots.add(slot)
        select(slot.model)
    }

    fun detach(slot: AvatarSlot) {
        slots.remove(slot)
        active?.let { select(it.model) }
    }

    private fun select(model: AvatarModel) {
        if (retained?.key == model.key) return
        retained = model
        attempt = 0
        reset()
    }

    private fun reset() {
        ready = false
        failure = null
        web = null
    }

    fun retry() {
        reset()
        attempt++
    }

    @Composable
    fun Render() {
        val model = retained ?: return
        key(model.key, attempt) {
            AvatarPage(model, this, attempt % 2 == 1)
        }
    }
}

@Composable
internal fun WebAvatar(
    model: AvatarModel,
    state: AvatarState,
    modifier: Modifier = Modifier,
    fallback: @Composable (String, () -> Unit) -> Unit,
) {
    val renderer = LocalRenderer.current
    val host = LocalAvatarHost.current
    val slot = remember(model.key) { AvatarSlot(model) }
    DisposableEffect(slot) {
        renderer.attach(slot)
        onDispose { renderer.detach(slot) }
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
        if (renderer.active !== slot) return@BoxWithConstraints
        val failure = renderer.failure
        if (failure != null) {
            fallback(failure, renderer::retry)
            return@BoxWithConstraints
        }
        val ready = renderer.ready
        val offset = if (LocalHomePortrait.current) .09f else 0f
        val close = maxWidth == maxHeight && LocalFocusStage.current == null
        renderer.web?.let { view ->
            val touch = LocalTouch.current
            val scope = rememberCoroutineScope()
            val interaction = if (!ready || touch == null) Modifier else Modifier.avatarGestures(view) { x, y, stroke ->
                scope.launch {
                    if (view.parent !== host || view.url != PAGE || renderer.active !== slot) return@launch
                    val name = view.evaluate("window.avatarPart($x,$y)").trim('"')
                    AvatarPart.entries.find { it.name == name }?.let { touch(Touch(it, stroke)) }
                }
            }
            Spacer(interaction.fillMaxSize().onGloballyPositioned { slot ->
                if (view.parent === host) view.placeAvatar(slot)
            }.drawBehind {
                if (ready) drawRect(Color.Transparent, blendMode = BlendMode.Clear)
            })
            val accent = portraitBackground
            LaunchedEffect(view, ready, accent) {
                if (!ready || view.url != PAGE) return@LaunchedEffect
                val tint = (accent.toArgb() and 0xffffff).toString(16).padStart(6, '0')
                view.evaluateJavascript("document.body.style.background='radial-gradient(ellipse at 50% 35%,#fff,#${tint} 72%,#cbd6e6)'", null)
            }
            LaunchedEffect(view, ready, offset, close) {
                if (ready && view.url == PAGE) view.evaluateJavascript("window.avatarOffset($offset,$close)", null)
            }
            LaunchedEffect(view, ready, state) {
                if (!ready || view.url != PAGE) return@LaunchedEffect
                val script = "window.companionCue(${JSONObject.quote(state.cue.lowercase())},${JSONObject.quote(state.motion?.name?.lowercase().orEmpty())})"
                view.evaluateJavascript(script, null)
            }
        }
        if (!ready) AvatarLoading()
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun AvatarPage(model: AvatarModel, renderer: AvatarRenderer, simple: Boolean) {
    val url = PAGE
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var web by remember { mutableStateOf<WebView?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var stage by remember { mutableStateOf("page") }
    var error by remember { mutableStateOf<String?>(null) }
    val ready = stage == "ready"
    if (error != null) {
        LaunchedEffect(error) {
            if (simple) renderer.failure = error else renderer.retry()
        }
        return
    }
    val assets = remember { AvatarAssets(context, model.open) }
    val visible = renderer.active != null
    DisposableEffect(web, lifecycle, visible, ready) {
        val view = web
        fun sync() {
            if (view == null) return
            view.visibility = if (visible || !ready) View.VISIBLE else View.INVISIBLE
            if ((visible || !ready) && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                view.onResume()
            } else view.onPause()
        }
        val observer = LifecycleEventObserver { _, _ -> sync() }
        lifecycle.addObserver(observer)
        sync()
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(ready) {
        if (!ready) {
            delay(30000)
            error = "timeout-$stage"
        }
    }
    LaunchedEffect(loaded, web) {
        val view = web ?: return@LaunchedEffect
        if (!loaded) return@LaunchedEffect
        try {
            stage = "viewer"
            check(view.url == url && view.evaluate("window.loadModel($simple,0)") == "true")
            while (isActive) {
                when (val status = view.evaluate("document.title").trim('"')) {
                    "ready" -> {
                        stage = "compositor"
                        view.postVisualStateCallback(1L, object : WebView.VisualStateCallback() {
                            override fun onComplete(requestId: Long) {
                                view.invalidate()
                                if (renderer.web === view) {
                                    stage = "ready"
                                    renderer.ready = true
                                }
                            }
                        })
                        break
                    }
                    "loading", "parsing", "graphics-init", "drawing" -> stage = status
                    "model", "graphics", "failed", "shader", "blank", "context-lost" -> {
                        error = status
                        break
                    }
                    else -> { error = "viewer"; break }
                }
                delay(150)
            }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { error = stage }
    }
    val host = LocalAvatarHost.current
    DisposableEffect(host) {
        val view = WebView(context).apply {
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.javaScriptEnabled = true
            settings.cacheMode = WebSettings.LOAD_NO_CACHE
            webChromeClient = object : WebChromeClient() {
                override fun onReceivedTitle(view: WebView, title: String?) {
                    if (title == "context-lost") error = title
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) =
                    assets.intercept(request.url, request.method, request.isForMainFrame)
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
                override fun onPageFinished(view: WebView, location: String?) {
                    if (location == url) loaded = true
                }
                override fun onReceivedError(view: WebView, request: WebResourceRequest, failure: WebResourceError) {
                    if (request.isForMainFrame) error = "page ${failure.errorCode}"
                }
                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    error = "renderer"
                    return true
                }
            }
        }
        host.attachAvatar(view)
        web = view
        renderer.web = view
        onDispose {
            if (renderer.web === view) {
                renderer.web = null
                renderer.ready = false
            }
            host.detachAvatar(view)
            view.destroy()
        }
    }
    LaunchedEffect(web) {
        val view = web ?: return@LaunchedEffect
        while (view.width == 0 || view.height == 0) delay(16)
        view.loadUrl(url)
    }
}

@Composable
private fun AvatarLoading() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}
