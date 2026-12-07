package com.example.tts

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/**
 * Kontrak tetap antarmuka semua mesin suara (CETAK BIRU bagian 3):
 * - id: pengenal unik mesin ("hp", "sherpa", "eksternal")
 * - bisaDiolah: true bila menghasilkan audio mentah untuk diolah Penerap & Penyatu
 * - tersedia(): cek kesiapan mesin
 * - sintesis(teks, idSuara, opsi): menghasilkan PCM + penanda waktu kata
 */
interface MesinSuara {
  val id: String
  val nama: String
  val bisaDiolah: Boolean
  fun tersedia(): Boolean
  suspend fun sintesis(
    teks: String,
    idSuara: String? = null,
    opsi: OpsiSintesisMesin = OpsiSintesisMesin(),
  ): HasilSintesisMesin
}

data class OpsiSintesisMesin(
  val pitch: Float = 1.0f,
  val speed: Float = 1.0f,
  val targetSampleRate: Int = 22050,
  val notasi: NotasiKalimat? = null,
  val profil: CharacterVoiceProfile? = null,
)

/**
 * Adaptor Sherpa-ONNX lokal (bisaDiolah = true, mesin utama jalur notasi offline).
 * Menghasilkan suara dasar netral per kata agar batas suku kata proporsional akurat.
 */
class SherpaMesinAdapter(
  private val sherpaEngine: SherpaTtsEngine,
  private val getVoiceByIdOrDefault: (String?) -> InstalledVoiceState?,
) : MesinSuara {
  override val id: String = "sherpa"
  override val nama: String = "Sherpa Indo (Lokal)"
  override val bisaDiolah: Boolean = true

  override fun tersedia(): Boolean {
    val v = getVoiceByIdOrDefault(null)
    return v != null && v.isInstalled
  }

  override suspend fun sintesis(
    teks: String,
    idSuara: String?,
    opsi: OpsiSintesisMesin,
  ): HasilSintesisMesin {
    val voice = getVoiceByIdOrDefault(idSuara)
      ?: throw IllegalStateException("Model Sherpa lokal belum terpasang.")
    require(voice.isInstalled) { "Model '${voice.spec.name}' belum diunduh." }
    val clean = TtsScriptParser.cleanSpokenText(teks)
    require(clean.isNotBlank()) { "Teks ucapan kosong." }

    // Gunakan noise netral (0.72) sesuai SPEK bagian 2 [C]: suara dasar netral tanpa emosi
    val raw = sherpaEngine.generateNeutralSegment(
      voice = voice,
      text = clean,
      speed = opsi.speed.coerceIn(0.70f, 1.40f),
      noiseScale = 0.72f,
      noiseScaleW = 0.88f,
    )
    val durMs = ((raw.first.size.toDouble() / raw.second.toDouble()) * 1000.0).toLong().coerceAtLeast(1L)
    val words = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
    val tanda = buildProportionalWordMarkers(words, 0L, durMs)
    return HasilSintesisMesin(
      audio = raw.first,
      sr = raw.second,
      tanda = tanda,
      engineId = id,
      engineLabel = voice.spec.name,
    )
  }
}

/**
 * Adaptor Google/HP (bisaDiolah = false per aturan CETAK BIRU bagian 3:
 * hanya pratinjau cepat / cadangan saat mesin baru gagal, tanpa voice changer paksa).
 */
class GoogleHpMesinAdapter(
  private val systemEngine: AndroidSystemTtsEngine?,
  private val getSelectedSystemVoice: () -> String?,
) : MesinSuara {
  override val id: String = "hp"
  override val nama: String = "Google / Sistem HP"
  override val bisaDiolah: Boolean = false

  override fun tersedia(): Boolean = systemEngine != null

  override suspend fun sintesis(
    teks: String,
    idSuara: String?,
    opsi: OpsiSintesisMesin,
  ): HasilSintesisMesin {
    val eng = systemEngine ?: throw IllegalStateException("Mesin suara HP belum siap.")
    val clean = TtsScriptParser.cleanSpokenText(teks)
    require(clean.isNotBlank()) { "Teks ucapan kosong." }
    val sr = opsi.targetSampleRate.coerceIn(16000, 48000)
    val raw = eng.synthesizeToMonoFloat(
      text = clean,
      voiceName = idSuara?.takeIf { it.isNotBlank() } ?: getSelectedSystemVoice(),
      pitch = opsi.pitch.coerceIn(0.5f, 2.0f),
      speechRate = opsi.speed.coerceIn(0.5f, 2.0f),
      targetSampleRate = sr,
    )
    val trimmedCandidate = AudioPostProcessor.trimSilence(raw, sr)
    val trimmed = if (trimmedCandidate.isNotEmpty()) trimmedCandidate else raw
    val durMs = ((trimmed.size.toDouble() / sr.toDouble()) * 1000.0).toLong().coerceAtLeast(1L)
    val words = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
    return HasilSintesisMesin(
      audio = trimmed,
      sr = sr,
      tanda = buildProportionalWordMarkers(words, 0L, durMs),
      engineId = id,
      engineLabel = nama,
    )
  }
}

