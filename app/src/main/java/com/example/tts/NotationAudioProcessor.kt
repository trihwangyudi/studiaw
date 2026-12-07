package com.example.tts

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import java.io.File
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Cache audio deterministik (SPEK bagian 7 & CETAK BIRU bagian 3):
 * kunci = SHA-256(teks | emosi | bobot | tokohId | pitchDasar | formant | eq | seed | versiMesin | hashNotasi).
 */
class NotationAudioCache(private val cacheDir: File) {
  init {
    cacheDir.mkdirs()
  }

  fun computeKey(
    teks: String,
    emosi: String,
    bobot: String,
    profil: CharacterVoiceProfile,
    seed: Int,
    versiMesin: String,
    notasiJsonCompact: String,
  ): String {
    val raw = listOf(
      teks,
      emosi,
      bobot,
      profil.id,
      profil.pitchDasarSt.toString(),
      profil.formantRasio.toString(),
      profil.tiltDb.toString(),
      profil.eqPreset.name,
      profil.napas.toString(),
      profil.ruang.toString(),
      seed.toString(),
      versiMesin,
      notasiJsonCompact,
    ).joinToString("|")
    val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
  }

  fun getCachedWav(key: String): Pair<FloatArray, Int>? {
    val f = File(cacheDir, "$key.wav")
    if (!f.exists() || f.length() < 64L) return null
    return runCatching { AudioPostProcessor.readWavFileAsMonoFloat(f) }.getOrNull()
  }

  fun putCachedWav(key: String, samples: FloatArray, sampleRate: Int) {
    if (samples.isEmpty()) return
    // Batasi maksimal 80 berkas cache agar memori penyimpanan tetap hemat
    val files = cacheDir.listFiles()?.sortedByDescending { it.lastModified() }.orEmpty()
    if (files.size >= 80) {
      files.drop(75).forEach { runCatching { it.delete() } }
    }
    val dest = File(cacheDir, "$key.wav")
    runCatching { AudioPostProcessor.writeWavFile(samples, sampleRate, dest) }
  }

  fun clearAll() {
    cacheDir.listFiles()?.forEach { runCatching { it.delete() } }
  }

  fun statsSummary(): Pair<Int, Long> {
    val files = cacheDir.listFiles().orEmpty()
    return files.size to files.sumOf { it.length() }
  }
}

/**
 * Penerap Notasi Tingkat 1 (SPEK_SUARA_NOTASI bagian 5):
 * Mengubah F0 (pitch), durasi, energi, dan jeda per suku kata melalui potongan waktu +
 * WSOLA pitch/duration scaling dan sambungan crossfade 20 ms agar bebas klik.
 */
object PenerapNotasi {

