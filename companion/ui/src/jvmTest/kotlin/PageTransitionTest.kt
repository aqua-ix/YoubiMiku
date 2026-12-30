package companion.ui

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import kotlin.test.*

class PageTransitionTest {
    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    @Test fun backReturnsToActualCaller() = java.awt.EventQueue.invokeAndWait {
        lateinit var stack: PageStack
        val scene = ImageComposeScene(360, 640, Density(1f)) {
            stack = localPages()
            stack.render { assertTrue(it in pages) }
        }
        var time = 0L
        fun render() {
            time += 16_000_000L
            scene.render(time).close()
        }
        try {
            render()
            for (path in listOf(
                listOf("settings", "about", "oss"), listOf("settings", "picker"),
                listOf(displayPage, timerPage, "expanded"), listOf(timerPage), listOf("history")
            )) {
                for (page in path) {
                    stack.open(page)
                    render()
                    assertEquals(page, stack.current)
                }
                for (page in (listOf("home") + path.dropLast(1)).asReversed()) {
                    stack.back()
                    render()
                    assertEquals(page, stack.current)
                }
            }
        } finally {
            scene.close()
        }
    }
}
