package com.example.tts

/**
 * Sumbu bobot suara karakter (terpisah dari emosi), ditumpuk di atas pola emosi.
 * Nilai diambil langsung dari SPEK_SUARA_NOTASI bagian 4.
 */
enum class VoiceWeight(
  val id: String,
  val label: String,
  val pitchShiftSt: Float,
  val formantRatio: Float,
  val tempoMul: Float,
  val energiDb: Float,
  val shelfFreqHz: Double,
  val shelfGainDb: Double,
  val isLowShelf: Boolean,
) {
  NORMAL(
    id = "normal",
    label = "Normal",
    pitchShiftSt = 0f,
    formantRatio = 1.0f,
    tempoMul = 1.0f,
    energiDb = 0f,
    shelfFreqHz = 200.0,
    shelfGainDb = 0.0,
    isLowShelf = true,
  ),
  BERAT(
    id = "berat",
    label = "Berat (-3st)",
    pitchShiftSt = -3.0f,
    formantRatio = 0.92f,
    tempoMul = 0.90f,
    energiDb = +2.0f,
    shelfFreqHz = 200.0,
    shelfGainDb = +3.0,
    isLowShelf = true,
  ),
  RINGAN(
    id = "ringan",
    label = "Ringan (+3st)",
    pitchShiftSt = +3.0f,
    formantRatio = 1.08f,
    tempoMul = 1.05f,
    energiDb = -2.0f,
    shelfFreqHz = 5000.0,
    shelfGainDb = +2.0,
    isLowShelf = false,
  ),
  ;

  companion object {
    fun fromId(raw: String?): VoiceWeight {
      val clean = raw?.trim()?.lowercase().orEmpty()
      return entries.firstOrNull { it.id == clean || it.name.lowercase() == clean } ?: NORMAL
    }
  }
}

/**
 * Pola akustik emosi per spek bagian 4 (dapat disetel pengguna dan disimpan persisten).
 */
data class EmotionPattern(
  val nama: String,
  val geserRata2St: Float,
  val rentang: Float,
  val tempo: Float,
  val energiDb: Float,
  val napas: Float,
  val jedaMul: Float,
  val aksen: String,
)

/**
 * Profil suara tokoh yang dapat dipakai lintas kalimat agar karakter konsisten
 * dalam satu ruang bersama.
 */
data class CharacterVoiceProfile(
  val id: String,
  val nama: String,
  val mesin: String = "sherpa",
  val idSuara: String = TtsModelRepository.DEFAULT_VOICE_ID,
  val pitchDasarSt: Float = 0f,
  val formantRasio: Float = 1.0f,
  val tiltDb: Float = 0f,
  val eqPreset: EqPreset = EqPreset.NATURAL,
  val napas: Float = 1.0f,
  val ruang: Float = 0.14f,
  val seedDefault: Int = 7,
)

/**
 * Data notasi per suku kata sesuai format JSON bagian 3.2 SPEK_SUARA_NOTASI.
 */
data class NotasiSukuKata(
  val s: String,
  val st: List<Float>,
  val dur: Float = 1.0f,
  val db: Float = 0f,
  val isStressed: Boolean = false,
  val isCaps: Boolean = false,
) {
  fun normalized(): NotasiSukuKata {
    val cleanSt = if (st.isEmpty()) {
      listOf(0f, 0f)
    } else if (st.size == 1) {
      val v = st[0].coerceIn(-8f, 8f)
      listOf(v, v)
    } else {
      st.take(3).map { it.coerceIn(-8f, 8f) }
    }
    return copy(
      st = cleanSt,
      dur = dur.coerceIn(0.6f, 1.8f),
      db = db.coerceIn(-8f, 8f),
    )
  }
}

data class NotasiKata(
  val k: String,
  val suku: List<NotasiSukuKata>,
  val jeda: Int = 0,
) {
  fun normalized(): NotasiKata = copy(
    suku = suku.map { it.normalized() },
    jeda = jeda.coerceIn(0, 1500),
  )
}

/**
 * Struktur JSON "not balok" intonasi per kalimat / baris.
 */
