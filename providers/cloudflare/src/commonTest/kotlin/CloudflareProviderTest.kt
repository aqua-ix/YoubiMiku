package companion.cloudflare

import companion.core.Request
import companion.core.Turn
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.*
import io.ktor.http.*
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import kotlin.test.*

class CloudflareProviderTest {
    private val request = Request("miku", emptyList(), "元気？")
    private fun event(value: String) = """data: {"choices":[{"delta":{"content":${JsonPrimitive(value)}},"finish_reason":null}]}"""
    private val chunk = event("""{"reply":"はい","expression":"nod","memory":null}""")
    private val stop = """data: {"choices":[{"delta":{},"finish_reason":"stop"}]}"""

    private suspend fun read(body: String, status: HttpStatusCode = HttpStatusCode.OK,
                             onDelta: (String) -> Unit = {}): String {
        val client = HttpClient(MockEngine {
            assertEquals("Bearer user", it.headers[HttpHeaders.Authorization])
            assertEquals("proof", it.headers["X-Firebase-AppCheck"])
            respond(body, status, headersOf(HttpHeaders.ContentType, "text/event-stream"))
        })
        try {
            return CloudflareProvider(client, "https://example.org/v1/chat", { "proof" }) { "user" }
                .reply(request, onDelta)
        } finally {
            client.close()
        }
    }

    @Test fun touchPayloadOmitsSyntheticInput() = runTest {
        val client = HttpClient(MockEngine {
            val payload = it.body.toByteArray().decodeToString()
            assertFalse(payload.contains("\"input\""))
            assertTrue(payload.contains("\"touch\":\"tap_arm\""))
            respond("$chunk\n\n$stop\n\ndata: [DONE]\n\n", headers = headersOf(HttpHeaders.ContentType, "text/event-stream"))
        })
        try {
            CloudflareProvider(client, "https://example.org/v1/chat", { "proof" }) { "user" }
                .reply(request.copy(touch = "tap_arm"))
        } finally { client.close() }
    }

    @Test fun trimsOldestHistoryByEncodedBytes() = runTest {
        val history = (1..6).map { Turn("turn-$it", "あ".repeat(4000)) }
        val client = HttpClient(MockEngine {
            val bytes = it.body.toByteArray()
            assertTrue(bytes.size <= 65_536)
            assertFalse(bytes.decodeToString().contains("turn-1"))
            assertTrue(bytes.decodeToString().contains("turn-6"))
            respond("$chunk\n\n$stop\n\ndata: [DONE]\n\n", headers = headersOf(HttpHeaders.ContentType, "text/event-stream"))
        })
        try {
            CloudflareProvider(client, "https://example.org/v1/chat", { "proof" }) { "user" }
                .reply(request.copy(history = history))
        } finally {
            client.close()
        }
    }

    @Test fun deliversDeltasBeforeCompletion() = runTest {
        val parts = mutableListOf<String>()
        val a = event("""{"reply":"はい""")
        val b = event("""はい","expression":"nod","memory":null}""")
        val reply = read("$a\n\n$b\n\n$stop\n\ndata: [DONE]\n\n") { parts.add(it) }
        assertEquals(listOf("はい", "はい"), parts)
        assertEquals("はいはい", reply)
    }

    @Test fun splitEscapesAndMetadataNeverLeakIntoText() = runTest {
        val parts = mutableListOf<String>()
        val json = """{"reply":"a\"b\n\u732b","expression":"curious","motion":"wave","topics":[" 猫の話をしよう ","","猫の話をしよう",null,3,"好きな動物は？"],"memory":{"fact":"猫好き","evidence":"猫が好き"}}"""
        val client = HttpClient(MockEngine {
            assertTrue(it.body.toByteArray().decodeToString().contains("\"memoryEnabled\":true"))
            val data = json.map { event(it.toString()) }.joinToString("\n\n")
            respond("$data\n\n$stop\n\ndata: [DONE]\n\n", headers = headersOf(HttpHeaders.ContentType, "text/event-stream"))
        })
        try {
            val turn = CloudflareProvider(client, "https://example.org/v1/chat", { "proof" }) { "user" }
                .respond(request.copy(input = "猫が好き", memoryEnabled = true)) { parts.add(it) }
            assertEquals("CURIOUS", turn.expression.name)
            assertEquals("WAVE", turn.motion?.name)
            assertEquals(listOf("猫の話をしよう", "好きな動物は？"), turn.topics)
            assertEquals("a\"b\n猫", turn.reply)
            assertEquals(turn.reply, parts.joinToString(""))
            assertEquals("猫好き", turn.memory?.fact)
            assertEquals("猫が好き", turn.memory?.evidence)
        } finally { client.close() }
    }

    @Test fun rejectsPartialReplies() = runTest {
        assertFailsWith<IllegalStateException> { read("$chunk\n\n") }
        assertFailsWith<IllegalStateException> { read("$chunk\n\ndata: [DONE]\n\n") }
    }

    @Test fun exposesRateLimit() = runTest {
        val error = assertFailsWith<ChatHttpException> { read("", HttpStatusCode.TooManyRequests) }
        assertEquals(429, error.status)
    }
}
