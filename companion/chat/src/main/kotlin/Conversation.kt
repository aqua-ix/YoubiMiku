package companion.chat

import companion.core.Message
import companion.core.Role
import companion.memory.recentContext

fun interface ReplyProvider {
    fun reply(history: List<Message>, input: String): String
}

/** Synchronous adapter for local providers. */
class Conversation(private val provider: ReplyProvider) {
    fun send(messages: List<Message>, input: String): List<Message> {
        val text = input.trim()
        if (text.isEmpty()) return messages
        val context = recentContext(messages.asReversed(), maxMessages = 12, maxChars = 2000)
        return messages + Message(Role.USER, text) + Message(Role.ASSISTANT, provider.reply(context, text))
    }
}
