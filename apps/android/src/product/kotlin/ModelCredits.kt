package com.aqua_ix.youbimiku

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.*
import androidx.compose.ui.unit.dp
import companion.ui.Panel
import kotlinx.coroutines.*

@Composable
fun ModelCredits() {
    val context = LocalContext.current
    Panel {
        Text(stringResource(R.string.character_rights), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        SelectionContainer {
            Text(AnnotatedString.fromHtml(stringResource(R.string.character_credit),
                linkStyles = TextLinkStyles(style = SpanStyle(color = MaterialTheme.colorScheme.primary,
                    textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline))),
                style = MaterialTheme.typography.bodyMedium)
        }
    }
    val models by produceState<List<ModelCredit>?>(null, context) {
        value = withContext(Dispatchers.IO) {
            fun load(input: () -> java.io.InputStream) = try {
                input().use { readCredits(it, context) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) { null }
            val singers = Singer.entries.associateBy { it.modelAsset }
            buildList {
                fun bundled(dir: String) {
                    val names = context.assets.list(dir).orEmpty().sortedWith(
                        compareBy<String> { singers["$dir/$it"]?.ordinal ?: Int.MAX_VALUE }.thenBy { it }
                    )
                    for (name in names) {
                        val path = "$dir/$name"
                        if (name.endsWith(".vrm", true)) {
                            val character = singers[path]
                            val info = load { context.assets.open(path) }
                            val label = character?.let { context.getString(it.title) }
                                ?: info?.name?.takeIf { it.isNotBlank() } ?: name
                            add(ModelCredit(label, info))
                        } else bundled(path)
                    }
                }
                bundled("models")
            }
        }
    }
    if (models == null) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (!models.isNullOrEmpty()) {
        Text(stringResource(R.string.bundled_models), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        for ((label, info) in models.orEmpty()) {
            if (info == null) Panel {
                Text(label, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.load_failed))
            } else {
                CreditSummary(label,
                    listOf(info.format, info.version.takeIf { it.isNotBlank() }?.let { "v$it" }).filterNotNull().joinToString("   ·   "),
                    stringResource(R.string.model_by, info.author),
                    info.thumbnail?.asImageBitmap(), info.copyright)
            }
        }
    }
}

private data class ModelCredit(val label: String, val info: VrmCredits?)

@Composable
private fun CreditSummary(name: String, format: String, author: String,
                          image: ImageBitmap?, copyright: String) {
    val mint = Color(0xffa6ffed)
    Row(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xff17274b), Color(0xff086d70))),
        RoundedCornerShape(22.dp)).padding(16.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        if (image != null) Image(image, null, Modifier.size(92.dp).clip(RoundedCornerShape(18.dp))
            .background(Color(0xffe2faf7)), contentScale = ContentScale.Crop)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(format, color = mint, style = MaterialTheme.typography.labelMedium)
            Text(name, color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(author, color = Color.White, style = MaterialTheme.typography.bodyMedium)
            if (copyright.isNotBlank()) Text(copyright, color = Color.White, style = MaterialTheme.typography.bodySmall)
        }
    }
}
