package com.aqua_ix.youbimiku

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import companion.ui.*

@Composable
private fun rememberFlatPortrait(): MutableState<Boolean> {
    val prefs = LocalContext.current.getSharedPreferences("appearance", Context.MODE_PRIVATE)
    return remember(prefs) { mutableStateOf(prefs.getBoolean("flat", false)) }.also { state ->
        DisposableEffect(prefs) {
            val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { store, key ->
                if (key == "flat") state.value = store.getBoolean("flat", false)
            }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
        }
    }
}

private fun Context.selectFlat(flat: Boolean) {
    getSharedPreferences("appearance", Context.MODE_PRIVATE).edit().putBoolean("flat", flat).apply()
}

private val Singer.art get() = when (this) {
    Singer.MIKU -> AvatarArt(R.drawable.avatar_miku, R.drawable.sleeve_aqua, R.drawable.head_miku,
        R.drawable.fringe_miku, R.drawable.tails, R.drawable.face_blink, Reaction::face)
    Singer.RIN -> AvatarArt(R.drawable.avatar_rin, R.drawable.sleeve_gold, R.drawable.head_rin,
        R.drawable.fringe_rin, null, R.drawable.face_blink, Reaction::face)
    Singer.LEN -> AvatarArt(R.drawable.avatar_len, R.drawable.sleeve_gold, R.drawable.head_len,
        R.drawable.fringe_len, null, R.drawable.len_face_blink, Reaction::lenFace)
}

internal val Reaction.face get() = when (this) {
    Reaction.IDLE -> R.drawable.face_idle
    Reaction.DELIGHT -> R.drawable.face_delight
    Reaction.SHY -> R.drawable.face_shy
    Reaction.CURIOUS -> R.drawable.face_curious
    Reaction.LISTEN -> R.drawable.face_listen
    Reaction.NOD -> R.drawable.face_nod
    Reaction.CONCERN -> R.drawable.face_concern
}

internal val Reaction.lenFace get() = when (this) {
    Reaction.IDLE -> R.drawable.len_face_idle
    Reaction.DELIGHT -> R.drawable.len_face_delight
    Reaction.SHY -> R.drawable.len_face_shy
    Reaction.CURIOUS -> R.drawable.len_face_curious
    Reaction.LISTEN -> R.drawable.len_face_listen
    Reaction.NOD -> R.drawable.len_face_nod
    Reaction.CONCERN -> R.drawable.len_face_concern
}

@Composable
private fun Singer.portraitModel(): AvatarModel? {
    val assets = LocalContext.current.assets
    return if (hasBundledModel(this)) AvatarModel(modelAsset) { assets.open(modelAsset) } else null
}

@Composable
private fun Singer.Avatar(state: AvatarState, source: AvatarModel?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    AvatarView(art, state, source, modifier) { context.selectFlat(true) }
}

@Composable
internal fun PortraitSettings(character: Singer) {
    val context = LocalContext.current
    val model = character.portraitModel()
    val available = model != null
    val flat by rememberFlatPortrait()
    AvatarStudio(context.getString(character.title), character.color, flat || !available, available,
        selectFlat = context::selectFlat) { state, modifier ->
        character.Avatar(state, if (flat) null else model, modifier)
    }
}

@Composable fun Portrait(session: Session) {
    val character = singer(session.profile.id)
    val model = if (rememberFlatPortrait().value) null else character.portraitModel()
    character.Avatar(rememberAvatarState(session), model)
}

// Crop the top of the 5:6 portrait for static icons, without starting the animated viewer.
@Composable
private fun Singer.portraitIcon(): ImageBitmap {
    if (this == Singer.MIKU) return ImageBitmap.imageResource(R.drawable.launcher_face)
    val context = LocalContext.current
    return remember(context, this) {
        val layers = art
        val bitmap = Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        for (id in listOf(layers.head, layers.face(Reaction.IDLE), layers.fringe)) {
            requireNotNull(context.getDrawable(id)).apply {
                setBounds(-68, -4, 212, 332)
                draw(canvas)
            }
        }
        bitmap.asImageBitmap()
    }
}

val characterBadges = Singer.entries.associate { character ->
    character.id to CharacterBadge(character.color, icon = { character.portraitIcon() },
        levelComments = {
            val resources = LocalContext.current.resources
            remember(resources) {
                resources.getStringArray(when (character) {
                    Singer.MIKU -> R.array.miku_level
                    Singer.RIN -> R.array.rin_level
                    Singer.LEN -> R.array.len_level
                }).asList()
            }
        },
        pickerGreeting = {
            val context = LocalContext.current
            rememberSaveable { character.greetingOptions(context).random() }
        })
}
