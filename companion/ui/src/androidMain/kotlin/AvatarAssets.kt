package companion.ui

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceResponse
import androidx.webkit.WebViewAssetLoader
import java.io.IOException
import java.io.InputStream

/** Only the viewer document and the selected model are reachable from this WebView. */
class AvatarAssets(context: Context, private val openModel: () -> InputStream) {
    companion object {
        const val PAGE = "https://appassets.androidplatform.net/viewer/index.html"
        const val MODEL = "https://appassets.androidplatform.net/models/current.vrm"
    }

    private val loader = WebViewAssetLoader.Builder()
        .addPathHandler("/viewer/", WebViewAssetLoader.AssetsPathHandler(context))
        .addPathHandler("/models/") {
            try {
                WebResourceResponse("model/gltf-binary", null, 200, "OK",
                    mapOf("Cache-Control" to "no-store"), openModel())
            } catch (_: IOException) {
                WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", emptyMap(), null)
            }
        }.build()

    fun intercept(uri: Uri, method: String, mainFrame: Boolean): WebResourceResponse {
        val allowed = if (mainFrame) uri.toString().substringBefore('#') == PAGE else uri.toString() == MODEL
        if (method == "GET" && allowed) loader.shouldInterceptRequest(uri)?.let { return it }
        return WebResourceResponse("text/plain", "UTF-8", 403, "Forbidden", emptyMap(), null)
    }
}
