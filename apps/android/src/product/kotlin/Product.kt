package com.aqua_ix.youbimiku

import android.content.Context
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import companion.cloudflare.CloudflareProvider
import companion.core.*
import companion.ui.Session
import io.ktor.client.HttpClient
import io.ktor.client.request.*
import io.ktor.client.statement.bodyAsText
import org.json.JSONObject
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.*
import kotlinx.coroutines.tasks.await

private val client by lazy { HttpClient(OkHttp) { followRedirects = false } }
private val appCheck by lazy {
    FirebaseAppCheck.getInstance().apply {
        installAppCheckProviderFactory(PlayIntegrityAppCheckProviderFactory.getInstance())
    }
}

private val authLock = Mutex()
private var verifiedUid: String? = null

private suspend fun token(): String = authLock.withLock {
    val auth = FirebaseAuth.getInstance()
    val user = auth.currentUser
    if (user != null) {
        try {
            val result = user.getIdToken(user.uid != verifiedUid).await()
            verifiedUid = user.uid
            return@withLock checkNotNull(result.token)
        } catch (e: FirebaseAuthInvalidUserException) {
            if (!user.isAnonymous || e.errorCode != "ERROR_USER_NOT_FOUND") throw e
            if (auth.currentUser?.uid == user.uid) auth.signOut()
        }
    }
    val fresh = checkNotNull(auth.signInAnonymously().await().user)
    verifiedUid = fresh.uid
    checkNotNull(fresh.getIdToken(false).await().token)
}

private suspend fun proof(context: Context) =
    previewProof(context) ?: appCheck.getAppCheckToken(false).await().token

internal suspend fun sendReport(context: Context, id: String, reply: String, reason: String, detail: String?) {
    val result = client.post(BuildConfig.CHAT_ENDPOINT.removeSuffix("/chat") + "/reports") {
        bearerAuth(token())
        header("X-Firebase-AppCheck", proof(context))
        header("Content-Type", "application/json")
        setBody(JSONObject().put("characterId", id).put("reply", reply).put("reason", reason).put("detail", detail).toString())
    }
    check(result.status.value == 204)
}

internal suspend fun allowance(context: Context, session: Session): JSONObject = withContext(Dispatchers.IO) {
    val response = client.get(BuildConfig.CHAT_ENDPOINT.removeSuffix("/chat") + "/allowance") {
        parameter("singer", session.profile.id)
        bearerAuth(token())
        header("X-Firebase-AppCheck", proof(context))
    }
    check(response.status.value == 200)
    JSONObject(response.bodyAsText())
}.also { data ->
    session.updateRemaining(data.getInt("remaining"))
    val challenge = data.getJSONObject("challenge")
    val plan = data.getJSONObject("plan")
    session.syncChallenge(data.getString("day"), data.getInt("points"), challenge.getInt("replies"),
        challenge.getBoolean("touched"), challenge.getBoolean("timed"), data.getInt("bonusChats") > 0, data.getBoolean("beginner"),
        companion.progress.GestureGoal.entries.first { it.code == plan.getString("gesture") }, plan.getInt("minutes"))
}

suspend fun createSession(context: Context, scope: CoroutineScope, profile: CharacterProfile): Session {
    val endpoint = BuildConfig.CHAT_ENDPOINT
    val offline = BuildConfig.DEBUG && endpoint.isEmpty()
    val provider = if (offline) companion.ui.offlineProvider(applicationStrings(context), profile.greeting)
    else if (endpoint.isEmpty()) ConversationProvider { error("Chat disabled") }
    else CloudflareProvider(client, endpoint, { proof(context) }, ::token)
    val store = AndroidStore.open(context, singer(profile.id))
    scope.coroutineContext.job.invokeOnCompletion { store.close() }
    return Session(
        profile.copy(greeting = singer(profile.id).pickGreeting(context)),
        provider, store, scope, strings = applicationStrings(context), offline = offline, available = offline || endpoint.isNotEmpty(),
        reportActivity = { event ->
            withContext(Dispatchers.IO) {
                val response = client.post(endpoint.removeSuffix("/chat") + "/activity") {
                    parameter("event", event)
                    parameter("singer", profile.id)
                    bearerAuth(token())
                    header("X-Firebase-AppCheck", proof(context))
                }
                check(response.status.value == 204)
                response.headers["X-Challenge-Earned"] == "1"
            }
        },
        resetTime = { android.text.format.DateFormat.getTimeFormat(context).format(nextChatReset()) },
        day = { japanDate() }
    )
}
