package com.example.render

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class GeminiGenerationResult(
  val sceneSpec: ToonSceneSpec,
  val modelUsed: String,
  val summary: String,
)

object GeminiAnimationService {

  const val DEFAULT_MODEL = "gemini-3.5-flash-lite"

  private val FALLBACK_MODELS = listOf(
    "gemini-3.5-flash-lite",
    "gemini-2.5-flash-lite",
    "gemini-3-flash-preview",
    "gemini-2.0-flash",
  )

  fun normalizeGeminiModelName(raw: String?): String {
    var s = raw?.trim().orEmpty()
    if (s.isBlank()) return DEFAULT_MODEL
    if (s.startsWith("AIza", ignoreCase = false) && s.length > 25) {
      throw IllegalArgumentException("Kolom Model berisi API Key (AIza...). Isi dengan ID model seperti $DEFAULT_MODEL.")
    }
    if (s.contains("generativelanguage.googleapis.com")) {
      val idx = s.indexOf("models/")
      if (idx >= 0) {
        s = s.substring(idx + "models/".length).substringBefore(":").substringBefore("?")
      }
    }
    s = s.removePrefix("models/").substringBefore(":").trim().lowercase()
    s = s.replace(Regex("\\s+"), "-")
    if (s == "gemini-2.5-flash") return DEFAULT_MODEL
    if (!Regex("^[a-z0-9._-]+$").matches(s)) {
      return DEFAULT_MODEL
    }
    return s
  }

  private fun parseSuggestedModelFrom404(errBody: String): String? {
    val m = Regex("models/([a-zA-Z0-9._-]+)").findAll(errBody)
      .map { it.groupValues[1] }
      .firstOrNull { !it.equals("gemini-2.5-flash", ignoreCase = true) }
    return m
  }

  private suspend fun discoverAvailableModels(apiKey: String): List<String> = withContext(Dispatchers.IO) {
    runCatching {
      val url = URL("https://generativelanguage.googleapis.com/v1beta/models?key=${URLEncoder.encode(apiKey, "UTF-8")}")
      val conn = (url.openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 10_000
        readTimeout = 10_000
      }
      if (conn.responseCode !in 200..299) return@runCatching emptyList()
      val text = conn.inputStream.bufferedReader().use { it.readText() }
      val arr = JSONObject(text).optJSONArray("models") ?: return@runCatching emptyList()
      buildList {
        for (i in 0 until arr.length()) {
          val obj = arr.getJSONObject(i)
          val methods = obj.optJSONArray("supportedGenerationMethods")
          var supportsGen = false
          if (methods != null) {
            for (j in 0 until methods.length()) {
              if (methods.optString(j) == "generateContent") supportsGen = true
            }
          }
          if (supportsGen) {
            val name = obj.optString("name", "").removePrefix("models/")
            if (name.contains("gemini") && !name.contains("embedding") && !name.contains("tts")) {
              add(name)
            }
          }
        }
      }.sortedWith(
        compareByDescending<String> { it.contains("3.5") }
          .thenByDescending { it.contains("flash-lite") }
          .thenByDescending { it.contains("flash") },
      )
    }.getOrDefault(emptyList())
  }

  suspend fun enhancePrompt(
    apiKey: String,
    modelInput: String,
    rawPrompt: String,
    style: ToonStyle,
    motion: ToonMotion,
  ): String {
    val key = apiKey.trim()
    require(key.isNotBlank()) { "Masukkan Gemini API Key di tab Settings terlebih dahulu." }

    val sysPrompt = """
      You are an expert 2D animation prompt enhancer for ToonForge 2D.
      Rewrite the user's animation idea into ONE vivid, concise English/Indonesian 2D animation prompt (MAX 270 characters).
      Style: ${style.label}. Motion: ${motion.label}.
      Return JSON only: {"enhancedPrompt": "..."}
    """.trimIndent()

    val userText = rawPrompt.trim().ifBlank {
      "Cute black and silver fluffy creature walking on forest stone path"
    }

    val (jsonText, _) = callGeminiWithFallback(
      apiKey = key,
      modelInput = modelInput,
      systemInstruction = sysPrompt,
      userText = userText,
      imageBytes = null,
    )

    val parsed = runCatching {
      JSONObject(extractJsonObject(jsonText)).optString("enhancedPrompt", "").trim()
    }.getOrDefault("")
    val finalPrompt = (parsed.ifBlank { jsonText.trim() }).take(300)
    require(finalPrompt.isNotBlank()) { "Gemini mengembalikan prompt kosong." }
    return finalPrompt
  }

