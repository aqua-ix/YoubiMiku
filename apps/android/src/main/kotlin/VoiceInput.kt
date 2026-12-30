package com.aqua_ix.youbimiku

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay

@Composable
internal fun VoiceInput(onText: (String) -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val deliver by rememberUpdatedState(onText)
    var active by remember { mutableStateOf<SpeechRecognizer?>(null) }
    var error by remember { mutableIntStateOf(0) }

    fun cancel() {
        val recognizer = active ?: return
        active = null
        recognizer.cancel()
        recognizer.destroy()
    }

    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) cancel()
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            cancel()
        }
    }
    LaunchedEffect(error) {
        if (error != 0) {
            delay(2500)
            error = 0
        }
    }
    fun start() {
        if (active != null) return
        error = 0
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            error = R.string.voice_unavailable
            return
        }
        try {
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            active = recognizer
            recognizer.setRecognitionListener(object : RecognitionListener {
                fun finish(text: String?, failure: Int) {
                    if (active !== recognizer) return
                    active = null
                    recognizer.destroy()
                    if (text == null) error = failure else deliver(text)
                }

                override fun onResults(results: Bundle?) {
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull { it.isNotBlank() }
                    finish(text, R.string.voice_retry)
                }

                override fun onError(code: Int) = finish(null, when (code) {
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> R.string.voice_permission
                    SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                    SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> R.string.voice_unavailable
                    else -> R.string.voice_retry
                })

                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            recognizer.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, context.resources.configuration.locales[0].toLanguageTag())
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            })
        } catch (_: SecurityException) {
            cancel()
            error = R.string.voice_permission
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) start() else error = R.string.voice_permission
    }
    val mic = Manifest.permission.RECORD_AUDIO
    val cancelLabel = stringResource(R.string.voice_cancel)
    val listening = active != null
    val toggle: () -> Unit = {
        when {
            listening -> cancel()
            context.checkSelfPermission(mic) == PackageManager.PERMISSION_GRANTED -> start()
            else -> permission.launch(mic)
        }
    }
    if (error != 0) {
        TextButton(onClick = toggle) {
            Text(stringResource(error), style = MaterialTheme.typography.labelSmall, color = Color(0xffa52a42))
        }
    } else IconButton(onClick = toggle) {
        if (listening) {
            Box(Modifier.size(18.dp).background(Color(0xffcf3654), RoundedCornerShape(4.dp))
                .semantics { contentDescription = cancelLabel })
        } else {
            Icon(painterResource(R.drawable.ic_mic), stringResource(R.string.voice_input), tint = Color(0xff344968))
        }
    }
}