data class NotasiKalimat(
  val teks: String,
  val emosi: String = "datar",
  val bobot: String = "normal",
  val seed: Int = 7,
  val kata: List<NotasiKata>,
  val isManualEdited: Boolean = false,
) {
  fun normalized(): NotasiKalimat = copy(
    kata = kata.map { it.normalized() },
  )

  fun toJsonString(pretty: Boolean = true): String {
    val norm = normalized()
    val nl = if (pretty) "\n" else ""
    val sp1 = if (pretty) "  " else ""
    val sp2 = if (pretty) "    " else ""
    val sp3 = if (pretty) "      " else ""
    val sp4 = if (pretty) "        " else ""
    val sep = if (pretty) ": " else ":"
    val sb = StringBuilder()
    sb.append("{").append(nl)
    sb.append(sp1).append("\"teks\"").append(sep).append(escapeJsonString(norm.teks)).append(",").append(nl)
    sb.append(sp1).append("\"emosi\"").append(sep).append(escapeJsonString(norm.emosi)).append(",").append(nl)
    sb.append(sp1).append("\"bobot\"").append(sep).append(escapeJsonString(norm.bobot)).append(",").append(nl)
    sb.append(sp1).append("\"seed\"").append(sep).append(norm.seed).append(",").append(nl)
    if (norm.isManualEdited) {
      sb.append(sp1).append("\"manual\"").append(sep).append("true").append(",").append(nl)
    }
    sb.append(sp1).append("\"kata\"").append(sep).append("[")
    if (norm.kata.isNotEmpty()) sb.append(nl)
    norm.kata.forEachIndexed { wIdx, word ->
      sb.append(sp2).append("{").append(nl)
      sb.append(sp3).append("\"k\"").append(sep).append(escapeJsonString(word.k)).append(",").append(nl)
      sb.append(sp3).append("\"suku\"").append(sep).append("[")
      if (word.suku.isNotEmpty()) sb.append(nl)
      word.suku.forEachIndexed { sIdx, sy ->
        val stStr = sy.st.joinToString(if (pretty) ", " else ",") { formatNum(round1(it)) }
        sb.append(sp4).append("{")
        sb.append("\"s\"").append(sep).append(escapeJsonString(sy.s)).append(if (pretty) ", " else ",")
        sb.append("\"st\"").append(sep).append("[").append(stStr).append("]").append(if (pretty) ", " else ",")
        sb.append("\"dur\"").append(sep).append(formatNum(round2(sy.dur))).append(if (pretty) ", " else ",")
        sb.append("\"db\"").append(sep).append(formatNum(round1(sy.db)))
        sb.append("}")
        if (sIdx < word.suku.lastIndex) sb.append(",")
        sb.append(nl)
      }
      if (word.suku.isNotEmpty()) sb.append(sp3)
      sb.append("],").append(nl)
      sb.append(sp3).append("\"jeda\"").append(sep).append(word.jeda).append(nl)
      sb.append(sp2).append("}")
      if (wIdx < norm.kata.lastIndex) sb.append(",")
      sb.append(nl)
    }
    if (norm.kata.isNotEmpty()) sb.append(sp1)
    sb.append("]").append(nl).append("}")
    return sb.toString()
  }

  companion object {
    private fun round1(v: Float): Double = kotlin.math.round(v * 10.0) / 10.0
    private fun round2(v: Float): Double = kotlin.math.round(v * 100.0) / 100.0

    private fun formatNum(d: Double): String {
      val clean = if (d == -0.0) 0.0 else d
      val asLong = clean.toLong()
      return if (clean == asLong.toDouble()) asLong.toString() else clean.toString()
    }

    private fun escapeJsonString(s: String): String = buildString(s.length + 4) {
      append('"')
      for (ch in s) {
        when (ch) {
          '"' -> append("\\\"")
          '\\' -> append("\\\\")
          '\n' -> append("\\n")
          '\r' -> append("\\r")
          '\t' -> append("\\t")
          else -> if (ch.code < 0x20) {
            append("\\u%04x".format(ch.code))
          } else {
            append(ch)
          }
        }
      }
      append('"')
    }

    private class MiniJsonParser(private val src: String) {
      private var pos = 0

      fun parseValue(): Any? {
        skipWs()
        if (pos >= src.length) return null
        return when (val c = src[pos]) {
          '{' -> parseObject()
          '[' -> parseArray()
          '"' -> parseString()
          't', 'f' -> parseBool()
          'n' -> parseNull()
          else -> if (c == '-' || c == '+' || c in '0'..'9') parseNumber() else null
        }
      }

      private fun skipWs() {
        while (pos < src.length && src[pos].isWhitespace()) pos++
      }

      private fun parseObject(): Map<String, Any?> {
        val map = linkedMapOf<String, Any?>()
        pos++ // '{'
        skipWs()
        if (pos < src.length && src[pos] == '}') { pos++; return map }
        while (pos < src.length) {
          skipWs()
          val key = parseString()
          skipWs()
          if (pos < src.length && src[pos] == ':') pos++
          val value = parseValue()
          map[key] = value
          skipWs()
          if (pos < src.length && src[pos] == ',') {
            pos++
          } else {
            if (pos < src.length && src[pos] == '}') pos++
            break
          }
        }
        return map
      }

      private fun parseArray(): List<Any?> {
        val list = mutableListOf<Any?>()
        pos++ // '['
        skipWs()
        if (pos < src.length && src[pos] == ']') { pos++; return list }
        while (pos < src.length) {
          list.add(parseValue())
          skipWs()
          if (pos < src.length && src[pos] == ',') {
            pos++
          } else {
            if (pos < src.length && src[pos] == ']') pos++
            break
          }
        }
        return list
      }

      private fun parseString(): String {
        if (pos >= src.length || src[pos] != '"') return ""
        pos++
        val sb = StringBuilder()
        while (pos < src.length) {
          val ch = src[pos++]
          if (ch == '"') break
          if (ch == '\\' && pos < src.length) {
            when (val esc = src[pos++]) {
              '"', '\\', '/' -> sb.append(esc)
              'n' -> sb.append('\n')
              'r' -> sb.append('\r')
              't' -> sb.append('\t')
              'u' -> if (pos + 4 <= src.length) {
                val code = src.substring(pos, pos + 4).toIntOrNull(16) ?: 32
                sb.append(code.toChar())
                pos += 4
              }
              else -> sb.append(esc)
            }
          } else {
            sb.append(ch)
          }
        }
        return sb.toString()
      }

      private fun parseBool(): Boolean {
        return if (src.startsWith("true", pos)) {
          pos += 4; true
        } else {
          pos += 5; false
        }
      }

      private fun parseNull(): Any? {
        pos += 4
        return null
      }

      private fun parseNumber(): Double {
        val start = pos
        if (pos < src.length && (src[pos] == '-' || src[pos] == '+')) pos++
        while (pos < src.length && (src[pos] in '0'..'9' || src[pos] == '.' || src[pos] == 'e' || src[pos] == 'E' || src[pos] == '-' || src[pos] == '+')) {
          if ((src[pos] == '-' || src[pos] == '+') && pos > start && src[pos - 1] !in listOf('e', 'E')) break
          pos++
        }
        return src.substring(start, pos).toDoubleOrNull() ?: 0.0
      }
    }

    @Suppress("UNCHECKED_CAST")
    fun fromJsonString(raw: String): NotasiKalimat? {
      return runCatching {
        val obj = MiniJsonParser(raw.trim()).parseValue() as? Map<String, Any?> ?: return null
        val teks = obj["teks"] as? String ?: ""
        val emosi = obj["emosi"] as? String ?: "datar"
        val bobot = obj["bobot"] as? String ?: "normal"
        val seed = (obj["seed"] as? Number)?.toInt() ?: 7
        val isManual = obj["manual"] as? Boolean ?: false
        val arrKata = obj["kata"] as? List<Any?> ?: return null
        val words = buildList {
          for (item in arrKata) {
            val kw = item as? Map<String, Any?> ?: continue
            val arrSuku = kw["suku"] as? List<Any?> ?: continue
            val syllables = buildList {
              for (sItem in arrSuku) {
                val sy = sItem as? Map<String, Any?> ?: continue
                val stArr = sy["st"] as? List<Any?>
                val stList = if (!stArr.isNullOrEmpty()) {
                  stArr.map { (it as? Number)?.toFloat() ?: 0f }
                } else {
                  listOf(0f, 0f)
                }
                add(
                  NotasiSukuKata(
                    s = sy["s"] as? String ?: "",
                    st = stList,
                    dur = (sy["dur"] as? Number)?.toFloat() ?: 1.0f,
                    db = (sy["db"] as? Number)?.toFloat() ?: 0.0f,
                  ).normalized(),
                )
              }
            }
            if (syllables.isNotEmpty()) {
              add(
                NotasiKata(
                  k = kw["k"] as? String ?: "",
                  suku = syllables,
                  jeda = (kw["jeda"] as? Number)?.toInt() ?: 0,
                ).normalized(),
              )
            }
          }
        }
        NotasiKalimat(
          teks = teks,
          emosi = emosi,
          bobot = bobot,
          seed = seed,
          kata = words,
          isManualEdited = isManual,
        ).normalized()
      }.getOrNull()
    }
  }
}

