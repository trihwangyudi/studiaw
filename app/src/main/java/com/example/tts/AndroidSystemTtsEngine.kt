package com.example.tts

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Mesin suara kedua menggunakan Google / Android Neural TTS bawaan perangkat.
 * Menghasilkan audio WAV organik (termasuk suara cowok & cewek Bahasa Indonesia dari HP)
 * yang lalu dipoles EQ, reverb & dicampur mulus dengan SFX kucing.
 */
class AndroidSystemTtsEngine(private val context: Context) {

  private val initMutex = Mutex()
  private val synthMutex = Mutex()
  private var tts: TextToSpeech? = null
  private var initSuccess = false
  private val pendingUtterances = ConcurrentHashMap<String, CompletableDeferred<Result<Unit>>>()

  private suspend fun ensureTts(): TextToSpeech? = initMutex.withLock {
    if (tts != null && initSuccess) return tts

    withContext(Dispatchers.Main) {
      tts?.let {
        runCatching {
          it.stop()
          it.shutdown()
        }
      }
      tts = null
      initSuccess = false

      val deferred = CompletableDeferred<Int>()
      lateinit var instance: TextToSpeech
      val listener = TextToSpeech.OnInitListener { status ->
        if (!deferred.isCompleted) deferred.complete(status)
      }

      // Prefer Google TTS package if installed on device, otherwise default system engine
      val googleTts = "com.google.android.tts"
      val hasGoogle = runCatching {
        context.packageManager.getPackageInfo(googleTts, 0)
        true
      }.getOrDefault(false)

      instance = if (hasGoogle) {
        TextToSpeech(context.applicationContext, listener, googleTts)
      } else {
        TextToSpeech(context.applicationContext, listener)
      }

      instance.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) = Unit

        override fun onDone(utteranceId: String?) {
          if (utteranceId != null) {
            pendingUtterances.remove(utteranceId)?.complete(Result.success(Unit))
          }
        }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) {
          if (utteranceId != null) {
            pendingUtterances.remove(utteranceId)?.complete(
              Result.failure(IllegalStateException("Mesin TTS sistem gagal menghasilkan suara.")),
            )
          }
        }

