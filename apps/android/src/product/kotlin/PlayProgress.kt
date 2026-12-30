package com.aqua_ix.youbimiku

import android.content.Context
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import com.google.android.gms.games.*
import com.google.android.gms.games.snapshot.SnapshotMetadataChange
import companion.ui.Session
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import org.json.JSONObject

private val syncLock = Mutex()
internal fun initializeGames(context: Context) {
    if (context.getString(R.string.games_project_id).isNotBlank()) PlayGamesSdk.initialize(context)
}

private suspend fun sync(activity: MainActivity, session: Session) = syncLock.withLock {
    if (!PlayGames.getGamesSignInClient(activity).isAuthenticated().await().isAuthenticated) return@withLock
    val id = session.profile.id
    val client = PlayGames.getSnapshotsClient(activity)
    val result = client.open("bond_$id", true, SnapshotsClient.RESOLUTION_POLICY_HIGHEST_PROGRESS).await()
    val snapshot = result.data ?: return@withLock
    var committed = false
    try {
        val bytes = snapshot.snapshotContents.readFully()
        if (bytes.isNotEmpty()) {
            val saved = JSONObject(bytes.decodeToString())
            require(saved.getInt("version") == 1)
            val cloud = decodeJourney(saved.getString("journey"))
            val local = session.journey
            val points = local.serverPoints ?: maxOf(session.bond.points, saved.getInt("points"))
            session.updateJourney(local.copy(
                bonus = local.bonus + points - session.bond.points,
                replies = maxOf(local.replies,cloud.replies),
                sessions = maxOf(local.sessions,cloud.sessions),
                touches = maxOf(local.touches,cloud.touches),
                streak = if (local.lastVisit == cloud.lastVisit) maxOf(local.streak,cloud.streak)
                    else if (cloud.lastVisit == japanDate(-1)) maxOf(local.streak,cloud.streak+1) else local.streak
            ))
        }
        val data = JSONObject().put("version",1).put("points",session.bond.points)
            .put("journey",session.journey.encode()).toString()
        if (data != bytes.decodeToString()) {
            check(snapshot.snapshotContents.writeBytes(data.encodeToByteArray()))
            val meta = SnapshotMetadataChange.Builder().setProgressValue(session.bond.points.toLong()).build()
            client.commitAndClose(snapshot, meta).await()
            committed = true
        }
    } finally {
        if (!committed) client.discardAndClose(snapshot)
    }
    val achievements = PlayGames.getAchievementsClient(activity)
    fun unlock(key: String, earned: Boolean) {
        if (key.isNotEmpty() && earned) achievements.unlock(key)
    }
    with(session.journey) {
        unlock(BuildConfig.achievementFirstChat, replies >= 1)
        unlock(BuildConfig.achievementHundredChats, replies >= 100)
        unlock(BuildConfig.achievementPet, touches >= 1)
        unlock(BuildConfig.achievementFocus, sessions >= 1)
        unlock(BuildConfig.achievementWeek, streak >= 7)
    }
    unlock(when (id) {
        "miku" -> BuildConfig.achievementMiku
        "rin" -> BuildConfig.achievementRin
        else -> BuildConfig.achievementLen
    }, session.bond.level >= 10)
}

@Composable
internal fun SyncProgress(activity: MainActivity, session: Session) {
    LaunchedEffect(session) {
        while (isActive) {
            session.updateJourney(session.journey.visit(japanDate(), japanDate(-1)))
            delay(30_000)
        }
    }
    LaunchedEffect(session, session.canTalk, session.journey.day, session.allowanceRevision, session.exhausted) {
        if (session.offline || !session.canTalk) {
            session.updateRemaining(null)
        } else {
            try {
                allowance(activity, session)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                session.updateRemaining(null)
            }
        }
    }
    if (stringResource(R.string.games_project_id).isNotEmpty()) {
        LaunchedEffect(session.journey, session.bond.points) {
            delay(1500)
            try { sync(activity,session) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { /* Keep local progress for the next sync. */ }
        }
    }
}

@Composable
internal fun GamesButton(activity: MainActivity, session: Session) {
    if (stringResource(R.string.games_project_id).isEmpty()) return
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf(false) }
    var signedIn by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        signedIn = runCatching { PlayGames.getGamesSignInClient(activity).isAuthenticated().await().isAuthenticated }.getOrDefault(false)
    }
    TextButton(onClick = {
        scope.launch {
            try {
                error = false
                if (!signedIn) signedIn = PlayGames.getGamesSignInClient(activity).signIn().await().isAuthenticated
                if (signedIn) {
                    sync(activity,session)
                    activity.startActivity(PlayGames.getAchievementsClient(activity).achievementsIntent.await())
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { error = true }
        }
    }) { Text(stringResource(if (signedIn) R.string.achievements else R.string.games_connect)) }
    if (error) Text(stringResource(R.string.load_failed))
}
