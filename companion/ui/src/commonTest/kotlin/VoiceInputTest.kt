package companion.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class VoiceInputTest {
    @Test fun preservesTypedDraftAndLimitsRecognizedText() {
        assertEquals("こんにちは", appendTranscript("", " こんにちは "))
        assertEquals("今日は 晴れ", appendTranscript("今日は", "晴れ"))
        assertEquals("Hello world", appendTranscript("Hello ", "world"))
        assertEquals("Hello", appendTranscript("Hello", " "))
        assertEquals("a".repeat(1998) + " ", appendTranscript("a".repeat(1998), "🎤"))
    }
}
