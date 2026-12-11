package com.example.tts

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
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
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class SystemVoiceInfo(
  val name: String,
  val label: String,
  val localeTag: String,
  val isLocal: Boolean,
  val isLikelyMale: Boolean,
)

object WavAudioUtils {

  fun readWavAsMonoFloat(file: File): Pair<FloatArray, Int> {
    val bytes = file.readBytes()
    require(bytes.size >= 44 && String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF") {
      "File audio bukan WAV PCM yang valid."
    }
    val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    var pos = 12
    var sampleRate = 22050
    var channels = 1
    var bitsPerSample = 16
    var dataOffset = -1
    var dataSize = 0

    while (pos + 8 <= bytes.size) {
      val chunkId = String(bytes, pos, 4, Charsets.US_ASCII)
      val chunkSize = buf.getInt(pos + 4)
      val bodyPos = pos + 8
      if (chunkId == "fmt " && bodyPos + 16 <= bytes.size) {
        channels = buf.getShort(bodyPos + 2).toInt().coerceAtLeast(1)
        sampleRate = buf.getInt(bodyPos + 4).coerceAtLeast(8000)
        bitsPerSample = buf.getShort(bodyPos + 14).toInt().coerceAtLeast(8)
      } else if (chunkId == "data") {
        dataOffset = bodyPos
        dataSize = min(max(0, chunkSize), bytes.size - bodyPos)
        break
      }
      val paddedSize = chunkSize + (chunkSize and 1)
      pos = bodyPos + max(0, paddedSize)
    }

    require(dataOffset >= 0 && dataSize > 0) { "Chunk data WAV kosong." }
    val bytesPerSample = max(1, bitsPerSample / 8)
    val frameCount = dataSize / (bytesPerSample * channels)
    val out = FloatArray(frameCount)

    for (f in 0 until frameCount) {
      var sum = 0f
      for (c in 0 until channels) {
        val off = dataOffset + (f * channels + c) * bytesPerSample
        val sample = when (bitsPerSample) {
          8 -> ((bytes[off].toInt() and 0xFF) - 128) / 128f
          16 -> buf.getShort(off) / 32768f
          else -> buf.getShort(off) / 32768f
        }
        sum += sample
      }
      out[f] = (sum / channels).coerceIn(-1f, 1f)
    }
    return out to sampleRate
  }

