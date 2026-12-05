package com.example.render

import java.util.Locale

sealed interface GodotImportResult {
  data class ReadyGdScript(val gdCode: String, val summaryMessage: String) : GodotImportResult
  data class ReadyTscn(val tscnText: String, val summaryMessage: String) : GodotImportResult
  data class ReadyPckBase64(
    val base64: String,
    val fileName: String,
    val sizeBytes: Int,
    val summaryMessage: String,
  ) : GodotImportResult

  data class Unsupported(val reason: String) : GodotImportResult
}

/**
 * Memvalidasi dan mengklasifikasikan file resmi Godot 4 (.gd, .tscn, .pck)
 * agar dapat dijalankan langsung di runtime resmi Godot 4.4.1 WebAssembly.
 */
object GodotSceneImporter {

  private const val MAX_PCK_BYTES = 20 * 1024 * 1024
  private const val BASE64_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

  private fun encodeBase64(bytes: ByteArray): String {
    if (bytes.isEmpty()) return ""
    val out = StringBuilder(((bytes.size + 2) / 3) * 4)
    var i = 0
    while (i < bytes.size) {
      val b0 = bytes[i].toInt() and 0xFF
      val has1 = i + 1 < bytes.size
      val has2 = i + 2 < bytes.size
      val b1 = if (has1) bytes[i + 1].toInt() and 0xFF else 0
      val b2 = if (has2) bytes[i + 2].toInt() and 0xFF else 0

      out.append(BASE64_ALPHABET[(b0 ushr 2) and 0x3F])
      out.append(BASE64_ALPHABET[((b0 shl 4) or (b1 ushr 4)) and 0x3F])
      out.append(if (has1) BASE64_ALPHABET[((b1 shl 2) or (b2 ushr 6)) and 0x3F] else '=')
      out.append(if (has2) BASE64_ALPHABET[b2 and 0x3F] else '=')
      i += 3
    }
    return out.toString()
  }

  fun importBytes(rawBytes: ByteArray, fileName: String?): GodotImportResult {
    if (rawBytes.isEmpty()) {
      return GodotImportResult.Unsupported("File kosong.")
    }

    val lowerName = (fileName ?: "").lowercase(Locale.ROOT)
    val magic = if (rawBytes.size >= 4) String(rawBytes, 0, 4, Charsets.US_ASCII) else ""

    if (magic == "GDPC" || lowerName.endsWith(".pck")) {
      if (magic != "GDPC") {
        return GodotImportResult.Unsupported(
          "File '${fileName ?: ".pck"}' tidak memiliki header GDPC yang valid untuk Godot Resource Pack.",
        )
      }
      if (rawBytes.size > MAX_PCK_BYTES) {
        val mb = rawBytes.size / (1024 * 1024)
        return GodotImportResult.Unsupported(
          "Ukuran file .pck ($mb MB) melebihi batas WebView 20 MB. Ekspor aset lebih ringkas atau impor .gd / .tscn.",
        )
      }
      val display = fileName ?: "scene.pck"
      return GodotImportResult.ReadyPckBase64(
        base64 = encodeBase64(rawBytes),
        fileName = display,
        sizeBytes = rawBytes.size,
        summaryMessage = "Godot Pack '$display' (${rawBytes.size / 1024} KB) dimuat ke Godot 4.4.1!",
      )
    }

    if (magic == "RSCC" || magic == "RSRC" || lowerName.endsWith(".scn") || lowerName.endsWith(".res")) {
      return GodotImportResult.Unsupported(
        "Format biner tunggal ($magic / .scn) memerlukan ekspor sebagai .tscn (Text Scene) atau .pck di editor Godot.",
      )
    }

    val sampleLen = minOf(rawBytes.size, 2048)
    var controlCount = 0
    for (i in 0 until sampleLen) {
      val b = rawBytes[i].toInt() and 0xFF
      if (b == 0 || (b < 0x09) || (b in 0x0E..0x1F)) {
        controlCount++
      }
    }
    if (sampleLen > 0 && controlCount > sampleLen / 10) {
      return GodotImportResult.Unsupported(
        "File biner tidak dikenal. Pilih file resmi Godot 4: skrip GDScript (.gd), scene (.tscn), atau pack (.pck).",
      )
    }

    val text = rawBytes.toString(Charsets.UTF_8)
    val trimmed = text.trimStart()
    if (trimmed.isBlank()) {
      return GodotImportResult.Unsupported("File kosong.")
    }

    if (trimmed.startsWith("{") && trimmed.contains("\"layers\"") && trimmed.contains("\"fr\"")) {
      return GodotImportResult.Unsupported(
        "File ini berformat Lottie JSON. Gunakan tombol 'Impor Lottie'.",
      )
    }

    if (lowerName.endsWith(".tscn") || lowerName.endsWith(".escn") || trimmed.startsWith("[gd_scene")) {
      val display = fileName ?: "scene.tscn"
      return GodotImportResult.ReadyTscn(
        tscnText = text,
        summaryMessage = "Scene Godot '$display' siap dijalankan di Godot 4.4.1.",
      )
    }

    if (lowerName.endsWith(".gd") || looksLikeGdScript(trimmed)) {
      val display = fileName ?: "script.gd"
      return GodotImportResult.ReadyGdScript(
        gdCode = text,
        summaryMessage = "Skrip GDScript '$display' dimuat ke Godot 4.4.1!",
      )
    }

    if (lowerName.endsWith(".js") || trimmed.contains("THREE.") || trimmed.contains("GhibliEngine")) {
      return GodotImportResult.Unsupported(
        "File ini berformat JavaScript. Gunakan tombol 'Impor Three.js', atau pilih file GDScript (.gd) / .tscn / .pck untuk Godot 4.",
      )
    }

    return GodotImportResult.Unsupported(
      "Format file tidak dikenal sebagai skrip/scene Godot 4. Pilih file .gd, .tscn, atau .pck.",
    )
  }

  private fun looksLikeGdScript(text: String): Boolean {
    return Regex(
      """^\s*(extends\s+\w+|class_name\s+\w+|@export|@onready|func\s+_ready|func\s+_process|func\s+_draw|func\s+_apply_time)\b""",
      RegexOption.MULTILINE,
    ).containsMatchIn(text)
  }
}
