package com.example.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.example.tts.WavAudioUtils
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.UUID

class ScriptRepository(private val context: Context) {
  private val prefs = context.getSharedPreferences("toonforge_studio_prefs", Context.MODE_PRIVATE)
  private val scriptsFile = File(context.filesDir, "saved_projects.json")
  private val assetsMetaFile = File(context.filesDir, "user_assets_meta.json")
  val userAssetsDir = File(context.filesDir, "toon_assets").apply { mkdirs() }

  fun loadDefaultLottie(): String {
    return context.assets.open("engine/default_lottie.json").bufferedReader().use { it.readText() }
  }

  fun loadDefaultThreeJsScript(): String {
    return context.assets.open("engine/default_scene.js").bufferedReader().use { it.readText() }
  }

  fun loadCurrentThreeJsScript(): String {
    val saved = prefs.getString("current_threejs_script", null)
    if (!saved.isNullOrBlank()) return saved
    val def = runCatching { loadDefaultThreeJsScript() }.getOrDefault("")
    if (def.isNotBlank()) prefs.edit().putString("current_threejs_script", def).apply()
    return def
  }

  fun saveCurrentThreeJsScript(code: String) {
    prefs.edit().putString("current_threejs_script", code).apply()
  }

  fun loadCurrentLottie(): String {
    val savedVer = prefs.getInt("default_lottie_version", 0)
    if (savedVer < DEFAULT_LOTTIE_VERSION) {
      val def = loadDefaultLottie()
      prefs.edit()
        .putString("current_lottie_json", def)
        .putInt("default_lottie_version", DEFAULT_LOTTIE_VERSION)
        .apply()
      return def
    }
    return prefs.getString("current_lottie_json", null) ?: loadDefaultLottie()
  }

  fun saveCurrentLottie(json: String) {
    prefs.edit().putString("current_lottie_json", json).apply()
  }

  fun loadSourceType(): AnimationSourceType {
    val raw = prefs.getString("current_source_type", AnimationSourceType.THREEJS_2D.code)
    return AnimationSourceType.entries.firstOrNull { it.code == raw } ?: AnimationSourceType.THREEJS_2D
  }

  fun saveSourceType(type: AnimationSourceType) {
    prefs.edit().putString("current_source_type", type.code).apply()
  }

  fun loadToonScene(): ToonSceneSpec {
    val raw = prefs.getString("current_toon_scene_json", null)
    return raw?.let { ToonSceneSpec.fromJsonString(it) } ?: ToonSceneSpec()
  }

  fun saveToonScene(spec: ToonSceneSpec) {
    prefs.edit().putString("current_toon_scene_json", spec.toJsonString()).apply()
  }

  fun loadGeminiApiKey(): String = prefs.getString("gemini_api_key", "") ?: ""

  fun saveGeminiApiKey(key: String) {
    prefs.edit().putString("gemini_api_key", key.trim()).apply()
  }

  fun loadGeminiModelName(): String {
    return prefs.getString("gemini_model_name", DEFAULT_GEMINI_MODEL)
      ?.takeIf { it.isNotBlank() } ?: DEFAULT_GEMINI_MODEL
  }

  fun saveGeminiModelName(model: String) {
    prefs.edit().putString("gemini_model_name", model.trim().ifBlank { DEFAULT_GEMINI_MODEL }).apply()
  }

