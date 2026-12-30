package com.aqua_ix.youbimiku

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.runtime.Composable
import androidx.compose.material3.*
import companion.core.CharacterProfile
import companion.ui.*
import kotlinx.coroutines.CoroutineScope

fun characters(context: Context) = listOf(CharacterProfile("sora","こんにちは。今日はどんな一日だった？","ソラ"))
fun createSession(context: Context, scope: CoroutineScope, profile: CharacterProfile) = Session(
    profile,demoProvider,DemoStore(),scope,true
)

@Composable fun Portrait(session: Session) { Image(painterResource(R.drawable.sora),null,Modifier.fillMaxSize(),contentScale = ContentScale.Crop) }

@Composable fun AppearanceSettings(id: String) = Unit

@Composable fun ModelCredits() = Panel { Text("ソラ\nオフラインデモ用キャラクター。3Dモデルは使用していません。") }

val characterBadges = emptyMap<String, CharacterBadge>()

internal fun initializeGames(context: Context) = Unit
@Composable internal fun RewardControls(activity: MainActivity, session: Session) = Unit
@Composable internal fun SyncProgress(activity: MainActivity, session: Session) = Unit

@Composable internal fun rememberReminders(): Reminders? = null
@Composable internal fun ReportAction(id: String, text: String) = Unit
