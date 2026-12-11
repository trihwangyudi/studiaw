package com.example.render

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.tts.WavAudioUtils
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

class ScriptRepository(private val context: Context) {
  private val prefs = context.getSharedPreferences("toonforge_studio_prefs", Context.MODE_PRIVATE)
  private val scriptsFile = File(context.filesDir, "saved_projects.json")
  private val assetsMetaFile = File(context.filesDir, "user_assets_meta.json")
  val userAssetsDir = File(context.filesDir, "toon_assets").apply { mkdirs() }

  fun loadDefaultLottie(): String {
    return context.assets.open("engine/default_lottie.json").bufferedReader().use { it.readText() }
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
      ToonAssetItem(
        id = "starter_creature_01",
        name = "Creature_01",
        category = ToonAssetCategory.CHARACTER,
        drawableResName = "img_mascot_creature_1796972703706",
        assetUrl = "https://appassets.androidplatform.net/starter/mascot.jpg",
        isStarter = true,
      ),
      ToonAssetItem(
        id = "starter_forest_bg",
        name = "Forest_BG",
        category = ToonAssetCategory.BACKGROUND,
        drawableResName = "img_forest_bg_1796972703130",
        assetUrl = "https://appassets.androidplatform.net/starter/forest_bg.jpg",
        isStarter = true,
      ),
      ToonAssetItem(
        id = "starter_sparkle_fx",
        name = "Sparkle_FX",
        category = ToonAssetCategory.EFFECT,
        fxType = "sparkle",
        isStarter = true,
      ),
      ToonAssetItem(
        id = "starter_creature_sit",
        name = "Creature_Sit",
        category = ToonAssetCategory.CHARACTER,
        drawableResName = "img_mascot_creature_1796972703706",
        assetUrl = "https://appassets.androidplatform.net/starter/mascot.jpg",
        isStarter = true,
      ),
      ToonAssetItem(
        id = "starter_forest_alt",
        name = "Forest_Alt",
        category = ToonAssetCategory.BACKGROUND,
        drawableResName = "img_forest_alt_1796972705025",
        assetUrl = "https://appassets.androidplatform.net/starter/forest_alt.jpg",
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
            )
          )
        }
      }
    } catch (_: Exception) {
      emptyList()
    }
  }

  fun getAllAssets(): List<ToonAssetItem> = getUserAssets() + starterAssets()

  fun importPngAssetFromUri(uri: Uri, targetCategory: ToonAssetCategory = ToonAssetCategory.CHARACTER): ToonAssetItem {
    val (bytes, rawName) = readBytesAndNameFromUri(uri)
    val baseName = (rawName ?: "Sprite_${System.currentTimeMillis() % 10000}")
      .substringBeforeLast(".")
      .take(18)
      .ifBlank { "Custom_PNG" }
    val safeFileName = "asset_${UUID.randomUUID().toString().take(8)}.png"
    val destFile = File(userAssetsDir, safeFileName)
    destFile.writeBytes(bytes)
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
        }
      )
    }
    assetsMetaFile.writeText(arr.toString())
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
    return listOf(
      SavedScript(
        id = "starter_forest_walk",
        title = "Forest Walk 2D (Creature_01)",
        code = forestSpec.toJsonString(),
        updatedAt = now,
        sourceType = AnimationSourceType.THREEJS_2D,
      ),
      SavedScript(
        id = "starter_twilight_chase",
        title = "Twilight Spirit Sprint",
        code = forestSpec.copy(
          title = "Twilight Spirit Sprint",
          prompt = "Cute forest wolf sprinting fast under glowing twilight fireflies, dynamic camera",
          motionId = ToonMotion.SPRINT_RUN.id,
          styleId = ToonStyle.NEON.id,
          backgroundAssetId = "starter_forest_alt",
          backgroundUrl = "https://appassets.androidplatform.net/starter/forest_alt.jpg",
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
  }
}