  fun starterAssets(): List<ToonAssetItem> {
    val defaultLottie = runCatching { loadDefaultLottie() }.getOrDefault("")
    return listOf(
      // --- Characters (Organic motion + facial expressions) ---
      ToonAssetItem(
        id = "starter_creature_01",
        name = "Creature_01",
        category = ToonAssetCategory.CHARACTER,
        drawableResName = "img_mascot_creature_1796972703706",
        assetUrl = "https://appassets.androidplatform.net/starter/mascot.jpg",
        codeCallHint = """ToonAssets.createCharacter("wolf_cub")""",
        isStarter = true,
      ),
      ToonAssetItem(
        id = "starter_hero_boy",
        name = "Hero_Boy",
        category = ToonAssetCategory.CHARACTER,
        codeCallHint = """ToonAssets.createCharacter("hero_boy")""",
        isStarter = true,
      ),
      ToonAssetItem(
        id = "starter_spirit_girl",
        name = "Spirit_Girl",
        category = ToonAssetCategory.CHARACTER,
        codeCallHint = """ToonAssets.createCharacter("spirit_girl")""",
        isStarter = true,
      ),
      ToonAssetItem(
        id = "starter_creature_sit",
        name = "Creature_Sit",
        category = ToonAssetCategory.CHARACTER,
        drawableResName = "img_mascot_creature_1796972703706",
        assetUrl = "https://appassets.androidplatform.net/starter/mascot.jpg",
        codeCallHint = """ToonAssets.createCharacter("wolf_cub") // isSitting: true""",
        isStarter = true,
      ),
      // --- Shooting Location Sets ---
      ToonAssetItem(
        id = "starter_forest_bg",
        name = "Forest_BG",
        category = ToonAssetCategory.BACKGROUND,
        drawableResName = "img_forest_bg_1796972703130",
        assetUrl = "https://appassets.androidplatform.net/starter/forest_bg.jpg",
        codeCallHint = """ToonAssets.createSet("forest_path")""",
        isStarter = true,
      ),
      ToonAssetItem(
        id = "starter_forest_alt",
        name = "Forest_Alt",
        category = ToonAssetCategory.BACKGROUND,
        drawableResName = "img_forest_alt_1796972705025",
        assetUrl = "https://appassets.androidplatform.net/starter/forest_alt.jpg",
        codeCallHint = """ToonAssets.createSet("twilight_clearing")""",
        isStarter = true,
      ),
      ToonAssetItem(
        id = "starter_set_hill_sea",
        name = "Set_HillSea",
        category = ToonAssetCategory.BACKGROUND,
        codeCallHint = """ToonAssets.createSet("hill_sea")""",
        isStarter = true,
      ),
      ToonAssetItem(
        id = "starter_set_city_street",
        name = "Set_CityStreet",
        category = ToonAssetCategory.BACKGROUND,
        codeCallHint = """ToonAssets.createSet("city_street")""",
        isStarter = true,
      ),
      // --- Moving Additional Objects ---
      ToonAssetItem(
        id = "starter_prop_scooter",
        name = "Motor_Scooter",
        category = ToonAssetCategory.MOVING_PROP,
        fxType = "scooter",
        codeCallHint = """ToonAssets.createMovingProp("scooter")""",
        isStarter = true,
      ),
      ToonAssetItem(
        id = "starter_prop_car",
        name = "Retro_Car",
        category = ToonAssetCategory.MOVING_PROP,
        fxType = "compact_car",
        codeCallHint = """ToonAssets.createMovingProp("compact_car")""",
        isStarter = true,
      ),
      ToonAssetItem(
        id = "starter_prop_boulder",
        name = "Earth_Boulder",
        category = ToonAssetCategory.MOVING_PROP,
        fxType = "rolling_boulder",
        codeCallHint = """ToonAssets.createMovingProp("rolling_boulder")""",
        isStarter = true,
      ),
      ToonAssetItem(
        id = "starter_prop_drone",
        name = "Sky_Drone",
        category = ToonAssetCategory.MOVING_PROP,
        fxType = "flying_drone",
        codeCallHint = """ToonAssets.createMovingProp("flying_drone")""",
        isStarter = true,
      ),
      // --- Static Objects ---
      ToonAssetItem(
        id = "starter_static_oak",
        name = "Oak_Tree",
        category = ToonAssetCategory.STATIC_PROP,
        fxType = "oak_tree",
        codeCallHint = """ToonAssets.createStaticProp("oak_tree")""",
        isStarter = true,
      ),
      ToonAssetItem(
        id = "starter_static_lamp",
        name = "Street_Lamp",
        category = ToonAssetCategory.STATIC_PROP,
        fxType = "street_lamp",
        codeCallHint = """ToonAssets.createStaticProp("street_lamp")""",
        isStarter = true,
      ),
      ToonAssetItem(
        id = "starter_static_bench",
        name = "Wooden_Bench",
        category = ToonAssetCategory.STATIC_PROP,
        fxType = "wooden_bench",
        codeCallHint = """ToonAssets.createStaticProp("wooden_bench")""",
        isStarter = true,
      ),
      ToonAssetItem(
        id = "starter_static_sign",
        name = "Wood_Signpost",
        category = ToonAssetCategory.STATIC_PROP,
        fxType = "signpost",
        codeCallHint = """ToonAssets.createStaticProp("signpost")""",
        isStarter = true,
      ),
      // --- Effects & Lottie ---
      ToonAssetItem(
        id = "starter_sparkle_fx",
        name = "Sparkle_FX",
        category = ToonAssetCategory.EFFECT,
        fxType = "sparkle",
        isStarter = true,
      ),
      ToonAssetItem(
        id = "starter_wind_fx",
        name = "Wind_FX",
        category = ToonAssetCategory.EFFECT,
        fxType = "wind",
        isStarter = true,
      ),
      ToonAssetItem(
        id = "starter_lottie_white",
        name = "Roh_Putih.lottie",
        category = ToonAssetCategory.LOTTIE,
        lottieJson = defaultLottie,
        isStarter = true,
      ),
    )
  }

