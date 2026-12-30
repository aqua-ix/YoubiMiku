package com.aqua_ix.youbimiku

import android.media.AudioManager
import android.media.RingtoneManager
import android.os.Bundle
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.*
import androidx.compose.runtime.*
import companion.ui.*
import kotlinx.coroutines.*

private const val POLICY_URL = "https://www.aqua-ix.com/apps/policy"

class MainActivity : ComponentActivity() {
    private fun playFocusChime() {
        val audio = getSystemService(AudioManager::class.java) ?: return
        if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL ||
            audio.getStreamVolume(AudioManager.STREAM_NOTIFICATION) == 0) return
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            RingtoneManager.getRingtone(applicationContext, uri)?.play()
        } catch (e: RuntimeException) {
            android.util.Log.w("FocusTimer", "Cannot play the notification sound", e)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        initializeGames(applicationContext)
        enableEdgeToEdge()
        setAvatarContent {
            val characters = remember { characters(this@MainActivity) }
            val prefs = remember { getSharedPreferences("cast", MODE_PRIVATE) }
            var showTutorial by remember { mutableStateOf(!prefs.getBoolean("tutorialComplete", false)) }
            var profile by remember {
                mutableStateOf(characters.firstOrNull { it.id == prefs.getString("selected", null) } ?: characters.first())
            }
            val navigation = rememberAndroidPages()
            val reminders = rememberReminders()
            CompositionLocalProvider(
                LocalNotificationSetting provides reminders?.setting,
                LocalReplyAction provides { id, text -> ReportAction(id, text) },
                LocalStrings provides applicationStrings(this@MainActivity),
                LocalPrivacyPolicy provides PrivacyPolicy(getString(R.string.privacy_policy), openLink(POLICY_URL)),
                LocalRewards provides { session -> RewardControls(this@MainActivity, session) },
            ) {
            CompanionTheme(accentColor = characterBadges[profile.id]?.color) {
                Surface {
                    key(profile.id) {
                        val current = profile
                        val scope = rememberCoroutineScope()
                        val session by produceState<Session?>(null) {
                            val loaded = withContext(Dispatchers.IO) { createSession(applicationContext, scope, current) }
                            value = loaded
                        }
                        session?.let { active ->
                            SyncProgress(this@MainActivity, active)
                            CompanionScreen(active,
                                characters = characters,
                                navigation = navigation,
                                badges = characterBadges,
                                voiceInput = { onText -> VoiceInput(onText) },
                                selectCharacter = { next ->
                                    active.cancel()
                                    prefs.edit().putString("selected", next.id).apply()
                                    profile = next
                                },
                                appearance = { AppearanceSettings(current.id) },
                                about = { pageName, open, back -> AboutEntry(pageName, open, back) },
                                clock = android.os.SystemClock::elapsedRealtime,
                                onFocusFinished = ::playFocusChime,
                                localTime = { android.text.format.DateFormat.getTimeFormat(this@MainActivity).format(java.util.Date()) },
                                immersive = { ImmersiveBars(window) },
                                displayControls = {
                                    ImmersiveBars(window)
                                    DisposableEffect(Unit) {
                                        val flag = android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                                        window.addFlags(flag)
                                        onDispose { window.clearFlags(flag) }
                                    }
                                },
                                focusControls = { running ->
                                    DisposableEffect(running) {
                                        val flag = android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                                        if (running) window.addFlags(flag)
                                        onDispose { if (running) window.clearFlags(flag) }
                                    }
                                }) { Portrait(active) }
                        } ?: LinearProgressIndicator()
                    }
                    if (showTutorial) {
                        WelcomeTutorial(characters, characterBadges, reminders?.offer) {
                            prefs.edit().putBoolean("tutorialComplete", true).apply()
                            showTutorial = false
                        }
                    }
                }
            }
            }
        }
    }
}

@Composable
internal fun ImmersiveBars(window: android.view.Window) {
    DisposableEffect(window) {
        val bars = WindowInsetsCompat.Type.systemBars()
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        val previous = controller.systemBarsBehavior
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(bars)
        onDispose {
            controller.show(bars)
            controller.systemBarsBehavior = previous
        }
    }
}


internal fun applicationStrings(context: android.content.Context): UiStrings =
    if (context.resources.configuration.locales[0].language == "en") EnglishStrings else JapaneseStrings

internal class Reminders(val offer: TutorialOffer, val setting: NotificationSetting)
