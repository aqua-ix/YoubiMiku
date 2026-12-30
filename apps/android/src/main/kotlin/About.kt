package com.aqua_ix.youbimiku

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import companion.ui.Panel
import companion.ui.SettingsPage
import companion.ui.SettingLink
import companion.ui.ExternalSettingLink
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

private const val TERMS_URL = "https://www.aqua-ix.com/apps/terms"

@Composable
internal fun openLink(url: String): () -> Unit {
    val context = LocalContext.current
    val handler = androidx.compose.ui.platform.LocalUriHandler.current
    return {
        try {
            handler.openUri(url)
        } catch (_: IllegalArgumentException) {
            android.widget.Toast.makeText(context, R.string.load_failed, android.widget.Toast.LENGTH_SHORT).show()
        }
    }
}

private const val ABOUT = "about"
private const val OSS = "oss"
@Composable
fun AboutEntry(page: String, open: (String) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    fun label(key: String) = when (key) {
        ABOUT -> context.getString(R.string.about)
        OSS -> context.getString(R.string.oss)
        else -> key
    }
    val version = context.getString(R.string.version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)
    if (page == "settings") {
        SettingLink("i", label(ABOUT), version, Color(0xffbff6ea)) { open(ABOUT) }
        return
    }
    SettingsPage(label(page), page, back, scrollable = page == ABOUT) {
        if (page == OSS) LicenseList() else {
            Panel {
                Text(context.applicationInfo.loadLabel(context.packageManager).toString(),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(version, color = MaterialTheme.colorScheme.primary)
                Text(context.getString(R.string.summary))
                val note = context.getString(R.string.fan_work)
                if (note.isNotBlank()) Text(note, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            ModelCredits()
            Panel {
                ExternalSettingLink(context.getString(R.string.terms), openLink(TERMS_URL))
                HorizontalDivider()
                SettingLink("§", label(OSS), "", Color(0xffdcdcff)) { open(OSS) }
            }
        }
    }
}

private data class Notice(val module: String, val license: String, val text: String)

@Composable
private fun LicenseList() {
    val context = LocalContext.current
    val notices by produceState<List<Notice>?>(null, context) {
        value = withContext(Dispatchers.IO) {
            val assets = context.assets
            fun read(path: String) = assets.open(path).bufferedReader().use { it.readText() }
            val terms = mutableMapOf<String, String>()
            val catalogs = listOf("licenses.json") +
                if (BuildConfig.FLAVOR == "product") listOf("viewer-licenses.json") else emptyList()
            catalogs.flatMap { path ->
                val entries = org.json.JSONArray(read(path))
                List(entries.length()) { i ->
                    val entry = entries.getJSONObject(i)
                    val file = entry.optString("file")
                    val text = if (file.isEmpty()) entry.getString("text")
                        else terms.getOrPut(file) { read("licenses/$file") }
                    Notice(entry.getString("module"), entry.getString("title"), text)
                }
            }.sortedBy { it.module.lowercase() }
        }
    }
    var expanded by rememberSaveable { mutableStateOf("") }
    val entries = notices
    if (entries == null) { LinearProgressIndicator(); return }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(entries) { notice ->
            val id = notice.module + notice.license
            val open = expanded == id
            Panel {
                Surface(onClick = { expanded = if (open) "" else id }) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(notice.module, fontWeight = FontWeight.Bold)
                            Text(notice.license, color = MaterialTheme.colorScheme.primary)
                        }
                        Text(if (open) "−" else "+", style = MaterialTheme.typography.titleLarge)
                    }
                }
                if (open) SelectionContainer { Text(notice.text, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}
