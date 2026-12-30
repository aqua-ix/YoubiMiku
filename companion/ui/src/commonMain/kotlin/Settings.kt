package companion.ui

import companion.core.CharacterProfile
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*

class NotificationSetting(val title: String, val summary: String, val content: @Composable () -> Unit)
val LocalNotificationSetting = staticCompositionLocalOf<NotificationSetting?> { null }

@Composable
internal fun Settings(s: Session, characters: List<CharacterProfile>, badge: CharacterBadge?, choose: (() -> Unit)?,
                      page: String, back: () -> Unit, open: (String) -> Unit,
                      appearance: (@Composable () -> Unit)?,
                      about: (@Composable () -> Unit)?) {
    val t = LocalStrings.current
    val notifications = LocalNotificationSetting.current
    val title = when (page) {
        "notifications" -> notifications?.title ?: t.settings
        "nickname" -> t.nickname
        "privacy" -> t.privacy
        "data" -> t.manageData
        "memory" -> t.notes
        "appearance" -> t.appearance
        else -> t.settings
    }
    SettingsPage(title, page, back) {
        when {
            page == "nickname" -> Panel {
                val prefs = s.preferences
                OutlinedTextField(prefs.name, { if (it.length <= 40) s.update(prefs.copy(name = it, nameSuggestion = "")) },
                    Modifier.fillMaxWidth(), singleLine = true, label = { Text(t.nickname) })
                if (prefs.name.isBlank() && prefs.nameSuggestion.isNotBlank()) {
                    SuggestionChip(
                        onClick = { s.update(prefs.copy(name = prefs.nameSuggestion, nameSuggestion = "")) },
                        label = { Text(prefs.nameSuggestion) }
                    )
                }
                Text(t.nameHint, style = MaterialTheme.typography.bodySmall)
            }
            page == "notifications" && notifications != null -> Panel { notifications.content() }
            page == "privacy" -> Privacy(s)
            page == "data" -> DataManagement(s, characters) { open("memory") }
            page == "memory" -> MemoryList(s)
            page == "appearance" && appearance != null -> Panel { appearance() }
            else -> {
                Row(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(ink, characterShade)), RoundedCornerShape(24.dp)).padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    CharacterIcon(badge, s.profile.displayName, Modifier.size(72.dp)
                        .border(2.dp, badge?.color ?: characterAccent, CircleShape).padding(4.dp))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.profile.displayName, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Black)
                        Text(t.level(s.bond.level), color = characterAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        LinearProgressIndicator(progress = { s.bond.fraction }, color = characterAccent,
                            trackColor = Color.White.copy(.24f), modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                    }
                    if (choose != null) TextButton(onClick = choose) { Text(t.change, color = Color.White) }
                }
                Panel {
                    if (appearance != null) {
                        SettingLink("◉", t.appearance, s.profile.displayName, Color(0xffffe4b0)) { open("appearance") }
                        HorizontalDivider()
                    }
                    SettingLink("@", t.nickname, s.preferences.name.ifBlank { t.nicknameHint }, Color(0xffffddec)) { open("nickname") }
                    HorizontalDivider()
                    SettingLink("▤", t.manageData, t.dataHint, Color(0xffd6e8f6)) { open("data") }
                    notifications?.let { setting ->
                        HorizontalDivider()
                        SettingLink("◷", setting.title, setting.summary, Color(0xffc5f4df)) { open("notifications") }
                    }
                    val policy = LocalPrivacyPolicy.current
                    if (policy != null || (!s.offline && s.available)) {
                        HorizontalDivider()
                        val subtitle = when {
                            s.offline || !s.available -> policy?.label.orEmpty()
                            s.preferences.consent -> t.allowed
                            else -> t.notAllowed
                        }
                        SettingLink("◇", t.privacy, subtitle, Color(0xffdcdcff)) { open("privacy") }
                    }
                    if (about != null) {
                        HorizontalDivider()
                        about()
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsPage(title: String, page: String, back: () -> Unit, scrollable: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val t = LocalStrings.current
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp)) {
        Row(Modifier.padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = back) { Text(t.back) }
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
        }
        key(page) {
            val scroll = if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier
            Column(Modifier.weight(1f).then(scroll).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                content()
            }
        }
    }
}

@Composable
fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(.14f))) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
fun ExternalSettingLink(label: String, action: () -> Unit) {
    SettingLink("↗", label, "", Color(0xffbff6ea), action)
}