  fun getUserAssets(): List<ToonAssetItem> {
    if (!assetsMetaFile.exists()) return emptyList()
    return try {
      val arr = JSONArray(assetsMetaFile.readText())
      buildList {
        for (i in 0 until arr.length()) {
          val obj = arr.getJSONObject(i)
          val cat = ToonAssetCategory.entries.firstOrNull {
            it.name == obj.optString("category")
          } ?: ToonAssetCategory.CHARACTER
          add(
            ToonAssetItem(
              id = obj.getString("id"),
              name = obj.getString("name"),
              category = cat,
              assetUrl = obj.optString("assetUrl", ""),
              isStarter = false,
              isPngCutout = obj.optBoolean("isPngCutout", false),
              fxType = obj.optString("fxType", ""),
              lottieJson = obj.optString("lottieJson", ""),
              codeCallHint = obj.optString("codeCallHint", ""),
              customSpecJson = obj.optString("customSpecJson", ""),
              accentHex = obj.optString("accentHex", ""),
            )
          )
        }
      }
    } catch (_: Exception) {
      emptyList()
    }
  }

  fun getAllAssets(): List<ToonAssetItem> = getUserAssets() + starterAssets()

  suspend fun importPngAssetFromUri(
    uri: Uri,
    targetCategory: ToonAssetCategory = ToonAssetCategory.CHARACTER,
    customName: String = "",
    svgRasterizer: (suspend (ByteArray) -> ByteArray)? = null,
  ): ToonAssetItem {
    val (rawBytes, rawName) = readBytesAndNameFromUri(uri)
    val mimeType = runCatching { context.contentResolver.getType(uri) }.getOrNull()
    val isSvg = isSvgFile(rawBytes, rawName, mimeType)
    val finalBytes = if (isSvg) {
      val rasterizer = svgRasterizer
        ?: throw IllegalStateException("Engine rasterizer SVG belum siap.")
      rasterizer(prepareSvgWithExplicitSize(rawBytes))
    } else {
      rawBytes
    }
    val baseName = customName.trim().ifBlank {
      (rawName ?: "Sprite_${System.currentTimeMillis() % 10000}").substringBeforeLast(".")
    }
      .take(22)
      .ifBlank { if (isSvg) "Custom_SVG" else "Custom_PNG" }
    val safeFileName = "asset_${UUID.randomUUID().toString().take(8)}.png"
    val destFile = File(userAssetsDir, safeFileName)
    destFile.writeBytes(finalBytes)
    val item = ToonAssetItem(
      id = "user_${UUID.randomUUID().toString().take(8)}",
      name = baseName,
      category = targetCategory,
      assetUrl = "https://appassets.androidplatform.net/user_assets/$safeFileName",
      isStarter = false,
      isPngCutout = true,
    )
    val updated = listOf(item) + getUserAssets()
    saveUserAssets(updated)
    return item
  }

