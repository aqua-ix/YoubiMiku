package com.aqua_ix.youbimiku

import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import com.unity3d.mediation.*
import com.unity3d.mediation.rewarded.*
import companion.ui.Session
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private val initLock = Mutex()
private var initializedFor: String? = null

private suspend fun watch(activity: MainActivity, player: String) {
    initLock.withLock {
        if (initializedFor == null) suspendCancellableCoroutine<Unit> { result ->
            val request = LevelPlayInitRequest.Builder(BuildConfig.levelPlayAppKey).withUserId(player).build()
            LevelPlay.init(activity.applicationContext, request, object : LevelPlayInitListener {
                override fun onInitSuccess(configuration: LevelPlayConfiguration) {
                    initializedFor = player
                    result.resume(Unit)
                }
                override fun onInitFailed(error: LevelPlayInitError) {
                    result.resumeWithException(IllegalStateException())
                }
            })
        }
        check(initializedFor == player)
    }
    val ad = LevelPlayRewardedAd(BuildConfig.levelPlayRewardedId)
    suspendCancellableCoroutine<Unit> { result ->
        ad.setListener(object : LevelPlayRewardedAdListener {
            override fun onAdLoaded(adInfo: LevelPlayAdInfo) {
                if (result.isActive && !activity.isFinishing && !activity.isDestroyed) ad.showAd(activity)
            }
            override fun onAdLoadFailed(error: LevelPlayAdError) = fail()
            override fun onAdDisplayFailed(error: LevelPlayAdError, adInfo: LevelPlayAdInfo) = fail()
            private fun fail() {
                if (result.isActive) result.resumeWithException(IllegalStateException())
            }
            override fun onAdDisplayed(adInfo: LevelPlayAdInfo) {}
            override fun onAdRewarded(reward: LevelPlayReward, adInfo: LevelPlayAdInfo) {
                // Only the signed server callback grants chats.
            }
            override fun onAdClosed(adInfo: LevelPlayAdInfo) {
                if (result.isActive) result.resume(Unit)
            }
        })
        ad.loadAd()
    }
}

@Composable
internal fun RewardControls(activity: MainActivity, session: Session) {
    val j = session.journey
    if (session.offline || !session.canTalk) {
        GamesButton(activity, session)
        return
    }
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf<JSONObject?>(null) }
    suspend fun refresh(): JSONObject = allowance(activity, session).also { info = it }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableIntStateOf(0) }
    LaunchedEffect(session, j.day, session.allowanceRevision) {
        info = null
        message = 0
        try { refresh() }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { message = R.string.no_quota }
    }
    info?.let { data ->
        val remaining = data.getInt("remaining")
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHighest, shape = MaterialTheme.shapes.large) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(stringResource(R.string.remaining_chats, remaining, data.getInt("limit")),
                    style = MaterialTheme.typography.titleMedium)
                if (remaining == 0) {
                    val time = android.text.format.DateFormat.getTimeFormat(activity).format(nextChatReset())
                    Text(stringResource(R.string.chat_reset, time), style = MaterialTheme.typography.bodyMedium)
                    if (data.getInt("bonusChats") == 0) Text(companion.ui.LocalStrings.current.challengeHint,
                        color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        if (remaining == 0 && data.optBoolean("rewards") && data.getInt("ads") < 5 &&
            BuildConfig.levelPlayAppKey.isNotBlank() && BuildConfig.levelPlayRewardedId.isNotBlank()) {
            Button(enabled = !loading, onClick = {
                loading = true
                message = 0
                scope.launch {
                    try {
                        withTimeout(180_000) { watch(activity,data.getString("player")) }
                        message = R.string.checking_reward
                        repeat(8) {
                            delay(1500)
                            val updated = refresh()
                            if (updated.getInt("remaining") > 0) {
                                message = 0
                                return@launch
                            }
                        }
                        message = R.string.no_ad
                    } catch (_: TimeoutCancellationException) { message = R.string.no_ad }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { message = R.string.no_ad }
                    finally { loading = false }
                }
            }) { Text(stringResource(R.string.watch_ad)) }
        }
    }
    if (message != 0) Text(stringResource(message))
    GamesButton(activity, session)
}
