package com.example.render

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

class ScriptRepository(private val context: Context) {
  private val prefs = context.getSharedPreferences("ghibli_studio_prefs", Context.MODE_PRIVATE)
  private val scriptsFile = File(context.filesDir, "saved_scripts.json")
  private val extensionFile = File(context.filesDir, "custom_extension.js")

  fun loadDefaultScene(): String {
    return context.assets.open("engine/default_scene.js").bufferedReader().use { it.readText() }
  }

  fun loadDefaultLottie(): String {
    return context.assets.open("engine/default_lottie.json").bufferedReader().use { it.readText() }
  }

  fun loadDefaultGodot2d(): String {
    return context.assets.open("engine/default_godot.gd").bufferedReader().use { it.readText() }
  }

  fun loadCurrentCode(): String {
    return prefs.getString("current_scene_code", null) ?: loadDefaultScene()
  }

  fun saveCurrentCode(code: String) {
    prefs.edit().putString("current_scene_code", code).apply()
  }

  fun loadCurrentGodot2d(): String {
    val savedVer = prefs.getInt("default_godot_gd_version", 0)
    if (savedVer < DEFAULT_GODOT_GD_VERSION) {
      val def = loadDefaultGodot2d()
      prefs.edit()
        .putString("current_godot_gd_code", def)
        .putString("current_source_type", AnimationSourceType.GODOT_2D.code)
        .putInt("default_godot_gd_version", DEFAULT_GODOT_GD_VERSION)
        .apply()
      return def
    }
    return prefs.getString("current_godot_gd_code", null) ?: loadDefaultGodot2d()
  }

  fun saveCurrentGodot2d(code: String) {
    prefs.edit().putString("current_godot_gd_code", code).apply()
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
    val raw = prefs.getString("current_source_type", AnimationSourceType.GODOT_2D.code)
    return AnimationSourceType.entries.firstOrNull { it.code == raw } ?: AnimationSourceType.GODOT_2D
  }

  fun saveSourceType(type: AnimationSourceType) {
    prefs.edit().putString("current_source_type", type.code).apply()
  }

  companion object {
    private const val DEFAULT_LOTTIE_VERSION = 2
    private const val DEFAULT_GODOT_GD_VERSION = 2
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
        name = obj.optString("nm", "Animasi Lottie").ifBlank { "Animasi Lottie" },
        width = obj.optInt("w", 500).coerceAtLeast(1),
        height = obj.optInt("h", 500).coerceAtLeast(1),
        fps = fr,
        cycleSec = span / fr,
      )
    } catch (_: Exception) {
      null
    }
  }

  fun loadCustomExtension(): String {
    return if (extensionFile.exists()) extensionFile.readText() else ""
  }

  fun saveCustomExtension(code: String) {
    if (code.isBlank()) {
      if (extensionFile.exists()) extensionFile.delete()
    } else {
      extensionFile.writeText(code)
    }
  }

  fun getSavedScripts(): List<SavedScript> {
    if (!scriptsFile.exists()) return emptyList()
    return try {
      val arr = JSONArray(scriptsFile.readText())
      buildList {
        for (i in 0 until arr.length()) {
          val obj = arr.getJSONObject(i)
          val rawType = obj.optString("sourceType", AnimationSourceType.THREEJS.code)
          val srcType = AnimationSourceType.entries.firstOrNull { it.code == rawType }
            ?: AnimationSourceType.THREEJS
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
    } catch (_: Exception) {
      emptyList()
    }
  }

  fun saveScriptToLibrary(
    title: String,
    code: String,
    sourceType: AnimationSourceType = AnimationSourceType.THREEJS,
  ): List<SavedScript> {
    val list = getSavedScripts().toMutableList()
    val cleanTitle = title.trim().ifBlank { "Adegan Tanpa Judul" }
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
    var name = "Audio Impor"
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
      try {
        retriever.release()
      } catch (_: Exception) {
      }
    }

    return AudioBundleConfig(
      uri = uri,
      displayName = name,
      durationMs = durationMs,
    )
  }
}
