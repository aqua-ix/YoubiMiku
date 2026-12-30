import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import companion.ui.*
import kotlin.test.*

class AvatarStudioTest {
    @OptIn(ExperimentalComposeUiApi::class)
    @Test fun switchDisplayModeAcrossCharacters() {
        var flat by mutableStateOf(false)
        var name by mutableStateOf("初音ミク")
        val scene = ImageComposeScene(390, 844, Density(1f)) {
            CompanionTheme(true) {
                Surface {
                    SettingsPage("キャラクター表示", "appearance", {}) {
                        Panel {
                            AvatarStudio(name, Color(0xff50ffdf), flat, true, { flat = it }) { _, modifier ->
                                Box(modifier)
                            }
                        }
                    }
                }
            }
        }
        fun tap(x: Float, y: Float) {
            for (type in listOf(PointerEventType.Press, PointerEventType.Release)) {
                scene.sendPointerEvent(type, Offset(x, y))
            }
            repeat(3) { scene.render().close() }
        }
        try {
            repeat(3) { scene.render().close() }
            assertFalse(flat)
            tap(260f, 122f)
            assertTrue(flat)
            name = "鏡音リン"
            repeat(3) { scene.render().close() }
            assertTrue(flat)
            tap(316f, 122f)
            assertFalse(flat)
        } finally { scene.close() }
    }
}
