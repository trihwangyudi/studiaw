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
  val threeJsScript: String? = null,
  val modelUsed: String,
  val summary: String,
)

data class GeneratedAssetResult(
  val name: String,
  val category: ToonAssetCategory,
  val customSpecJson: String,
  val accentHex: String,
  val codeCallHint: String,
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
      You are an expert 2D/3D anime prompt enhancer for ToonForge 2D (powered by GhibliEngine & ToonAssets).
      Rewrite the user's animation idea into ONE vivid, detailed animation prompt (MAX 1400 characters) including character expressions, camera angles (side, top-down, front, 360 orbit), lighting, and action beats.
      Style: ${style.label}. Motion: ${motion.label}.
      Return JSON only: {"enhancedPrompt": "..."}
    """.trimIndent()

    val userText = rawPrompt.trim().ifBlank {
      "Hero boy walking along scenic path while scooter passes by, cinematic side and 360 orbit camera"
    }

    val (jsonText, _) = callGeminiWithFallback(
      apiKey = key,
      modelInput = modelInput,
      systemInstruction = sysPrompt,
      userText = userText,
      imageBytes = null,
      imageMime = "image/jpeg",
    )

    val parsed = runCatching {
      JSONObject(extractJsonObject(jsonText)).optString("enhancedPrompt", "").trim()
    }.getOrDefault("")
    val finalPrompt = (parsed.ifBlank { jsonText.trim() }).take(ToonSceneSpec.MAX_PROMPT_LENGTH)
    require(finalPrompt.isNotBlank()) { "Gemini mengembalikan prompt kosong." }
    return finalPrompt
  }

  suspend fun generateAssetFromReference(
    apiKey: String,
    modelInput: String,
    category: ToonAssetCategory,
    prompt: String,
    customName: String = "",
    referenceImageBytes: ByteArray? = null,
    referenceImageMime: String = "image/jpeg",
  ): GeneratedAssetResult {
    val key = apiKey.trim()
    require(key.isNotBlank()) { "Masukkan Gemini API Key di tab Settings terlebih dahulu." }
    require(prompt.isNotBlank() || (referenceImageBytes != null && referenceImageBytes.isNotEmpty())) {
      "Unggah gambar referensi atau tulis deskripsi aset terlebih dahulu."
    }

    val schemaDesc = when (category) {
      ToonAssetCategory.CHARACTER -> """
        Build a detailed 2D cel-shaded anime articulated character rig JSON (`spec`) compatible with `ToonAssets.createCustomCharacter(spec)`.
        Inspect any attached reference image very carefully: replicate the exact body build (chubby vs slim), outfit silhouette (e.g. beige plaid blazer + white tee vs hoodie/kimono/dress), fabric patterns (plaid grid, stripes, dots, solid), pocket square/scarf/backpack accents, trousers/skirt color, shoe/loafer color, hairstyle (e.g. slicked_back glossy black hair, bob, spiky, long, curly), glasses style (e.g. thick round black frames vs square), headwear, and facial expression mood (e.g. laughing cheerfully with wide smile & curved eyes).
        `spec` schema:
        {
          "bodyType": "humanoid" | "quadruped" | "chibi_spirit",
          "bodyBuild": "chubby" | "average" | "slim",
          "outfit": "blazer" | "suit" | "hoodie" | "kimono" | "dress" | "casual_tee",
          "pattern": "plaid" | "striped" | "dots" | "solid",
          "hairStyle": "slicked_back" | "spiky" | "bob" | "long" | "curly" | "ponytail" | "short",
          "glassesStyle": "round_thick" | "square" | "none",
          "defaultAction": "walk" | "run" | "idle" | "leap" | "float",
          "defaultEmotion": "laughing" | "happy" | "calm" | "scared" | "angry" | "wonder",
          "palette": {
            "primary": "#RRGGBB",
            "patternHex": "#RRGGBB",
            "innerHex": "#RRGGBB",
            "secondary": "#RRGGBB",
            "shoes": "#RRGGBB",
            "accent": "#RRGGBB",
            "skin": "#RRGGBB",
            "hair": "#RRGGBB",
            "eyes": "#RRGGBB",
            "outline": "#141622"
          },
          "proportions": {
            "headScale": 0.85-1.35,
            "torsoHeight": 0.8-1.25,
            "torsoWidth": 0.85-1.4,
            "earType": "human" | "cat_wolf" | "bunny" | "none",
            "tailType": "none" | "fluffy" | "thin" | "cape",
            "headwear": "none" | "cap" | "hat" | "halo" | "horns",
            "glasses": boolean,
            "scarf": boolean,
            "backpack": boolean
          },
          "details": {
            "eyeStyle": "anime_big" | "round"
          }
        }
      """.trimIndent()
      ToonAssetCategory.BACKGROUND -> """
        Build a full 3D Location Set JSON (`spec`) compatible with `ToonAssets.createCustomSet(spec)` so cameras can orbit 360 degrees, tilt top-down, and track side views.
        Inspect any attached image carefully for time of day, sky colors, ground texture, road/path type, trees, buildings, street lamps, water, or mountains.
        `spec` schema:
        {
          "theme": "forest" | "city" | "coastal" | "village" | "meadow" | "night_alley",
          "sky": {
            "zenithHex": "#RRGGBB",
            "horizonHex": "#RRGGBB",
            "sunHex": "#RRGGBB",
            "isNight": boolean
          },
          "ground": {
            "baseHex": "#RRGGBB",
            "secondaryHex": "#RRGGBB",
            "pathType": "stone" | "asphalt" | "dirt" | "none",
            "pathHex": "#RRGGBB"
          },
          "elements": {
            "treeCount": 0-12,
            "treeHex": "#RRGGBB",
            "buildingCount": 0-8,
            "buildingHex": "#RRGGBB",
            "lampCount": 0-6,
            "waterPond": boolean,
            "waterHex": "#RRGGBB",
            "mountainBg": boolean,
            "mountainHex": "#RRGGBB"
          }
        }
      """.trimIndent()
      ToonAssetCategory.MOVING_PROP -> """
        Build a moving prop JSON (`spec`) compatible with `ToonAssets.createMovingProp`:
        {"kind": "scooter" | "compact_car" | "rolling_boulder" | "flying_drone", "color": "#RRGGBB"}
      """.trimIndent()
      else -> """
        Build a static prop JSON (`spec`) compatible with `ToonAssets.createStaticProp`:
        {"kind": "oak_tree" | "street_lamp" | "wooden_bench" | "signpost" | "rock_cluster", "color": "#RRGGBB"}
      """.trimIndent()
    }

    val sysPrompt = """
      You are the Lead Character & Environment Rigger for ToonForge 2D (GhibliEngine & ToonAssets).
      $schemaDesc
      Return ONLY valid JSON:
      {
        "name": "Short_Clean_Name",
        "accentHex": "#RRGGBB",
        "spec": { ... },
        "summary": "Brief Indonesian summary of the generated asset details"
      }
    """.trimIndent()

    val userText = buildString {
      append("Target Asset Category: ${category.label}\n")
      if (customName.isNotBlank()) append("Requested Name: $customName\n")
      append("Description / Behavior Prompt: ${prompt.ifBlank { "Analyze the attached reference image faithfully." }}")
    }

    val (rawJson, usedModel) = callGeminiWithFallback(
      apiKey = key,
      modelInput = modelInput,
      systemInstruction = sysPrompt,
      userText = userText,
      imageBytes = referenceImageBytes,
      imageMime = referenceImageMime,
    )

    val obj = JSONObject(extractJsonObject(rawJson))
    val cleanName = (customName.trim().ifBlank { obj.optString("name", category.label) })
      .replace(Regex("[^a-zA-Z0-9_ -]"), "")
      .trim()
      .replace(" ", "_")
      .take(22)
      .ifBlank { "Custom_Asset" }

    val specObj = obj.optJSONObject("spec") ?: JSONObject()
    val accentHex = obj.optString("accentHex", "#7C3AED").takeIf {
      Regex("^#[0-9a-fA-F]{6}$").matches(it)
    } ?: "#7C3AED"

    val assetSlug = "custom_${cleanName.lowercase()}"
    val callHint = when (category) {
      ToonAssetCategory.CHARACTER -> """ToonAssets.createCharacter("$assetSlug")"""
      ToonAssetCategory.BACKGROUND -> """ToonAssets.createSet("$assetSlug")"""
      ToonAssetCategory.MOVING_PROP -> """ToonAssets.createMovingProp("$assetSlug")"""
      else -> """ToonAssets.createStaticProp("$assetSlug")"""
    }
    val summary = obj.optString("summary", "Aset '$cleanName' berhasil dibuat ($usedModel).")

    return GeneratedAssetResult(
      name = cleanName,
      category = category,
      customSpecJson = specObj.toString(),
      accentHex = accentHex,
      codeCallHint = callHint,
      modelUsed = usedModel,
      summary = summary,
    )
  }

  suspend fun generateScene(
    apiKey: String,
    modelInput: String,
    prompt: String,
    style: ToonStyle,
    motion: ToonMotion,
    currentSpec: ToonSceneSpec,
    preferScriptEngine: Boolean = false,
    referenceImageBytes: ByteArray? = null,
    referenceImageMime: String = "image/jpeg",
    customAssetsHint: String = "",
  ): GeminiGenerationResult {
    val key = apiKey.trim()
    require(key.isNotBlank()) { "Masukkan Gemini API Key di tab Settings terlebih dahulu." }
    require(prompt.isNotBlank()) { "Tulis prompt animasi terlebih dahulu." }

    val sysPrompt = """
      You are the AI Director & Technical Animator for ToonForge 2D (GhibliEngine Three.js Studio).
      You can generate BOTH structured scene specs AND executable GhibliEngine Three.js scripts using our built-in modular library `ToonAssets` + `GhibliEngine`.

      Available globals inside `threeJsScript` (function body receiving: THREE, renderer, W, H, AnimeEngine, GhibliEngine, ToonAssets, SSAA, DURATION):
      1. `ToonAssets.createCharacter(id)` where id is `"wolf_cub"`, `"hero_boy"`, `"spirit_girl"`, or any user custom asset ID listed below.
         -> returns `{ root, update(t, { action: "walk"|"run"|"leap"|"idle"|"float", emotion: "calm"|"happy"|"angry"|"scared"|"wonder", blink, windStrength, headYaw, headPitch }), getHeadWorldPosition(vec) }`.
      2. `ToonAssets.createSet(id)` where id is `"forest_path"`, `"twilight_clearing"`, `"city_street"`, `"hill_sea"`, or any user custom set ID listed below.
         -> returns `{ group, update(t, windStrength) }`.
      3. `ToonAssets.createMovingProp(id)` where id is `"scooter"` (motor), `"compact_car"` (mobil), `"rolling_boulder"` (bola tanah mengejar), or `"flying_drone"`.
         -> returns `{ group, update(t, speed) }`.
      4. `ToonAssets.createStaticProp(id)` where id is `"oak_tree"`, `"street_lamp"`, `"wooden_bench"`, `"signpost"`, or `"rock_cluster"`.
         -> returns `{ group }`.
      5. `GhibliEngine`: `createGhibliComposer(renderer, scene, cam, W, H, { ssaa, maxBlur, bloomStrength, vignette })`, `createSkyDome(scene, opts)`, `createCameraRig(shots, { blendDuration })`, `createAtmosphereParticles(opts)`, `math: { sm, smoother, mix, clamp }`.
      ${if (customAssetsHint.isNotBlank()) "User Custom Assets available in `ToonAssets`: $customAssetsHint" else ""}
      IMPORTANT for `threeJsScript`: MUST be valid ES6 Three.js code compatible with THREE r128, and MUST end with `return (t, i) => { ... composer.render(t, { focusDistance, aperture, warmth, fade }); };` (or `renderer.render(scene, cam)`). Always animate moving vehicles/characters smoothly over `DUR = DURATION` and switch cinematic camera angles (side, top, front, 360 orbit)!

      Allowed values for sceneSpec fields:
      - styleId: "Toon", "Painterly", "Neon", "Chibi"
      - motionId: "Walk Cycle", "Sprint Run", "Idle Bounce", "Action Leap", "Mystic Float"
      - emotion: "happy", "angry", "scared", "wonder", "calm"
      - cameraMode: "side_track", "pan_zoom", "orbit_2d", "closeup", "top_angle"
      - fxTypes: array of "sparkle", "wind", "glow"
      - backgroundAssetId: "starter_forest_bg", "starter_forest_alt", "starter_set_hill_sea", "starter_set_city_street" (or custom set id)
      - characterAssetId: "starter_creature_01", "starter_creature_sit", "starter_hero_boy", "starter_spirit_girl" (or custom character id)
      - movingPropId: "", "scooter", "compact_car", "rolling_boulder", "flying_drone"
      - staticPropId: "", "oak_tree", "street_lamp", "wooden_bench", "signpost"
      - durationSec: integer 5..60
      - keyframes: 3-5 float timestamps within durationSec
      - speechLine: optional short dialogue line for TTS voiceover
      - threeJsScript: provide a complete GhibliEngine script string whenever the user asks for multi-shot camera, story sequence, vehicles (motor/mobil), chasing boulder, or cinematic 3D/2.5D scene (or when preferScriptEngine=true). Otherwise set "" if simple 2D card edit suffices.
      - nodeGraph: {"parallaxDepth": 0.0-1.0, "cameraPanZoom": 0.0-1.0, "bounceAmplitude": 0.1-1.4, "particleDensity": 0.1-1.0, "outlineGlow": 0.0-1.0, "cameraFovDeg": 32-55, "enableVignette": bool, "enableSparkles": bool, "enableWindFx": bool, "cameraOrbit360": bool}

      Return ONLY valid JSON with keys: title, durationSec, styleId, motionId, emotion, cameraMode, fxTypes, backgroundAssetId, characterAssetId, movingPropId, staticPropId, keyframes, speechLine, threeJsScript, summary, nodeGraph.
    """.trimIndent()

    val contextText = """
      User Prompt: $prompt
      Requested Style: ${style.label}
      Requested Motion: ${motion.label}
      Prefer Full GhibliEngine Script: $preferScriptEngine
      Keep custom PNG sprite if characterMode is "${currentSpec.characterMode}".
    """.trimIndent()

    val (rawJson, usedModel) = callGeminiWithFallback(
      apiKey = key,
      modelInput = modelInput,
      systemInstruction = sysPrompt,
      userText = contextText,
      imageBytes = referenceImageBytes,
      imageMime = referenceImageMime,
    )

    val obj = JSONObject(extractJsonObject(rawJson))
    val dur = obj.optInt("durationSec", currentSpec.durationSec).coerceIn(4, 90)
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

    val rawScript = obj.optString("threeJsScript", "").trim()
    val validScript = rawScript.takeIf {
      it.length >= 80 && it.contains("return") && (it.contains("THREE") || it.contains("GhibliEngine") || it.contains("ToonAssets"))
    }

    val updatedSpec = currentSpec.copy(
      title = obj.optString("title", currentSpec.title).ifBlank { "AI Animation" },
      prompt = prompt.take(ToonSceneSpec.MAX_PROMPT_LENGTH),
      durationSec = dur,
      styleId = obj.optString("styleId", style.id),
      motionId = obj.optString("motionId", motion.id),
      characterAssetId = charId,
      backgroundAssetId = if (currentSpec.backgroundUrl.contains("/user_assets/")) currentSpec.backgroundAssetId else bgId,
      backgroundUrl = bgUrl,
      movingPropId = obj.optString("movingPropId", currentSpec.movingPropId),
      staticPropId = obj.optString("staticPropId", currentSpec.staticPropId),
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
      threeJsScript = validScript,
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
    imageMime: String = "image/jpeg",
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
        val resp = postGenerateContent(apiKey, model, systemInstruction, userText, imageBytes, imageMime)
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
    imageMime: String = "image/jpeg",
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
              .put("mimeType", imageMime)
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
