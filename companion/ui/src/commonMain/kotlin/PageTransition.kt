package companion.ui

import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder

internal val pages = listOf(
    "home", "settings", "nickname", "notifications", "privacy", "data", "memory", "appearance", "about", "oss",
    "history", "picker", displayPage, timerPage, "expanded",
)

class PageStack internal constructor(
    val current: String,
    val open: (String) -> Unit,
    val back: () -> Unit,
    val render: @Composable (@Composable (String) -> Unit) -> Unit,
)

@Composable
internal fun localPages(): PageStack {
    var history by rememberSaveable { mutableStateOf(listOf("home")) }
    val holder = rememberSaveableStateHolder()
    return PageStack(history.last(), { if (it != history.last()) history += it }, {
        if (history.size > 1) history = history.dropLast(1)
    }) { content ->
        val page = history.last()
        holder.SaveableStateProvider(page) { content(page) }
    }
}