  suspend fun generateScene(
    apiKey: String,
    modelInput: String,
    prompt: String,
    style: ToonStyle,
    motion: ToonMotion,
    currentSpec: ToonSceneSpec,
    referenceImageBytes: ByteArray? = null,
  ): GeminiGenerationResult {
    val key = apiKey.trim()
    require(key.isNotBlank()) { "Masukkan Gemini API Key di tab Settings terlebih dahulu." }
    require(prompt.isNotBlank()) { "Tulis prompt animasi terlebih dahulu." }

    val sysPrompt = """
      You are the AI Director for ToonForge 2D (Three.js 2D WebGL Studio).
      Convert the user's prompt into a structured 2D animation specification JSON.
      Allowed values:
      - styleId: "Toon", "Painterly", "Neon", "Chibi"
      - motionId: "Walk Cycle", "Sprint Run", "Idle Bounce", "Action Leap", "Mystic Float"
      - emotion: "happy", "angry", "scared", "curious", "calm"
      - cameraMode: "side_track", "pan_zoom", "orbit_2d", "closeup", "top_angle"
      - fxTypes: array containing any of "sparkle", "wind", "glow"
      - backgroundAssetId: "starter_forest_bg" (daylight green forest) or "starter_forest_alt" (twilight glowing forest)
      - characterAssetId: "starter_creature_01" (standing/walking) or "starter_creature_sit" (sitting cute)
      - durationSec: integer between 5 and 45
      - keyframes: array of 3-5 float timestamps in seconds within durationSec
      - speechLine: optional short Indonesian or English dialogue/narration for TTS voiceover (empty string if none)
      - nodeGraph: {"parallaxDepth": 0.0-1.0, "cameraPanZoom": 0.0-1.0, "bounceAmplitude": 0.1-1.4, "particleDensity": 0.1-1.0, "outlineGlow": 0.0-1.0, "cameraFovDeg": 32-55, "enableVignette": bool, "enableSparkles": bool, "enableWindFx": bool, "cameraOrbit360": bool}
      Return ONLY valid JSON with these keys: title, durationSec, styleId, motionId, emotion, cameraMode, fxTypes, backgroundAssetId, characterAssetId, keyframes, speechLine, summary, nodeGraph.
    """.trimIndent()

    val contextText = """
      User Prompt: $prompt
      Requested Style: ${style.label}
      Requested Motion: ${motion.label}
      Keep custom PNG sprite if characterMode is "${currentSpec.characterMode}".
    """.trimIndent()

    val (rawJson, usedModel) = callGeminiWithFallback(
      apiKey = key,
      modelInput = modelInput,
      systemInstruction = sysPrompt,
      userText = contextText,
      imageBytes = referenceImageBytes,
    )

    val obj = JSONObject(extractJsonObject(rawJson))
    val dur = obj.optInt("durationSec", currentSpec.durationSec).coerceIn(4, 45)
    val bgId = obj.optString("backgroundAssetId", currentSpec.backgroundAssetId)
    val bgUrl = when {
      currentSpec.backgroundUrl.contains("/user_assets/") -> currentSpec.backgroundUrl
      bgId == "starter_forest_alt" -> "https://appassets.androidplatform.net/starter/forest_alt.jpg"
      else -> "https://appassets.androidplatform.net/starter/forest_bg.jpg"
    }
    val fxArr = obj.optJSONArray("fxTypes")
    val fxList = buildList {
      if (fxArr != null) {
        for (i in 0 until fxArr.length()) {
          val v = fxArr.optString(i).trim().lowercase()
          if (v.isNotBlank()) add(v)
        }
      }
    }.ifEmpty { listOf("sparkle") }

    val kfArr = obj.optJSONArray("keyframes")
    val kfs = buildList {
      if (kfArr != null) {
        for (i in 0 until kfArr.length()) {
          val ts = kfArr.optDouble(i, 1.0).toFloat().coerceIn(0.2f, dur - 0.2f)
          add(ts)
        }
      }
    }.sorted().ifEmpty { listOf(dur * 0.2f, dur * 0.5f, dur * 0.8f) }

    val ng = ToonNodeGraph.fromJson(obj.optJSONObject("nodeGraph"))
    val charId = if (currentSpec.characterMode == "sprite") {
      currentSpec.characterAssetId
    } else {
      obj.optString("characterAssetId", currentSpec.characterAssetId)
    }

    val updatedSpec = currentSpec.copy(
      title = obj.optString("title", currentSpec.title).ifBlank { "AI Animation" },
      prompt = prompt.take(300),
      durationSec = dur,
      styleId = obj.optString("styleId", style.id),
      motionId = obj.optString("motionId", motion.id),
      characterAssetId = charId,
      backgroundAssetId = if (currentSpec.backgroundUrl.contains("/user_assets/")) currentSpec.backgroundAssetId else bgId,
      backgroundUrl = bgUrl,
      fxTypes = fxList,
      emotion = obj.optString("emotion", "happy"),
      cameraMode = obj.optString("cameraMode", "side_track"),
      speechLine = obj.optString("speechLine", ""),
      keyframes = kfs,
      nodeGraph = ng,
    )

    val summary = obj.optString("summary", "Adegan '${updatedSpec.title}' selesai dibuat ($usedModel).")
    return GeminiGenerationResult(
      sceneSpec = updatedSpec,
      modelUsed = usedModel,
      summary = summary,
    )
  }

