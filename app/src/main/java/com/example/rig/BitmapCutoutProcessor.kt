package com.example.rig

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.max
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
        if (Color.alpha(bitmap.getPixel(x, y)) < 235) transparent++
        x += stepX
      }
      y += stepY
    }
    return total > 0 && (transparent.toFloat() / total.toFloat()) >= 0.03f
  }

  fun processCharacterBitmap(
    source: Bitmap,
    mode: CutoutMode,
    threshold: Int = 42,
  ): CutoutResult {
    val argb = source.copy(Bitmap.Config.ARGB_8888, true)
    val existingAlpha = hasMeaningfulAlpha(argb)
    var removedCount = 0

    when (mode) {
      CutoutMode.AUTO_BORDER -> {
        if (!existingAlpha) {
          removedCount = removeBackgroundPixels(argb, threshold = threshold, globalPass = false)
        }
      }
      CutoutMode.CHROMA_GLOBAL -> {
        removedCount = removeBackgroundPixels(argb, threshold = threshold, globalPass = true)
      }
      CutoutMode.TRANSPARENT_AS_IS,
      CutoutMode.FULL_IMAGE,
      -> Unit
    }

    val bones = estimateBonesFromBitmap(argb)
    return CutoutResult(
      bitmap = argb,
      hadExistingAlpha = existingAlpha,
      removedBackgroundPixels = removedCount,
      estimatedBones = bones,
    )
  }

  private fun sampleDominantBorderColor(pixels: IntArray, w: Int, h: Int): FloatArray {
    val samples = ArrayList<Int>(256)
    val insets = intArrayOf(0, 2, 5, 10)
    for (m in insets) {
      if (m >= w / 3 || m >= h / 3) continue
      val stepX = max(1, w / 28)
      val stepY = max(1, h / 28)
      var x = m
      while (x < w - m) {
        samples.add(pixels[m * w + x])
        samples.add(pixels[(h - 1 - m) * w + x])
        x += stepX
      }
      var y = m
      while (y < h - m) {
        samples.add(pixels[y * w + m])
        samples.add(pixels[y * w + (w - 1 - m)])
        y += stepY
      }
    }
    if (samples.isEmpty()) return floatArrayOf(255f, 255f, 255f)

    // Quantize into 16-level buckets to find the true dominant background color
    // (immune to thin dark screenshot edges or shoes touching bottom center).
    val counts = HashMap<Int, Int>()
    val sumR = HashMap<Int, Long>()
    val sumG = HashMap<Int, Long>()
    val sumB = HashMap<Int, Long>()
    for (c in samples) {
      if (Color.alpha(c) < 128) continue
      val r = Color.red(c)
      val g = Color.green(c)
      val b = Color.blue(c)
      val key = ((r shr 4) shl 8) or ((g shr 4) shl 4) or (b shr 4)
      counts[key] = (counts[key] ?: 0) + 1
      sumR[key] = (sumR[key] ?: 0L) + r
      sumG[key] = (sumG[key] ?: 0L) + g
      sumB[key] = (sumB[key] ?: 0L) + b
    }

    val bestKey = counts.maxByOrNull { it.value }?.key ?: return floatArrayOf(255f, 255f, 255f)
    val cnt = (counts[bestKey] ?: 1).toFloat()
    return floatArrayOf(
      (sumR[bestKey] ?: 255L) / cnt,
      (sumG[bestKey] ?: 255L) / cnt,
      (sumB[bestKey] ?: 255L) / cnt,
    )
  }

  internal fun removeBackgroundPixels(
    bitmap: Bitmap,
    threshold: Int,
    globalPass: Boolean,
  ): Int {
    val w = bitmap.width
    val h = bitmap.height
    if (w < 4 || h < 4) return 0

    val pixels = IntArray(w * h)
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

    val bg = sampleDominantBorderColor(pixels, w, h)
    val bgR = bg[0]
    val bgG = bg[1]
    val bgB = bg[2]
    val bgLum = (bgR * 299f + bgG * 587f + bgB * 114f) / 1000f

    val cleanThresh = threshold.coerceIn(10, 100).toFloat()
    val maxColorDist = cleanThresh * 1.65f + 10f
    val maxNeighborGrad = (cleanThresh * 1.10f).coerceAtLeast(20f)

    val visited = BooleanArray(w * h)
    val isBg = BooleanArray(w * h)
    val queue = IntArray(w * h)
    var head = 0
    var tail = 0

    fun trySeed(idx: Int) {
      if (idx < 0 || idx >= pixels.size || visited[idx]) return
      val c = pixels[idx]
      if (Color.alpha(c) < 128) {
        visited[idx] = true
        isBg[idx] = true
        queue[tail++] = idx
        return
      }
      if (colorDist(c, bgR, bgG, bgB) <= maxColorDist * 1.15f) {
        visited[idx] = true
        isBg[idx] = true
        queue[tail++] = idx
      }
    }

    // Seed outer rim AND inset rings (prevents 1-6px screenshot/frame borders from blocking flood fill)
    val rings = intArrayOf(0, 2, 4, 6)
    for (r in rings) {
      if (r >= w / 4 || r >= h / 4) continue
      for (x in r until w - r) {
        trySeed(r * w + x)
        trySeed((h - 1 - r) * w + x)
      }
      for (y in r until h - r) {
        trySeed(y * w + r)
        trySeed(y * w + (w - 1 - r))
      }
    }

    // Flood fill connected background
    while (head < tail) {
      val cur = queue[head++]
      val cx = cur % w
      val cy = cur / w
      val curCol = pixels[cur]
      val curR = Color.red(curCol).toFloat()
      val curG = Color.green(curCol).toFloat()
      val curB = Color.blue(curCol).toFloat()

      val neighbors = intArrayOf(
        if (cx > 0) cur - 1 else -1,
        if (cx + 1 < w) cur + 1 else -1,
        if (cy > 0) cur - w else -1,
        if (cy + 1 < h) cur + w else -1,
      )
      for (n in neighbors) {
        if (n < 0 || visited[n]) continue
        val ncol = pixels[n]
        if (Color.alpha(ncol) < 80) {
          visited[n] = true
          isBg[n] = true
          queue[tail++] = n
          continue
        }
        val dGlobal = colorDist(ncol, bgR, bgG, bgB)
        val dLocal = colorDist(ncol, curR, curG, curB)
        val lum = (Color.red(ncol) * 299 + Color.green(ncol) * 587 + Color.blue(ncol) * 114) / 1000
        val hitsDarkOutline = bgLum > 125f && lum < 85 && dLocal > 26f
        if (!hitsDarkOutline && dGlobal <= maxColorDist && dLocal <= maxNeighborGrad) {
          visited[n] = true
          isBg[n] = true
          queue[tail++] = n
        }
      }
    }

    // Clean any thin outer 1..4px frame border left outside flooded white region
    val borderMax = minOf(5, w / 20, h / 20)
    for (y in 0 until h) {
      for (x in 0 until w) {
        if (x < borderMax || x >= w - borderMax || y < borderMax || y >= h - borderMax) {
          val idx = y * w + x
          if (!isBg[idx]) {
            val innerX = x.coerceIn(borderMax, w - 1 - borderMax)
            val innerY = y.coerceIn(borderMax, h - 1 - borderMax)
            if (isBg[innerY * w + innerX]) {
              isBg[idx] = true
            }
          }
        }
      }
    }

    // Optional global pass (handles enclosed gaps between arms & legs)
    if (globalPass) {
      val globalThresh = maxColorDist * 0.72f
      for (i in pixels.indices) {
        if (!isBg[i]) {
          val d = colorDist(pixels[i], bgR, bgG, bgB)
          if (d <= globalThresh) {
            isBg[i] = true
          }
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

    // 1px soft anti-aliased edge feathering along character contour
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
          val d = colorDist(c, bgR, bgG, bgB)
          if (d < maxColorDist * 1.1f) {
            val alpha = ((1f - (bgNeighbors / 5f)) * 255f).toInt().coerceIn(55, 225)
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
