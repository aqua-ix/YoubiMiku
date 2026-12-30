package companion.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import companion.core.CharacterProfile
import kotlin.test.*

@OptIn(ExperimentalComposeUiApi::class)
class WelcomeTutorialTest {
    @Test fun nextFinishAndSkip() {
        for (strings in listOf(JapaneseStrings, EnglishStrings)) {
            var page by mutableIntStateOf(0)
            var exits = 0
            var requests = 0
            val offer = TutorialOffer(TutorialStep("通知", "19:00"), "通知を受け取る") { requests++ }
            val cast = listOf("Miku", "Rin", "Len").map { CharacterProfile(it, "") }
            val scene = ImageComposeScene(300, 540, Density(1f)) {
                CompositionLocalProvider(LocalStrings provides strings) {
                    CompanionTheme(true) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                            TutorialCard(cast, emptyMap(), page, { page++ }, { exits++ }, offer)
                        }
                    }
                }
            }
            fun tap(x: Float) {
                repeat(3) { scene.render().close() }
                for (type in listOf(PointerEventType.Press, PointerEventType.Release)) {
                    scene.sendPointerEvent(type, Offset(x, 496f))
                }
                repeat(3) { scene.render().close() }
            }
            try {
                tap(55f)
                assertEquals(1, exits)
                assertEquals(0, page)
                strings.tutorial.indices.forEach { index ->
                    tap(210f)
                    assertEquals(index + 1, page)
                    assertEquals(1, exits)
                }
                assertEquals(0, requests)
                tap(55f)
                assertEquals(2, exits)
                assertEquals(0, requests)
                tap(210f)
                assertEquals(3, exits)
                assertEquals(1, requests)
            } finally { scene.close() }
        }
    }
}