@Composable
fun SettingLink(symbol: String, label: String, detail: String, accent: Color, action: () -> Unit) {
    Surface(onClick = action, shape = RoundedCornerShape(14.dp), color = Color.Transparent) {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(42.dp).background(accent, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                Text(symbol, color = ink, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
            Column(Modifier.weight(1f)) {
                Text(label, fontWeight = FontWeight.Bold)
                if (detail.isNotEmpty()) Text(detail, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
            }
            Text("›", fontSize = 24.sp)
        }
    }
}

@Composable
private fun Privacy(s: Session) {
    val t = LocalStrings.current
    LocalPrivacyPolicy.current?.let { policy ->
        Panel { ExternalSettingLink(policy.label, policy.open) }
    }
    if (s.offline || !s.available) return
    val granted = s.preferences.consent
    Panel {
        Text(t.sharing, fontWeight = FontWeight.Bold)
        Text(if (granted) t.allowed else t.notAllowed, color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelLarge)
        HorizontalDivider()
        if (granted) {
            OutlinedButton(onClick = { s.setConsent(false) }, modifier = Modifier.fillMaxWidth()) {
                Text(t.withdraw)
            }
        } else {
            Text(t.consentInfo, style = MaterialTheme.typography.bodyMedium)
            Button(onClick = { s.setConsent(true) }, modifier = Modifier.fillMaxWidth()) {
                Text(t.grant)
            }
        }
    }
}

private data class DeleteTarget(val label: String, val value: String? = null)

@Composable
private fun DataManagement(s: Session, characters: List<CharacterProfile>, openMemory: () -> Unit) {
    val t = LocalStrings.current
    val showAll = s.canSwitchCharacter && characters.size > 1
    var target by remember(s, showAll) { mutableStateOf<DeleteTarget?>(null) }
    val colors = MaterialTheme.colorScheme
    val total = if (showAll) s.historyCounts.values.sum() else s.historyCounts[s.profile.id] ?: 0
    val label = if (showAll) t.everyHistory else t.allHistory(s.profile.displayName)
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t.rememberUse, Modifier.weight(1f))
            Switch(checked = s.preferences.remember, onCheckedChange = {
                s.update(s.preferences.copy(remember = it))
            })
        }
        Text(t.noteHint, style = MaterialTheme.typography.bodySmall)
        HorizontalDivider()
        SettingLink("♡", t.notes, t.memoryCount(s.preferences.notes.size), Color(0xffffddec), openMemory)
    }
    Panel {
        DataRow(label, t.messageCount(total), !s.clearing && (total > 0 || s.importFailed)) {
            target = DeleteTarget(label, if (showAll) null else s.profile.id)
        }
        if (s.clearing) Text(t.clearing)
        else if (s.error != null) Text(s.error.orEmpty(), color = colors.error)
        else if (s.importFailed) Text(t.importError, color = colors.error)
        if (showAll) {
            characters.forEach { character ->
                HorizontalDivider()
                val count = s.historyCounts[character.id] ?: 0
                DataRow(t.allHistory(character.displayName), t.messageCount(count), !s.clearing && count > 0) {
                    target = DeleteTarget(t.allHistory(character.displayName), character.id)
                }
            }
        }
    }
    target?.let { selection ->
        DeleteConfirmation(selection.label, t.deleteWarning, { target = null }) {
            s.clear(selection.value)
        }
    }
}

