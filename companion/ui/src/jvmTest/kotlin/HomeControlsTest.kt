import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import companion.core.CharacterProfile
import companion.ui.*
import kotlinx.coroutines.*
import kotlin.test.*

class HomeControlsTest {
    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    @Test fun historyOpensFromNameRowAndCompactComposer() {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val session = Session(CharacterProfile("demo", "Hello"), demoProvider, DemoStore(), scope)
        try {
            for ((width, height) in listOf(390 to 844, 320 to 640, 360 to 340)) {
                var destination = ""
                val draft = androidx.compose.runtime.mutableStateOf("draft")
                val scene = ImageComposeScene(width, height, Density(1f)) {
                    CompanionTheme(false) {
                        Lobby(session, {}, {}, draft, {}) { destination = it }
                    }
                }
                try {
                    repeat(2) { scene.render().close() }
                    val position = if (height < 460) Offset(40f, height - 44f)
                        else Offset(width - 52f, height - 152f)
                    for (type in listOf(PointerEventType.Press, PointerEventType.Release)) {
                        scene.sendPointerEvent(type, position)
                    }
                    repeat(2) { scene.render().close() }
                    assertEquals("history", destination, "${width}x$height")
                    assertEquals("draft", draft.value)
                } finally { scene.close() }
            }
        } finally { scope.cancel() }
    }
}