  fun saveCustomAssetItem(item: ToonAssetItem): List<ToonAssetItem> {
    val current = getUserAssets().filterNot { it.id == item.id }
    val updated = listOf(item) + current
    saveUserAssets(updated)
    return updated + starterAssets()
  }

  fun deleteUserAsset(id: String): List<ToonAssetItem> {
    val target = getUserAssets().firstOrNull { it.id == id }
    if (target != null && target.assetUrl.contains("/user_assets/")) {
      val fname = target.assetUrl.substringAfterLast("/user_assets/")
      runCatching { File(userAssetsDir, fname).delete() }
    }
    val updated = getUserAssets().filterNot { it.id == id }
    saveUserAssets(updated)
    return updated + starterAssets()
  }

  private fun saveUserAssets(list: List<ToonAssetItem>) {
    val arr = JSONArray()
    list.forEach { item ->
      arr.put(
        JSONObject().apply {
          put("id", item.id)
          put("name", item.name)
          put("category", item.category.name)
          put("assetUrl", item.assetUrl)
          put("isPngCutout", item.isPngCutout)
          put("fxType", item.fxType)
          put("lottieJson", item.lottieJson)
          put("codeCallHint", item.codeCallHint)
          put("customSpecJson", item.customSpecJson)
          put("accentHex", item.accentHex)
        }
      )
    }
    assetsMetaFile.writeText(arr.toString())
  }

  fun buildCustomCatalogJson(assets: List<ToonAssetItem> = getUserAssets()): String {
    val arr = JSONArray()
    assets.filter { it.customSpecJson.isNotBlank() }.forEach { item ->
      runCatching {
        val specObj = JSONObject(item.customSpecJson)
        arr.put(
          JSONObject().apply {
            put("id", item.id)
            put("name", item.name)
            put("category", item.category.name)
            put("spec", specObj)
          }
        )
      }
    }
    return arr.toString()
  }

  fun exportToonProjectBundle(project: ToonProjectFile): String {
    val pngMap = mutableMapOf<String, String>()
    listOf(project.sceneSpec.characterUrl, project.sceneSpec.backgroundUrl).forEach { url ->
      if (url.contains("/user_assets/")) {
        val fname = url.substringAfterLast("/user_assets/")
        val file = File(userAssetsDir, fname)
        if (file.exists() && file.length() <= 3_000_000L) {
          runCatching {
            pngMap[fname] = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
          }
        }
      }
    }
    return project.copy(
      customPngAssetsBase64 = pngMap,
      customAssetCatalogJson = buildCustomCatalogJson(),
    ).toJsonString()
  }

  fun restoreCustomPngsFromProject(project: ToonProjectFile) {
    project.customPngAssetsBase64.forEach { (fileName, b64) ->
      if (fileName.isNotBlank() && !fileName.contains("..") && !fileName.contains("/") && b64.isNotBlank()) {
        runCatching {
          val bytes = Base64.decode(b64, Base64.DEFAULT)
          File(userAssetsDir, fileName).writeBytes(bytes)
        }
      }
    }
    if (project.customAssetCatalogJson.isNotBlank()) {
      runCatching {
        val arr = JSONArray(project.customAssetCatalogJson)
        for (i in 0 until arr.length()) {
          val obj = arr.getJSONObject(i)
          val id = obj.optString("id")
          val name = obj.optString("name")
          val cat = ToonAssetCategory.entries.firstOrNull { it.name == obj.optString("category") }
            ?: ToonAssetCategory.CHARACTER
          val spec = obj.optJSONObject("spec")?.toString().orEmpty()
          if (id.isNotBlank() && spec.isNotBlank()) {
            saveCustomAssetItem(
              ToonAssetItem(
                id = id,
                name = name.ifBlank { id },
                category = cat,
                isStarter = false,
                codeCallHint = when (cat) {
                  ToonAssetCategory.CHARACTER -> """ToonAssets.createCharacter("$id")"""
                  ToonAssetCategory.BACKGROUND -> """ToonAssets.createSet("$id")"""
                  ToonAssetCategory.MOVING_PROP -> """ToonAssets.createMovingProp("$id")"""
                  else -> """ToonAssets.createStaticProp("$id")"""
                },
                customSpecJson = spec,
              ),
            )
          }
        }
      }
    }
  }