  private suspend fun callGeminiWithFallback(
    apiKey: String,
    modelInput: String,
    systemInstruction: String,
    userText: String,
    imageBytes: ByteArray?,
  ): Pair<String, String> = withContext(Dispatchers.IO) {
    val primary = normalizeGeminiModelName(modelInput)
    val candidates = (listOf(primary) + FALLBACK_MODELS).distinct().toMutableList()
    var lastError: Throwable? = null
    var discovered = false

    var idx = 0
    while (idx < candidates.size) {
      val model = candidates[idx]
      idx++
      try {
        val resp = postGenerateContent(apiKey, model, systemInstruction, userText, imageBytes)
        return@withContext resp to model
      } catch (e: HttpStatusException) {
        lastError = e
        if (e.code == 404) {
          val suggested = parseSuggestedModelFrom404(e.body)
          if (suggested != null && !candidates.contains(suggested)) {
            candidates.add(idx, suggested)
          } else if (!discovered) {
            discovered = true
            discoverAvailableModels(apiKey).forEach { m ->
              if (!candidates.contains(m)) candidates.add(m)
            }
          }
          continue
        }
        if (e.code in setOf(429, 500, 502, 503, 504)) {
          delay(650L)
          continue
        }
        throw e
      }
    }

    throw lastError ?: IllegalStateException("Semua model Gemini sibuk atau tidak tersedia. Coba lagi sebentar.")
  }

  private fun postGenerateContent(
    apiKey: String,
    model: String,
    systemInstruction: String,
    userText: String,
    imageBytes: ByteArray?,
  ): String {
    val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/" +
      "${URLEncoder.encode(model, "UTF-8")}:generateContent?key=${URLEncoder.encode(apiKey, "UTF-8")}"
    val parts = JSONArray().apply {
      put(JSONObject().put("text", userText))
      if (imageBytes != null && imageBytes.isNotEmpty()) {
        put(
          JSONObject().put(
            "inlineData",
            JSONObject()
              .put("mimeType", "image/png")
              .put("data", Base64.encodeToString(imageBytes, Base64.NO_WRAP)),
          ),
        )
      }
    }
    val payload = JSONObject().apply {
      put(
        "systemInstruction",
        JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemInstruction))),
      )
      put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
      put(
        "generationConfig",
        JSONObject()
          .put("temperature", 0.55)
          .put("responseMimeType", "application/json"),
      )
    }

    val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      connectTimeout = 20_000
      readTimeout = 45_000
      doOutput = true
      setRequestProperty("Content-Type", "application/json; charset=UTF-8")
    }

    OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload.toString()) }

    val code = conn.responseCode
    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
    val body = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText() }.orEmpty()
    if (code !in 200..299) {
      val msg = runCatching {
        JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
      }.getOrDefault("").ifBlank { body.take(240) }
      throw HttpStatusException(code, body, "Server AI ($code, model: $model): $msg")
    }

    val root = JSONObject(body)
    val textOut = root.optJSONArray("candidates")
      ?.optJSONObject(0)
      ?.optJSONObject("content")
      ?.optJSONArray("parts")
      ?.optJSONObject(0)
      ?.optString("text", "")
      .orEmpty()
    require(textOut.isNotBlank()) { "Respon Gemini kosong untuk model $model." }
    return textOut
  }

  private fun extractJsonObject(raw: String): String {
    val trimmed = raw.trim()
      .removePrefix("```json")
      .removePrefix("```")
      .removeSuffix("```")
      .trim()
    val start = trimmed.indexOf('{')
    val end = trimmed.lastIndexOf('}')
    return if (start >= 0 && end > start) trimmed.substring(start, end + 1) else trimmed
  }

  private class HttpStatusException(
    val code: Int,
    val body: String,
    override val message: String,
  ) : RuntimeException(message)
}
