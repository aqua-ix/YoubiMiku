import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.material3.Surface
import companion.core.CharacterProfile
import companion.ui.*
import java.io.File
import kotlin.test.*
import kotlinx.coroutines.*

class RenderTest {
    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    @Test fun renderPhone() {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val session = Session(CharacterProfile("ソラ","今日はどんな一日だった？"),demoProvider,DemoStore(),scope,true)
        for (dark in listOf(false,true)) {
            val scene = ImageComposeScene(390,844,Density(1f)) {
                CompanionTheme(dark) { Surface { CompanionScreen(session) { SkyPortrait() } } }
            }
            try {
                scene.render().close()
                scene.render().use { image ->
                    val bytes = image.encodeToData()!!.bytes
                    assertTrue(bytes.size > 3000)
                    File("build/showcase-$dark.png").writeBytes(bytes)
                }
            } finally { scene.close() }
        }
        scope.cancel()
    }
}
