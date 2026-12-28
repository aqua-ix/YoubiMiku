package com.aqua_ix.showcase

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import companion.chat.Conversation
import companion.core.Message
import companion.core.Role

class ShowcaseActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                DemoChat()
            }
        }
    }
}

class DemoModel : ViewModel() {
    private val greeting = Message(Role.ASSISTANT, "ソラだよ。今日はどんな一日だった？")
    private val chat = Conversation { history, input ->
        val last = history.lastOrNull { it.role == Role.USER }
        when {
            input == "さっきの話" -> last?.let { "「${it.text}」のことだね。続きを聞かせて。" }
                ?: "最初に今日の出来事を教えてね。"
            input == "応援して" -> "まずは小さな一歩から。今日やってみたいことは？"
            else -> "「${input.take(60)}」なんだね。どんな気持ちだった？"
        }
    }
    var messages by mutableStateOf(listOf(greeting))
        private set

    fun send(text: String) { messages = chat.send(messages, text) }
    fun reset() { messages = listOf(greeting) }
}

@Composable
private fun DemoChat(model: DemoModel = viewModel()) {
    var draft by rememberSaveable { mutableStateOf("") }
    val scroll = rememberLazyListState()
    LaunchedEffect(model.messages.size) { scroll.scrollToItem(model.messages.lastIndex) }
    Scaffold { padding ->
        Column(Modifier.padding(padding).imePadding().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("ソラ  /  オフラインデモ", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { model.reset(); draft = "" }) { Text("リセット") }
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = scroll,
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(model.messages) { message ->
                    val mine = message.role == Role.USER
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                        Surface(shape = MaterialTheme.shapes.large, color = if (mine)
                            MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant) {
                            Text(message.text, Modifier.padding(16.dp))
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (topic in listOf("応援して", "さっきの話")) {
                    SuggestionChip(onClick = { model.send(topic) }, label = { Text(topic) })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(draft, { draft = it }, Modifier.weight(1f),
                    placeholder = { Text("話しかける") }, maxLines = 3)
                TextButton(enabled = draft.isNotBlank(), onClick = {
                    model.send(draft)
                    draft = ""
                }) { Text("送信") }
            }
        }
    }
}
