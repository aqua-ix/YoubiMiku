package com.aqua_ix.youbimiku

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONObject
import java.io.DataInputStream
import java.io.InputStream

internal data class VrmCredits(
    val name: String,
    val version: String,
    val author: String,
    val format: String,
    val copyright: String,
    val thumbnail: Bitmap?,
)

private fun DataInputStream.thumbnail(root: JSONObject, index: Int): Bitmap? {
    val image = root.optJSONArray("images")?.optJSONObject(index) ?: return null
    val view = root.optJSONArray("bufferViews")?.optJSONObject(image.optInt("bufferView", -1)) ?: return null
    val offset = view.optInt("byteOffset", 0)
    val length = view.optInt("byteLength")
    if (view.optInt("buffer") != 0 || length !in 1..4194304 || offset !in 0..100663296) return null
    val chunk = Integer.reverseBytes(readInt())
    if (Integer.reverseBytes(readInt()) != 0x004e4942 || offset + length > chunk) return null
    if (skipBytes(offset) != offset) return null
    val bytes = ByteArray(length).also { readFully(it) }
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, length, opts)
    if (opts.outWidth !in 1..8192 || opts.outHeight !in 1..8192) return null
    opts.inJustDecodeBounds = false
    opts.inSampleSize = 1
    while (maxOf(opts.outWidth, opts.outHeight) / opts.inSampleSize > 384) opts.inSampleSize *= 2
    return BitmapFactory.decodeByteArray(bytes, 0, length, opts)
}

internal fun readCredits(input: InputStream, context: Context): VrmCredits {
    val data = DataInputStream(input)
    require(Integer.reverseBytes(data.readInt()) == 0x46546c67 && Integer.reverseBytes(data.readInt()) == 2)
    data.readInt()
    val length = Integer.reverseBytes(data.readInt())
    require(length in 1..4194304 && Integer.reverseBytes(data.readInt()) == 0x4e4f534a)
    val root = JSONObject(ByteArray(length).also { data.readFully(it) }.decodeToString())
    val ext = root.getJSONObject("extensions")
    val modern = ext.optJSONObject("VRMC_vrm")
    val meta = (modern ?: ext.getJSONObject("VRM")).getJSONObject("meta")
    fun text(id: Int) = context.getString(id).trim().trimEnd(':')
    fun field(key: String) = meta.optString(key).take(1024).trim()
    fun list(key: String): List<String> {
        val values = meta.optJSONArray(key) ?: return emptyList()
        return (0 until minOf(values.length(), 64)).map { values.optString(it).take(1024).trim() }
    }
    val index = if (modern != null) meta.optInt("thumbnailImage", -1)
        else root.optJSONArray("textures")?.optJSONObject(meta.optInt("texture", -1))?.optInt("source", -1) ?: -1
    val thumbnail = try { data.thumbnail(root, index) } catch (_: java.io.IOException) { null }
    return VrmCredits(field("name").ifBlank { field("title") }, field("version"),
        list("authors").joinToString("、").ifBlank { field("author") }.ifBlank { text(R.string.unspecified) },
        if (modern == null) "VRM 0.x" else "VRM 1.0", field("copyrightInformation"), thumbnail)
}
