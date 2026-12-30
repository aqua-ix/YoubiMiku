package companion.cloudflare

import companion.core.ConversationProvider
import companion.core.Request
import companion.core.MemoryCandidate
import companion.core.ReplyExpression
import companion.core.ReplyMotion
import companion.core.Turn
import io.ktor.client.HttpClient
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.utils.io.*
import kotlinx.serialization.json.*

class ChatHttpException(val status: Int) : Exception("Chat HTTP $status")

class CloudflareProvider(
    private val client: HttpClient,
    private val endpoint: String,
    private val appCheck: suspend () -> String,
    private val idToken: suspend () -> String,
) : ConversationProvider {
    init { require(Url(endpoint).protocol == URLProtocol.HTTPS) }

    override suspend fun reply(request: Request): String = reply(request) {}

    override suspend fun reply(request: Request, onDelta: (String) -> Unit): String =
        respond(request, onDelta).reply

    override suspend fun respond(request: Request, onDelta: (String) -> Unit): Turn =
        respond(request, {}, onDelta)

    override suspend fun respond(request: Request, onAccepted: () -> Unit, onDelta: (String) -> Unit): Turn {
        val token = idToken()
        val proof = appCheck()
        require(token.isNotBlank() && proof.isNotBlank())
        fun payload(skip: Int) = buildJsonObject {
            put("characterId", request.characterId)
            put("memoryEnabled", request.memoryEnabled && request.touch == null)
            if (request.topic) put("topic", true)
            if (request.touch == null) put("input", request.input)
            else put("touch", request.touch)
            putJsonArray("memories") { request.memories.forEach { add(it) } }
            putJsonArray("history") {
                request.history.drop(skip).forEach { turn ->
                    addJsonObject {
                        put("input", turn.input)
                        put("reply", turn.reply)
                    }
                }
            }
        }.toString()
        var skip = 0
        var body = payload(skip)
        while (body.encodeToByteArray().size > 65_536) {
            require(skip < request.history.size)
            body = payload(++skip)
        }
        return client.preparePost(endpoint) {
            bearerAuth(token)
            header("X-Firebase-AppCheck", proof)
            contentType(ContentType.Application.Json)
            accept(ContentType.Text.EventStream)
            setBody(body)
        }.execute { response ->
            if (response.status.value == 402) throw companion.core.DailyLimitReached()
            if (!response.status.isSuccess()) throw ChatHttpException(response.status.value)
            check(response.contentType()?.match(ContentType.Text.EventStream) == true)
            onAccepted()
            readStream(request, response.bodyAsChannel(), onDelta)
        }
    }

    private suspend fun readStream(request: Request, channel: ByteReadChannel, onDelta: (String) -> Unit): Turn {
        val answer = ReplyStream(onDelta)
        var stopped = false
        while (true) {
            val line = channel.readUTF8Line(65536) ?: error("Incomplete chat stream")
            if (!line.startsWith("data:")) continue
            val data = line.removePrefix("data:").trim()
            if (data == "[DONE]") {
                check(stopped) { "Incomplete reply" }
                return answer.finish(request)
            }
            val event = Json.parseToJsonElement(data).jsonObject
            check("error" !in event)
            val choice = event.getValue("choices").jsonArray.firstOrNull()?.jsonObject ?: continue
            val delta = choice["delta"]?.jsonObject
            check(delta?.get("refusal")?.jsonPrimitive?.contentOrNull == null)
            delta?.get("content")?.jsonPrimitive?.contentOrNull?.let(answer::append)
            choice["finish_reason"]?.jsonPrimitive?.contentOrNull?.let {
                check(it == "stop") { "Reply interrupted" }
                stopped = true
            }
        }
    }
}

// The schema puts reply first. Decode complete JSON string fragments only.
// If the provider reorders keys, wait for the full object rather than exposing metadata.
private val replyStart = Regex("""^\s*\{\s*"reply"\s*:\s*""" + '"')

private class ReplyStream(private val onDelta: (String) -> Unit) {
    private val raw = StringBuilder()
    private val sent = StringBuilder()
    private var cursor = -1
    private var closed = false

    fun append(chunk: String) {
        check(raw.length + chunk.length <= 65536)
        raw.append(chunk)
        if (closed) return
        if (cursor < 0) cursor = replyStart.find(raw)?.value?.length ?: return
        var end = cursor
        while (end < raw.length) {
            when (raw[end]) {
                '"' -> { closed = true; break }
                '\\' -> {
                    if (end + 1 == raw.length) break
                    val width = if (raw[end + 1] == 'u') 6 else 2
                    if (end + width > raw.length) break
                    end += width
                }
                else -> end++
            }
        }
        if (end == cursor) return
        val text = Json.decodeFromString<String>("\"" + raw.substring(cursor, end) + "\"")
        if (text.lastOrNull()?.isHighSurrogate() == true) return
        check(sent.length + text.length <= 6000)
        cursor = end
        sent.append(text)
        onDelta(text)
    }

    fun finish(request: Request): Turn {
        val result = Json.parseToJsonElement(raw.toString()).jsonObject
        val reply = checkNotNull(result.string("reply"))
        check(reply.isNotBlank() && reply.length <= 6000 && reply.startsWith(sent.toString()))
        val expression = ReplyExpression.entries.firstOrNull {
            it.name.equals(result.string("expression"), ignoreCase = true)
        } ?: ReplyExpression.NOD
        val memory = (result["memory"] as? JsonObject)?.let {
            if (!request.memoryEnabled || request.touch != null) return@let null
            MemoryCandidate(it.string("fact") ?: return@let null, it.string("evidence") ?: return@let null)
        }
        if (reply.length > sent.length) onDelta(reply.substring(sent.length))
        val motion = ReplyMotion.entries.firstOrNull { it.name.equals(result.string("motion"), ignoreCase = true) }
        val topics = (result["topics"] as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonPrimitive)?.takeIf { value -> value.isString }?.content?.trim() }
            .filter { it.length in 1..40 && it.none(Char::isISOControl) }
            .distinct().take(3)
        return Turn(request.input, reply, expression, memory, motion, topics)
    }

    private fun JsonObject.string(key: String) = (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content
}
