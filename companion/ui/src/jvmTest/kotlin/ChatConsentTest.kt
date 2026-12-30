package companion.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import kotlin.test.*

@OptIn(ExperimentalComposeUiApi::class)
class ChatConsentTest {
    @Test fun choosingATopicSendsOnlyThatSuggestion() {
        val events = mutableListOf<String>()
        val scene = ImageComposeScene(320, 520, Density(1f)) {
            CompanionTheme(true) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    TopicPicker("リン", null, listOf("映画", "音楽"), { events.add("close") }) { events.add(it) }
                }
            }
        }
        try {
            repeat(3) { scene.render().close() }
            for (type in listOf(PointerEventType.Press, PointerEventType.Release)) {
                scene.sendPointerEvent(type, Offset(160f, 215f))
            }
            assertEquals(listOf("音楽"), events)
        } finally { scene.close() }
    }

    @Test fun readingPolicyAndGoingBackNeverGrantConsent() {
        val events = mutableListOf<String>()
        val policy = PrivacyPolicy("プライバシーポリシー") { events.add("open") }
        val scene = ImageComposeScene(320, 520, Density(1f)) {
            CompositionLocalProvider(LocalPrivacyPolicy provides policy) {
                CompanionTheme(true) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                        ChatConsent("初音ミク", null, { events.add("back") }, { events.add("accept") })
                    }
                }
            }
        }
        try {
            fun tap(y: Float) {
                repeat(3) { scene.render().close() }
                for (type in listOf(PointerEventType.Press, PointerEventType.Release)) {
                    scene.sendPointerEvent(type, Offset(160f, y))
                }
            }
            tap(362f)
            tap(488f)
            assertEquals(listOf("open", "back"), events)
            tap(438f)
            assertEquals("accept", events.last())
        } finally { scene.close() }
    }
}
