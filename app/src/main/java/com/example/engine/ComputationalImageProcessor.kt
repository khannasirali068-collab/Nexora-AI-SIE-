package com.example.engine

import android.graphics.Bitmap
import android.graphics.PointF
import com.example.domain.DetectedFaceInfo
import com.example.domain.EnhancementParams
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Genuine computational signal-processing pipelines (non-AI DSP).
 * Works completely offline without external AI model weights and never claims to be AI.
 */
class ComputationalImageProcessor {

  suspend fun enhanceBlurAndDetail(
    source: Bitmap,
    params: EnhancementParams,
    onProgress: (String) -> Unit,
  ): Bitmap =
    withContext(Dispatchers.Default) {
      val w = source.width
      val h = source.height
      val src = IntArray(w * h)
      source.getPixels(src, 0, w, 0, 0, w, h)

      onProgress("Deconvolving moderate blur...")
      // Stage 1: Multi-radius Gaussian approximation for deblur residual
      val blurFine = boxBlurRgb(src, w, h, radius = 1)
      val blurMedium = boxBlurRgb(src, w, h, radius = 2)

      val deblurAmt = params.deblurStrength.coerceIn(0f, 1f) * 1.15f
      val sharpAmt = params.sharpenAmount.coerceIn(0f, 1f) * 1.35f
      val edgeThresh = (params.textureThreshold.coerceIn(0f, 1f) * 28f).roundToInt()

      onProgress("Applying edge-aware controlled sharpening...")
      val out = IntArray(w * h)
      for (i in src.indices) {
        val p = src[i]
        val a = (p ushr 24) and 0xFF
        val r = (p ushr 16) and 0xFF
        val g = (p ushr 8) and 0xFF
        val b = p and 0xFF

        val bf = blurFine[i]
        val rf = (bf ushr 16) and 0xFF
        val gf = (bf ushr 8) and 0xFF
        val bfb = bf and 0xFF

        val bm = blurMedium[i]
        val rm = (bm ushr 16) and 0xFF
        val gm = (bm ushr 8) and 0xFF
        val bmb = bm and 0xFF

        // Luminance-based edge activity prevents sharpening flat sky/skin noise
        val lumDiffFine = abs((r - rf) * 3 + (g - gf) * 6 + (b - bfb)) / 10
        val lumDiffMed = abs((r - rm) * 3 + (g - gm) * 6 + (b - bmb)) / 10

        val fineMask = smoothStep(edgeThresh * 0.6f, edgeThresh * 1.8f + 6f, lumDiffFine.toFloat())
        val medMask = smoothStep(edgeThresh * 0.4f, edgeThresh * 1.5f + 5f, lumDiffMed.toFloat())

        // Soft highlight/shadow rolloff to suppress halo ringing
        val nr =
          softClampHalo(
            r + (r - rm) * deblurAmt * medMask + (r - rf) * sharpAmt * fineMask,
            r,
          )
        val ng =
          softClampHalo(
            g + (g - gm) * deblurAmt * medMask + (g - gf) * sharpAmt * fineMask,
            g,
          )
        val nb =
          softClampHalo(
            b + (b - bmb) * deblurAmt * medMask + (b - bfb) * sharpAmt * fineMask,
            b,
          )

        out[i] = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
      }

      Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

  suspend fun restoreOldPhoto(
    source: Bitmap,
    params: EnhancementParams,
    onProgress: (String) -> Unit,
  ): Bitmap =
    withContext(Dispatchers.Default) {
      val w = source.width
      val h = source.height
      var buf = IntArray(w * h)
      source.getPixels(buf, 0, w, 0, 0, w, h)

      // Stage 1: Repair fine dust specks & scratches using thresholded local median
      if (params.scratchRepair > 0.05f) {
        onProgress("Repairing fine scratches & dust artifacts...")
        buf = repairScratchesOutlierMedian(buf, w, h, params.scratchRepair)
      }

      // Stage 2: Edge-preserving fast bilateral denoise for vintage grain
      if (params.denoiseLevel > 0.05f) {
        onProgress("Reducing archival grain noise...")
        buf = fastEdgePreservingDenoise(buf, w, h, params.denoiseLevel)
      }

      // Stage 3: Percentile histogram fade recovery + white balance + gentle S-curve
      onProgress("Recovering faded contrast & tonal balance...")
      val total = w * h
      val histR = IntArray(256)
      val histG = IntArray(256)
      val histB = IntArray(256)
      var sumR = 0L
      var sumG = 0L
      var sumB = 0L

      for (p in buf) {
        val r = (p ushr 16) and 0xFF
        val g = (p ushr 8) and 0xFF
        val b = p and 0xFF
        histR[r]++
        histG[g]++
        histB[b]++
        sumR += r
        sumG += g
        sumB += b
      }

      val lowCount = (total * 0.01f).roundToInt()
      val highCount = (total * 0.99f).roundToInt()
      val (rMin, rMax) = findPercentileBounds(histR, lowCount, highCount)
      val (gMin, gMax) = findPercentileBounds(histG, lowCount, highCount)
      val (bMin, bMax) = findPercentileBounds(histB, lowCount, highCount)

      val avgR = sumR.toFloat() / total
      val avgG = sumG.toFloat() / total
      val avgB = sumB.toFloat() / total
      val avgGray = (avgR + avgG + avgB) / 3f
      val wbGainR = (avgGray / avgR.coerceAtLeast(1f)).coerceIn(0.82f, 1.22f)
      val wbGainG = (avgGray / avgG.coerceAtLeast(1f)).coerceIn(0.85f, 1.18f)
      val wbGainB = (avgGray / avgB.coerceAtLeast(1f)).coerceIn(0.82f, 1.28f)

      val fadeBlend = params.fadeRecovery.coerceIn(0f, 1f)
      val colorBlend = params.colorRestore.coerceIn(0f, 1f)

      val rSpan = (rMax - rMin).coerceAtLeast(16).toFloat()
      val gSpan = (gMax - gMin).coerceAtLeast(16).toFloat()
      val bSpan = (bMax - bMin).coerceAtLeast(16).toFloat()

      val out = IntArray(total)
      for (i in buf.indices) {
        val p = buf[i]
        val a = (p ushr 24) and 0xFF
        val r = (p ushr 16) and 0xFF
        val g = (p ushr 8) and 0xFF
        val b = p and 0xFF

        val stretchedR = ((r - rMin) / rSpan * 255f).coerceIn(0f, 255f)
        val stretchedG = ((g - gMin) / gSpan * 255f).coerceIn(0f, 255f)
        val stretchedB = ((b - bMin) / bSpan * 255f).coerceIn(0f, 255f)

        val wbR = (stretchedR * (1f + (wbGainR - 1f) * colorBlend)).coerceIn(0f, 255f)
        val wbG = (stretchedG * (1f + (wbGainG - 1f) * colorBlend)).coerceIn(0f, 255f)
        val wbB = (stretchedB * (1f + (wbGainB - 1f) * colorBlend)).coerceIn(0f, 255f)

        // Subtle S-curve contrast + vibrancy lift
        val cr = applySoftSCurve(wbR / 255f, 0.25f * fadeBlend) * 255f
        val cg = applySoftSCurve(wbG / 255f, 0.25f * fadeBlend) * 255f
        val cb = applySoftSCurve(wbB / 255f, 0.25f * fadeBlend) * 255f

        val finalR = (r + (cr - r) * fadeBlend).roundToInt().coerceIn(0, 255)
        val finalG = (g + (cg - g) * fadeBlend).roundToInt().coerceIn(0, 255)
        val finalB = (b + (cb - b) * fadeBlend).roundToInt().coerceIn(0, 255)

        out[i] = (a shl 24) or (finalR shl 16) or (finalG shl 8) or finalB
      }

      Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

  suspend fun enhancePortrait(
    source: Bitmap,
    faces: List<DetectedFaceInfo>,
    params: EnhancementParams,
    onProgress: (String) -> Unit,
  ): Bitmap =
    withContext(Dispatchers.Default) {
      val w = source.width
      val h = source.height
      val src = IntArray(w * h)
      source.getPixels(src, 0, w, 0, 0, w, h)

      onProgress("Separating illumination & natural skin texture...")
      // Frequency separation: low-frequency carries lighting/tone; high-frequency preserves pores/hair
      val lowFreq = boxBlurRgb(src, w, h, radius = 4)

      val lightingLift = params.portraitLighting.coerceIn(0f, 1f)
      val texturePreserve = params.skinTexturePreserve.coerceIn(0f, 1f)
      val eyeBoost = params.eyeClarity.coerceIn(0f, 1f)

      // Prepare fallback center-portrait mask if no ML Kit face detected
      val useCenterFallback = faces.isEmpty()
      val centerX = w * 0.5f
      val centerY = h * 0.42f
      val fallbackRx = w * 0.34f
      val fallbackRy = h * 0.38f

      onProgress("Balancing facial lighting without plastic smoothing...")
      val out = IntArray(w * h)
      for (y in 0 until h) {
        val rowOffset = y * w
        for (x in 0 until w) {
          val idx = rowOffset + x
          val p = src[idx]
          val a = (p ushr 24) and 0xFF
          val r = (p ushr 16) and 0xFF
          val g = (p ushr 8) and 0xFF
          val b = p and 0xFF

          val lp = lowFreq[idx]
          val lr = (lp ushr 16) and 0xFF
          val lg = (lp ushr 8) and 0xFF
          val lb = lp and 0xFF

          // Compute soft face weight in [0, 1]
          val faceWeight =
            if (useCenterFallback) {
              ellipticalMask(x.toFloat(), y.toFloat(), centerX, centerY, fallbackRx, fallbackRy) * 0.7f
            } else {
              var maxW = 0f
              for (face in faces) {
                val cx = face.bounds.centerX()
                val cy = face.bounds.centerY()
                val rx = (face.bounds.width() * 0.62f).coerceAtLeast(12f)
                val ry = (face.bounds.height() * 0.68f).coerceAtLeast(12f)
                val fw = ellipticalMask(x.toFloat(), y.toFloat(), cx, cy, rx, ry)
                if (fw > maxW) maxW = fw
              }
              maxW
            }

          // Eye landmark clarity mask
          var eyeWeight = 0f
          for (face in faces) {
            val eyeRadius = (face.bounds.width() * 0.14f).coerceAtLeast(10f)
            face.leftEye?.let { eye ->
              eyeWeight = max(eyeWeight, radialMask(x.toFloat(), y.toFloat(), eye, eyeRadius))
            }
            face.rightEye?.let { eye ->
              eyeWeight = max(eyeWeight, radialMask(x.toFloat(), y.toFloat(), eye, eyeRadius))
            }
          }

          // Low-frequency fill light (lifts facial shadows subtly without washing out highlights)
          val lowLum = (lr * 0.299f + lg * 0.587f + lb * 0.114f) / 255f
          val shadowMask = (1f - lowLum).pow(1.4f)
          val keyBoost = 1f + faceWeight * lightingLift * (0.14f + 0.28f * shadowMask)

          // Preserve natural high-frequency skin pores & micro-texture!
          // Higher texturePreserve keeps 100%+ of natural skin micro-detail; lower gently evens harshness
          val hfScale = (0.72f + 0.36f * texturePreserve) + eyeWeight * eyeBoost * 0.65f
          val hfR = (r - lr) * hfScale
          val hfG = (g - lg) * hfScale
          val hfB = (b - lb) * hfScale

          // Warm gentle key light tint on face shadows
          val warmthR = 1f + faceWeight * lightingLift * 0.025f
          val warmthB = 1f - faceWeight * lightingLift * 0.015f

          val nr = (lr * keyBoost * warmthR + hfR).roundToInt().coerceIn(0, 255)
          val ng = (lg * keyBoost + hfG).roundToInt().coerceIn(0, 255)
          val nb = (lb * keyBoost * warmthB + hfB).roundToInt().coerceIn(0, 255)

          out[idx] = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
        }
      }

      Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

  /**
   * Explicit non-AI Face Clarity DSP preview when GFPGAN weights are not installed.
   */
  suspend fun computationalFaceClarity(
    source: Bitmap,
    faces: List<DetectedFaceInfo>,
    strength: Float,
    onProgress: (String) -> Unit,
  ): Bitmap =
    withContext(Dispatchers.Default) {
      val w = source.width
      val h = source.height
      val src = IntArray(w * h)
      source.getPixels(src, 0, w, 0, 0, w, h)

      onProgress("Applying region-masked local micro-contrast (Non-AI)...")
      val blurred = boxBlurRgb(src, w, h, radius = 2)
      val gain = strength.coerceIn(0f, 1f) * 0.95f

      val out = IntArray(w * h)
      for (y in 0 until h) {
        val rowOffset = y * w
        for (x in 0 until w) {
          val idx = rowOffset + x
          val p = src[idx]
          val a = (p ushr 24) and 0xFF
          val r = (p ushr 16) and 0xFF
          val g = (p ushr 8) and 0xFF
          val b = p and 0xFF

          var weight = if (faces.isEmpty()) 0.45f else 0f
          for (face in faces) {
            val fw =
              ellipticalMask(
                x.toFloat(),
                y.toFloat(),
                face.bounds.centerX(),
                face.bounds.centerY(),
                (face.bounds.width() * 0.58f).coerceAtLeast(12f),
                (face.bounds.height() * 0.64f).coerceAtLeast(12f),
              )
            if (fw > weight) weight = fw
          }

          val bp = blurred[idx]
          val br = (bp ushr 16) and 0xFF
          val bg = (bp ushr 8) and 0xFF
          val bb = bp and 0xFF

          val nr = softClampHalo(r + (r - br) * gain * weight, r)
          val ng = softClampHalo(g + (g - bg) * gain * weight, g)
          val nb = softClampHalo(b + (b - bb) * gain * weight, b)
          out[idx] = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
        }
      }

      Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

  /**
   * Separable Lanczos-3 mathematical resampling (2x / 4x), explicitly distinct from AI super-resolution.
   */
  suspend fun conventionalLanczosUpscale(
    source: Bitmap,
    scale: Int,
    lowRamMode: Boolean,
    onProgress: (String) -> Unit,
  ): Bitmap =
    withContext(Dispatchers.Default) {
      val clampedScale = if (scale >= 4) 4 else 2
      val srcW = source.width
      val srcH = source.height
      // Protect limited mobile RAM by capping extreme output dimensions
      val maxDim = if (lowRamMode) 2800 else 4096
      val targetW = (srcW * clampedScale).coerceAtMost(maxDim)
      val targetH = (srcH * clampedScale).coerceAtMost(maxDim)

      val src = IntArray(srcW * srcH)
      source.getPixels(src, 0, srcW, 0, 0, srcW, srcH)

      onProgress("Resampling horizontally (Lanczos-3)...")
      val horiz = IntArray(targetW * srcH)
      val a = 3f
      val xRatio = srcW.toFloat() / targetW
      for (xOut in 0 until targetW) {
        val center = (xOut + 0.5f) * xRatio - 0.5f
        val left = kotlin.math.floor(center - a + 1).toInt().coerceAtLeast(0)
        val right = kotlin.math.ceil(center + a - 1).toInt().coerceAtMost(srcW - 1)
        val weights = FloatArray(right - left + 1)
        var wSum = 0f
        for (kx in left..right) {
          val wVal = lanczosKernel(center - kx, a)
          weights[kx - left] = wVal
          wSum += wVal
        }
        val invSum = if (wSum != 0f) 1f / wSum else 1f
        for (y in 0 until srcH) {
          val rowBase = y * srcW
          var r = 0f
          var g = 0f
          var b = 0f
          var alpha = 0f
          for (kx in left..right) {
            val weight = weights[kx - left] * invSum
            val px = src[rowBase + kx]
            alpha += ((px ushr 24) and 0xFF) * weight
            r += ((px ushr 16) and 0xFF) * weight
            g += ((px ushr 8) and 0xFF) * weight
            b += (px and 0xFF) * weight
          }
          horiz[y * targetW + xOut] =
            (alpha.roundToInt().coerceIn(0, 255) shl 24) or
              (r.roundToInt().coerceIn(0, 255) shl 16) or
              (g.roundToInt().coerceIn(0, 255) shl 8) or
              b.roundToInt().coerceIn(0, 255)
        }
      }

      onProgress("Resampling vertically (Lanczos-3)...")
      val out = IntArray(targetW * targetH)
      val yRatio = srcH.toFloat() / targetH
      for (yOut in 0 until targetH) {
        val center = (yOut + 0.5f) * yRatio - 0.5f
        val top = kotlin.math.floor(center - a + 1).toInt().coerceAtLeast(0)
        val bottom = kotlin.math.ceil(center + a - 1).toInt().coerceAtMost(srcH - 1)
        val weights = FloatArray(bottom - top + 1)
        var wSum = 0f
        for (ky in top..bottom) {
          val wVal = lanczosKernel(center - ky, a)
          weights[ky - top] = wVal
          wSum += wVal
        }
        val invSum = if (wSum != 0f) 1f / wSum else 1f
        val outRow = yOut * targetW
        for (x in 0 until targetW) {
          var r = 0f
          var g = 0f
          var b = 0f
          var alpha = 0f
          for (ky in top..bottom) {
            val weight = weights[ky - top] * invSum
            val px = horiz[ky * targetW + x]
            alpha += ((px ushr 24) and 0xFF) * weight
            r += ((px ushr 16) and 0xFF) * weight
            g += ((px ushr 8) and 0xFF) * weight
            b += (px and 0xFF) * weight
          }
          out[outRow + x] =
            (alpha.roundToInt().coerceIn(0, 255) shl 24) or
              (r.roundToInt().coerceIn(0, 255) shl 16) or
              (g.roundToInt().coerceIn(0, 255) shl 8) or
              b.roundToInt().coerceIn(0, 255)
        }
      }

      Bitmap.createBitmap(out, targetW, targetH, Bitmap.Config.ARGB_8888)
    }

  private fun lanczosKernel(x: Float, a: Float): Float {
    if (x == 0f) return 1f
    if (abs(x) >= a) return 0f
    val px = PI.toFloat() * x
    return (sin(px) / px) * (sin(px / a) / (px / a))
  }

  private fun boxBlurRgb(src: IntArray, w: Int, h: Int, radius: Int): IntArray {
    val temp = IntArray(src.size)
    val dst = IntArray(src.size)
    val kernel = radius * 2 + 1

    // Horizontal pass
    for (y in 0 until h) {
      val row = y * w
      for (x in 0 until w) {
        var r = 0
        var g = 0
        var b = 0
        for (dx in -radius..radius) {
          val sx = (x + dx).coerceIn(0, w - 1)
          val px = src[row + sx]
          r += (px ushr 16) and 0xFF
          g += (px ushr 8) and 0xFF
          b += px and 0xFF
        }
        val a = (src[row + x] ushr 24) and 0xFF
        temp[row + x] = (a shl 24) or ((r / kernel) shl 16) or ((g / kernel) shl 8) or (b / kernel)
      }
    }

    // Vertical pass
    for (x in 0 until w) {
      for (y in 0 until h) {
        var r = 0
        var g = 0
        var b = 0
        for (dy in -radius..radius) {
          val sy = (y + dy).coerceIn(0, h - 1)
          val px = temp[sy * w + x]
          r += (px ushr 16) and 0xFF
          g += (px ushr 8) and 0xFF
          b += px and 0xFF
        }
        val a = (temp[y * w + x] ushr 24) and 0xFF
        dst[y * w + x] = (a shl 24) or ((r / kernel) shl 16) or ((g / kernel) shl 8) or (b / kernel)
      }
    }
    return dst
  }

  private fun repairScratchesOutlierMedian(
    src: IntArray,
    w: Int,
    h: Int,
    strength: Float,
  ): IntArray {
    val out = src.copyOf()
    // Threshold drops as strength increases so fainter scratches get caught while real edges stay intact
    val outlierThreshold = (48f - strength.coerceIn(0f, 1f) * 28f).roundToInt()
    val neighborsR = IntArray(8)
    val neighborsG = IntArray(8)
    val neighborsB = IntArray(8)

    for (y in 1 until h - 1) {
      val row = y * w
      for (x in 1 until w - 1) {
        val idx = row + x
        val center = src[idx]
        val cr = (center ushr 16) and 0xFF
        val cg = (center ushr 8) and 0xFF
        val cb = center and 0xFF
        val cLum = (cr * 3 + cg * 6 + cb) / 10

        var n = 0
        var sumLum = 0
        for (dy in -1..1) {
          for (dx in -1..1) {
            if (dx == 0 && dy == 0) continue
            val p = src[(y + dy) * w + (x + dx)]
            val pr = (p ushr 16) and 0xFF
            val pg = (p ushr 8) and 0xFF
            val pb = p and 0xFF
            neighborsR[n] = pr
            neighborsG[n] = pg
            neighborsB[n] = pb
            sumLum += (pr * 3 + pg * 6 + pb) / 10
            n++
          }
        }
        val meanLum = sumLum / 8
        if (abs(cLum - meanLum) > outlierThreshold) {
          neighborsR.sort()
          neighborsG.sort()
          neighborsB.sort()
          val mr = (neighborsR[3] + neighborsR[4]) / 2
          val mg = (neighborsG[3] + neighborsG[4]) / 2
          val mb = (neighborsB[3] + neighborsB[4]) / 2
          val a = (center ushr 24) and 0xFF
          val nr = (cr + (mr - cr) * strength).roundToInt().coerceIn(0, 255)
          val ng = (cg + (mg - cg) * strength).roundToInt().coerceIn(0, 255)
          val nb = (cb + (mb - cb) * strength).roundToInt().coerceIn(0, 255)
          out[idx] = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
        }
      }
    }
    return out
  }

  private fun fastEdgePreservingDenoise(
    src: IntArray,
    w: Int,
    h: Int,
    strength: Float,
  ): IntArray {
    val out = IntArray(src.size)
    val sigmaColor = 18f + strength.coerceIn(0f, 1f) * 34f
    val invTwoSigmaSq = 1f / (2f * sigmaColor * sigmaColor)
    val blend = strength.coerceIn(0f, 1f) * 0.85f

    for (y in 0 until h) {
      for (x in 0 until w) {
        val idx = y * w + x
        val center = src[idx]
        val ca = (center ushr 24) and 0xFF
        val cr = (center ushr 16) and 0xFF
        val cg = (center ushr 8) and 0xFF
        val cb = center and 0xFF

        var sumR = 0f
        var sumG = 0f
        var sumB = 0f
        var sumW = 0f

        for (dy in -1..1) {
          val sy = (y + dy).coerceIn(0, h - 1)
          for (dx in -1..1) {
            val sx = (x + dx).coerceIn(0, w - 1)
            val p = src[sy * w + sx]
            val pr = (p ushr 16) and 0xFF
            val pg = (p ushr 8) and 0xFF
            val pb = p and 0xFF
            val distSq =
              ((pr - cr) * (pr - cr) + (pg - cg) * (pg - cg) + (pb - cb) * (pb - cb)) / 3f
            val weight = exp(-distSq * invTwoSigmaSq)
            sumR += pr * weight
            sumG += pg * weight
            sumB += pb * weight
            sumW += weight
          }
        }

        val dr = sumR / sumW
        val dg = sumG / sumW
        val db = sumB / sumW
        val nr = (cr + (dr - cr) * blend).roundToInt().coerceIn(0, 255)
        val ng = (cg + (dg - cg) * blend).roundToInt().coerceIn(0, 255)
        val nb = (cb + (db - cb) * blend).roundToInt().coerceIn(0, 255)
        out[idx] = (ca shl 24) or (nr shl 16) or (ng shl 8) or nb
      }
    }
    return out
  }

  private fun findPercentileBounds(hist: IntArray, lowTarget: Int, highTarget: Int): Pair<Int, Int> {
    var acc = 0
    var minIdx = 0
    var maxIdx = 255
    for (i in 0..255) {
      acc += hist[i]
      if (acc >= lowTarget) {
        minIdx = i
        break
      }
    }
    acc = 0
    for (i in 0..255) {
      acc += hist[i]
      if (acc >= highTarget) {
        maxIdx = i
        break
      }
    }
    if (maxIdx <= minIdx + 8) {
      return 0 to 255
    }
    return minIdx to maxIdx
  }

  private fun applySoftSCurve(v: Float, amount: Float): Float {
    val s = v * v * (3f - 2f * v)
    return (v + (s - v) * amount).coerceIn(0f, 1f)
  }

  private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0).coerceAtLeast(1f)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
  }

  private fun softClampHalo(value: Float, original: Int): Int {
    // Limit extreme overshoot relative to original pixel to prevent bright/dark edge halos
    val delta = (value - original).coerceIn(-46f, 46f)
    return (original + delta).roundToInt().coerceIn(0, 255)
  }

  private fun ellipticalMask(
    x: Float,
    y: Float,
    cx: Float,
    cy: Float,
    rx: Float,
    ry: Float,
  ): Float {
    val nx = (x - cx) / rx
    val ny = (y - cy) / ry
    val d = sqrt(nx * nx + ny * ny)
    return (1f - smoothStep(0.45f, 1.0f, d)).coerceIn(0f, 1f)
  }

  private fun radialMask(x: Float, y: Float, center: PointF, radius: Float): Float {
    val dx = x - center.x
    val dy = y - center.y
    val d = sqrt(dx * dx + dy * dy) / radius.coerceAtLeast(1f)
    return (1f - smoothStep(0.3f, 1.0f, d)).coerceIn(0f, 1f)
  }
}
