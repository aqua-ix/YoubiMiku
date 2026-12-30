import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.window.*
import androidx.compose.material3.Surface
import companion.core.CharacterProfile
import companion.ui.*

fun main() = application {
    Window(onCloseRequest = ::exitApplication, title = "CompanionKit") {
        val scope = rememberCoroutineScope()
        val session = remember {
            Session(CharacterProfile("ソラ","今日はどんな一日だった？"),demoProvider,DemoStore(),scope,true)
        }
        CompanionTheme { Surface { CompanionScreen(session, localTime = { java.text.SimpleDateFormat("HH:mm").format(java.util.Date()) }) { SkyPortrait() } } }
    }
}

@Composable
fun SkyPortrait() {
    val bitmap = remember {
        val bytes = checkNotNull(Session::class.java.getResourceAsStream("/drawable-nodpi/sora.png")).use { it.readBytes() }
        org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap()
    }
    androidx.compose.foundation.Image(bitmap,null,androidx.compose.ui.Modifier.fillMaxSize(),
        contentScale = androidx.compose.ui.layout.ContentScale.Crop)
}
