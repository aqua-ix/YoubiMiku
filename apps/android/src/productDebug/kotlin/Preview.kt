package com.aqua_ix.youbimiku

import android.content.Context
import com.google.firebase.FirebaseApp
import java.net.URL
import java.util.UUID
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.*
import org.json.JSONObject

private val enabled get() = BuildConfig.APPLICATION_ID.endsWith(".preview") && BuildConfig.CHAT_ENDPOINT.isNotEmpty()

private fun exchange(secret: String): String {
    require(UUID.fromString(secret).toString() == secret)
    val options = FirebaseApp.getInstance().options
    val url = "https://firebaseappcheck.googleapis.com/v1/projects/${options.gcmSenderId}/apps/" +
        "${options.applicationId}:exchangeDebugToken?key=${options.apiKey}"
    val connection = URL(url).openConnection() as HttpsURLConnection
    try {
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 10000
        connection.readTimeout = 15000
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json")
        val body = JSONObject().put("debugToken", secret).toString()
        connection.outputStream.use { it.write(body.toByteArray()) }
        check(connection.responseCode == 200)
        return JSONObject(connection.inputStream.bufferedReader().use { it.readText() }).getString("token")
    } finally {
        connection.disconnect()
    }
}

internal suspend fun previewProof(context: Context): String? =
    if (!enabled) null else withContext(Dispatchers.IO) {
        if (context.assets.list("")?.contains("personal.connection") != true) return@withContext null
        val secret = context.assets.open("personal.connection").bufferedReader().use { it.readText() }
        exchange(secret)
    }
