package com.aqua_ix.youbimiku

import android.content.Context
import androidx.compose.ui.graphics.Color
import companion.core.CharacterProfile

enum class Singer(val id: String, val color: Color, val title: Int, val greeting: Int) {
    MIKU("miku", Color(0xff50ffdf), R.string.miku, R.string.miku_hello),
    RIN("rin", Color(0xffffb34d), R.string.rin, R.string.rin_hello),
    LEN("len", Color(0xffffe655), R.string.len, R.string.len_hello);

    fun profile(context: Context) = CharacterProfile(id, context.getString(greeting), context.getString(title))
    val suffix get() = if (this == MIKU) "" else "-$id"
    val modelAsset get() = "models/$id.vrm"
}

fun characters(context: Context) = Singer.entries.map { it.profile(context) }
fun singer(id: String) = Singer.entries.first { it.id == id }

internal fun greetingPeriod(hour: Int) = when (hour) {
    in 5..10 -> 0
    in 11..13 -> 1
    in 14..16 -> 2
    in 17..18 -> 3
    in 19..22 -> 4
    else -> 5
}

internal fun Singer.greetingOptions(context: Context, hour: Int = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)): List<String> {
    val lines = context.resources.getStringArray(when (this) {
        Singer.MIKU -> R.array.miku_notes
        Singer.RIN -> R.array.rin_notes
        Singer.LEN -> R.array.len_notes
    })
    val size = lines.size / 6
    val start = greetingPeriod(hour) * size
    return lines.asList().subList(start, start + size)
}

// Shared rotation for greetings and notifications, independent for each singer and time of day.
@Synchronized
internal fun Singer.pickGreeting(context: Context, hour: Int = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)): String {
    val lines = greetingOptions(context, hour)
    val period = greetingPeriod(hour)
    val size = lines.size
    val prefs = context.getSharedPreferences("greetings", Context.MODE_PRIVATE)
    val key = "$id-$period"
    val last = prefs.getInt(key, -1)
    val used = prefs.getInt("$key-used", 0)
    val choices = (0 until size).filter { (used and (1 shl it)) == 0 }
    val index = choices.ifEmpty { (0 until size).filter { it != last } }.random()
    val mask = if (choices.isEmpty()) 0 else used
    prefs.edit().putInt(key, index).putInt("$key-used", mask or (1 shl index)).apply()
    return lines[index]
}
