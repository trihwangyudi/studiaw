package com.example.tts

import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pemecah suku kata Bahasa Indonesia sesuai SPEK_SUARA_NOTASI bagian 2 [A]:
 * - Vokal a i u e o; diftong ai au oi tetap satu kesatuan
 * - Gabungan huruf ng, ny, sy, kh dihitung satu konsonan
 * - Pola V-KV -> V.KV dan VK-KV -> VK.KV
 * - Penanda tekanan pada suku kata kedua dari akhir (atau akhir jika bersuku 1)
 */
object PemecahSukuKataId {
  private val VOKAL = setOf('a', 'i', 'u', 'e', 'o')
  private val DIFTONG = setOf("ai", "au", "oi")

  private data class SegUnit(val text: String, val isVowel: Boolean)

  fun pecahKata(kataBersih: String): List<String> {
    val clean = kataBersih.lowercase().filter { it in 'a'..'z' }
    if (clean.isEmpty()) return emptyList()
    if (clean.length <= 2) return listOf(clean)

    // Tokenisasi satuan fonetik (ng/ny/sy/kh dan diftong ai/au/oi)
    val units = mutableListOf<SegUnit>()
    var idx = 0
    while (idx < clean.length) {
      val two = if (idx + 1 < clean.length) clean.substring(idx, idx + 2) else ""
      when {
        two == "ng" || two == "ny" || two == "sy" || two == "kh" -> {
          units.add(SegUnit(two, isVowel = false))
          idx += 2
        }
        two in DIFTONG -> {
          // Diftong ai/au/oi dipertahankan jika di akhir kata atau sebelum konsonan
          val nextAfter = if (idx + 2 < clean.length) clean[idx + 2] else null
          if (nextAfter == null || nextAfter !in VOKAL) {
            units.add(SegUnit(two, isVowel = true))
            idx += 2
          } else {
            units.add(SegUnit(clean[idx].toString(), isVowel = true))
            idx += 1
          }
        }
        clean[idx] in VOKAL -> {
          units.add(SegUnit(clean[idx].toString(), isVowel = true))
          idx += 1
        }
        else -> {
          units.add(SegUnit(clean[idx].toString(), isVowel = false))
          idx += 1
        }
      }
    }

    val vowelIndices = units.indices.filter { units[it].isVowel }
    if (vowelIndices.size <= 1) return listOf(clean)

    val syllables = mutableListOf<String>()
    var startUnit = 0
    for (vIdxPos in 0 until vowelIndices.lastIndex) {
      val v1 = vowelIndices[vIdxPos]
      val v2 = vowelIndices[vIdxPos + 1]
      val consCount = v2 - v1 - 1
      // Aturan: V-KV -> belah sebelum K (splitAt = v1 + 1), VK-KV -> belah di tengah konsonan
      val splitAt = when {
        consCount <= 0 -> v1 + 1
        consCount == 1 -> v1 + 1
        else -> v1 + 1 + (consCount / 2)
      }
      val chunk = units.subList(startUnit, splitAt).joinToString("") { it.text }
      if (chunk.isNotEmpty()) syllables.add(chunk)
      startUnit = splitAt
    }
    val tail = units.subList(startUnit, units.size).joinToString("") { it.text }
    if (tail.isNotEmpty()) syllables.add(tail)

    return if (syllables.isEmpty()) listOf(clean) else syllables
  }

  fun indeksTekanan(jumlahSuku: Int): Int {
    if (jumlahSuku <= 1) return 0
    return (jumlahSuku - 2).coerceAtLeast(0)
  }
}

/**
 * Penyusun Notasi intonasi berbasis data JSON sesuai SPEK_SUARA_NOTASI bagian 3 & 4.
 * Antarmuka tetap: Notasi.buat(teks, emosi, bobot, seed) -> NotasiKalimat
 */
object PenyusunNotasi {

