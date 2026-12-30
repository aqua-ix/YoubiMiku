import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import companion.core.CharacterProfile
import companion.ui.*
import kotlin.test.*
import kotlinx.coroutines.*

class CharacterPickerTest {
    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    @Test fun previewRequiresConfirmation() {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val current = CharacterProfile("one", "Hello")
        val other = CharacterProfile("two", "Hi")
        val session = Session(current, demoProvider, DemoStore(), scope)
        var selected: CharacterProfile? = null
        val scene = ImageComposeScene(390, 844, Density(1f)) {
            CompanionTheme(false) {
                CharacterPicker(session, listOf(current, other), emptyMap(), { fail("Unexpected close") }) {
                    selected = it
                }
            }
        }
        fun tap(y: Float) {
            for (type in listOf(PointerEventType.Press, PointerEventType.Release)) {
                scene.sendPointerEvent(type, Offset(155f, y))
            }
            repeat(3) { scene.render().close() }
        }
        try {
            scene.render().close()
            tap(315f)
            assertNull(selected)
            tap(800f)
            assertEquals(other, selected)
        } finally {
            scene.close()
            scope.cancel()
        }
    }

    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    @Test fun pickerUnlocksAtLevelThreeInBothHomeLayouts() {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val current = CharacterProfile("one", "Hello")
        val session = Session(current, demoProvider, DemoStore(), scope)
        try {
            for (points in listOf(209, 210)) for ((height, y) in listOf(400 to 40f, 844 to 690f)) {
                session.syncChallenge("demo", points, 0, false, false, false)
                var opened = ""
                val pages = PageStack("home", { opened = it }, {}) { it("home") }
                val scene = ImageComposeScene(390, height, Density(1f)) {
                    CompanionTheme(false) {
                        CompanionScreen(session, characters = listOf(current, CharacterProfile("two", "Hi")), navigation = pages)
                    }
                }
                try {
                    repeat(3) { scene.render().close() }
                    for (type in listOf(PointerEventType.Press, PointerEventType.Release)) {
                        scene.sendPointerEvent(type, Offset(40f, y))
                    }
                    scene.render().close()
                    assertEquals(if (points >= 210) "picker" else "", opened, "Home height $height")
                } finally {
                    scene.close()
                }
            }
        } finally {
            scope.cancel()
        }
    }
}
