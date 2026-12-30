package companion.ui

import companion.core.CharacterProfile
import companion.progress.Goal
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.dp

internal val ink = Color(0xff17274b)
private val mint = Color(0xff50ffdf)
private val LocalAccent = staticCompositionLocalOf { mint }
internal val characterAccent: Color @Composable get() = LocalAccent.current
internal val portraitBackground: Color @Composable get() = lerp(Color.White, characterAccent, .14f)
internal val characterShade: Color @Composable get() = lerp(ink, characterAccent, .28f)

@Composable
fun CompanionTheme(dark: Boolean = isSystemInDarkTheme(), accentColor: Color? = null, content: @Composable () -> Unit) {
    val accent = accentColor ?: mint
    val base = Color(0xff0d1420)
    val strong = lerp(Color.Black, accent, .40f)
    val colors = if (dark) darkColorScheme(
        primary = accent, onPrimary = ink,
        background = lerp(base, accent, .055f), surface = lerp(base, accent, .09f),
        surfaceContainer = lerp(base, accent, .10f), surfaceContainerHighest = lerp(base, accent, .17f),
        primaryContainer = lerp(base, accent, .23f), onPrimaryContainer = Color.White,
    ) else lightColorScheme(
        primary = strong, onPrimary = Color.White,
        background = lerp(Color.White, accent, .065f), surface = Color.White,
        surfaceContainer = lerp(Color.White, accent, .09f), surfaceContainerHighest = lerp(Color.White, accent, .20f),
        primaryContainer = lerp(Color.White, accent, .33f), onPrimaryContainer = ink,
    )
    CompositionLocalProvider(LocalAccent provides accent) { MaterialTheme(colorScheme = colors, content = content) }
}

internal val gold = Color(0xffffe655)

@Composable
fun CompanionScreen(
    session: Session,
    characters: List<CharacterProfile> = emptyList(),
    selectCharacter: (CharacterProfile) -> Unit = {},
    badges: Map<String, CharacterBadge> = emptyMap(),
    navigation: PageStack = localPages(),
    appearance: (@Composable () -> Unit)? = null,
    about: (@Composable (String, (String) -> Unit, () -> Unit) -> Unit)? = null,
    clock: () -> Long = ::monotonicMillis,
    localTime: () -> String = { "" },
    immersive: @Composable () -> Unit = {},
    displayControls: @Composable () -> Unit = {},
    onFocusFinished: () -> Unit = {},
    focusControls: @Composable (Boolean) -> Unit = {},
    voiceInput: @Composable ((String) -> Unit) -> Unit = {},
    avatar: @Composable () -> Unit = { Text("♪") },
) {
    val t = LocalStrings.current
    val colors = MaterialTheme.colorScheme
    val draft = remember(session) { mutableStateOf("") }
    val page = navigation.current
    val open = navigation.open
    val back = navigation.back
    val choose: (() -> Unit)? = if (characters.size > 1 && session.canSwitchCharacter) ({ open("picker") }) else null
    var fromDisplay by rememberSaveable { mutableStateOf(false) }
    val focus = rememberSaveable(stateSaver = Focus.saver) { mutableStateOf(Focus()) }
    LaunchedEffect(session, page == displayPage, session.displayMinutes, session.today) {
        if (page == displayPage) {
            session.timerEvent(Goal.DISPLAY, true)
            kotlinx.coroutines.delay(session.displayMinutes * 60_000L)
            session.timerEvent(Goal.DISPLAY, false)
        }
    }
    val notifyFinished by rememberUpdatedState(onFocusFinished)
    LaunchedEffect(session, focus.value.end, session.focusMinutes, session.today) {
        val timer = focus.value
        if (timer.end > 0) {
            if (timer.minutes >= session.focusMinutes) session.timerEvent(Goal.FOCUS, true)
            kotlinx.coroutines.delay(timer.left(clock()))
            if (focus.finishIfDue(timer, clock())) {
                session.timerEvent(Goal.FOCUS, false, eligible = timer.minutes >= session.focusMinutes)
                notifyFinished()
            }
        }
    }
    when (page) {
        displayPage -> displayControls()
        "expanded" -> immersive()
    }
    CompositionLocalProvider(LocalUnlocks provides session.unlocks) {
        navigation.render { route ->
            when (route) {
                "picker" -> if (choose == null) LaunchedEffect(Unit) { back() } else CharacterPicker(session, characters, badges, back) { back(); selectCharacter(it) }
                displayPage -> DisplayScreen(avatar, localTime, back) { fromDisplay = true; open(timerPage) }
                else -> Box(Modifier.fillMaxSize().background(ink), contentAlignment = Alignment.Center) {
                    Box(Modifier.widthIn(max = 680.dp).fillMaxSize().background(colors.background).navigationBarsPadding().imePadding()) {
                        when (route) {
                            "home" -> Lobby(session, avatar, choose, draft, voiceInput, badges[session.profile.id]) { fromDisplay = false; open(it) }
                            timerPage, "expanded" -> FocusScreen(
                                focus, avatar, if (fromDisplay) t.fullscreen else t.home, clock, route == "expanded",
                                { if (route == timerPage) open("expanded") else back() },
                                { if (route == page) focusControls(it) }, back
                            )
                            "history" -> History(session, badges[session.profile.id], back)
                            "about", "oss" -> about?.invoke(route, open, back)
                            else -> Settings(session, characters, badges[session.profile.id], choose, route, back, open, appearance,
                                about?.let { entry -> { entry(route, open, back) } })
                        }
                    }
                }
            }
        }
    }
}