  fun parseLottieMeta(jsonStr: String): LottieMeta? {
    return try {
      val obj = JSONObject(jsonStr)
      if (!obj.has("layers")) return null
      val fr = obj.optDouble("fr", 30.0).takeIf { it > 0.0 } ?: 30.0
      val ip = obj.optDouble("ip", 0.0)
      val op = obj.optDouble("op", ip + 90.0)
      val span = (op - ip).coerceAtLeast(1.0)
      LottieMeta(
        name = obj.optString("nm", "Lottie Animation").ifBlank { "Lottie Animation" },
        width = obj.optInt("w", 500).coerceAtLeast(1),
        height = obj.optInt("h", 500).coerceAtLeast(1),
        fps = fr,
        cycleSec = span / fr,
      )
    } catch (_: Exception) {
      null
    }
  }

  fun getSavedScripts(): List<SavedScript> {
    if (!scriptsFile.exists()) return defaultStarterProjects()
    return try {
      val arr = JSONArray(scriptsFile.readText())
      val loaded = buildList {
        for (i in 0 until arr.length()) {
          val obj = arr.getJSONObject(i)
          val rawType = obj.optString("sourceType", AnimationSourceType.THREEJS_2D.code)
          val srcType = AnimationSourceType.entries.firstOrNull { it.code == rawType }
            ?: AnimationSourceType.THREEJS_2D
          add(
            SavedScript(
              id = obj.getString("id"),
              title = obj.getString("title"),
              code = obj.getString("code"),
              updatedAt = obj.optLong("updatedAt", System.currentTimeMillis()),
              sourceType = srcType,
            )
          )
        }
      }.sortedByDescending { it.updatedAt }
      loaded.ifEmpty { defaultStarterProjects() }
    } catch (_: Exception) {
      defaultStarterProjects()
    }
  }

  private fun defaultStarterProjects(): List<SavedScript> {
    val now = System.currentTimeMillis()
    val forestSpec = ToonSceneSpec()
    val lottieJson = runCatching { loadDefaultLottie() }.getOrDefault("")
    val ghibliScript = runCatching { loadDefaultThreeJsScript() }.getOrDefault("")
    return listOf(
      SavedScript(
        id = "starter_forest_walk",
        title = "Forest Walk 2D (Creature_01)",
        code = forestSpec.toJsonString(),
        updatedAt = now,
        sourceType = AnimationSourceType.THREEJS_2D,
      ),
      SavedScript(
        id = "starter_ghibli_hill",
        title = "Bukit Angin Tepi Laut (GhibliEngine 24s)",
        code = ghibliScript,
        updatedAt = now - 1_800_000L,
        sourceType = AnimationSourceType.THREEJS_SCRIPT,
      ),
      SavedScript(
        id = "starter_city_chase",
        title = "Hero City Chase + Scooter",
        code = forestSpec.copy(
          title = "Hero City Chase + Scooter",
          prompt = "Hero boy running along city street with retro scooter passing by",
          characterAssetId = "starter_hero_boy",
          backgroundAssetId = "starter_set_city_street",
          movingPropId = "scooter",
          staticPropId = "street_lamp",
          motionId = ToonMotion.SPRINT_RUN.id,
          durationSec = 10,
        ).toJsonString(),
        updatedAt = now - 3_600_000L,
        sourceType = AnimationSourceType.THREEJS_2D,
      ),
      SavedScript(
        id = "starter_lottie_roh",
        title = "Roh Putih Adventure (Lottie 40s)",
        code = lottieJson,
        updatedAt = now - 7_200_000L,
        sourceType = AnimationSourceType.LOTTIE,
      ),
    )
  }