@Composable
private fun MemoryList(s: Session) {
    val t = LocalStrings.current
    val notes = s.preferences.notes
    var target by remember(s, notes) { mutableStateOf<DeleteTarget?>(null) }
    Panel {
        if (notes.isEmpty()) Text(t.emptyMemory, color = MaterialTheme.colorScheme.onSurfaceVariant)
        else {
            notes.asReversed().forEachIndexed { index, note ->
                if (index > 0) HorizontalDivider()
                DataRow(note, null, true) { target = DeleteTarget(t.thisMemory, note) }
            }
            HorizontalDivider()
            TextButton(onClick = { target = DeleteTarget(t.allMemories) }, modifier = Modifier.fillMaxWidth()) {
                Text(t.deleteAllMemory, color = MaterialTheme.colorScheme.error)
            }
        }
    }
    target?.let { selection ->
        val note = selection.value
        DeleteConfirmation(selection.label, t.irreversible, { target = null },
            memories = note?.let { listOf(it) } ?: notes.asReversed(), all = note == null) {
            s.deleteMemory(note)
        }
    }
}

@Composable
private fun DeleteConfirmation(label: String, warning: String, dismiss: () -> Unit,
                               memories: List<String> = emptyList(), all: Boolean = false,
                               confirm: () -> Unit) {
    val t = LocalStrings.current
    val colors = MaterialTheme.colorScheme
    androidx.compose.ui.window.Dialog(onDismissRequest = dismiss) {
        Surface(shape = RoundedCornerShape(28.dp), color = colors.surfaceContainerHigh) {
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        DeleteIcon()
                        Spacer(Modifier.weight(1f))
                        if (memories.isNotEmpty()) {
                            Surface(shape = CircleShape, color = colors.errorContainer) {
                                Text(t.memoryCount(memories.size), Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Text(t.confirmDelete(label), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    if (memories.isNotEmpty()) {
                        Surface(Modifier.fillMaxWidth(), color = colors.surface, shape = RoundedCornerShape(16.dp)) {
                            Column(Modifier.padding(horizontal = 16.dp)) {
                                memories.forEachIndexed { index, memory ->
                                    if (index > 0) HorizontalDivider(color = colors.outlineVariant)
                                    Text(memory, Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                    Text(warning, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val button = Modifier.weight(1f).heightIn(min = 48.dp)
                    OutlinedButton(onClick = dismiss, modifier = button, contentPadding = PaddingValues(6.dp)) {
                        Text(t.cancel)
                    }
                    Button(onClick = { confirm(); dismiss() }, modifier = button, contentPadding = PaddingValues(6.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.error, contentColor = colors.onError)) {
                        Text(if (all) t.deleteAllMemory else t.delete, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun DeleteIcon() {
    val colors = MaterialTheme.colorScheme
    Canvas(Modifier.size(44.dp).background(colors.errorContainer, CircleShape).padding(10.dp)) {
        val unit = size.minDimension / 24
        fun line(x: Int, y: Int, endX: Int, endY: Int) {
            drawLine(colors.onErrorContainer, androidx.compose.ui.geometry.Offset(x * unit, y * unit),
                androidx.compose.ui.geometry.Offset(endX * unit, endY * unit), 1.8f * unit, StrokeCap.Round)
        }
        line(9, 3, 15, 3)
        line(4, 6, 20, 6)
        line(6, 6, 7, 21)
        line(7, 21, 17, 21)
        line(17, 21, 18, 6)
        line(10, 10, 10, 17)
        line(14, 10, 14, 17)
    }
}

@Composable
private fun DataRow(label: String, detail: String?, enabled: Boolean, onDelete: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, fontWeight = FontWeight.Bold)
            if (detail != null) Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        TextButton(enabled = enabled, onClick = onDelete,
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
            Text(LocalStrings.current.delete)
        }
    }
}
