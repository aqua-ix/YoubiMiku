package com.aqua_ix.youbimiku

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext

internal fun android.content.res.AssetManager.hasModel(character: Singer): Boolean =
    try { open(character.modelAsset).use { it.read() != -1 } } catch (_: java.io.IOException) { false }

@Composable internal fun hasBundledModel(character: Singer): Boolean {
    val assets = LocalContext.current.assets
    return remember(assets, character) { assets.hasModel(character) }
}

@Composable internal fun AppearanceSettings(id: String) = PortraitSettings(singer(id))
