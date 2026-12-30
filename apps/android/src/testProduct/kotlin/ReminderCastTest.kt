package com.aqua_ix.youbimiku

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class ReminderCastTest {
    @Test fun eachTimeBandHasFiveDistinctLinesWithoutImmediateRepeats() {
        val context: Context = RuntimeEnvironment.getApplication()
        for (locale in listOf(java.util.Locale.JAPANESE, java.util.Locale.ENGLISH)) {
            val config = android.content.res.Configuration(context.resources.configuration)
            config.setLocale(locale)
            val localized = context.createConfigurationContext(config)
            val all = mutableSetOf<String>()
            localized.getSharedPreferences("greetings", Context.MODE_PRIVATE).edit().clear().apply()
            for (singer in Singer.entries) for (hour in listOf(5, 11, 14, 17, 19, 23)) {
                val batch = List(5) { singer.pickGreeting(localized, hour) }
                assertEquals(5, batch.distinct().size)
                assertEquals(batch.toSet(), singer.greetingOptions(localized, hour).toSet())
                all.addAll(batch)
                org.junit.Assert.assertNotEquals(batch.last(), singer.pickGreeting(localized, hour))
            }
            assertEquals(90, all.size)
        }
    }

    @Test fun launcherCentersFaceWithinAdaptiveMask() {
        val context: Context = RuntimeEnvironment.getApplication()
        val icon = context.getDrawable(R.mipmap.ic_launcher) as android.graphics.drawable.AdaptiveIconDrawable
        icon.setBounds(0, 0, 288, 288)
        val layer = icon.foreground as android.graphics.drawable.InsetDrawable
        val bounds = layer.drawable!!.bounds
        assertEquals(144f, bounds.exactCenterX(), 1f)
        assertEquals(144f, bounds.exactCenterY(), 1f)
        assertEquals(288f, bounds.width().toFloat(), 2f)
        assertEquals(bounds.width().toFloat(), bounds.height().toFloat(), 2f)
    }

    @Test fun readsLatestSelectionAtDelivery() {
        val context: Context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("cast", Context.MODE_PRIVATE)
        for (id in listOf("miku", "rin", "len")) {
            prefs.edit().putString("selected", id).apply()
            assertEquals(id, context.currentSinger().id)
        }
        prefs.edit().remove("selected").apply()
        assertEquals(Singer.MIKU, context.currentSinger())
    }
}