        override fun onError(utteranceId: String?, errorCode: Int) {
          if (utteranceId != null) {
            pendingUtterances.remove(utteranceId)?.complete(
              Result.failure(IllegalStateException("Mesin TTS sistem error (kode $errorCode).")),
            )
          }
        }
      })

      val status = withTimeoutOrNull(7_000L) { deferred.await() } ?: TextToSpeech.ERROR
      if (status == TextToSpeech.SUCCESS) {
        tts = instance
        initSuccess = true
        instance
      } else {
        runCatching { instance.shutdown() }
        null
      }
    }
  }

  suspend fun loadAvailableVoices(): List<SystemVoiceInfo> {
    val engine = ensureTts() ?: return emptyList()
    val rawVoices: Set<Voice> = withContext(Dispatchers.IO) {
      runCatching { engine.voices ?: emptySet() }.getOrDefault(emptySet())
    }

    val idVoices = rawVoices.filter { v ->
      val lang = v.locale?.language?.lowercase().orEmpty()
      lang == "id" || lang == "in"
    }
    // Only show English voices as secondary options if user explicitly opens the list;
    // Indonesian voices always come first, and default falls back to Locale("id", "ID").
    val filtered = if (idVoices.isNotEmpty()) {
      idVoices + rawVoices.filter { v ->
        val lang = v.locale?.language?.lowercase().orEmpty()
        lang == "en"
      }.take(6)
    } else {
      rawVoices.filter { v ->
        val lang = v.locale?.language?.lowercase().orEmpty()
        lang == "id" || lang == "in" || lang == "en"
      }.ifEmpty { rawVoices.toList() }
    }

    return filtered.map { v ->
      val lang = v.locale?.language?.lowercase().orEmpty()
      val isId = lang == "id" || lang == "in"
      val lowerName = v.name.lowercase()
      val featuresStr = v.features?.joinToString(" ")?.lowercase().orEmpty()
      val isLikelyMale = lowerName.contains("ide") ||
        lowerName.contains("idf") ||
        lowerName.contains("male") && !lowerName.contains("female") ||
        featuresStr.contains("male") && !featuresStr.contains("female")
      val isLikelyFemale = !isLikelyMale && (
        lowerName.contains("idd") ||
          lowerName.contains("idc") ||
          lowerName.contains("dfz") ||
          lowerName.contains("female") ||
          featuresStr.contains("female")
        )

      val langTag = if (isId) "Indonesia" else (v.locale?.displayLanguage?.takeIf { it.isNotBlank() } ?: "Umum")
      val genderTag = when {
        isLikelyMale -> "Cowok"
        isLikelyFemale -> "Cewek"
        else -> "Standar"
      }
      val shortCode = v.name.substringAfterLast("-x-").substringBefore("-").take(8).ifBlank { v.name.take(8) }
      val netTag = if (v.isNetworkConnectionRequired) "Online" else "Lokal"
      SystemVoiceInfo(
        name = v.name,
        label = "$langTag • $genderTag ($shortCode) [$netTag]",
        localeTag = v.locale?.toLanguageTag() ?: "id-ID",
        isLocal = !v.isNetworkConnectionRequired,
        isLikelyMale = isLikelyMale,
      )
    }.sortedWith(
      compareByDescending<SystemVoiceInfo> { it.localeTag.startsWith("id", ignoreCase = true) || it.localeTag.startsWith("in", ignoreCase = true) }
        .thenByDescending { it.isLocal }
        .thenByDescending { it.isLikelyMale }
        .thenBy { it.label },
    )
  }

  suspend fun synthesizeToMonoFloat(
    text: String,
    voiceName: String?,
    pitch: Float,
    speechRate: Float,
    targetSampleRate: Int = 22050,
  ): FloatArray = synthMutex.withLock {
    val engine = ensureTts()
      ?: throw IllegalStateException("Google / Sistem TTS tidak tersedia di perangkat ini.")

    val chosenVoice = if (!voiceName.isNullOrBlank()) {
      runCatching { engine.voices?.firstOrNull { it.name == voiceName } }.getOrNull()
    } else null

    withContext(Dispatchers.Main) {
      if (chosenVoice != null) {
        engine.voice = chosenVoice
      } else {
        // Explicitly try Indonesian voices before settling on Locale("id", "ID")
        val idVoice = runCatching {
          engine.voices?.firstOrNull { v ->
            val l = v.locale?.language?.lowercase().orEmpty()
            (l == "id" || l == "in") && !v.isNetworkConnectionRequired
          } ?: engine.voices?.firstOrNull { v ->
            val l = v.locale?.language?.lowercase().orEmpty()
            l == "id" || l == "in"
          }
        }.getOrNull()
        if (idVoice != null) {
          engine.voice = idVoice
        } else {
          engine.language = Locale.forLanguageTag("id-ID")
        }
      }
      engine.setPitch(pitch.coerceIn(0.65f, 1.45f))
      engine.setSpeechRate(speechRate.coerceIn(0.60f, 1.55f))
    }

    val tempFile = File(context.cacheDir, "sys_tts_${System.nanoTime()}.wav")
    val utteranceId = UUID.randomUUID().toString()
    val done = CompletableDeferred<Result<Unit>>()
    pendingUtterances[utteranceId] = done

    try {
      val params = Bundle().apply {
        putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
      }
      val rc = withContext(Dispatchers.Main) {
        engine.synthesizeToFile(text, params, tempFile, utteranceId)
      }
      if (rc != TextToSpeech.SUCCESS) {
        pendingUtterances.remove(utteranceId)
        throw IllegalStateException("Gagal memanggil sintesis TTS sistem.")
      }

      val res = withTimeoutOrNull(25_000L) { done.await() }
        ?: throw IllegalStateException("Waktu sintesis TTS sistem habis.")
      res.getOrThrow()

      val (rawSamples, srcRate) = withContext(Dispatchers.IO) {
        AudioPostProcessor.readWavFileAsMonoFloat(tempFile)
      }
      val trimmed = AudioPostProcessor.trimSilence(rawSamples, srcRate)
      return@withLock AudioPostProcessor.resampleCubic(trimmed, srcRate, targetSampleRate)
    } finally {
      pendingUtterances.remove(utteranceId)
      runCatching { tempFile.delete() }
    }
  }

  fun release() {
    tts?.let {
      runCatching {
        it.stop()
        it.shutdown()
      }
    }
    tts = null
    initSuccess = false
    pendingUtterances.clear()
  }
}
