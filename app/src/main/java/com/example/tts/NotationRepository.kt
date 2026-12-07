package com.example.tts

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Penyimpanan persisten untuk sistem Suara Notasi:
 * - profilTokoh (profil_tokoh.json)
 * - polaEmosi (pola_emosi.json)
 * - notasi_settings.json (saklar Jalur Notasi Beta, ruang bersama, mesin eksternal L7)
 * - migrasi aman data lama (tanpa menghapus data lama sesuai CETAK BIRU bagian 3)
 */
class NotationRepository(private val context: Context) {

  private val rootDir = File(context.filesDir, "notasi_system").apply { mkdirs() }
  private val profilesFile = File(rootDir, "profil_tokoh.json")
  private val emotionsFile = File(rootDir, "pola_emosi.json")
  private val settingsFile = File(rootDir, "notasi_settings.json")
  val audioCache = NotationAudioCache(File(rootDir, "cache_audio"))

  fun loadConfig(): NotationSystemConfig {
    if (!settingsFile.exists()) return NotationSystemConfig()
    return runCatching {
      val obj = JSONObject(settingsFile.readText())
      val extObj = obj.optJSONObject("externalEngine") ?: JSONObject()
      NotationSystemConfig(
        jalurNotasiBeta = obj.optBoolean("jalurNotasiBeta", false),
        ruangBersamaWet = obj.optDouble("ruangBersamaWet", 0.14).toFloat().coerceIn(0.10f, 0.20f),
        externalEngine = ExternalEngineSettings(
          enabled = extObj.optBoolean("enabled", false),
          endpointUrl = extObj.optString("endpointUrl", ""),
          apiKey = extObj.optString("apiKey", ""),
        ),
      )
    }.getOrDefault(NotationSystemConfig())
  }

  fun saveConfig(config: NotationSystemConfig) {
    val obj = JSONObject().apply {
      put("jalurNotasiBeta", config.jalurNotasiBeta)
      put("ruangBersamaWet", config.ruangBersamaWet.coerceIn(0.10f, 0.20f).toDouble())
      put(
        "externalEngine",
        JSONObject().apply {
          put("enabled", config.externalEngine.enabled)
          put("endpointUrl", config.externalEngine.endpointUrl.trim())
          put("apiKey", config.externalEngine.apiKey.trim())
        },
      )
    }
    settingsFile.writeText(obj.toString(2))
  }