/**
 * Adaptor mesin eksternal HTTP (L7): mendukung VoiceStudio Local API,
 * Colab/VPS WORLD server (/render -> JSON {audio_base64, sr, tanda} atau audio/wav).
 * Bila server mati atau gagal, langsung melempar exception agar scheduler jatuh aman ke Sherpa/HP.
 */
class EksternalHttpMesinAdapter(
  private val getSettings: () -> ExternalEngineSettings,
) : MesinSuara {
  override val id: String = "eksternal"
  override val nama: String = "Eksternal HTTP (WORLD / Server)"
  override val bisaDiolah: Boolean = true

  override fun tersedia(): Boolean {
    val cfg = getSettings()
    return cfg.enabled && cfg.endpointUrl.trim().startsWith("http", ignoreCase = true)
  }

  override suspend fun sintesis(
    teks: String,
    idSuara: String?,
    opsi: OpsiSintesisMesin,
  ): HasilSintesisMesin {
    val cfg = getSettings()
    require(cfg.enabled && cfg.endpointUrl.isNotBlank()) {
      "Server mesin eksternal belum diaktifkan di Pengaturan."
    }
    val endpoint = cfg.endpointUrl.trim()
    val payload = JSONObject().apply {
      put("text", teks)
      put("voice_id", idSuara ?: opsi.profil?.idSuara ?: "default")
      opsi.profil?.let { p ->
        put(
          "tokoh",
          JSONObject().apply {
            put("id", p.id)
            put("nama", p.nama)
            put("pitch_dasar_st", p.pitchDasarSt.toDouble())
            put("formant", p.formantRasio.toDouble())
            put("eq", p.eqPreset.name)
            put("ruang", p.ruang.toDouble())
          },
        )
      }
      opsi.notasi?.let { n ->
        put("notasi", JSONObject(n.toJsonString(pretty = false)))
      }
    }

    var conn: HttpURLConnection? = null
    try {
      conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 7_000
        readTimeout = 25_000
        doOutput = true
        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        if (cfg.apiKey.isNotBlank()) {
          setRequestProperty("Authorization", "Bearer ${cfg.apiKey.trim()}")
          setRequestProperty("xi-api-key", cfg.apiKey.trim())
        }
      }
      BufferedOutputStream(conn.outputStream).use { out ->
        out.write(payload.toString().toByteArray(Charsets.UTF_8))
      }
      val code = conn.responseCode
      if (code !in 200..299) {
        throw IllegalStateException("Server eksternal membalas HTTP $code")
      }
      val ctype = (conn.contentType ?: "").lowercase()
      val bytes = conn.inputStream.use { it.readBytes() }
      if (ctype.contains("audio/wav") || (bytes.size >= 12 && String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF")) {
        val (pcm, sr) = decodeWavBytes(bytes)
        val durMs = ((pcm.size.toDouble() / sr.toDouble()) * 1000.0).toLong().coerceAtLeast(1L)
        val words = teks.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        return HasilSintesisMesin(pcm, sr, buildProportionalWordMarkers(words, 0L, durMs), id, nama)
      } else {
        val json = JSONObject(String(bytes, Charsets.UTF_8))
        val b64 = json.optString("audio_base64", json.optString("wav_base64", ""))
        require(b64.isNotBlank()) { "Respon JSON server eksternal tidak memuat audio_base64." }
        val rawWav = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
        val (pcm, sr) = decodeWavBytes(rawWav)
        val tandaArr = json.optJSONArray("tanda")
        val markers = if (tandaArr != null && tandaArr.length() > 0) {
          (0 until tandaArr.length()).map { i ->
            val tObj = tandaArr.getJSONObject(i)
            TandaKata(
              kata = tObj.optString("kata", ""),
              mulaiMs = tObj.optLong("mulai", 0L),
              selesaiMs = tObj.optLong("selesai", 0L),
            )
          }
        } else {
          val durMs = ((pcm.size.toDouble() / sr.toDouble()) * 1000.0).toLong().coerceAtLeast(1L)
          buildProportionalWordMarkers(teks.trim().split(Regex("\\s+")).filter { it.isNotBlank() }, 0L, durMs)
        }
        return HasilSintesisMesin(pcm, sr, markers, id, nama)
      }
    } finally {
      conn?.disconnect()
    }
  }

  private fun decodeWavBytes(bytes: ByteArray): Pair<FloatArray, Int> {
    val tmp = File.createTempFile("ext_tts_", ".wav")
    return try {
      tmp.writeBytes(bytes)
      AudioPostProcessor.readWavFileAsMonoFloat(tmp)
    } finally {
      tmp.delete()
    }
  }
}

internal fun buildProportionalWordMarkers(
  words: List<String>,
  offsetMs: Long,
  totalDurationMs: Long,
): List<TandaKata> {
  if (words.isEmpty()) return emptyList()
  val totalChars = words.sumOf { it.length.coerceAtLeast(1) }.toDouble()
  var cursor = offsetMs.toDouble()
  val span = totalDurationMs.coerceAtLeast(1L).toDouble()
  return words.map { w ->
    val frac = w.length.coerceAtLeast(1).toDouble() / totalChars
    val start = cursor.toLong()
    cursor += span * frac
    val end = cursor.toLong().coerceAtLeast(start + 1L)
    TandaKata(kata = w, mulaiMs = start, selesaiMs = end)
  }
}
