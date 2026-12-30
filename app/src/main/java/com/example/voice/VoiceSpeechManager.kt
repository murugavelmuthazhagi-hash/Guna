package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

private const val TAG = "VoiceSpeechManager"

class VoiceSpeechManager(private val context: Context) {

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _activeUtteranceText = MutableStateFlow<String?>(null)
    val activeUtteranceText: StateFlow<String?> = _activeUtteranceText.asStateFlow()

    private val _speechRate = MutableStateFlow(1.0f)
    val speechRate: StateFlow<Float> = _speechRate.asStateFlow()

    init {
        initTts()
    }

    private fun initTts() {
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val result = tts?.setLanguage(Locale.getDefault())
                    if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                        tts?.setLanguage(Locale.US)
                    }
                    tts?.setSpeechRate(_speechRate.value)
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _isSpeaking.value = true
                        }

                        override fun onDone(utteranceId: String?) {
                            _isSpeaking.value = false
                            _activeUtteranceText.value = null
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            _isSpeaking.value = false
                            _activeUtteranceText.value = null
                        }
                    })
                    ttsReady = true
                } else {
                    Log.w(TAG, "TextToSpeech init failed with status $status")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize TextToSpeech", e)
        }
    }

    fun setSpeechRate(rate: Float) {
        val clamped = rate.coerceIn(0.75f, 1.5f)
        _speechRate.value = clamped
        try {
            tts?.setSpeechRate(clamped)
        } catch (_: Exception) {
            // Safe ignore if TTS isn't ready
        }
    }

    fun isRecognitionAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun startListening(
        languageName: String,
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onError("Speech recognition is not available on this device. You can type your question below.")
            return
        }

        stopSpeaking()
        stopListening()

        try {
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            speechRecognizer = recognizer
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _isListening.value = true
                    _partialTranscript.value = ""
                }

                override fun onBeginningOfSpeech() = Unit

                override fun onRmsChanged(rmsdB: Float) {
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    _rmsLevel.value = normalized
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    _isListening.value = false
                    _rmsLevel.value = 0f
                }

                override fun onError(error: Int) {
                    _isListening.value = false
                    _rmsLevel.value = 0f
                    val msg = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH ->
                            "I didn't catch that. Tap the mic and speak clearly."
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                            "No speech detected. Tap the microphone whenever you're ready."
                        SpeechRecognizer.ERROR_AUDIO ->
                            "Audio recording error. Please check your microphone."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                            "Microphone permission is required for Voice Assistant."
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                            "Network issue during voice recognition. Please try again."
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                            "Voice recognizer is busy. Please wait a moment and try again."
                        else -> "Could not recognize speech right now. Please try again."
                    }
                    onError(msg)
                }

                override fun onResults(results: Bundle?) {
                    _isListening.value = false
                    _rmsLevel.value = 0f
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val spoken = matches?.firstOrNull()?.trim().orEmpty()
                    if (spoken.isNotEmpty()) {
                        _partialTranscript.value = ""
                        onResult(spoken)
                    } else {
                        onError("I didn't catch any words. Please try again.")
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val text = matches?.firstOrNull().orEmpty()
                    if (text.isNotBlank()) {
                        _partialTranscript.value = text
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeForLanguage(languageName).toLanguageTag())
            }
            recognizer.startListening(intent)
        } catch (e: Exception) {
            _isListening.value = false
            Log.e(TAG, "Failed to start listening", e)
            onError("Unable to start the microphone on this device.")
        }
    }

    fun stopListening() {
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
            // Safe teardown
        } finally {
            speechRecognizer = null
            _isListening.value = false
            _rmsLevel.value = 0f
        }
    }

    fun speak(
        text: String,
        languageName: String,
        onError: ((String) -> Unit)? = null
    ) {
        if (!ttsReady) {
            onError?.invoke("Voice playback is still warming up. Please try again in a moment.")
            return
        }
        if (text.isBlank()) return
        try {
            val clean = text
                .replace(Regex("```[\\s\\S]*?```"), " Here is the code snippet on your screen. ")
                .replace(Regex("[*_#`]+"), "")
                .trim()
            if (clean.isEmpty()) return

            val targetLocale = localeForLanguage(languageName)
            val langResult = tts?.setLanguage(targetLocale)
            if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                Log.w(TAG, "TTS voice for $languageName not installed; falling back to device default.")
                tts?.setLanguage(Locale.getDefault())
            }
            tts?.setSpeechRate(_speechRate.value)

            val status = tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "coco_utt_${System.currentTimeMillis()}")
            if (status == TextToSpeech.SUCCESS) {
                _isSpeaking.value = true
                _activeUtteranceText.value = text
            } else {
                _isSpeaking.value = false
                _activeUtteranceText.value = null
                onError?.invoke("Unable to read this reply aloud on this device.")
            }
        } catch (e: Exception) {
            Log.e(TAG, "TTS speak failed", e)
            _isSpeaking.value = false
            _activeUtteranceText.value = null
            onError?.invoke("Voice playback failed on this device.")
        }
    }

    fun stopSpeaking() {
        try {
            tts?.stop()
        } catch (_: Exception) {
            // Safe stop
        } finally {
            _isSpeaking.value = false
            _activeUtteranceText.value = null
        }
    }

    fun release() {
        stopListening()
        stopSpeaking()
        try {
            tts?.shutdown()
        } catch (_: Exception) {
            // Safe shutdown
        } finally {
            tts = null
            ttsReady = false
        }
    }

    private fun localeForLanguage(languageName: String): Locale = when (languageName) {
        "Tamil" -> Locale.forLanguageTag("ta-IN")
        "Hindi" -> Locale.forLanguageTag("hi-IN")
        "Spanish" -> Locale.forLanguageTag("es-ES")
        "French" -> Locale.FRANCE
        "German" -> Locale.GERMANY
        "Japanese" -> Locale.JAPAN
        "Arabic" -> Locale.forLanguageTag("ar-SA")
        else -> Locale.ENGLISH
    }
}
