package com.example.render

import java.util.Locale

sealed interface GodotImportResult {
  data class ReadyJs(val jsCode: String, val summaryMessage: String) : GodotImportResult
  data class Unsupported(val reason: String) : GodotImportResult
}

/**
 * Mengimpor file skrip Godot 2D (.js) atau file scene teks Godot (.tscn)
 * menjadi skrip yang dapat dijalankan langsung oleh mesin Godot2D di WebView.
 */
object GodotSceneImporter {

  private fun jsQuote(raw: String): String {
    val sb = StringBuilder(raw.length + 4)
    sb.append('"')
    for (ch in raw) {
      when (ch) {
        '\\' -> sb.append("\\\\")
        '"' -> sb.append("\\\"")
        '\n' -> sb.append("\\n")
        '\r' -> sb.append("\\r")
        '\t' -> sb.append("\\t")
        else -> if (ch.code < 0x20) {
          sb.append(String.format(Locale.US, "\\u%04x", ch.code))
        } else {
          sb.append(ch)
        }
      }
    }
    sb.append('"')
    return sb.toString()
  }

  data class TscnNode(
    val name: String,
    val type: String,
    val parent: String,
    val props: MutableMap<String, String> = linkedMapOf(),
  )

  fun importText(rawBytes: ByteArray, fileName: String?): GodotImportResult {
    if (rawBytes.size >= 4) {
      val header = String(rawBytes, 0, 4, Charsets.US_ASCII)
      if (header == "GDPC" || header == "RSCC" || header == "RSRC") {
        return GodotImportResult.Unsupported(
          "File biner Godot ($header / .pck / .scn) tidak dapat dijalankan langsung. " +
            "Gunakan skrip Godot 2D (.js) atau file scene teks (.tscn).",
        )
      }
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
        "File yang dipilih berupa file biner. Pilih skrip Godot 2D (.js) atau scene teks (.tscn).",
      )
    }

    val text = rawBytes.toString(Charsets.UTF_8)
    val trimmed = text.trimStart()
    val lowerName = (fileName ?: "").lowercase(Locale.ROOT)

    if (lowerName.endsWith(".tscn") || lowerName.endsWith(".escn") || trimmed.startsWith("[gd_scene")) {
      return convertTscnToGodot2d(text, fileName ?: "scene.tscn")
    }

    if (lowerName.endsWith(".gd") ||
      Regex("""^\s*(extends\s+\w+|class_name\s+\w+|@export|func\s+_ready|func\s+_process)\b""", RegexOption.MULTILINE)
        .containsMatchIn(trimmed)
    ) {
      return GodotImportResult.Unsupported(
        "File .gd (GDScript) tidak berjalan langsung tanpa runtime Godot penuh. " +
          "Gunakan file skrip Godot 2D (.js) atau impor struktur scene (.tscn).",
      )
    }

    if (trimmed.isBlank()) {
      return GodotImportResult.Unsupported("File kosong.")
    }

    if (trimmed.startsWith("{") && trimmed.contains("\"layers\"") && trimmed.contains("\"fr\"")) {
      return GodotImportResult.Unsupported(
        "File ini berformat Lottie JSON. Gunakan tombol 'Impor Lottie'.",
      )
    }

