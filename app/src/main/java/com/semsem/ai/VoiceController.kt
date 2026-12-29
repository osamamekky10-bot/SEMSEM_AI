package com.semsem.ai

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Voice in and voice out.
 * Speaking uses the device Arabic voice (Egyptian when installed, Arabic otherwise).
 * Listening uses the device speech recogniser with ar-EG.
 */
class VoiceController(private val context: Context) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var ready = false
    private var arabicAvailable = false
    private var egyptianAvailable = false
    private var recognizer: SpeechRecognizer? = null

    init {
        tts = TextToSpeech(context.applicationContext, this)
    }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            ready = false
            return
        }
        val engine = tts ?: return
        val egyptian = engine.setLanguage(Locale("ar", "EG"))
        egyptianAvailable = egyptian != TextToSpeech.LANG_MISSING_DATA && egyptian != TextToSpeech.LANG_NOT_SUPPORTED
        if (!egyptianAvailable) {
            val arabic = engine.setLanguage(Locale("ar"))
            arabicAvailable = arabic != TextToSpeech.LANG_MISSING_DATA && arabic != TextToSpeech.LANG_NOT_SUPPORTED
        } else {
            arabicAvailable = true
        }
        engine.setSpeechRate(0.97f)
        engine.setPitch(1.0f)
        ready = true
    }

    fun status(): VoiceStatus = when {
        tts == null -> VoiceStatus.Unavailable
        !ready -> VoiceStatus.Loading
        egyptianAvailable -> VoiceStatus.Egyptian
        arabicAvailable -> VoiceStatus.ArabicOnly
        else -> VoiceStatus.NoArabicVoice
    }

    fun canListen(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun speak(text: String) {
        val engine = tts ?: return
        if (!ready) return
        val clean = text
            .replace(Regex("[*_#`>\\[\\]]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (clean.isEmpty()) return
        engine.speak(clean.take(700), TextToSpeech.QUEUE_FLUSH, null, "semsem_reply")
    }

    fun stopSpeaking() {
        tts?.stop()
    }

    fun listen(
        onPartial: (String) -> Unit,
        onFinal: (String) -> Unit,
        onError: (String) -> Unit,
        onSpeechEnd: () -> Unit = {}
    ) {
        if (!canListen()) {
            onError("التعرف على الصوت مش متاح على الجهاز ده. تقدر تكتب بدل ما تتكلم.")
            return
        }
        try {
            recognizer?.destroy()
        } catch (_: Throwable) {
        }
        val engine = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = engine
        engine.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                onSpeechEnd()
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}

            override fun onPartialResults(partialResults: Bundle?) {
                val text = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                if (text.isNotBlank()) onPartial(text)
            }

            override fun onResults(results: Bundle?) {
                val text = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                if (text.isBlank()) onError("مسمعتش حاجة. جرّب تاني.") else onFinal(text)
            }

            override fun onError(error: Int) {
                val message = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "مسمعتش حاجة. جرّب تاني."
                    SpeechRecognizer.ERROR_NETWORK,
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "التعرف على الصوت محتاج نت."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "لازم تسمح للميكروفون."
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "الميكروفون مشغول. جرّب بعد لحظة."
                    else -> "حصلت مشكلة في السماع. جرّب تاني."
                }
                onError(message)
            }
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar-EG")
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        try {
            engine.startListening(intent)
        } catch (t: Throwable) {
            onError("مقدرتش أفتح الميكروفون. جرّب تاني.")
        }
    }

    fun cancelListening() {
        try {
            recognizer?.cancel()
            recognizer?.destroy()
        } catch (_: Throwable) {
        }
        recognizer = null
    }

    fun shutdown() {
        cancelListening()
        tts?.stop()
        tts?.shutdown()
        tts = null
    }

    enum class VoiceStatus { Unavailable, Loading, Egyptian, ArabicOnly, NoArabicVoice }
}
