package com.aqua_ix.youbimiku

import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.InputStream

/** One bucket per service. A rejected avatar request must not stop chat. */
internal class RequestPause(private val now: () -> Long) {
    @Volatile private var until = 0L

    fun active() = now() < until

    fun start() {
        until = now() + 60_000L
    }
}

/** One Activity only. No disk, HTML, chat history, query strings or credentials. */
internal class AvatarAssets(private val now: () -> Long) {
    private val entries = LinkedHashMap<String, Asset>(16, 0.75f, true)
    private var bytes = 0

    class Asset(val type: String, val encoding: String, val body: ByteArray, val expires: Long)

    @Synchronized
    fun get(url: String): Asset? {
        val asset = entries[url] ?: return null
        if (now() < asset.expires) return asset
        entries.remove(url)
        bytes -= asset.body.size
        return null
    }

    fun read(
        url: String, type: String?, encoding: String, hint: String?,
        length: Int, stream: InputStream
    ): InputStream {
        if (hint != "300" || length !in 1..524288 || url.length > 2048 || '?' in url ||
            type == null || type !in types
        ) return stream

        val body = ByteArray(length)
        DataInputStream(stream).use { it.readFully(body) }
        synchronized(this) {
            entries.put(url, Asset(type, encoding, body, now() + 300_000L))?.let { bytes -= it.body.size }
            bytes += length
            while (bytes > 4 * 1024 * 1024 || entries.size > 64) {
                bytes -= entries.remove(entries.keys.first())!!.body.size
            }
        }
        return ByteArrayInputStream(body)
    }

    private val types = setOf("image/png", "image/jpeg", "image/webp", "font/woff2")
}
