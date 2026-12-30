package com.aqua_ix.youbimiku

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.Dialog
import companion.ui.CharacterIcon
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

private const val detailLimit = 300
private val reasons = listOf("unsafe", "sexual", "abuse", "other")

@Composable
internal fun ReportAction(id: String, text: String) = key(id, text) {
    val context = LocalContext.current
    val title = stringResource(R.string.report_reply)
    var open by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }, enabled = !sent,
        modifier = Modifier.semantics { contentDescription = title }) {
        Text(if (sent) "✓" else "⚑", color = Color.White)
    }
    if (open) {
        var selected by remember { mutableIntStateOf(-1) }
        var detail by remember { mutableStateOf("") }
        val reason = reasons.getOrNull(selected)
        val canSubmit = reason != null && (reason != "other" || detail.isNotBlank())
        var sending by remember { mutableStateOf(false) }
        var failed by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        val close = { if (!sending) open = false }
        Dialog(onDismissRequest = close) {
            ReportPanel(singer(id), text, title, selected, sending, failed, canSubmit,
                detail = detail.takeIf { reason == "other" },
                edit = { detail = it; failed = false },
                select = { selected = it; failed = false }, close = close) {
                if (sending || !canSubmit || reason == null) return@ReportPanel
                val explanation = detail.trim().takeIf { reason == "other" }
                sending = true
                failed = false
                scope.launch {
                    try {
                        withTimeoutOrNull(20000) { sendReport(context, id, text, reason, explanation) } ?: error("timeout")
                        sent = true
                        open = false
                        android.widget.Toast.makeText(context, R.string.report_done, android.widget.Toast.LENGTH_SHORT).show()
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { failed = true }
                    finally { sending = false }
                }
            }
        }
    }
}

@Composable
private fun ReportPanel(
    character: Singer, text: String, title: String, selected: Int, sending: Boolean, failed: Boolean,
    canSubmit: Boolean, detail: String?, edit: (String) -> Unit,
    select: (Int) -> Unit, close: () -> Unit, submit: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val accent = character.color
    val ink = Color(0xff17274b)
    val name = stringResource(character.title)
    Surface(shape = RoundedCornerShape(28.dp), color = colors.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(title, style = type.titleLarge, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp))
                Column(Modifier.fillMaxWidth().background(
                    Brush.linearGradient(listOf(ink, androidx.compose.ui.graphics.lerp(ink, accent, .26f))),
                    RoundedCornerShape(20.dp)).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CharacterIcon(characterBadges[character.id], name, Modifier.size(40.dp))
                        Text(name, color = accent, style = type.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    Text(text, color = Color.White, style = type.bodyMedium)
                }
                Text(stringResource(R.string.report_reason_title), style = type.titleSmall,
                    fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp))
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    stringArrayResource(R.array.report_reasons).forEachIndexed { index, label ->
                        val chosen = selected == index
                        Surface(shape = RoundedCornerShape(15.dp),
                            color = if (chosen) accent else colors.surfaceContainerHighest,
                            contentColor = if (chosen) ink else colors.onSurface) {
                            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .selectable(chosen, enabled = !sending, role = Role.RadioButton) { select(index) }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(label, Modifier.weight(1f), style = type.bodyMedium,
                                    fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal)
                                RadioButton(chosen, null, colors = RadioButtonDefaults.colors(selectedColor = ink))
                            }
                        }
                    }
                }
                if (detail != null) {
                    val focus = remember { FocusRequester() }
                    OutlinedTextField(
                        value = detail, onValueChange = { if (it.length <= detailLimit) edit(it) },
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                        label = { Text(stringResource(R.string.report_detail)) },
                        supportingText = { Text("${detail.length} / $detailLimit") },
                        enabled = !sending, minLines = 2, maxLines = 4, shape = RoundedCornerShape(15.dp)
                    )
                    LaunchedEffect(Unit) { focus.requestFocus() }
                }
            }
            if (failed) Text(stringResource(R.string.report_error), style = type.bodySmall,
                color = colors.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = close, enabled = !sending, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.report_cancel))
                }
                Button(onClick = submit, enabled = canSubmit && !sending,
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = ink),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    if (sending) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    else Text(stringResource(R.string.report_send), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