  fun writeWavFile(samples: FloatArray, sampleRate: Int, outFile: File) {
    outFile.parentFile?.mkdirs()
    val numSamples = samples.size
    val dataBytes = numSamples * 2
    val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
      put("RIFF".toByteArray(Charsets.US_ASCII))
      putInt(36 + dataBytes)
      put("WAVE".toByteArray(Charsets.US_ASCII))
      put("fmt ".toByteArray(Charsets.US_ASCII))
      putInt(16)
      putShort(1)
      putShort(1)
      putInt(sampleRate)
      putInt(sampleRate * 2)
      putShort(2)
      putShort(16)
      put("data".toByteArray(Charsets.US_ASCII))
      putInt(dataBytes)
    }
    val pcm = ByteBuffer.allocate(dataBytes).order(ByteOrder.LITTLE_ENDIAN)
    for (s in samples) {
      val clamped = (s.coerceIn(-1f, 1f) * 32767f).toInt().toShort()
      pcm.putShort(clamped)
    }
    FileOutputStream(outFile).use { fos ->
      fos.write(header.array())
      fos.write(pcm.array())
    }
  }

  fun trimSilence(samples: FloatArray, sampleRate: Int, threshold: Float = 0.008f): FloatArray {
    if (samples.isEmpty()) return samples
    val pad = (sampleRate * 0.03f).toInt()
    var first = 0
    while (first < samples.size && abs(samples[first]) < threshold) first++
    if (first >= samples.size) return samples
    var last = samples.lastIndex
    while (last > first && abs(samples[last]) < threshold) last--
    val start = max(0, first - pad)
    val end = min(samples.size, last + 1 + pad)
    return samples.copyOfRange(start, end)
  }

  fun resampleCubic(samples: FloatArray, srcRate: Int, dstRate: Int): FloatArray {
    if (samples.isEmpty() || srcRate <= 0 || dstRate <= 0 || srcRate == dstRate) {
      return samples.copyOf()
    }
    val ratio = srcRate.toDouble() / dstRate.toDouble()
    val outLen = max(1, (samples.size / ratio).toInt())
    val out = FloatArray(outLen)
    for (i in 0 until outLen) {
      val x = i * ratio
      val idx = x.toInt()
      val t = (x - idx).toFloat()
      val y0 = samples[max(0, idx - 1)]
      val y1 = samples[min(samples.lastIndex, idx)]
      val y2 = samples[min(samples.lastIndex, idx + 1)]
      val y3 = samples[min(samples.lastIndex, idx + 2)]
      val c0 = y1
      val c1 = 0.5f * (y2 - y0)
      val c2 = y0 - 2.5f * y1 + 2f * y2 - 0.5f * y3
      val c3 = 0.5f * (y3 - y0) + 1.5f * (y1 - y2)
      out[i] = (((c3 * t + c2) * t + c1) * t + c0).coerceIn(-1f, 1f)
    }
    return out
  }

  fun downsampleWaveform(samples: FloatArray, barCount: Int = 56): List<Float> {
    if (barCount <= 0) return emptyList()
    if (samples.isEmpty()) return List(barCount) { 0.15f }
    val step = max(1, samples.size / barCount)
    val raw = FloatArray(barCount)
    var globalMax = 0.001f
    for (b in 0 until barCount) {
      val start = min(samples.size - 1, b * step)
      val end = min(samples.size, start + step)
      var peak = 0f
      for (i in start until end) {
        val a = abs(samples[i])
        if (a > peak) peak = a
      }
      raw[b] = peak
      if (peak > globalMax) globalMax = peak
    }
    return raw.map { v -> (v / globalMax).coerceIn(0.10f, 1.0f) }
  }

  fun extractWaveformBarsFromUri(context: Context, uri: Uri, barCount: Int = 56): List<Float> {
    // Try direct WAV decode first if RIFF header present
    runCatching {
      val tmp = File(context.cacheDir, "wf_probe_${System.nanoTime()}.tmp")
      try {
        context.contentResolver.openInputStream(uri)?.use { input ->
          tmp.outputStream().use { out -> input.copyTo(out) }
        }
        if (tmp.length() in 48..25_000_000) {
          val head = ByteArray(4)
          tmp.inputStream().use { it.read(head) }
          if (String(head, Charsets.US_ASCII) == "RIFF") {
            val (samples, _) = readWavAsMonoFloat(tmp)
            return downsampleWaveform(samples, barCount)
          }
        }
      } finally {
        runCatching { tmp.delete() }
      }
    }

    // Fallback: decode compressed audio via MediaExtractor + MediaCodec (first ~80k PCM samples)
    val extractor = MediaExtractor()
    var codec: MediaCodec? = null
    return try {
      extractor.setDataSource(context, uri, null)
      var audioTrack = -1
      var format: MediaFormat? = null
      for (i in 0 until extractor.trackCount) {
        val fmt = extractor.getTrackFormat(i)
        val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
        if (mime.startsWith("audio/")) {
          audioTrack = i
          format = fmt
          break
        }
      }
      if (audioTrack < 0 || format == null) return defaultOrganicWaveform(barCount)
      extractor.selectTrack(audioTrack)
      val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
      codec = MediaCodec.createDecoderByType(mime).apply {
        configure(format, null, null, 0)
        start()
      }
      val info = MediaCodec.BufferInfo()
      val buckets = FloatArray(barCount)
      var totalSeen = 0
      var eos = false
      var loops = 0
      while (!eos && loops < 120) {
        loops++
        val inIdx = codec.dequeueInputBuffer(5_000)
        if (inIdx >= 0) {
          val buf = codec.getInputBuffer(inIdx)!!
          val sampleSize = extractor.readSampleData(buf, 0)
          if (sampleSize < 0) {
            codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            eos = true
          } else {
            codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
            extractor.advance()
          }
        }
        val outIdx = codec.dequeueOutputBuffer(info, 5_000)
        if (outIdx >= 0) {
          val outBuf = codec.getOutputBuffer(outIdx)
          if (outBuf != null && info.size > 0) {
            val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            val count = shortBuf.remaining()
            for (i in 0 until count step 8) {
              val amp = abs(shortBuf.get(i).toFloat() / 32768f)
              val bucket = (totalSeen % barCount)
              if (amp > buckets[bucket]) buckets[bucket] = amp
              totalSeen++
            }
          }
          codec.releaseOutputBuffer(outIdx, false)
          if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
        }
      }
      val mx = buckets.maxOrNull()?.takeIf { it > 0.01f } ?: 1f
      buckets.map { (it / mx).coerceIn(0.12f, 1f) }
    } catch (_: Throwable) {
      defaultOrganicWaveform(barCount)
    } finally {
      runCatching { codec?.stop(); codec?.release() }
      runCatching { extractor.release() }
    }
  }

  fun defaultOrganicWaveform(barCount: Int = 56): List<Float> {
    return List(barCount) { idx ->
      val x = idx.toFloat() / max(1, barCount - 1)
      val env = 0.35f + 0.45f * abs(sin(x * Math.PI * 5.2)).toFloat() +
        0.2f * abs(sin(x * Math.PI * 13.7)).toFloat()
      env.coerceIn(0.12f, 0.96f)
    }
  }
}