    return GodotImportResult.ReadyJs(
      jsCode = text,
      summaryMessage = "Skrip Godot 2D${fileName?.let { " '$it'" } ?: ""} berhasil diimpor.",
    )
  }

  fun parseTscnNodes(tscnText: String): List<TscnNode> {
    val nodes = mutableListOf<TscnNode>()
    var currentNode: TscnNode? = null

    val nodeHeaderRegex = Regex("""^\[node\s+(.+)]$""")
    val attrRegex = Regex("""(\w+)="([^"]*)"""")

    for (rawLine in tscnText.lineSequence()) {
      val line = rawLine.trim()
      if (line.isEmpty() || line.startsWith(";")) continue

      if (line.startsWith("[")) {
        val m = nodeHeaderRegex.matchEntire(line)
        if (m != null) {
          val attrs = mutableMapOf<String, String>()
          attrRegex.findAll(m.groupValues[1]).forEach { am ->
            attrs[am.groupValues[1]] = am.groupValues[2]
          }
          val name = attrs["name"] ?: "Node2D"
          val type = attrs["type"] ?: "Node2D"
          val parent = attrs["parent"] ?: ""
          currentNode = TscnNode(name = name, type = type, parent = parent)
          nodes.add(currentNode)
        } else {
          currentNode = null
        }
        continue
      }

      val eqIdx = line.indexOf('=')
      if (currentNode != null && eqIdx > 0) {
        val key = line.substring(0, eqIdx).trim()
        val value = line.substring(eqIdx + 1).trim()
        currentNode.props[key] = value
      }
    }
    return nodes
  }

  fun convertTscnToGodot2d(tscnText: String, fileName: String): GodotImportResult {
    val nodes = parseTscnNodes(tscnText)
    if (nodes.isEmpty()) {
      return GodotImportResult.Unsupported("Tidak ditemukan definisi [node ...] di file $fileName.")
    }

    val vec2Regex = Regex("""Vector2\(\s*([-+]?\d*\.?\d+)\s*,\s*([-+]?\d*\.?\d+)\s*\)""")
    val colorRegex = Regex("""Color\(\s*([-+]?\d*\.?\d+)\s*,\s*([-+]?\d*\.?\d+)\s*,\s*([-+]?\d*\.?\d+)(?:\s*,\s*([-+]?\d*\.?\d+))?\s*\)""")

    fun parseVec2(raw: String?, defX: Double, defY: Double): Pair<Double, Double> {
      if (raw == null) return defX to defY
      val m = vec2Regex.find(raw) ?: return defX to defY
      val x = m.groupValues[1].toDoubleOrNull() ?: defX
      val y = m.groupValues[2].toDoubleOrNull() ?: defY
      return x to y
    }

    fun parseColorCss(raw: String?, fallback: String): String {
      if (raw == null) return fallback
      val m = colorRegex.find(raw) ?: return fallback
      val r = ((m.groupValues[1].toDoubleOrNull() ?: 1.0) * 255.0).toInt().coerceIn(0, 255)
      val g = ((m.groupValues[2].toDoubleOrNull() ?: 1.0) * 255.0).toInt().coerceIn(0, 255)
      val b = ((m.groupValues[3].toDoubleOrNull() ?: 1.0) * 255.0).toInt().coerceIn(0, 255)
      val a = (m.groupValues[4].toDoubleOrNull() ?: 1.0).coerceIn(0.0, 1.0)
      return String.format(Locale.US, "rgba(%d, %d, %d, %.3f)", r, g, b, a)
    }

    fun parsePolygon(raw: String?): List<Pair<Double, Double>> {
      if (raw == null) return emptyList()
      val numRegex = Regex("""[-+]?\d*\.?\d+""")
      val nums = numRegex.findAll(raw.substringAfter("(", raw))
        .mapNotNull { it.value.toDoubleOrNull() }
        .toList()
      val pts = mutableListOf<Pair<Double, Double>>()
      var i = 0
      while (i + 1 < nums.size) {
        pts.add(nums[i] to nums[i + 1])
        i += 2
      }
      return pts
    }

    var camX = 0.0
    var camY = 0.0
    var camZoom = 1.0
    var hasExternalTextures = false

    val sb = StringBuilder()
    sb.appendLine("// Diimpor dari file scene Godot: $fileName (${nodes.size} node)")
    sb.appendLine("const { SceneTree, Node2D, ParallaxLayer, GPUParticles2D, drawGodRays, clamp, lerp } = window.Godot2D;")
    sb.appendLine()
    sb.appendLine("const tree = new SceneTree(W, H, {")
    sb.appendLine("  postFX: { paperAlpha: 0.075, bloomAlpha: 0.20, vignetteAlpha: 0.18, warmthAlpha: 0.06 },")
    sb.appendLine("  backgroundDrawer: (ctx, t, tr) => {")
    sb.appendLine("    const g = ctx.createLinearGradient(0, 0, 0, tr.height);")
    sb.appendLine("    g.addColorStop(0, '#5A8EC4');")
    sb.appendLine("    g.addColorStop(0.65, '#CDE3DF');")
    sb.appendLine("    g.addColorStop(1, '#F3DAB8');")
    sb.appendLine("    ctx.fillStyle = g;")
    sb.appendLine("    ctx.fillRect(0, 0, tr.width, tr.height);")
    sb.appendLine("  },")
    sb.appendLine("});")
    sb.appendLine()

    var renderableCount = 0
    nodes.forEachIndexed { idx, node ->
      val pos = parseVec2(node.props["position"], 0.0, 0.0)
      val scale = parseVec2(node.props["scale"], 1.0, 1.0)
      val rot = node.props["rotation"]?.toDoubleOrNull() ?: 0.0
      val zIdx = node.props["z_index"]?.toIntOrNull() ?: idx
      val visible = node.props["visible"]?.equals("false", ignoreCase = true) != true

      if (node.props.values.any { it.contains("ExtResource") || it.contains("res://") }) {
        hasExternalTextures = true
      }

      when (node.type) {
        "Camera2D" -> {
          camX = pos.first
          camY = pos.second
          val z = parseVec2(node.props["zoom"], 1.0, 1.0)
          camZoom = ((z.first + z.second) * 0.5).coerceIn(0.25, 4.0)
        }
        "GPUParticles2D", "CPUParticles2D" -> {
          renderableCount++
          val amount = node.props["amount"]?.toIntOrNull()?.coerceIn(4, 120) ?: 28
          sb.appendLine("tree.world.addChild(new GPUParticles2D({")
          sb.appendLine("  name: ${jsQuote(node.name)},")
          sb.appendLine("  x: ${pos.first}, y: ${pos.second},")
          sb.appendLine("  preset: 'petal', count: $amount, areaW: W, areaH: H, zIndex: $zIdx, visible: $visible")
          sb.appendLine("}));")
        }
        "ColorRect" -> {
          renderableCount++
          val left = node.props["offset_left"]?.toDoubleOrNull() ?: pos.first
          val top = node.props["offset_top"]?.toDoubleOrNull() ?: pos.second
          val right = node.props["offset_right"]?.toDoubleOrNull() ?: (left + 160.0)
          val bottom = node.props["offset_bottom"]?.toDoubleOrNull() ?: (top + 100.0)
          val sizePair = parseVec2(node.props["size"], right - left, bottom - top)
          val colorCss = parseColorCss(node.props["color"], "#7CB557")
          sb.appendLine("tree.world.addChild(new Node2D({")
          sb.appendLine("  name: ${jsQuote(node.name)}, x: $left, y: $top, rotation: $rot, scaleX: ${scale.first}, scaleY: ${scale.second}, zIndex: $zIdx, visible: $visible,")
          sb.appendLine("  onDraw: (ctx) => {")
          sb.appendLine("    ctx.fillStyle = ${jsQuote(colorCss)};")
          sb.appendLine("    ctx.fillRect(0, 0, ${sizePair.first}, ${sizePair.second});")
          sb.appendLine("  }")
          sb.appendLine("}));")
        }
        "Polygon2D" -> {
          val pts = parsePolygon(node.props["polygon"])
          if (pts.isNotEmpty()) {
            renderableCount++
            val colorCss = parseColorCss(node.props["color"], "#6EA853")
            val ptsArray = pts.joinToString(",") { "[${it.first},${it.second}]" }
            sb.appendLine("tree.world.addChild(new Node2D({")
            sb.appendLine("  name: ${jsQuote(node.name)}, x: ${pos.first}, y: ${pos.second}, rotation: $rot, scaleX: ${scale.first}, scaleY: ${scale.second}, zIndex: $zIdx, visible: $visible,")
            sb.appendLine("  onDraw: (ctx) => {")
            sb.appendLine("    const pts = [$ptsArray];")
            sb.appendLine("    ctx.beginPath();")
            sb.appendLine("    pts.forEach((p, k) => k === 0 ? ctx.moveTo(p[0], p[1]) : ctx.lineTo(p[0], p[1]));")
            sb.appendLine("    ctx.closePath();")
            sb.appendLine("    ctx.fillStyle = ${jsQuote(colorCss)};")
            sb.appendLine("    ctx.fill();")
            sb.appendLine("    ctx.strokeStyle = '#372620'; ctx.lineWidth = 1.6; ctx.stroke();")
            sb.appendLine("  }")
            sb.appendLine("}));")
          }
        }
        "Sprite2D", "AnimatedSprite2D", "CharacterBody2D" -> {
          renderableCount++
          val colorCss = parseColorCss(node.props["modulate"], "#F6E4C6")
          sb.appendLine("tree.world.addChild(new Node2D({")
          sb.appendLine("  name: ${jsQuote(node.name)}, x: ${pos.first}, y: ${pos.second}, rotation: $rot, scaleX: ${scale.first}, scaleY: ${scale.second}, zIndex: $zIdx, visible: $visible,")
          sb.appendLine("  onDraw: (ctx, n, t) => {")
          sb.appendLine("    const bob = Math.sin(t * 2.1 + $idx) * 3;")
          sb.appendLine("    ctx.fillStyle = ${jsQuote(colorCss)};")
          sb.appendLine("    ctx.strokeStyle = '#372620'; ctx.lineWidth = 2;")
          sb.appendLine("    ctx.beginPath(); ctx.roundRect(-36, -48 + bob, 72, 96, 12); ctx.fill(); ctx.stroke();")
          sb.appendLine("    ctx.fillStyle = '#372620'; ctx.font = '12px sans-serif'; ctx.textAlign = 'center';")
          sb.appendLine("    ctx.fillText(${jsQuote(node.name)}, 0, 5 + bob);")
          sb.appendLine("  }")
          sb.appendLine("}));")
        }
        "ParallaxLayer" -> {
          val ms = parseVec2(node.props["motion_scale"], 1.0, 1.0)
          sb.appendLine("tree.parallax.addChild(new ParallaxLayer({ name: ${jsQuote(node.name)}, motionScaleX: ${ms.first}, motionScaleY: ${ms.second}, zIndex: $zIdx }));")
        }
      }
    }

    if (renderableCount == 0) {
      sb.appendLine("// Node placeholder saat .tscn belum berisi shape/color 2D")
      sb.appendLine("tree.world.addChild(new Node2D({")
      sb.appendLine("  onDraw: (ctx, n, t) => {")
      sb.appendLine("    ctx.fillStyle = 'rgba(255, 250, 240, 0.88)';")
      sb.appendLine("    ctx.strokeStyle = '#372620'; ctx.lineWidth = 2;")
      sb.appendLine("    ctx.beginPath(); ctx.roundRect(W * 0.22, H * 0.34, W * 0.56, H * 0.32, 18); ctx.fill(); ctx.stroke();")
      sb.appendLine("    ctx.fillStyle = '#372620'; ctx.font = 'bold 26px sans-serif'; ctx.textAlign = 'center';")
      sb.appendLine("    ctx.fillText(${jsQuote("Godot Scene: $fileName (${nodes.size} node)")}, W * 0.5, H * 0.49);")
      sb.appendLine("  }")
      sb.appendLine("}));")
    }

    sb.appendLine()
    sb.appendLine("return function (t, i) {")
    sb.appendLine("  tree.camera.x = $camX + Math.sin(t * 0.45) * 18;")
    sb.appendLine("  tree.camera.y = $camY + Math.cos(t * 0.55) * 8;")
    sb.appendLine("  tree.camera.zoom = $camZoom;")
    sb.appendLine("  tree.render(ctx, t, canvas);")
    sb.appendLine("};")

    val extraNote = if (hasExternalTextures) {
      " (Catatan: tekstur eksternal res:// diganti frame node berlabel.)"
    } else {
      ""
    }
    return GodotImportResult.ReadyJs(
      jsCode = sb.toString(),
      summaryMessage = "Scene Godot '$fileName' (${nodes.size} node) berhasil diimpor.$extraNote",
    )
  }
}