/**
 * Penanda waktu kata (ms) hasil sintesis untuk lip-sync dan sinkronisasi timeline.
 */
data class TandaKata(
  val kata: String,
  val mulaiMs: Long,
  val selesaiMs: Long,
)

data class HasilSintesisMesin(
  val audio: FloatArray,
  val sr: Int,
  val tanda: List<TandaKata>,
  val engineId: String,
  val engineLabel: String,
)

data class ExternalEngineSettings(
  val enabled: Boolean = false,
  val endpointUrl: String = "",
  val apiKey: String = "",
)

data class NotationSystemConfig(
  val jalurNotasiBeta: Boolean = false,
  val ruangBersamaWet: Float = 0.14f,
  val externalEngine: ExternalEngineSettings = ExternalEngineSettings(),
)

object NotationDefaults {
  val DEFAULT_EMOTION_PATTERNS: Map<String, EmotionPattern> = linkedMapOf(
    "datar" to EmotionPattern(
      nama = "datar",
      geserRata2St = 0f,
      rentang = 0.4f,
      tempo = 0.95f,
      energiDb = 0f,
      napas = 1.0f,
      jedaMul = 1.0f,
      aksen = "aksen kecil +1 st",
    ),
    "marah" to EmotionPattern(
      nama = "marah",
      geserRata2St = +1.0f,
      rentang = 1.6f,
      tempo = 1.15f,
      energiDb = +4.0f,
      napas = 1.1f,
      jedaMul = 0.8f,
      aksen = "naik tajam +5 lalu turun cepat; tilt terang +3 dB",
    ),
    "sedih" to EmotionPattern(
      nama = "sedih",
      geserRata2St = -2.0f,
      rentang = 0.6f,
      tempo = 0.80f,
      energiDb = -4.0f,
      napas = 1.5f,
      jedaMul = 1.5f,
      aksen = "turun landai, akhir -4 st; suara berdesah",
    ),
    "ceria" to EmotionPattern(
      nama = "ceria",
      geserRata2St = +2.5f,
      rentang = 1.4f,
      tempo = 1.10f,
      energiDb = +2.0f,
      napas = 1.0f,
      jedaMul = 0.9f,
      aksen = "naik halus +3 pada kata penting; akhir pernyataan +1",
    ),
    "kaget" to EmotionPattern(
      nama = "kaget",
      geserRata2St = +4.0f,
      rentang = 1.8f,
      tempo = 1.25f,
      energiDb = +4.0f,
      napas = 1.0f,
      jedaMul = 0.7f,
      aksen = "lonjakan +5 di awal, lalu stabil tinggi",
    ),
    "ragu" to EmotionPattern(
      nama = "ragu",
      geserRata2St = 0f,
      rentang = 0.8f,
      tempo = 0.85f,
      energiDb = -1.0f,
      napas = 1.2f,
      jedaMul = 1.8f,
      aksen = "akhir naik tipis +2, penuh jeda, kata penghubung x1.3",
    ),
  )