/**
 * Lightweight Android System / Google Neural TTS engine for voiceover synthesis.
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
        (lowerName.contains("male") && !lowerName.contains("female")) ||
        (featuresStr.contains("male") && !featuresStr.contains("female"))
      val isLikelyFemale = !isLikelyMale && (
        lowerName.contains("idd") ||
          lowerName.contains("idc") ||
          lowerName.contains("dfz") ||
          lowerName.contains("female") ||
          featuresStr.contains("female")
        )

      val langTag = if (isId) "Indonesia" else (v.locale?.displayLanguage?.takeIf { it.isNotBlank() } ?: "Umum")
      val genderTag = when {
        isLikelyMale -> "Male"
        isLikelyFemale -> "Female"
        else -> "Standard"
      }
      val shortCode = v.name.substringAfterLast("-x-").substringBefore("-").take(8).ifBlank { v.name.take(8) }
      val netTag = if (v.isNetworkConnectionRequired) "Online" else "Local"
      SystemVoiceInfo(
        name = v.name,
        label = "$langTag • $genderTag ($shortCode) [$netTag]",
        localeTag = v.locale?.toLanguageTag() ?: "id-ID",
        isLocal = !v.isNetworkConnectionRequired,
        isLikelyMale = isLikelyMale,
      )
    }.sortedWith(
      compareByDescending<SystemVoiceInfo> {
        it.localeTag.startsWith("id", ignoreCase = true) || it.localeTag.startsWith("in", ignoreCase = true)
      }
        .thenByDescending { it.isLocal }
        .thenByDescending { it.isLikelyMale }
        .thenBy { it.label },
    )
  }

  suspend fun synthesizeToWavFile(
    text: String,
    voiceName: String?,
    pitch: Float,
    speechRate: Float,
    outFile: File,
    targetSampleRate: Int = 22050,
  ): Pair<File, List<Float>> = synthMutex.withLock {
    val cleanText = text.trim()
    require(cleanText.isNotEmpty()) { "Teks voiceover kosong." }

    val engine = ensureTts()
      ?: throw IllegalStateException("Google / Sistem TTS tidak tersedia di perangkat ini.")

    val chosenVoice = if (!voiceName.isNullOrBlank()) {
      runCatching { engine.voices?.firstOrNull { it.name == voiceName } }.getOrNull()
    } else null

    withContext(Dispatchers.Main) {
      if (chosenVoice != null) {
        engine.voice = chosenVoice
      } else {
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
        engine.synthesizeToFile(cleanText, params, tempFile, utteranceId)
      }
      if (rc != TextToSpeech.SUCCESS) {
        pendingUtterances.remove(utteranceId)
        throw IllegalStateException("Gagal memanggil sintesis TTS sistem.")
      }

      val res = withTimeoutOrNull(25_000L) { done.await() }
        ?: throw IllegalStateException("Waktu sintesis TTS sistem habis.")
      res.getOrThrow()

      val (trimmed, bars) = withContext(Dispatchers.IO) {
        val (rawSamples, srcRate) = WavAudioUtils.readWavAsMonoFloat(tempFile)
        val clean = WavAudioUtils.trimSilence(rawSamples, srcRate)
        val resampled = WavAudioUtils.resampleCubic(clean, srcRate, targetSampleRate)
        WavAudioUtils.writeWavFile(resampled, targetSampleRate, outFile)
        resampled to WavAudioUtils.downsampleWaveform(resampled, 56)
      }
      outFile to bars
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
