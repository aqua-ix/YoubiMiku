package companion.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

internal val LocalHomePortrait = staticCompositionLocalOf { false }

@Composable
internal fun Lobby(s: Session, art: @Composable () -> Unit, choose: (() -> Unit)?, draftState: MutableState<String>, voiceInput: @Composable ((String) -> Unit) -> Unit, badge: CharacterBadge? = null, navigate: (String) -> Unit) {
    val t = LocalStrings.current
    val bond = s.bond
    val comments = badge?.levelComments?.invoke().orEmpty()
    var levelMessage by remember(s) { mutableStateOf<String?>(null) }
    val fallback = remember { mutableStateOf<FallbackActions?>(null) }
    val progress by animateFloatAsState(bond.fraction)
    var mission by remember { mutableStateOf(false) }
    var bondDetails by remember { mutableStateOf(false) }
    val blocked = s.busy || s.error != null || mission || bondDetails
    var draft by draftState
    var consent by rememberSaveable { mutableStateOf(false) }
    var showTopics by remember(s, s.topics) { mutableStateOf(false) }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val busy = s.pending.isNotEmpty()
    fun submit(text: String, topic: Boolean = false) {
        if (!s.canTalk || busy || text.isBlank() || s.clearing) return
        focus.clearFocus()
        if (s.remainingChats == 0 || s.exhausted) {
            bondDetails = true
            return
        }
        draft = ""
        s.send(text, topic)
    }
    LaunchedEffect(s.exhausted) { if (s.exhausted) { mission = false; bondDetails = true } }
    LaunchedEffect(s.failedInput) {
        if (draft.isEmpty() && s.failedInput.isNotEmpty()) draft = s.failedInput
    }
    val goals = s.dailyGoals
    val count = goals.count { it in s.challenge.completed }
    BoxWithConstraints(Modifier.fillMaxSize().background(portraitBackground)) {
        val compact = maxHeight < 460.dp
        LaunchedEffect(s, bond.level, blocked, compact) {
            if (!blocked && !compact) {
                levelMessage = s.takeLevelMessage(comments) ?: return@LaunchedEffect
                try {
                    kotlinx.coroutines.delay(5000)
                } finally {
                    levelMessage = null
                }
            }
        }
        Box(Modifier.fillMaxWidth().fillMaxHeight(if (compact) 1f else .86f)) {
            CompositionLocalProvider(LocalHomePortrait provides !compact, LocalFallback provides fallback) {
                InteractiveAvatar(s, art)
            }
        }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            0f to when {
                bond.level >= 30 -> Color(0xff6846a6).copy(.65f)
                bond.level >= 5 -> characterShade.copy(.55f)
                else -> ink.copy(.35f)
            }, .2f to Color.Transparent, .51f to Color.Transparent, .9f to ink)))
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(16.dp)) {
            if (compact && choose != null) {
                Surface(onClick = choose, color = characterAccent, shape = CircleShape, modifier = Modifier.size(48.dp)) {
                    Box(contentAlignment = Alignment.Center) { HomeIcon(HomeAction.Switch) }
                }
            }
            if (!compact) Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).padding(end = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(onClick = { bondDetails = true }, modifier = Modifier.weight(1f, fill = false), shape = RoundedCornerShape(26.dp),color = ink.copy(.94f),border = BorderStroke(1.dp,Color.White.copy(.7f))) {
                        Row(Modifier.padding(start = 5.dp,end = 15.dp,top = 5.dp,bottom = 5.dp),verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(42.dp).background(characterAccent,CircleShape),contentAlignment = Alignment.Center) {
                                Text("Lv.${bond.level}", fontWeight = FontWeight.Black,fontSize = 13.sp,color = ink)
                            }
                            Spacer(Modifier.width(9.dp))
                            Column(Modifier.weight(1f, fill = false)) {
                                Text(t.bond(if (bond.maxed) "MAX" else "${bond.progress}/${bond.required}"),color = Color.White,fontSize = 11.sp,fontWeight = FontWeight.Bold)
                                Box(Modifier.width(98.dp).height(6.dp).background(Color(0xff455982),CircleShape)) {
                                    Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(characterAccent,CircleShape))
                                }
                            }
                        }
                    }
                    Surface(onClick = { mission = true }, shape = RoundedCornerShape(18.dp, 6.dp, 18.dp, 6.dp),
                        color = gold, modifier = Modifier.heightIn(min = 52.dp)) {
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Text(t.challengeShort, fontWeight = FontWeight.Black, color = ink, fontSize = 11.sp, lineHeight = 16.sp)
                            Text(if (count == goals.size) t.done else "$count / ${goals.size}", color = ink, fontWeight = FontWeight.Bold,
                                fontSize = 14.sp, lineHeight = 20.sp)
                        }
                    }
                }
                Spacer(Modifier.width(48.dp))
            }
            if (!compact) Column(Modifier.align(Alignment.End).padding(top = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                HomeButton(HomeAction.Settings) { navigate("settings") }
                HomeButton(HomeAction.Timer) { navigate(timerPage) }
            }
            Spacer(Modifier.weight(1f))
            if (!compact) {
                val message = levelMessage
                if (message != null) LevelNotice(bond.level, message)
                else fallback.value?.let { FallbackNotice(it) }
            }
            if (!compact) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Surface(modifier = if (choose == null) Modifier else Modifier.clickable(onClick = choose),
                    color = characterAccent, shape = CutCornerShape(topEnd = 16.dp)) {
                    Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(s.profile.displayName, fontSize = 18.sp, fontWeight = FontWeight.Black, color = ink)
                        if (choose != null) {
                            Spacer(Modifier.width(8.dp))
                            HomeIcon(HomeAction.Switch)
                        }
                    }
                }
                BoxWithConstraints(Modifier.weight(1f).padding(start = 6.dp, bottom = 6.dp),
                    contentAlignment = Alignment.CenterEnd) {
                    HistoryButton(t.history, Modifier.width(94.dp), compact = maxWidth < 80.dp) { navigate("history") }
                    if (s.offline && maxWidth >= 180.dp) Text(t.offline, Modifier.align(Alignment.CenterStart),
                        maxLines = 1, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
            val reply = s.homeMessage
            val scroll = rememberScrollState()
            LaunchedEffect(reply) { scroll.scrollTo(if (s.busy) scroll.maxValue else 0) }
            Surface(Modifier.fillMaxWidth(), color = Color.White.copy(.96f),
                shape = RoundedCornerShape(if (compact) 20.dp else 0.dp,20.dp,20.dp,20.dp)) {
                if (s.thinking) ThinkingDots() else Text(reply, Modifier.heightIn(max = if (compact) 70.dp else 140.dp)
                    .verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 10.dp),
                    color = ink, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 23.sp)
            }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (compact) HistoryButton(t.history, Modifier.width(50.dp), compact = true) { navigate("history") }
                if (!s.canTalk) {
                    Button(onClick = { consent = true }, enabled = s.available, modifier = Modifier.weight(1f).height(54.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = gold, contentColor = ink)) {
                        Text(if (s.available) t.startChat else t.unavailable)
                    }
                } else if (busy) {
                    Text(s.pending, Modifier.weight(1f), color = Color.White, maxLines = 2)
                    TalkButton(TalkAction.Stop) { draft = s.pending; s.cancel() }
                } else Surface(Modifier.weight(1f), color = Color.White, shape = CircleShape) {
                    Row(Modifier.heightIn(min = 58.dp).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        BasicTextField(draft, { if (it.length <= 2000) draft = it },
                            Modifier.weight(1f).padding(horizontal = 12.dp), singleLine = true,
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                imeAction = androidx.compose.ui.text.input.ImeAction.Send),
                            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSend = { submit(draft) }),
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = ink),
                            decorationBox = { field -> Box {
                                if (draft.isEmpty()) Text(t.input, color = Color(0xff546783))
                                field()
                            } })
                        voiceInput { transcript ->
                            draft = appendTranscript(draft, transcript)
                        }
                        if (draft.isNotBlank()) TalkButton(TalkAction.Send) { submit(draft) }
                        else if (s.topics.isNotEmpty()) TalkButton(TalkAction.Topics) { showTopics = true }
                    }
                }
            }
        }
        if (!compact) FullscreenButton(expanded = false) { navigate(displayPage) }
    }
    if (showTopics && s.topics.isNotEmpty()) {
        val dismiss = { showTopics = false }
        androidx.compose.ui.window.Dialog(onDismissRequest = dismiss) {
            TopicPicker(s.profile.displayName, badge, s.topics, dismiss) { text ->
                dismiss()
                submit(text, topic = true)
            }
        }
    }
    if (consent) androidx.compose.ui.window.Dialog(onDismissRequest = { consent = false }) {
        ChatConsent(s.profile.displayName, badge, dismiss = { consent = false }) {
            s.setConsent(true)
            consent = false
        }
    }
    if (bondDetails) androidx.compose.ui.window.Dialog(onDismissRequest = { bondDetails = false }) {
        BondPanel(s, badge) { bondDetails = false }
    }
    if (mission) AlertDialog(onDismissRequest = { mission = false },
        title = { Text(t.mission) },
        text = { DailyPanel(s) },
        confirmButton = { TextButton(onClick = { mission = false }) { Text(t.close) } })
}

internal fun appendTranscript(draft: String, transcript: String): String {
    val words = transcript.trim()
    if (words.isEmpty()) return draft
    val separator = if (draft.isNotEmpty() && !draft.last().isWhitespace()) " " else ""
    val result = (draft + separator + words).take(2000)
    return result.dropLast(if (result.last().isHighSurrogate()) 1 else 0)
}
