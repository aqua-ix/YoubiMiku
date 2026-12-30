package companion.ui

import companion.core.MemoryCandidate

// Defense in depth for sensitive data and explicit requests not to remember.
private val excluded = Regex(
    """[0-9０-９@＠:/]|秘密|住所|電話|パスワード|本名|暗証|メール|病気|持病|口座|カード|内緒|覚えない|覚えず|記憶しなくて|保存しなくて|覚えなくて|記憶しない|保存しない|忘れて|記録しない|do not remember|don[’']t remember|password|secret|address|phone|email""",
    RegexOption.IGNORE_CASE
)

internal fun Preferences.learn(input: String, candidate: MemoryCandidate?): Preferences {
    if (!remember || candidate == null || excluded.containsMatchIn(input)) return this
    val fact = candidate.fact.trim()
    val source = candidate.evidence.trim()
    if (input.substringAfter(source).trimStart().firstOrNull() in listOf('?', '？')) return this
    if (source.isEmpty() || source !in input || fact.length !in 2..64 ||
        (fact + source).any { it.isISOControl() || it == '?' || it == '？' } || excluded.containsMatchIn(fact)) return this
    val recent = (notes.filterNot { it.equals(fact, ignoreCase = true) } + fact).takeLast(7)
    return if (recent == notes) this else copy(notes = recent)
}