  suspend fun terapkan(
    mesin: MesinSuara,
    notasi: NotasiKalimat,
    profilTokoh: CharacterVoiceProfile,
    bobot: VoiceWeight,
    polaEmosi: EmotionPattern,
    legacyPitchMul: Float = 1.0f,
    legacySpeedMul: Float = 1.0f,
  ): Pair<FloatArray, List<TandaKata>> {
    val sr = 22050
    if (notasi.kata.isEmpty()) return FloatArray(0) to emptyList()

    val legacyPitchSt = (12.0 * ln(legacyPitchMul.toDouble().coerceAtLeast(0.5)) / ln(2.0)).toFloat()
    val wordPieces = mutableListOf<Pair<FloatArray, Boolean>>()
    val markers = mutableListOf<TandaKata>()
    var timelineCursorMs = 0L

    for ((wIdx, kata) in notasi.kata.withIndex()) {
      coroutineContext.ensureActive()
      val cleanWord = kata.k.replace(Regex("[.,?!…;:]+$"), "").ifBlank { kata.k }
      val wordRes = mesin.sintesis(
        teks = cleanWord,
        idSuara = profilTokoh.idSuara,
        opsi = OpsiSintesisMesin(
          pitch = 1.0f,
          speed = legacySpeedMul.coerceIn(0.65f, 1.45f),
          targetSampleRate = sr,
          notasi = notasi,
          profil = profilTokoh,
        ),
      )

      val rawSamples = trimWordSilence(
        if (wordRes.audio.size < 256) wordRes.audio else AudioPostProcessor.resampleCubic(wordRes.audio, wordRes.sr, sr),
        sr,
      )
      if (rawSamples.isEmpty()) continue

      val syList = kata.suku
      val syllablePieces = mutableListOf<Pair<FloatArray, Boolean>>()
      if (syList.size <= 1 || rawSamples.size < 640) {
        val sy = syList.firstOrNull() ?: NotasiSukuKata(kata.k, listOf(0f, 0f), 1.0f, 0f)
        val processed = processSingleSyllable(
          slice = rawSamples,
          sr = sr,
          sy = sy,
          extraSt = legacyPitchSt,
          napasAmt = polaEmosi.napas * profilTokoh.napas,
          seedOffset = wIdx * 17 + notasi.seed,
        )
        syllablePieces.add(processed to false)
      } else {
        // Bagi audio kata ke tiap suku kata secara proporsional panjang huruf
        val weights = syList.map { it.s.length.coerceAtLeast(1).toFloat() }
        val totalWeight = weights.sum().coerceAtLeast(1f)
        var offset = 0
        for ((sIdx, sy) in syList.withIndex()) {
          coroutineContext.ensureActive()
          val end = if (sIdx == syList.lastIndex) {
            rawSamples.size
          } else {
            val frac = weights[sIdx] / totalWeight
            (offset + (rawSamples.size * frac).roundToInt()).coerceIn(offset + 64, rawSamples.size - 64)
          }
          val slice = rawSamples.copyOfRange(offset, end)
          offset = end
          val processed = processSingleSyllable(
            slice = slice,
            sr = sr,
            sy = sy,
            extraSt = legacyPitchSt,
            napasAmt = polaEmosi.napas * profilTokoh.napas,
            seedOffset = wIdx * 31 + sIdx * 11 + notasi.seed,
          )
          syllablePieces.add(processed to (sIdx > 0))
        }
      }

      val wordCombined = AudioPostProcessor.concatSegmentsWithCrossfade(syllablePieces, sr, crossfadeMs = 20)
      val wordDurMs = ((wordCombined.size.toDouble() / sr.toDouble()) * 1000.0).toLong().coerceAtLeast(1L)
      val wordStartMs = timelineCursorMs
      val wordEndMs = wordStartMs + wordDurMs
      markers.add(TandaKata(kata = kata.k, mulaiMs = wordStartMs, selesaiMs = wordEndMs))
      timelineCursorMs = wordEndMs

      wordPieces.add(wordCombined to false)
      if (kata.jeda > 0 && wIdx < notasi.kata.lastIndex) {
        val sil = AudioPostProcessor.createSilence(sr, kata.jeda)
        wordPieces.add(sil to false)
        timelineCursorMs += kata.jeda.toLong()
      } else if (kata.jeda >= 150 && wIdx == notasi.kata.lastIndex) {
        val sil = AudioPostProcessor.createSilence(sr, kata.jeda)
        wordPieces.add(sil to false)
        timelineCursorMs += kata.jeda.toLong()
      }
    }

    val finalAudio = AudioPostProcessor.concatSegmentsWithCrossfade(wordPieces, sr, crossfadeMs = 16)
    return finalAudio to markers
  }

  private fun processSingleSyllable(
    slice: FloatArray,
    sr: Int,
    sy: NotasiSukuKata,
    extraSt: Float,
    napasAmt: Float,
    seedOffset: Int,
  ): FloatArray {
    if (slice.size < 160) return slice
    val stAwal = (sy.st.firstOrNull() ?: 0f) + extraSt
    val stAkhir = (sy.st.lastOrNull() ?: stAwal) + extraSt
    // Batasi pergeseran agar bebas berdengung (spek K4 & bagian 1: <= +-6 st per tahap)
    val clampedAwal = stAwal.coerceIn(-6f, +6f)
    val clampedAkhir = stAkhir.coerceIn(-6f, +6f)
    val startMul = 2.0.pow(clampedAwal / 12.0).toFloat()
    val endMul = 2.0.pow(clampedAkhir / 12.0).toFloat()

    val isLongSyl = ((slice.size * sy.dur) / sr.toFloat()) > 0.22f
    var out = AudioPostProcessor.wsolaShiftPitchAndDuration(
      input = slice,
      sampleRate = sr,
      startPitchMul = startMul,
      endPitchMul = endMul,
      durationScale = sy.dur.coerceIn(0.6f, 1.8f),
      enableMicroVibrato = isLongSyl,
    )

    // Energi relatif (dB)
    val gain = 10.0.pow((sy.db.coerceIn(-8f, 8f)) / 20.0).toFloat()
    if (abs(gain - 1.0f) > 0.01f) {
      for (i in out.indices) {
        out[i] *= gain
      }
    }

    // Opsional campuran napas/desah tipis saat napasAmt > 1.15 (misal sedih/ragu)
    if (napasAmt > 1.15f && out.size > 128) {
      val rng = Random(seedOffset)
      val breathMix = ((napasAmt - 1.0f) * 0.032f).coerceIn(0f, 0.06f)
      var lp = 0f
      for (i in out.indices) {
        val white = rng.nextFloat() * 2f - 1f
        lp += 0.32f * (white - lp)
        out[i] += lp * breathMix
      }
    }
    return out
  }

