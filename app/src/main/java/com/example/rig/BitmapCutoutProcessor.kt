package com.example.rig

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class CutoutResult(
  val bitmap: Bitmap,
  val hadExistingAlpha: Boolean,
  val removedBackgroundPixels: Int,
  val estimatedBones: Map<RigBoneId, RigBonePoint>,
)

object BitmapCutoutProcessor {

  fun hasMeaningfulAlpha(bitmap: Bitmap): Boolean {
    val w = bitmap.width
    val h = bitmap.height
    if (w <= 0 || h <= 0) return false
    val stepX = max(1, w / 48)
    val stepY = max(1, h / 48)
    var total = 0
    var transparent = 0
    var y = 0
    while (y < h) {
      var x = 0
      while (x < w) {
        total++
        val a = Color.alpha(bitmap.getPixel(x, y))
        if (a < 235) transparent++
        x += stepX
      }
      y += stepY
    }
    if (total == 0) return false
    return transparent.toFloat() / total.toFloat() >= 0.03f
  }

  fun processCharacterBitmap(
    source: Bitmap,
    mode: CutoutMode,
    threshold: Int = 38,
  ): CutoutResult {
    val argb = if (source.config == Bitmap.Config.ARGB_8888) {
      source.copy(Bitmap.Config.ARGB_8888, true)
    } else {
      source.copy(Bitmap.Config.ARGB_8888, true)
    }

    val existingAlpha = hasMeaningfulAlpha(argb)
    var removedCount = 0

    if (mode == CutoutMode.AUTO_BORDER && !existingAlpha) {
      removedCount = removeBorderBackground(argb, threshold)
    }

    val bones = estimateBonesFromBitmap(argb)
    return CutoutResult(
      bitmap = argb,
      hadExistingAlpha = existingAlpha,
      removedBackgroundPixels = removedCount,
      estimatedBones = bones,
    )
  }

  /**
   * Multi-seed perceptual border flood fill with edge-barrier check + soft 1px alpha feathering.
   * Preserves interior colors (e.g. white shirts/eyes inside dark anime outlines).
   */
  internal fun removeBorderBackground(bitmap: Bitmap, threshold: Int): Int {
    val w = bitmap.width
    val h = bitmap.height
    if (w < 4 || h < 4) return 0

    val pixels = IntArray(w * h)
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

    // Estimate dominant border color(s) by sampling perimeter
    val borderSamples = mutableListOf<Int>()
    val stepX = max(1, w / 24)
    val stepY = max(1, h / 24)
    var x = 0
    while (x < w) {
      borderSamples.add(pixels[x])
      borderSamples.add(pixels[(h - 1) * w + x])
      x += stepX
    }
    var y = 0
    while (y < h) {
      borderSamples.add(pixels[y * w])
      borderSamples.add(pixels[y * w + (w - 1)])
      y += stepY
    }

    val avgR = borderSamples.map { Color.red(it) }.average().toFloat()
    val avgG = borderSamples.map { Color.green(it) }.average().toFloat()
    val avgB = borderSamples.map { Color.blue(it) }.average().toFloat()

    val maxColorDist = threshold.coerceIn(10, 120).toFloat() * 1.85f
    val maxNeighborGrad = (threshold.coerceIn(10, 120) * 1.15f).coerceAtLeast(18f)

    val visited = BooleanArray(w * h)
    val isBg = BooleanArray(w * h)
    val queue = IntArray(w * h)
    var head = 0
    var tail = 0

    fun trySeed(idx: Int) {
      if (visited[idx]) return
      val c = pixels[idx]
      val dist = colorDist(c, avgR, avgG, avgB)
      if (dist <= maxColorDist * 1.25f) {
        visited[idx] = true
        isBg[idx] = true
        queue[tail++] = idx
      }
    }

    for (bx in 0 until w) {
      trySeed(bx)
      trySeed((h - 1) * w + bx)
    }
    for (by in 0 until h) {
      trySeed(by * w)
      trySeed(by * w + (w - 1))
    }

    while (head < tail) {
      val cur = queue[head++]
      val cx = cur % w
      val cy = cur / w
      val curCol = pixels[cur]

      val neighbors = intArrayOf(
        if (cx > 0) cur - 1 else -1,
        if (cx + 1 < w) cur + 1 else -1,
        if (cy > 0) cur - w else -1,
        if (cy + 1 < h) cur + w else -1,
      )
      for (n in neighbors) {
        if (n < 0 || visited[n]) continue
        val ncol = pixels[n]
        val dGlobal = colorDist(ncol, avgR, avgG, avgB)
        val dLocal = colorDist(ncol, Color.red(curCol).toFloat(), Color.green(curCol).toFloat(), Color.blue(curCol).toFloat())
        // Stop at strong outline / subject edge
        val lum = (Color.red(ncol) * 299 + Color.green(ncol) * 587 + Color.blue(ncol) * 114) / 1000
        val bgLum = (avgR * 299f + avgG * 587f + avgB * 114f) / 1000f
        val hitsDarkOutline = bgLum > 120f && lum < 65 && dLocal > 28f
        if (!hitsDarkOutline && dGlobal <= maxColorDist && dLocal <= maxNeighborGrad) {
          visited[n] = true
          isBg[n] = true
          queue[tail++] = n
        }
      }
    }

    var removed = 0
    for (i in pixels.indices) {
      if (isBg[i]) {
        pixels[i] = Color.argb(0, Color.red(pixels[i]), Color.green(pixels[i]), Color.blue(pixels[i]))
        removed++
      }
    }

    // 1-pixel soft anti-aliased edge feathering along foreground/background boundary
    val outPixels = pixels.copyOf()
    for (py in 1 until h - 1) {
      for (px in 1 until w - 1) {
        val idx = py * w + px
        if (isBg[idx]) continue
        var bgNeighbors = 0
        if (isBg[idx - 1]) bgNeighbors++
        if (isBg[idx + 1]) bgNeighbors++
        if (isBg[idx - w]) bgNeighbors++
        if (isBg[idx + w]) bgNeighbors++
        if (bgNeighbors > 0) {
          val c = pixels[idx]
          val d = colorDist(c, avgR, avgG, avgB)
          if (d < maxColorDist * 1.1f) {
            val alpha = ((1f - (bgNeighbors / 5f)) * 255f).toInt().coerceIn(48, 220)
            outPixels[idx] = Color.argb(alpha, Color.red(c), Color.green(c), Color.blue(c))
          }
        }
      }
    }

    bitmap.setPixels(outPixels, 0, w, 0, 0, w, h)
    return removed
  }

