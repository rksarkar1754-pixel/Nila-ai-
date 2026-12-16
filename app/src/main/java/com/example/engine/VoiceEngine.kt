package com.example.engine

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.data.NoiseCancellationMode
import com.example.data.VoiceLanguage
import com.example.data.VoiceOption
import com.example.service.DiagnosticLogBus
import java.util.Locale
import java.util.UUID

class VoiceEngine(
    private val context: Context,
    private val onPartialSpeech: (String) -> Unit,
    private val onFinalSpeech: (String) -> Unit,
    private val onRmsChanged: (Float) -> Unit,
    private val onListeningEnded: (errorCode: Int?) -> Unit,
    private val onSpeakingStateChanged: (Boolean) -> Unit
) {
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var isListeningActive = false
    private var currentNoiseMode = NoiseCancellationMode.NORMAL
    private var currentVoiceOption = VoiceOption.KORE
    private var currentLanguage = VoiceLanguage.BENGALI
    private var audioTrack: AudioTrack? = null

    init {
        initTts()
    }

    private fun initTts() {
        tts = TextToSpeech(context.applicationContext) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) {
                applyVoiceAndLanguage(currentVoiceOption, currentLanguage)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        onSpeakingStateChanged(true)
                    }

                    override fun onDone(utteranceId: String?) {
                        onSpeakingStateChanged(false)
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        onSpeakingStateChanged(false)
                    }
                })
                DiagnosticLogBus.log("VoiceEngine", "TextToSpeech engine ready")
            } else {
                DiagnosticLogBus.log("VoiceEngine", "TextToSpeech init failed ($status)", isError = true)
            }
        }
    }

    fun configure(
        voiceOption: VoiceOption,
        language: VoiceLanguage,
        noiseMode: NoiseCancellationMode
    ) {
        currentVoiceOption = voiceOption
        currentLanguage = language
        currentNoiseMode = noiseMode
        if (ttsReady) {
            applyVoiceAndLanguage(voiceOption, language)
        }
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        runCatching {
            when (noiseMode) {
                NoiseCancellationMode.STRONG -> {
                    audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
                }
                NoiseCancellationMode.NORMAL, NoiseCancellationMode.OFF -> {
                    audioManager.mode = AudioManager.MODE_NORMAL
                }
            }
        }
    }

    private fun applyVoiceAndLanguage(voiceOption: VoiceOption, language: VoiceLanguage) {
        val engine = tts ?: return
        val preferredLocale = when (language) {
            VoiceLanguage.BENGALI, VoiceLanguage.AUTO -> Locale.forLanguageTag("bn-BD")
            VoiceLanguage.ENGLISH -> Locale.US
        }
        val res = engine.setLanguage(preferredLocale)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            // Fallback to bn-IN if bn-BD unavailable on device
            val fallbackLocale = Locale.forLanguageTag("bn-IN")
            val fbRes = engine.setLanguage(fallbackLocale)
            if (fbRes == TextToSpeech.LANG_MISSING_DATA || fbRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.US)
            }
        }
        engine.setPitch(voiceOption.ttsPitch)
        engine.setSpeechRate(voiceOption.ttsRate)
    }

    fun startListening(language: VoiceLanguage, noiseMode: NoiseCancellationMode) {
        currentLanguage = language
        currentNoiseMode = noiseMode
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            DiagnosticLogBus.log("VoiceEngine", "SpeechRecognizer unavailable on device", isError = true)
            onListeningEnded(SpeechRecognizer.ERROR_CLIENT)
            return
        }

        stopSpeaking()
        if (speechRecognizer == null) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(createRecognitionListener())
            }
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.speechLocaleTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language.speechLocaleTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            if (noiseMode == NoiseCancellationMode.STRONG) {
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1200L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1100L)
            }
        }

        isListeningActive = true
        speechRecognizer?.startListening(intent)
        DiagnosticLogBus.log("VoiceEngine", "Listening started (lang=${language.speechLocaleTag}, nc=${noiseMode.id})")
    }

    fun stopListening() {
        isListeningActive = false
        runCatching { speechRecognizer?.stopListening() }
        onRmsChanged(0f)
    }

    fun cancelListening() {
        isListeningActive = false
        runCatching { speechRecognizer?.cancel() }
        onRmsChanged(0f)
    }

    fun speak(text: String) {
        if (text.isBlank()) return
        if (!ttsReady) {
            DiagnosticLogBus.log("VoiceEngine", "TTS not ready; skipping speech playback")
            return
        }
        applyVoiceAndLanguage(currentVoiceOption, currentLanguage)
        val utteranceId = UUID.randomUUID().toString()
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    fun playPcm24kAudio(pcmBytes: ByteArray) {
        if (pcmBytes.isEmpty()) return
        runCatching {
            if (audioTrack == null) {
                val minBuf = AudioTrack.getMinBufferSize(
                    24000,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                audioTrack = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(24000)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(maxOf(minBuf, pcmBytes.size * 2))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
                audioTrack?.play()
            }
            audioTrack?.write(pcmBytes, 0, pcmBytes.size)
        }
    }

    fun stopSpeaking() {
        runCatching { tts?.stop() }
        runCatching { audioTrack?.pause(); audioTrack?.flush() }
        onSpeakingStateChanged(false)
    }

    private fun createRecognitionListener() = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            onRmsChanged(0.12f)
        }

        override fun onBeginningOfSpeech() {}

        override fun onRmsChanged(rmsdB: Float) {
            val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            val gated = if (normalized < currentNoiseMode.rmsGate) 0.04f else normalized
            onRmsChanged(gated)
        }

        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {
            onRmsChanged(0f)
        }

        override fun onError(error: Int) {
            isListeningActive = false
            onRmsChanged(0f)
            onListeningEnded(error)
        }

        override fun onResults(results: Bundle?) {
            isListeningActive = false
            onRmsChanged(0f)
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            val best = matches.firstOrNull()?.trim().orEmpty()
            if (best.isNotBlank()) {
                onFinalSpeech(best)
            } else {
                onListeningEnded(SpeechRecognizer.ERROR_NO_MATCH)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()?.trim().orEmpty()
            if (partial.isNotBlank()) {
                onPartialSpeech(partial)
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    fun destroy() {
        cancelListening()
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = null
        runCatching { tts?.stop(); tts?.shutdown() }
        tts = null
        runCatching { audioTrack?.release() }
        audioTrack = null
    }
}