  fun defaultCharacterProfiles(): List<CharacterVoiceProfile> = listOf(
    CharacterVoiceProfile(
      id = "tokoh_narator",
      nama = "Narator",
      mesin = "sherpa",
      idSuara = TtsModelRepository.DEFAULT_VOICE_ID,
      pitchDasarSt = -1.0f,
      formantRasio = 0.97f,
      tiltDb = -0.8f,
      eqPreset = EqPreset.WARM,
      napas = 1.0f,
      ruang = 0.14f,
      seedDefault = 7,
    ),
    CharacterVoiceProfile(
      id = "tokoh_kucing",
      nama = "Kucing",
      mesin = "sherpa",
      idSuara = TtsModelRepository.DEFAULT_VOICE_ID,
      pitchDasarSt = +3.5f,
      formantRasio = 1.10f,
      tiltDb = +1.5f,
      eqPreset = EqPreset.BRIGHT,
      napas = 1.0f,
      ruang = 0.14f,
      seedDefault = 7,
    ),
    CharacterVoiceProfile(
      id = "tokoh_botol_kecil",
      nama = "Botol Kecil",
      mesin = "sherpa",
      idSuara = TtsModelRepository.DEFAULT_VOICE_ID,
      pitchDasarSt = +4.0f,
      formantRasio = 1.12f,
      tiltDb = +1.8f,
      eqPreset = EqPreset.BRIGHT,
      napas = 1.0f,
      ruang = 0.14f,
      seedDefault = 7,
    ),
    CharacterVoiceProfile(
      id = "tokoh_cowok_asik",
      nama = "Cowok Asik",
      mesin = "sherpa",
      idSuara = TtsModelRepository.DEFAULT_VOICE_ID,
      pitchDasarSt = -0.5f,
      formantRasio = 0.98f,
      tiltDb = +0.5f,
      eqPreset = EqPreset.WARM,
      napas = 1.0f,
      ruang = 0.14f,
      seedDefault = 7,
    ),
  )

  fun mapVoiceEmotionToNotationKey(emotion: VoiceEmotion): String = when (emotion) {
    VoiceEmotion.AUTO -> "datar"
    VoiceEmotion.DATAR -> "datar"
    VoiceEmotion.CERIA -> "ceria"
    VoiceEmotion.KAGET -> "kaget"
    VoiceEmotion.SEDIH -> "sedih"
    VoiceEmotion.MARAH -> "marah"
    VoiceEmotion.RAGU -> "ragu"
    VoiceEmotion.BISIK -> "sedih"
    VoiceEmotion.TENANG -> "datar"
  }
}