  fun saveScriptToLibrary(
    title: String,
    code: String,
    sourceType: AnimationSourceType = AnimationSourceType.THREEJS_2D,
  ): List<SavedScript> {
    val list = getSavedScripts().toMutableList()
    val cleanTitle = title.trim().ifBlank { "Untitled Project" }
    val existingIdx = list.indexOfFirst { it.title.equals(cleanTitle, ignoreCase = true) }
    val item = SavedScript(
      id = if (existingIdx >= 0) list[existingIdx].id else UUID.randomUUID().toString(),
      title = cleanTitle,
      code = code,
      updatedAt = System.currentTimeMillis(),
      sourceType = sourceType,
    )
    if (existingIdx >= 0) list[existingIdx] = item else list.add(0, item)
    writeScripts(list)
    return list.sortedByDescending { it.updatedAt }
  }

  fun deleteScriptFromLibrary(id: String): List<SavedScript> {
    val list = getSavedScripts().filterNot { it.id == id }
    writeScripts(list)
    return list
  }

  private fun writeScripts(list: List<SavedScript>) {
    val arr = JSONArray()
    list.forEach { item ->
      arr.put(
        JSONObject().apply {
          put("id", item.id)
          put("title", item.title)
          put("code", item.code)
          put("updatedAt", item.updatedAt)
          put("sourceType", item.sourceType.code)
        }
      )
    }
    scriptsFile.writeText(arr.toString())
  }

  fun readTextFromUri(uri: Uri): String {
    return context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
      ?: throw IllegalStateException("Tidak dapat membaca file yang dipilih.")
  }

  fun readBytesAndNameFromUri(uri: Uri): Pair<ByteArray, String?> {
    var displayName: String? = null
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
      ?.use { cursor ->
        if (cursor.moveToFirst()) {
          val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          if (idx >= 0) displayName = cursor.getString(idx)
        }
      }
    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
      ?: throw IllegalStateException("Tidak dapat membaca file yang dipilih.")
    return bytes to displayName
  }