  private val KATA_PENGHUBUNG = setOf(
    "dan", "tapi", "tetapi", "namun", "lalu", "kemudian", "karena",
    "sebab", "supaya", "agar", "sambil", "ketika", "kalau", "atau", "yang",
  )

  fun buat(
    teks: String,
    emosi: String = "datar",
    bobot: VoiceWeight = VoiceWeight.NORMAL,
    seed: Int = 7,
    polaMap: Map<String, EmotionPattern> = NotationDefaults.DEFAULT_EMOTION_PATTERNS,
  ): NotasiKalimat {
    val cleanInput = teks.replace(Regex("\\s+"), " ").trim()
    if (cleanInput.isEmpty()) {
      return NotasiKalimat(teks = "", emosi = emosi, bobot = bobot.id, seed = seed, kata = emptyList())
    }

    val emosiKey = emosi.trim().lowercase()
    val pola = polaMap[emosiKey] ?: polaMap["datar"] ?: NotationDefaults.DEFAULT_EMOTION_PATTERNS.getValue("datar")
    val rng = Random((cleanInput.hashCode() * 31) xor (emosiKey.hashCode() * 131) xor (seed * 997))

    val rawWords = cleanInput.split(' ').filter { it.isNotBlank() }
    val totalWords = rawWords.size.coerceAtLeast(1)

    // Hitung bobot posisi per kata untuk deklinasi kalimat (turun bertahap 1..1.5 st di sepanjang frasa)
    val kataList = rawWords.mapIndexed { wIdx, rawWord ->
      val punct = detectTrailingPunct(rawWord)
      val lettersOnly = rawWord.replace(Regex("[^A-Za-z]"), "")
      val isAllCaps = lettersOnly.length >= 2 && lettersOnly.all { it.isUpperCase() }
      val isConnector = lettersOnly.lowercase() in KATA_PENGHUBUNG
      val syllablesRaw = PemecahSukuKataId.pecahKata(lettersOnly.ifBlank { rawWord })
      val syllablesText = if (syllablesRaw.isEmpty()) listOf(rawWord) else syllablesRaw
      val stressIdx = PemecahSukuKataId.indeksTekanan(syllablesText.size)

      val sentenceProgress = if (totalWords > 1) wIdx.toFloat() / (totalWords - 1).toFloat() else 0f
      // Kontur deklinasi alami (reset di setiap frasa)
      val declinationSt = -1.2f * sentenceProgress

      val syCount = syllablesText.size
      val notasiSuku = syllablesText.mapIndexed { sIdx, sText ->
        val isStressed = (sIdx == stressIdx) || isAllCaps
        val isFirstWordAndSyl = (wIdx == 0 && sIdx == 0)
        val isLastWordAndSyl = (wIdx == rawWords.lastIndex && sIdx == syCount - 1) ||
          (punct != null && sIdx == syCount - 1)

        // Pola kontur aksen per emosi (bagian 4)
        var startOffset = pola.geserRata2St + declinationSt
        var endOffset = startOffset

        when (emosiKey) {
          "kaget" -> {
            if (isFirstWordAndSyl) {
              startOffset += 1.0f * pola.rentang * 0.55f
              endOffset -= 1.0f * 0.6f
            } else if (isStressed) {
              endOffset += 0.8f * pola.rentang
            }
          }
          "marah" -> {
            if (isStressed || isAllCaps) {
              startOffset += 2.2f * pola.rentang
              endOffset -= 1.0f
            } else {
              endOffset -= 0.8f
            }
          }
          "sedih" -> {
            startOffset += 0.2f * sin(wIdx + sIdx.toDouble()).toFloat()
            endOffset -= 0.9f
            if (wIdx == rawWords.lastIndex && punct == null) {
              endOffset -= 2.0f
            }
          }
          "ceria" -> {
            if (isStressed) {
              startOffset += 0.5f
              endOffset += 1.6f * pola.rentang * 0.7f
            } else {
              endOffset += 0.4f
            }
            if (wIdx == rawWords.lastIndex && punct == ".") {
              endOffset += 1.0f
            }
          }
          "ragu" -> {
            if (isConnector) {
              endOffset += 0.6f
            } else if (sIdx == syCount - 1 && punct == null) {
              endOffset += 1.2f
            }
          }
          else -> {
            if (isStressed) {
              endOffset += 1.0f * pola.rentang
            }
          }
        }

        // Aturan akhir kalimat/tanda baca pada suku kata terakhir (bagian 3.3)
        var durMul = 1.0f
        var dbShift = pola.energiDb * 0.4f
        if (sIdx == syCount - 1 && punct != null) {
          when (punct) {
            "." -> {
              endOffset += -2.0f
              durMul *= 1.15f
            }
            "?" -> {
              endOffset += +4.0f
            }
            "!" -> {
              endOffset += +3.0f
              dbShift += 2.0f
            }
            "..." -> {
              endOffset += -1.0f
              durMul *= 1.30f
              dbShift -= 2.0f
            }
            "," -> {
              endOffset += +0.8f
              durMul *= 1.05f
            }
          }
        }

        // Kata penghubung pada emosi ragu dipanjangkan x1.3
        if (emosiKey == "ragu" && isConnector) {
          durMul *= 1.30f
        }

        // Kata KAPITAL -> +3 st, durasi x1.2 (bagian 2 [A])
        if (isAllCaps) {
          startOffset += 3.0f
          endOffset += 3.0f
          durMul *= 1.20f
          dbShift += 1.5f
        }

        // Variasi organik kecil berbasis seed tetap (bagian 3.4: +-0.4 st, durasi +-3%, energi +-0.5 dB)
        val jitterSt = (rng.nextFloat() * 2f - 1f) * 0.4f
        val jitterDur = 1.0f + (rng.nextFloat() * 2f - 1f) * 0.03f
        val jitterDb = (rng.nextFloat() * 2f - 1f) * 0.5f

        val finalDur = (durMul * (1.0f / pola.tempo.coerceIn(0.65f, 1.45f)) * (1.0f / bobot.tempoMul) * jitterDur)
          .coerceIn(0.6f, 1.8f)

        NotasiSukuKata(
          s = sText,
          st = listOf(
            (startOffset + jitterSt).coerceIn(-8f, 8f),
            (endOffset + jitterSt).coerceIn(-8f, 8f),
          ),
          dur = finalDur,
          db = (dbShift + jitterDb).coerceIn(-8f, 8f),
          isStressed = isStressed,
          isCaps = isAllCaps,
        ).normalized()
      }

      val baseJedaMs = when (punct) {
        "." -> 250
        "?" -> 300
        "!" -> 200
        "..." -> 400
        "," -> 120
        ";" -> 180
        else -> 25
      }
      val finalJeda = (baseJedaMs * pola.jedaMul).roundToInt().coerceIn(0, 1500)

      NotasiKata(
        k = rawWord,
        suku = notasiSuku,
        jeda = finalJeda,
      ).normalized()
    }

    return NotasiKalimat(
      teks = cleanInput,
      emosi = pola.nama,
      bobot = bobot.id,
      seed = seed,
      kata = kataList,
      isManualEdited = false,
    ).normalized()
  }

  private fun detectTrailingPunct(word: String): String? {
    val trimmed = word.trim()
    return when {
      trimmed.endsWith("...") || trimmed.endsWith("…") -> "..."
      trimmed.endsWith("?!") || trimmed.endsWith("!?") -> "?"
      trimmed.endsWith("?") -> "?"
      trimmed.endsWith("!") -> "!"
      trimmed.endsWith(".") -> "."
      trimmed.endsWith(",") -> ","
      trimmed.endsWith(";") -> ";"
      else -> null
    }
  }
}
