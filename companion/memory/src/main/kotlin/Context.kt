package companion.memory

import companion.core.Message

/** Input is newest first, excluding the current turn. Output is chronological. */
fun recentContext(newestFirst: List<Message>, maxMessages: Int, maxChars: Int): List<Message> {
    if (maxMessages <= 0 || maxChars <= 0) return emptyList()
    var remaining = maxChars
    val selected = mutableListOf<Message>()
    for (message in newestFirst.take(maxMessages)) {
        if (message.text.isBlank()) continue
        if (message.text.length > remaining) break
        remaining -= message.text.length
        selected.add(message)
    }
    return selected.asReversed()
}