  suspend fun readCompressedReferenceImage(
    uri: Uri,
    maxDim: Int = 1024,
    svgRasterizer: (suspend (ByteArray) -> ByteArray)? = null,
  ): Triple<ByteArray, String, String> {
    val (initialBytes, rawName) = readBytesAndNameFromUri(uri)
    val label = rawName?.ifBlank { "Reference Image" } ?: "Reference Image"
    val mimeType = runCatching { context.contentResolver.getType(uri) }.getOrNull()
    val rawBytes = if (isSvgFile(initialBytes, rawName, mimeType)) {
      val rasterizer = svgRasterizer
        ?: throw IllegalStateException("Engine rasterizer SVG belum siap.")
      rasterizer(prepareSvgWithExplicitSize(initialBytes))
    } else {
      initialBytes
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
      throw IllegalStateException("File gambar tidak dapat dibaca. Gunakan SVG, PNG, JPG, atau WebP.")
    }
    var sample = 1
    while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) {
      sample *= 2
    }
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts)
      ?: throw IllegalStateException("Gagal memproses gambar referensi.")
    val maxSide = maxOf(decoded.width, decoded.height)
    val scaled = if (maxSide > maxDim) {
      val ratio = maxDim.toFloat() / maxSide.toFloat()
      val w = (decoded.width * ratio).toInt().coerceAtLeast(1)
      val h = (decoded.height * ratio).toInt().coerceAtLeast(1)
      Bitmap.createScaledBitmap(decoded, w, h, true).also {
        if (it !== decoded) decoded.recycle()
      }
    } else {
      decoded
    }
    val flat = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(flat)
    canvas.drawColor(Color.WHITE)
    canvas.drawBitmap(scaled, 0f, 0f, null)
    scaled.recycle()
    val out = ByteArrayOutputStream()
    flat.compress(Bitmap.CompressFormat.JPEG, 86, out)
    flat.recycle()
    return Triple(out.toByteArray(), "image/jpeg", label)
  }

  fun writeTextToUri(uri: Uri, text: String) {
    context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(text) }
      ?: throw IllegalStateException("Tidak dapat menulis ke file tujuan.")
  }

  fun inspectAudioUri(uri: Uri): AudioBundleConfig {
    var name = "Audio Track"
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
      ?.use { cursor ->
        if (cursor.moveToFirst()) {
          val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          if (idx >= 0) name = cursor.getString(idx) ?: name
        }
      }

    var durationMs = 0L
    val retriever = MediaMetadataRetriever()
    try {
      retriever.setDataSource(context, uri)
      val durStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
      durationMs = durStr?.toLongOrNull() ?: 0L
    } catch (_: Exception) {
    } finally {
      runCatching { retriever.release() }
    }

    val bars = WavAudioUtils.extractWaveformBarsFromUri(context, uri, 56)

    return AudioBundleConfig(
      uri = uri,
      displayName = name,
      durationMs = durationMs,
      waveformBars = bars,
    )
  }

  companion object {
    private const val DEFAULT_LOTTIE_VERSION = 2
    const val DEFAULT_GEMINI_MODEL = "gemini-3.5-flash-lite"

    fun isSvgFile(rawBytes: ByteArray, fileName: String?, mimeType: String?): Boolean {
      if (fileName?.lowercase(Locale.ROOT)?.endsWith(".svg") == true) return true
      if (mimeType?.contains("svg", ignoreCase = true) == true) return true
      val head = rawBytes.copyOfRange(0, minOf(rawBytes.size, 4096))
        .toString(Charsets.UTF_8)
        .trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        .lowercase(Locale.ROOT)
      return head.contains("<svg") && (
        head.startsWith("<svg") ||
          head.startsWith("<?xml") ||
          head.startsWith("<!doctype") ||
          head.startsWith("<!--")
      )
    }

    fun prepareSvgWithExplicitSize(svgBytes: ByteArray): ByteArray {
      val text = svgBytes.toString(Charsets.UTF_8)
      val svgTagRegex = Regex("""<svg\b([^>]*)>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
      val match = svgTagRegex.find(text) ?: return svgBytes
      var attrs = match.groupValues[1]

      val vbMatch = Regex("""\bviewBox\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE).find(attrs)
      val vbParts = vbMatch?.groupValues?.getOrNull(1)
        ?.trim()
        ?.split(Regex("""[\s,]+"""))
        ?.mapNotNull { it.toDoubleOrNull() }
      val targetW = (vbParts?.getOrNull(2)?.takeIf { it > 0.0 } ?: 768.0).toInt().coerceAtLeast(1)
      val targetH = (vbParts?.getOrNull(3)?.takeIf { it > 0.0 } ?: 768.0).toInt().coerceAtLeast(1)

      val pctWidthRegex = Regex("""\bwidth\s*=\s*["'][^"']*%[^"']*["']""", RegexOption.IGNORE_CASE)
      val pctHeightRegex = Regex("""\bheight\s*=\s*["'][^"']*%[^"']*["']""", RegexOption.IGNORE_CASE)
      attrs = pctWidthRegex.replace(attrs, """ width="$targetW"""")
      attrs = pctHeightRegex.replace(attrs, """ height="$targetH"""")

      val hasWidth = Regex("""\bwidth\s*=""", RegexOption.IGNORE_CASE).containsMatchIn(attrs)
      val hasHeight = Regex("""\bheight\s*=""", RegexOption.IGNORE_CASE).containsMatchIn(attrs)
      val hasXmlns = Regex("""\bxmlns\s*=""", RegexOption.IGNORE_CASE).containsMatchIn(attrs)

      val injected = buildString {
        if (!hasXmlns) append(""" xmlns="http://www.w3.org/2000/svg"""")
        if (!hasWidth) append(""" width="$targetW"""")
        if (!hasHeight) append(""" height="$targetH"""")
      }
      if (injected.isEmpty() && attrs == match.groupValues[1]) return svgBytes
      val updated = text.replaceRange(match.range, "<svg$attrs$injected>")
      return updated.toByteArray(Charsets.UTF_8)
    }
  }
}