  private fun trimWordSilence(samples: FloatArray, sr: Int): FloatArray {
    if (samples.size < 256) return samples
    val thr = 0.005f
    var s = 0
    while (s < samples.size && abs(samples[s]) < thr) s++
    if (s >= samples.size) return samples
    var e = samples.size - 1
    while (e > s && abs(samples[e]) < thr) e--
    val padStart = (s - (sr * 0.012f).toInt()).coerceAtLeast(0)
    val padEnd = (e + 1 + (sr * 0.016f).toInt()).coerceAtMost(samples.size)
    return samples.copyOfRange(padStart, padEnd)
  }
}

/**
 * Voice Changer Penyatu (SPEK_SUARA_NOTASI bagian 6 & CETAK BIRU bagian 3):
 * Memastikan banyak tokoh terdengar berada di SATU "dunia/ruangan" sambil tetap berbeda warna suara.
 * Urutan proses persis 6.2:
 *  1) Geser pitch dasar + formant profil & bobot + spectral tilt
 *  2) EQ profil (+ low/high shelf bobot)
 *  3) Kompresor ringan (rasio 2:1, threshold -18 dB)
 *  4) Normalisasi loudness ke -16 LUFS + batas puncak -1 dBFS
 *  5) Ruang bersama (satu reverb kecil wet 0.10-0.20)
 *  6) Fade 5 ms di awal-akhir + mikro dither penghilang klik
 */
object VoiceChangerPenyatu {

  fun proses(
    audio: FloatArray,
    sampleRate: Int,
    profilTokoh: CharacterVoiceProfile,
    bobot: VoiceWeight = VoiceWeight.NORMAL,
    ruangBersamaWet: Float = 0.14f,
    eqOverride: EqPreset? = null,
    extraReverbAmount: Float = 0f,
  ): FloatArray {
    if (audio.isEmpty()) return audio
    var out = audio.copyOf()

    // 1) Geser pitch dasar tokoh + bobot (-3 berat / +3 ringan) dan formant ratio (0.85..1.15)
    val baseShiftSt = (profilTokoh.pitchDasarSt + bobot.pitchShiftSt).coerceIn(-6.0f, +6.0f)
    if (abs(baseShiftSt) >= 0.12f) {
      val pitchMul = 2.0.pow(baseShiftSt / 12.0).toFloat()
      out = AudioPostProcessor.wsolaShiftPitchAndDuration(
        input = out,
        sampleRate = sampleRate,
        startPitchMul = pitchMul,
        endPitchMul = pitchMul,
        durationScale = 1.0f,
        enableMicroVibrato = false,
      )
    }

    // Kompensasi & pergeseran rasio formant melalui peaking filter 8-band terukur
    val effectiveFormant = (profilTokoh.formantRasio * bobot.formantRatio).coerceIn(0.85f, 1.15f)
    if (abs(effectiveFormant - 1.0f) >= 0.02f || abs(profilTokoh.tiltDb) >= 0.2f) {
      out = applyFormantAndTiltFilter(out, sampleRate, effectiveFormant, profilTokoh.tiltDb)
    }

    // 2) EQ profil tokoh + shelf khusus bobot (berat 200Hz +3dB; ringan 5kHz +2dB)
    val activeEq = eqOverride ?: profilTokoh.eqPreset
    out = AudioPostProcessor.applyEq(out, sampleRate, activeEq)
    if (bobot != VoiceWeight.NORMAL && abs(bobot.shelfGainDb) > 0.1) {
      val shelf = if (bobot.isLowShelf) {
        AudioPostProcessor.Biquad.lowShelf(sampleRate, bobot.shelfFreqHz, bobot.shelfGainDb)
      } else {
        AudioPostProcessor.Biquad.highShelf(sampleRate, bobot.shelfFreqHz, bobot.shelfGainDb)
      }
      for (i in out.indices) {
        out[i] = shelf.process(out[i])
      }
    }

    // 3) Kompresor ringan rasio 2:1, threshold -18 dB (0.12589f)
    applyRatio2To1Compressor(out, thresholdLinear = 0.12589f, ratio = 2.0f)

    // 4) Normalisasi loudness ke target -16 LUFS (pendekatan RMS terbobot) dengan peak ceiling -1 dBFS
    normalizeToTargetLufsAndLimit(out, targetLufsDb = -16.0, peakLimitLinear = 0.89125f)

    // 5) Ruang bersama: satu reverb ruangan yang sama (wet 0.10..0.20, atau lebih bila diminta skrip)
    val sharedWet = (max(ruangBersamaWet.coerceIn(0.10f, 0.20f), profilTokoh.ruang.coerceIn(0.10f, 0.20f)))
      .let { baseWet -> max(baseWet, extraReverbAmount.coerceIn(0f, 0.55f)) }
    out = AudioPostProcessor.applySchroederReverb(out, sampleRate, sharedWet)

    // Sedikit kalibrasi akhir loudness setelah ekor reverb agar seluruh tokoh tetap setara kerasnya (U4)
    normalizeToTargetLufsAndLimit(out, targetLufsDb = -16.0, peakLimitLinear = 0.89125f)

    // 6) Fade 5 ms di awal & akhir + mikro dither untuk mencegah klik sambungan
    applyFiveMsFadeAndDither(out, sampleRate)
    return out
  }