  private fun colorDist(c: Int, r2: Float, g2: Float, b2: Float): Float {
    val dr = Color.red(c) - r2
    val dg = Color.green(c) - g2
    val db = Color.blue(c) - b2
    return sqrt(dr * dr + dg * dg + db * db)
  }

  fun estimateBonesFromBitmap(bitmap: Bitmap): Map<RigBoneId, RigBonePoint> {
    val w = bitmap.width
    val h = bitmap.height
    if (w <= 0 || h <= 0) return RigCharacterConfig.defaultBonesMap()

    val pixels = IntArray(w * h)
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
    val opaqueMask = BooleanArray(w * h)
    for (i in pixels.indices) {
      opaqueMask[i] = Color.alpha(pixels[i]) >= 40
    }
    return estimateBonesFromOpaqueMask(opaqueMask, w, h)
  }

  /**
   * Pure silhouette-based bone estimation in UV space (u: 0..1 left-to-right, v: 0..1 bottom-to-top).
   * Unit-testable without native Bitmap pixel buffers.
   */
  fun estimateBonesFromOpaqueMask(mask: BooleanArray, w: Int, h: Int): Map<RigBoneId, RigBonePoint> {
    if (w <= 0 || h <= 0 || mask.size < w * h) return RigCharacterConfig.defaultBonesMap()

    var minX = w
    var maxX = -1
    var minY = h
    var maxY = -1
    val rowCentroidX = FloatArray(h)
    val rowMinX = IntArray(h) { w }
    val rowMaxX = IntArray(h) { -1 }
    val rowCounts = IntArray(h)

    for (y in 0 until h) {
      var sumX = 0L
      var cnt = 0
      for (x in 0 until w) {
        if (mask[y * w + x]) {
          if (x < minX) minX = x
          if (x > maxX) maxX = x
          if (y < minY) minY = y
          if (y > maxY) maxY = y
          if (x < rowMinX[y]) rowMinX[y] = x
          if (x > rowMaxX[y]) rowMaxX[y] = x
          sumX += x
          cnt++
        }
      }
      rowCounts[y] = cnt
      rowCentroidX[y] = if (cnt > 0) sumX.toFloat() / cnt.toFloat() else w * 0.5f
    }

    if (maxX <= minX || maxY <= minY) {
      return RigCharacterConfig.defaultBonesMap()
    }

    val boxW = (maxX - minX).toFloat()
    val boxH = (maxY - minY).toFloat()

    fun sampleSliceU(fracTop: Float, fallbackU: Float): Float {
      val py = (minY + (boxH * fracTop)).toInt().coerceIn(0, h - 1)
      return if (rowCounts[py] > 0) (rowCentroidX[py] / w.toFloat()).coerceIn(0.08f, 0.92f) else fallbackU
    }

    fun sliceWidthUV(fracTop: Float): Pair<Float, Float>? {
      val py = (minY + (boxH * fracTop)).toInt().coerceIn(0, h - 1)
      if (rowCounts[py] <= 0 || rowMaxX[py] <= rowMinX[py]) return null
      return (rowMinX[py].toFloat() / w.toFloat()) to (rowMaxX[py].toFloat() / w.toFloat())
    }

    fun toV(fracTop: Float): Float {
      val py = minY + boxH * fracTop
      return (1f - (py / h.toFloat())).coerceIn(0.05f, 0.95f)
    }

    val headU = sampleSliceU(0.16f, (minX + boxW * 0.5f) / w.toFloat())
    val chestU = sampleSliceU(0.38f, headU)
    val hipU = sampleSliceU(0.56f, chestU)

    val shoulderSpan = sliceWidthUV(0.34f)
    val torsoHalfSpan = ((shoulderSpan?.let { it.second - it.first } ?: (boxW / w * 0.65f)) * 0.34f)
      .coerceIn(0.07f, 0.24f)

    val armSpan = sliceWidthUV(0.50f)
    val handLU = (armSpan?.first?.plus(0.03f) ?: (chestU - torsoHalfSpan * 1.45f)).coerceIn(0.06f, chestU - 0.06f)
    val handRU = (armSpan?.second?.minus(0.03f) ?: (chestU + torsoHalfSpan * 1.45f)).coerceIn(chestU + 0.06f, 0.94f)

    // Split lower legs around hipU to locate left/right foot centroids cleanly
    var leftFootSumX = 0L
    var leftFootCnt = 0
    var rightFootSumX = 0L
    var rightFootCnt = 0
    val footStartY = (minY + boxH * 0.78f).toInt().coerceIn(0, h - 1)
    val splitPx = (hipU * w).toInt()
    for (py in footStartY..maxY) {
      for (px in minX..maxX) {
        if (mask[py * w + px]) {
          if (px <= splitPx) {
            leftFootSumX += px
            leftFootCnt++
          } else {
            rightFootSumX += px
            rightFootCnt++
          }
        }
      }
    }
    val footLU = if (leftFootCnt > 0) (leftFootSumX.toFloat() / leftFootCnt / w).coerceIn(0.12f, hipU - 0.03f) else (hipU - 0.09f)
    val footRU = if (rightFootCnt > 0) (rightFootSumX.toFloat() / rightFootCnt / w).coerceIn(hipU + 0.03f, 0.88f) else (hipU + 0.09f)

    val kneeLU = (hipU * 0.45f + footLU * 0.55f).coerceIn(0.10f, 0.90f)
    val kneeRU = (hipU * 0.45f + footRU * 0.55f).coerceIn(0.10f, 0.90f)

    return mapOf(
      RigBoneId.HEAD to RigBonePoint(RigBoneId.HEAD, headU, toV(0.16f)),
      RigBoneId.CHEST to RigBonePoint(RigBoneId.CHEST, chestU, toV(0.38f)),
      RigBoneId.HIP to RigBonePoint(RigBoneId.HIP, hipU, toV(0.55f)),
      RigBoneId.SHOULDER_L to RigBonePoint(RigBoneId.SHOULDER_L, (chestU - torsoHalfSpan * 0.85f).coerceIn(0.08f, 0.92f), toV(0.34f)),
      RigBoneId.HAND_L to RigBonePoint(RigBoneId.HAND_L, handLU, toV(0.53f)),
      RigBoneId.SHOULDER_R to RigBonePoint(RigBoneId.SHOULDER_R, (chestU + torsoHalfSpan * 0.85f).coerceIn(0.08f, 0.92f), toV(0.34f)),
      RigBoneId.HAND_R to RigBonePoint(RigBoneId.HAND_R, handRU, toV(0.53f)),
      RigBoneId.KNEE_L to RigBonePoint(RigBoneId.KNEE_L, kneeLU, toV(0.73f)),
      RigBoneId.FOOT_L to RigBonePoint(RigBoneId.FOOT_L, footLU, toV(0.91f)),
      RigBoneId.KNEE_R to RigBonePoint(RigBoneId.KNEE_R, kneeRU, toV(0.73f)),
      RigBoneId.FOOT_R to RigBonePoint(RigBoneId.FOOT_R, footRU, toV(0.91f)),
    )
  }
}
