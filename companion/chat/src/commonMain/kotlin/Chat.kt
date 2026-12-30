package companion.chat

import companion.core.CharacterProfile
import companion.core.ConversationProvider
import companion.core.Request
import companion.core.Turn

/** One session per character. Only completed exchanges enter the next request. */
class Chat(
    val character: CharacterProfile,
    private val provider: ConversationProvider,
    private val historyLimit: Int = 6,
) {
    init { require(historyLimit >= 0) }

    suspend fun send(previous: List<Turn>, input: String, memories: List<String> = emptyList(), touch: String? = null,
                     memoryEnabled: Boolean = false, topic: Boolean = false, onAccepted: () -> Unit = {}, onDelta: (String) -> Unit = {}): Turn {
        val text = input.trim()
        require(text.isNotEmpty())
        val request = Request(character.id, previous.takeLast(historyLimit), text, memories, touch, memoryEnabled && touch == null, topic && touch == null)
        return provider.respond(request, onAccepted, onDelta)
    }
}