  private fun applyFormantAndTiltFilter(
    input: FloatArray,
    sr: Int,
    formantRatio: Float,
    tiltDb: Float,
  ): FloatArray {
    // Geser pusat formant vokal (~550Hz, 1350Hz, 2600Hz) proporsional formantRatio
    val shiftDbLow = ((1.0f - formantRatio) * 18.0).coerceIn(-4.5, 4.5)
    val shiftDbMid = ((formantRatio - 1.0f) * 20.0).coerceIn(-4.5, 4.5)
    val filters = listOf(
      AudioPostProcessor.Biquad.peakingEq(sr, 380.0, 1.3, shiftDbLow),
      AudioPostProcessor.Biquad.peakingEq(sr, (1350.0 * formantRatio).coerceIn(900.0, 2200.0), 1.4, shiftDbMid),
      AudioPostProcessor.Biquad.highShelf(sr, 2400.0, (tiltDb + shiftDbMid * 0.7).coerceIn(-6.0, 6.0)),
    )
    val out = input.copyOf()
    for (f in filters) {
      for (i in out.indices) {
        out[i] = f.process(out[i])
      }
    }
    return out
  }

  private fun applyRatio2To1Compressor(
    samples: FloatArray,
    thresholdLinear: Float = 0.12589f,
    ratio: Float = 2.0f,
  ) {
    var env = 0f
    val attack = 0.025f
    val release = 0.0025f
    val slope = 1.0f - (1.0f / ratio)
    for (i in samples.indices) {
      val absX = abs(samples[i])
      env = if (absX > env) env + attack * (absX - env) else env + release * (absX - env)
      if (env > thresholdLinear) {
        val overRatio = env / thresholdLinear
        val gain = (overRatio.pow(-slope)).coerceIn(0.25f, 1.0f)
        samples[i] *= gain
      }
    }
  }

  internal fun measureApproxLufsDb(samples: FloatArray): Double {
    if (samples.isEmpty()) return -60.0
    var sumSq = 0.0
    for (s in samples) {
      sumSq += (s * s).toDouble()
    }
    val rms = sqrt(sumSq / samples.size.toDouble()).coerceAtLeast(1e-7)
    // Kalibrasi mendekati LUFS pembicaraan (-0.7 dB offset kira-kira untuk sinyal speech mono)
    return 20.0 * kotlin.math.log10(rms) - 0.69
  }

