package companion.core

data class CharacterProfile(val id: String, val greeting: String, val displayName: String = id)

enum class ReplyExpression { DELIGHT, SHY, CURIOUS, CONCERN, LISTEN, NOD }

enum class ReplyMotion { WAVE, NOD, CURIOUS, CHEER, LISTEN, SHY, GLANCE, STRETCH, BOW, WELCOME, LOOKUP, BREATHE }

data class MemoryCandidate(val fact: String, val evidence: String)

data class Turn(
    val input: String,
    val reply: String,
    val expression: ReplyExpression = ReplyExpression.NOD,
    val memory: MemoryCandidate? = null,
    val motion: ReplyMotion? = null,
    val topics: List<String> = emptyList(),
) {
    init {
        require(input.isNotBlank() && reply.isNotBlank())
    }
}

data class Request(
    val characterId: String,
    val history: List<Turn>,
    val input: String,
    val memories: List<String> = emptyList(),
    val touch: String? = null,
    val memoryEnabled: Boolean = false,
    val topic: Boolean = false,
)

fun interface ConversationProvider {
    suspend fun reply(request: Request): String
    suspend fun reply(request: Request, onDelta: (String) -> Unit): String =
        reply(request).also(onDelta)

    suspend fun respond(request: Request, onDelta: (String) -> Unit): Turn =
        Turn(request.input, reply(request, onDelta))

    suspend fun respond(request: Request, onAccepted: () -> Unit, onDelta: (String) -> Unit): Turn {
        onAccepted()
        return respond(request, onDelta)
    }
}

class DailyLimitReached : Exception()