  fun loadProfiles(existingClones: List<ClonedVoiceProfile> = emptyList()): List<CharacterVoiceProfile> {
    if (!profilesFile.exists()) {
      val initial = NotationDefaults.defaultCharacterProfiles().toMutableList()
      // Migrasi satu kali dari daftar kloning lama jika ada (tanpa menghapus data kloning)
      existingClones.forEach { clone ->
        if (initial.none { it.nama.equals(clone.name, ignoreCase = true) }) {
          val estShiftSt = (12.0 * kotlin.math.ln((clone.estimatedF0Hz / 165f).toDouble().coerceIn(0.6, 1.7)) / kotlin.math.ln(2.0)).toFloat()
          initial.add(
            CharacterVoiceProfile(
              id = "mig_${clone.id}",
              nama = clone.name,
              mesin = "sherpa",
              idSuara = TtsModelRepository.DEFAULT_VOICE_ID,
              pitchDasarSt = estShiftSt.coerceIn(-6f, 6f),
              formantRasio = if (clone.estimatedF0Hz > 195f) 1.06f else if (clone.estimatedF0Hz < 135f) 0.93f else 1.0f,
              tiltDb = (clone.brightnessScore - 0.5f) * 4f,
              eqPreset = EqPreset.NATURAL,
              napas = 1.0f,
              ruang = 0.14f,
              seedDefault = 7,
            ),
          )
        }
      }
      saveProfiles(initial)
      return initial
    }

    return runCatching {
      val arr = JSONArray(profilesFile.readText())
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.getJSONObject(i)
          val eqName = o.optString("eqPreset", EqPreset.NATURAL.name)
          val eq = EqPreset.entries.firstOrNull { it.name == eqName } ?: EqPreset.NATURAL
          add(
            CharacterVoiceProfile(
              id = o.optString("id", "tokoh_$i"),
              nama = o.optString("nama", "Tokoh ${i + 1}"),
              mesin = o.optString("mesin", "sherpa"),
              idSuara = o.optString("idSuara", TtsModelRepository.DEFAULT_VOICE_ID),
              pitchDasarSt = o.optDouble("pitchDasarSt", 0.0).toFloat().coerceIn(-6f, 6f),
              formantRasio = o.optDouble("formantRasio", 1.0).toFloat().coerceIn(0.85f, 1.15f),
              tiltDb = o.optDouble("tiltDb", 0.0).toFloat().coerceIn(-6f, 6f),
              eqPreset = eq,
              napas = o.optDouble("napas", 1.0).toFloat().coerceIn(0.5f, 2.0f),
              ruang = o.optDouble("ruang", 0.14).toFloat().coerceIn(0.10f, 0.20f),
              seedDefault = o.optInt("seedDefault", 7),
            ),
          )
        }
      }.ifEmpty { NotationDefaults.defaultCharacterProfiles() }
    }.getOrDefault(NotationDefaults.defaultCharacterProfiles())
  }

  fun saveProfiles(list: List<CharacterVoiceProfile>) {
    val arr = JSONArray()
    list.forEach { p ->
      arr.put(
        JSONObject().apply {
          put("id", p.id)
          put("nama", p.nama)
          put("mesin", p.mesin)
          put("idSuara", p.idSuara)
          put("pitchDasarSt", p.pitchDasarSt.toDouble())
          put("formantRasio", p.formantRasio.toDouble())
          put("tiltDb", p.tiltDb.toDouble())
          put("eqPreset", p.eqPreset.name)
          put("napas", p.napas.toDouble())
          put("ruang", p.ruang.toDouble())
          put("seedDefault", p.seedDefault)
        },
      )
    }
    profilesFile.writeText(arr.toString(2))
  }

  fun findOrCreateProfileForSpeaker(
    speakerName: String,
    currentList: List<CharacterVoiceProfile>,
  ): Pair<CharacterVoiceProfile, List<CharacterVoiceProfile>> {
    val cleanName = speakerName.trim().ifBlank { "Narator" }
    val match = currentList.firstOrNull {
      it.nama.equals(cleanName, ignoreCase = true) ||
        it.id.equals(cleanName, ignoreCase = true)
    }
    if (match != null) return match to currentList

    // Buat profil netral otomatis sesuai aturan kompatibilitas CETAK BIRU bagian 4
    val autoProfile = CharacterVoiceProfile(
      id = "auto_${cleanName.lowercase().replace(Regex("[^a-z0-9]"), "_")}_${System.currentTimeMillis() % 10000}",
      nama = cleanName,
      mesin = "sherpa",
      idSuara = TtsModelRepository.DEFAULT_VOICE_ID,
      pitchDasarSt = 0f,
      formantRasio = 1.0f,
      tiltDb = 0f,
      eqPreset = EqPreset.NATURAL,
      napas = 1.0f,
      ruang = 0.14f,
      seedDefault = 7,
    )
    val updated = currentList + autoProfile
    saveProfiles(updated)
    return autoProfile to updated
  }

  fun loadEmotionPatterns(): Map<String, EmotionPattern> {
    if (!emotionsFile.exists()) {
      val defaults = NotationDefaults.DEFAULT_EMOTION_PATTERNS
      saveEmotionPatterns(defaults)
      return defaults
    }
    return runCatching {
      val arr = JSONArray(emotionsFile.readText())
      val map = linkedMapOf<String, EmotionPattern>()
      for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        val nama = o.optString("nama", "").lowercase()
        if (nama.isNotBlank()) {
          map[nama] = EmotionPattern(
            nama = nama,
            geserRata2St = o.optDouble("geserRata2St", 0.0).toFloat().coerceIn(-6f, 6f),
            rentang = o.optDouble("rentang", 1.0).toFloat().coerceIn(0.2f, 2.2f),
            tempo = o.optDouble("tempo", 1.0).toFloat().coerceIn(0.65f, 1.5f),
            energiDb = o.optDouble("energiDb", 0.0).toFloat().coerceIn(-6f, 6f),
            napas = o.optDouble("napas", 1.0).toFloat().coerceIn(0.5f, 2.0f),
            jedaMul = o.optDouble("jedaMul", 1.0).toFloat().coerceIn(0.4f, 2.5f),
            aksen = o.optString("aksen", ""),
          )
        }
      }
      if (map.isEmpty()) NotationDefaults.DEFAULT_EMOTION_PATTERNS else map
    }.getOrDefault(NotationDefaults.DEFAULT_EMOTION_PATTERNS)
  }

  fun saveEmotionPatterns(map: Map<String, EmotionPattern>) {
    val arr = JSONArray()
    map.values.forEach { p ->
      arr.put(
        JSONObject().apply {
          put("nama", p.nama)
          put("geserRata2St", p.geserRata2St.toDouble())
          put("rentang", p.rentang.toDouble())
          put("tempo", p.tempo.toDouble())
          put("energiDb", p.energiDb.toDouble())
          put("napas", p.napas.toDouble())
          put("jedaMul", p.jedaMul.toDouble())
          put("aksen", p.aksen)
        },
      )
    }
    emotionsFile.writeText(arr.toString(2))
  }
}