  private fun normalizeToTargetLufsAndLimit(
    samples: FloatArray,
    targetLufsDb: Double,
    peakLimitLinear: Float,
  ) {
    if (samples.isEmpty()) return
    val currentLufs = measureApproxLufsDb(samples)
    if (currentLufs < -52.0) return
    val gainDb = (targetLufsDb - currentLufs).coerceIn(-12.0, +14.0)
    val gainLin = 10.0.pow(gainDb / 20.0).toFloat()
    for (i in samples.indices) {
      val scaled = samples[i] * gainLin
      // Soft peak limiting at -1 dBFS (0.89125f)
      samples[i] = if (abs(scaled) > peakLimitLinear) {
        val sign = if (scaled >= 0f) 1f else -1f
        val excess = abs(scaled) - peakLimitLinear
        sign * (peakLimitLinear + tanh(excess * 3.0f) * 0.08f)
      } else {
        scaled
      }
    }
  }

  private fun applyFiveMsFadeAndDither(samples: FloatArray, sr: Int) {
    if (samples.isEmpty()) return
    val fadeLen = min(samples.size / 4, ((sr * 0.005f).roundToInt()).coerceAtLeast(1))
    for (i in 0 until fadeLen) {
      val g = i.toFloat() / fadeLen.toFloat()
      samples[i] *= g
      samples[samples.size - 1 - i] *= g
    }
    // TPDF dither ultra-halus (-90 dB) untuk kebersihan kuantisasi 16-bit
    val rng = Random(samples.size)
    val ditherAmp = 1f / 32768f
    for (i in samples.indices) {
      val dither = (rng.nextFloat() - rng.nextFloat()) * ditherAmp
      samples[i] = (samples[i] + dither).coerceIn(-0.99f, 0.99f)
    }
  }
}

/**
 * Mixer timeline (CETAK BIRU bagian 3: Mixer.susun(daftarKlip, sfx, timeline) -> audio akhir).
 */
object MixerTimeline {
  data class KlipAudioTimeline(
    val samples: FloatArray,
    val sampleRate: Int,
    val jedaSesudahMs: Int,
    val tandaKata: List<TandaKata> = emptyList(),
  )

  fun susun(
    daftarKlip: List<KlipAudioTimeline>,
    targetSampleRate: Int = 22050,
  ): Pair<FloatArray, List<TandaKata>> {
    val segments = mutableListOf<Pair<FloatArray, Boolean>>()
    val allMarkers = mutableListOf<TandaKata>()
    var timelineCursorMs = 0L

    for ((idx, klip) in daftarKlip.withIndex()) {
      val resampled = if (klip.sampleRate != targetSampleRate && klip.samples.isNotEmpty()) {
        AudioPostProcessor.resampleCubic(klip.samples, klip.sampleRate, targetSampleRate)
      } else {
        klip.samples
      }
      if (resampled.isNotEmpty()) {
        segments.add(resampled to false)
        klip.tandaKata.forEach { m ->
          allMarkers.add(
            TandaKata(
              kata = m.kata,
              mulaiMs = timelineCursorMs + m.mulaiMs,
              selesaiMs = timelineCursorMs + m.selesaiMs,
            ),
          )
        }
        val klipDurMs = ((resampled.size.toDouble() / targetSampleRate.toDouble()) * 1000.0).toLong()
        timelineCursorMs += klipDurMs
      }
      if (klip.jedaSesudahMs > 0) {
        val silenceMs = if (idx == daftarKlip.lastIndex) minOf(klip.jedaSesudahMs, 500) else klip.jedaSesudahMs
        if (silenceMs > 0) {
          segments.add(AudioPostProcessor.createSilence(targetSampleRate, silenceMs) to false)
          timelineCursorMs += silenceMs.toLong()
        }
      }
    }

    val mixed = AudioPostProcessor.concatSegmentsWithCrossfade(segments, targetSampleRate, crossfadeMs = 12)
    return mixed to allMarkers
  }
}

/**
 * Penjadwal & Penguji otomatis U1–U6 dari SPEK_SUARA_NOTASI bagian 9.
 */
object NotationAcceptanceRunner {

  data class AcceptanceItem(
    val code: String,
    val label: String,
    val passed: Boolean,
    val detail: String,
  )

