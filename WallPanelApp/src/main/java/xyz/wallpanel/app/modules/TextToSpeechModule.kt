/*
 * Copyright (c) 2022 WallPanel
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed
 * under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package xyz.wallpanel.app.modules

import android.content.Context
import android.content.ContextWrapper
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import timber.log.Timber
import xyz.wallpanel.app.BuildConfig
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Module to use Android Text-to-Speech to speak MQTT/HTTP messages.
 */
class TextToSpeechModule(base: Context?) : ContextWrapper(base),
    TextToSpeech.OnInitListener, DefaultLifecycleObserver {

    private var textToSpeech: TextToSpeech? = null
    private val utterancePrefix = BuildConfig.APPLICATION_ID + ".UTTERANCE_ID."
    private var utteranceCounter = 0
    private val mainHandler = Handler(Looper.getMainLooper())
    private val pendingMessages = CopyOnWriteArrayList<String>()

    @Volatile
    var isInitialized: Boolean = false
        private set

    @Volatile
    var statusMessage: String = "initializing"
        private set

    override fun onStart(owner: LifecycleOwner) {
        start()
    }

    fun start() {
        mainHandler.post {
            if (textToSpeech == null) {
                Timber.i("TTS initializing")
                statusMessage = "initializing"
                isInitialized = false
                try {
                    textToSpeech = TextToSpeech(applicationContext, this)
                } catch (e: Exception) {
                    Timber.e(e, "Failed to create TextToSpeech instance")
                    statusMessage = "error: ${e.message}"
                }
            }
        }
    }

    override fun onInit(status: Int) {
        mainHandler.post {
            val tts = textToSpeech
            if (status == TextToSpeech.SUCCESS && tts != null) {
                val engines = try {
                    tts.engines?.map { it.name }.orEmpty()
                } catch (_: Exception) {
                    emptyList()
                }
                val defaultEngine = try {
                    tts.defaultEngine.orEmpty()
                } catch (_: Exception) {
                    ""
                }

                if (engines.isEmpty() && defaultEngine.isEmpty()) {
                    Timber.w("TTS initialized but no speech engines installed on device")
                    isInitialized = false
                    statusMessage = "no_engine_installed"
                    return@post
                }

                val preferredLocales = listOf(Locale.getDefault(), Locale.ITALIAN, Locale.US, Locale.ENGLISH)
                var chosenLocale: Locale? = null
                for (loc in preferredLocales) {
                    val res = tts.setLanguage(loc)
                    if (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED) {
                        chosenLocale = loc
                        break
                    }
                }

                try {
                    tts.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                } catch (e: Exception) {
                    Timber.w(e, "Failed to set TTS AudioAttributes")
                }

                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        Timber.e("TTS error for utterance: $utteranceId")
                    }

                    override fun onStart(utteranceId: String) {
                        Timber.i("TTS onStart: $utteranceId")
                    }

                    override fun onDone(utteranceId: String) {
                        Timber.i("TTS onDone: $utteranceId")
                    }

                    override fun onError(utteranceId: String, errorCode: Int) {
                        Timber.e("TTS onError ($utteranceId). Error code: $errorCode")
                    }
                })

                isInitialized = true
                val localeLabel = chosenLocale?.toLanguageTag() ?: "default"
                statusMessage = "ready (${defaultEngine.ifEmpty { engines.firstOrNull() ?: "system" }}, $localeLabel)"
                Timber.i("TTS initialized successfully: $statusMessage")

                if (pendingMessages.isNotEmpty()) {
                    val toSpeak = pendingMessages.toList()
                    pendingMessages.clear()
                    toSpeak.forEach { speakInternal(it) }
                }
            } else {
                isInitialized = false
                statusMessage = "init_failed (status=$status, no TTS engine?)"
                Timber.e("Error initializing text to speech: $status")
            }
        }
    }

    fun speakText(message: String) {
        val clean = message.trim()
        if (clean.isEmpty()) return
        mainHandler.post {
            if (textToSpeech != null && isInitialized) {
                speakInternal(clean)
            } else {
                Timber.w("TTS not ready ($statusMessage), queuing message and re-initializing")
                pendingMessages.add(clean)
                if (textToSpeech == null || !isInitialized) {
                    try {
                        textToSpeech?.shutdown()
                    } catch (_: Exception) {
                    }
                    textToSpeech = null
                    start()
                }
            }
        }
    }

    private fun speakInternal(message: String) {
        Timber.d("Speak this: $message")
        val params = Bundle().apply {
            putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC)
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
        }
        utteranceCounter += 1
        val result = textToSpeech?.speak(
            message,
            TextToSpeech.QUEUE_ADD,
            params,
            utterancePrefix + utteranceCounter
        )
        if (result == TextToSpeech.ERROR) {
            Timber.e("TTS speak() returned ERROR")
        }
    }

    override fun onDestroy(owner: LifecycleOwner) {
        stop()
    }

    fun stop() {
        mainHandler.post {
            pendingMessages.clear()
            isInitialized = false
            if (textToSpeech != null) {
                try {
                    textToSpeech?.stop()
                    textToSpeech?.shutdown()
                } catch (_: Exception) {
                }
                textToSpeech = null
            }
        }
    }
}
