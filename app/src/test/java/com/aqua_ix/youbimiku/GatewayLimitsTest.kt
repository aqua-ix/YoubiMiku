package com.aqua_ix.youbimiku

import org.junit.Assert.*
import org.junit.Test

class GatewayLimitsTest {
    private var time = 0L
    private val assets = AvatarAssets { time }

    @Test fun independentPausesExpire() {
        val chat = RequestPause { time }
        val avatar = RequestPause { time }
        chat.start()
        time = 59_999
        assertTrue(chat.active())
        assertFalse(avatar.active())
        time++
        assertFalse(chat.active())
    }

    @Test fun onlyApprovedStaticAssetsAreReused() {
        val bytes = byteArrayOf(1, 2)
        fun read(url: String, type: String, hint: String?, size: Int = 2) {
            val source = bytes.inputStream()
            val result = assets.read(url, type, "utf-8", hint, size, source)
            assertArrayEquals(bytes, result.readBytes())
        }
        read("a", "image/png", null)
        read("b", "text/html", "300")
        read("c?user=1", "image/png", "300")
        read("d", "image/png", "300", 524289)
        for (key in listOf("a", "b", "c?user=1", "d")) assertNull(assets.get(key))
        read("ok", "image/png", "300")
        assertArrayEquals(bytes, assets.get("ok")!!.body)
        time = 300_000
        assertNull(assets.get("ok"))
    }

    @Test fun evictsLeastRecentlyUsedAssets() {
        val body = ByteArray(524288)
        fun put(i: Int) {
            assets.read("$i", "image/webp", "utf-8", "300", body.size, body.inputStream())
        }
        repeat(8) { put(it) }
        assertNotNull(assets.get("0"))
        put(8)
        assertNull(assets.get("1"))
        assertNotNull(assets.get("0"))
    }
}