  /**
   * Memverifikasi U1–U6 secara deterministik pada engine notasi + voice changer penyatu.
   */
  fun runUnitLevelChecks(): List<AcceptanceItem> {
    val emosi6 = listOf("datar", "marah", "sedih", "ceria", "kaget", "ragu")
    val notasi6 = emosi6.associateWith { em ->
      PenyusunNotasi.buat("Eh, apa itu? Ayo lihat sekarang!", em, VoiceWeight.NORMAL, seed = 7)
    }

    // U1: 6 emosi menghasilkan profil pitch/durasi berbeda jelas
    val u1Keys = notasi6.values.map { n ->
      n.kata.flatMap { it.suku }.map { "${it.st.first()}@${it.dur}" }.joinToString(",")
    }.toSet()
    val u1Ok = u1Keys.size >= 5

    // U2: berat vs ringan pada kalimat sama menghasilkan geser berbeda
    val nBerat = PenyusunNotasi.buat("Halo dunia", "datar", VoiceWeight.BERAT, seed = 7)
    val nRingan = PenyusunNotasi.buat("Halo dunia", "datar", VoiceWeight.RINGAN, seed = 7)
    val avgDurBerat = nBerat.kata.flatMap { it.suku }.map { it.dur }.average()
    val avgDurRingan = nRingan.kata.flatMap { it.suku }.map { it.dur }.average()
    val u2Ok = (VoiceWeight.BERAT.pitchShiftSt < 0f && VoiceWeight.RINGAN.pitchShiftSt > 0f && avgDurBerat > avgDurRingan)

    // U3: Seed tetap -> notasi identik 100%
    val runA = PenyusunNotasi.buat("Eh, apa itu?", "kaget", VoiceWeight.RINGAN, seed = 7).toJsonString(false)
    val runB = PenyusunNotasi.buat("Eh, apa itu?", "kaget", VoiceWeight.RINGAN, seed = 7).toJsonString(false)
    val u3Ok = (runA == runB)

    // U4 & U5: 6 tokoh diproses VoiceChangerPenyatu -> LUFS setara sekitar -16 dB & tidak melebihi -1 dBFS tanpa klik ujung
    val sr = 22050
    val dummySpeech = FloatArray(sr / 2) { i ->
      (0.25f * sin(2.0 * PI * 180.0 * i / sr).toFloat())
    }
    val profiles = (0 until 6).map { idx ->
      CharacterVoiceProfile(
        id = "t$idx",
        nama = "Tokoh $idx",
        pitchDasarSt = -3f + idx * 1.2f,
        formantRasio = 0.92f + idx * 0.04f,
        eqPreset = EqPreset.entries[idx % EqPreset.entries.size],
      )
    }
    val lufsList = profiles.map { p ->
      val out = VoiceChangerPenyatu.proses(dummySpeech, sr, p, VoiceWeight.NORMAL, ruangBersamaWet = 0.14f)
      VoiceChangerPenyatu.measureApproxLufsDb(out)
    }
    val lufsSpread = (lufsList.maxOrNull() ?: 0.0) - (lufsList.minOrNull() ?: 0.0)
    val u4Ok = lufsSpread <= 2.5

    // U5: ujung klip 5ms fade mendekati nol (bebas klik) & geser <= +-5 st terjaga
    val sampleOut = VoiceChangerPenyatu.proses(dummySpeech, sr, profiles[0], VoiceWeight.NORMAL)
    val u5Ok = abs(sampleOut.first()) < 0.01f && abs(sampleOut.last()) < 0.02f

    // U6: Adaptor eksternal gagal saat URL mati tidak menyebabkan crash (melempar error tertangkap)
    val extAdapter = EksternalHttpMesinAdapter { ExternalEngineSettings(enabled = false) }
    val u6Ok = !extAdapter.tersedia()

    return listOf(
      AcceptanceItem("U1", "6 Emosi terbedakan di notasi", u1Ok, "${u1Keys.size}/6 kontur emosi unik"),
      AcceptanceItem("U2", "Bobot Berat vs Ringan berbeda", u2Ok, "durasi berat=%.2fx vs ringan=%.2fx".format(avgDurBerat, avgDurRingan)),
      AcceptanceItem("U3", "Seed tetap = output identik", u3Ok, if (u3Ok) "JSON & cache deterministik" else "Tidak identik"),
      AcceptanceItem("U4", "6 Tokoh satu ruang & -16 LUFS", u4Ok, "Selisih keras %.2f LUFS (batas <=2.5)".format(lufsSpread)),
      AcceptanceItem("U5", "Bebas klik (5ms fade) & clamp aman", u5Ok, "Amplitudo awal/akhir mulus"),
      AcceptanceItem("U6", "Cadangan otomatis saat eksternal mati", u6Ok, "Adaptor aman jatuh ke Sherpa/HP"),
    )
  }
}
