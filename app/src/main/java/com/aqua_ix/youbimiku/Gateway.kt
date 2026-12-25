package com.aqua_ix.youbimiku

import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.auth.FirebaseAuth
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.utils.io.*
import java.io.IOException
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

internal data class ChatMessage(val role: String, val content: String)
internal data class ChatDelta(val content: String?, val reason: String?)

internal object Gateway {
    val configured = BuildConfig.GATEWAY_HOST.isNotBlank()
    val baseUrl = if (configured) "https://${BuildConfig.GATEWAY_HOST}/" else "https://gateway.invalid/"
    val chatPause = RequestPause(android.os.SystemClock::elapsedRealtime)
    val avatarPause = RequestPause(android.os.SystemClock::elapsedRealtime)
    class QuotaExceeded : IOException("Chat temporarily rate limited")

    private val signIn = Mutex()

    // The trailing slash is part of the match. Never authenticate a sibling host.
    fun isAvatarUrl(url: String) = configured && url.startsWith(baseUrl)

    private val client by lazy {
        HttpClient(OkHttp) {
            followRedirects = false
            engine {
                config {
                    followRedirects(false)
                    followSslRedirects(false)
                    retryOnConnectionFailure(false)
                }
            }
            install(HttpTimeout) {
                connectTimeoutMillis = 10_000
                socketTimeoutMillis = 30_000
                requestTimeoutMillis = 90_000
            }
        }
    }

    suspend fun headers(): Map<String, String> {
        check(configured)
        val appToken = FirebaseAppCheck.getInstance().getAppCheckToken(false).await().token
        val auth = FirebaseAuth.getInstance()
        val user = signIn.withLock {
            auth.currentUser ?: auth.signInAnonymously().await().user
        } ?: throw IOException("Sign-in failed")
        val id = user.getIdToken(false).await().token ?: throw IOException("Missing ID token")
        return mapOf("Authorization" to "Bearer $id", "X-Firebase-AppCheck" to appToken)
    }

    fun stream(messages: List<ChatMessage>, maxTokens: Int?) = flow {
        if (chatPause.active()) throw QuotaExceeded()
        val body = JSONObject().put("messages", JSONArray(messages.map {
            JSONObject().put("role", it.role).put("content", it.content)
        }))
        if (maxTokens != null && maxTokens > 0) body.put("max_tokens", maxTokens)
        val authHeaders = headers()
        client.preparePost(baseUrl + "v1/chat") {
            authHeaders.forEach { (key, value) -> headers.append(key, value) }
            contentType(ContentType.Application.Json)
            setBody(body.toString())
        }.execute { response ->
            if (response.status.value == 429) {
                chatPause.start()
                throw QuotaExceeded()
            }
            if (response.status.value != 200) throw IOException("Gateway HTTP ${response.status.value}")
            val channel = response.bodyAsChannel()
            while (true) {
                val line = channel.readUTF8Line(65536) ?: throw IOException("Incomplete stream")
                if (!line.startsWith("data:")) continue
                val data = line.substring(5).trim()
                if (data == "[DONE]") break
                val event = JSONObject(data)
                if (event.has("error")) throw IOException("Generation failed")
                val choice = event.getJSONArray("choices").optJSONObject(0) ?: continue
                val delta = choice.optJSONObject("delta")
                emit(ChatDelta(
                    delta?.takeUnless { it.isNull("content") }?.getString("content"),
                    choice.takeUnless { it.isNull("finish_reason") }?.getString("finish_reason")
                ))
            }
        }
    }
}
