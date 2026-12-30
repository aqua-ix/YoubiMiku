package com.aqua_ix.youbimiku

import companion.ui.AvatarAssets
import android.net.Uri
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class ModelTest {
    @Test fun viewerIsSelfContainedAndMatchesItsScriptPolicy() {
        val html = RuntimeEnvironment.getApplication().assets.open("index.html").bufferedReader().use { it.readText() }
        assertFalse(html.contains("<script src="))
        assertTrue(html.contains("default-src 'none'"))
        val script = html.substringAfter("<script>").substringBefore("</script>")
        assertTrue(script.contains("loadModel"))
        assertTrue(script.contains(Uri.parse(AvatarAssets.MODEL).path!!))
        assertTrue(html.contains("connect-src 'self' blob:"))
        val hash = java.security.MessageDigest.getInstance("SHA-256").digest(script.encodeToByteArray())
        val signature = android.util.Base64.encodeToString(hash, android.util.Base64.NO_WRAP)
        assertTrue(html.contains("script-src 'sha256-$signature'"))
    }

    @Test fun characterCreditsUseTheOfficialLinksForEachLocale() {
        val app = RuntimeEnvironment.getApplication()
        fun credit(locale: java.util.Locale): String {
            val config = android.content.res.Configuration(app.resources.configuration)
            config.setLocale(locale)
            return app.createConfigurationContext(config).getString(R.string.character_credit)
        }
        val ja = credit(java.util.Locale.JAPANESE)
        val en = credit(java.util.Locale.ENGLISH)
        for (term in listOf("初音ミク", "鏡音リン", "鏡音レン", "クリプトン・フューチャー・メディア株式会社", "href=\"https://piapro.jp/license/pcl/summary\"")) assertTrue(ja.contains(term))
        for (term in listOf("Hatsune Miku", "Kagamine Rin", "Kagamine Len", "Crypton Future Media, INC. 2007", "https://piapro.net/license", "https://creativecommons.org/licenses/by-nc/3.0/")) assertTrue(en.contains(term))
    }

    @Test fun onlySelectedModelCanBeFetched() {
        val bytes = glb("x".repeat(200000))
        var opens = 0
        val assets = AvatarAssets(RuntimeEnvironment.getApplication()) {
            opens++
            bytes.inputStream()
        }
        fun request(url: String, method: String = "GET", main: Boolean = false) =
            assets.intercept(Uri.parse(url), method, main)
        val model = AvatarAssets.MODEL
        for (url in listOf("$model?other", "$model/../private", AvatarAssets.PAGE,
            model.replace("current.vrm", "other.vrm"), model.replace("https:", "http:"),
            AvatarAssets.PAGE.replace("index.html", "personal.connection"))) {
            assertEquals(403, request(url).statusCode)
        }
        assertEquals(403, request(model, main = true).statusCode)
        assertEquals(403, request(model, "POST").statusCode)
        assertEquals(0, opens)
        val result = request(model)
        assertEquals("no-store", result.responseHeaders["Cache-Control"])
        assertArrayEquals(bytes, result.data.use { it.readBytes() })
        assertEquals(1, opens)
    }

    private fun glb(json: String): ByteArray {
        val bytes = json.encodeToByteArray()
        return ByteBuffer.allocate(20 + bytes.size).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(0x46546c67).putInt(2).putInt(20 + bytes.size)
            .putInt(bytes.size).putInt(0x4e4f534a).put(bytes).array()
    }

    @Test fun readsModelAttributionForBothFormats() {
        val modern = glb("""{"extensions":{"VRMC_vrm":{"meta":{"name":"Demo","authors":["Alice","Bob"],"version":"1.1","copyrightInformation":"© Alice and Bob"}}}}""")
        val app = RuntimeEnvironment.getApplication()
        val config = android.content.res.Configuration(app.resources.configuration)
        config.setLocale(java.util.Locale.JAPANESE)
        val context = app.createConfigurationContext(config)
        val credits = readCredits(modern.inputStream(), context)
        assertEquals("Demo", credits.name)
        assertEquals("© Alice and Bob", credits.copyright)
        assertEquals("Alice、Bob", credits.author)
        assertEquals("1.1", credits.version)
        val legacy = glb("""{"extensions":{"VRM":{"meta":{"title":"Old","author":"Carol"}}}}""")
        val old = readCredits(legacy.inputStream(), context)
        assertEquals("Carol", old.author)
        assertEquals("Old", old.name)
    }

}
