package com.example.engine

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import android.graphics.Bitmap
import android.graphics.Rect
import com.example.domain.DetectedFaceInfo
import java.nio.FloatBuffer
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Real ONNX Runtime Mobile inference engine for user-supplied GFPGAN and Real-ESRGAN weights.
 * Respects limited RAM via tiled inference and supports optional NNAPI hardware acceleration.
 */
class OnnxEnhancementEngine {

  data class OnnxRunResult(
    val bitmap: Bitmap,
    val computeTarget: String,
  )

  private fun createSession(
    modelPath: String,
    preferHardwareAcceleration: Boolean,
  ): Pair<OrtSession, String> {
    val env = OrtEnvironment.getEnvironment()
    val opts = OrtSession.SessionOptions()
    val threads = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
    opts.setIntraOpNumThreads(threads)
    opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)

    var target = "CPU (${threads}T ONNX)"
    if (preferHardwareAcceleration) {
      try {
        opts.addNnapi()
        target = "NNAPI / Hardware Delegate"
      } catch (_: Throwable) {
        target = "CPU (${threads}T Fallback)"
      }
    }
    return env.createSession(modelPath, opts) to target
  }

  suspend fun restoreFacesWithGfpgan(
    source: Bitmap,
    faces: List<DetectedFaceInfo>,
    modelPath: String,
    preferHardwareAcceleration: Boolean,
    onProgress: (String) -> Unit,
  ): OnnxRunResult =
    withContext(Dispatchers.Default) {
      val env = OrtEnvironment.getEnvironment()
      val (session, computeTarget) = createSession(modelPath, preferHardwareAcceleration)

      try {
        val inputName = session.inputNames.first()
        val inputInfo = session.inputInfo[inputName]?.info as? TensorInfo
        val shape = inputInfo?.shape
        val modelH = if (shape != null && shape.size >= 4 && shape[2] > 0) shape[2].toInt() else 512
        val modelW = if (shape != null && shape.size >= 4 && shape[3] > 0) shape[3].toInt() else 512

        val outputBitmap = source.copy(Bitmap.Config.ARGB_8888, true)
        val outPixels = IntArray(outputBitmap.width * outputBitmap.height)
        outputBitmap.getPixels(outPixels, 0, outputBitmap.width, 0, 0, outputBitmap.width, outputBitmap.height)

        faces.forEachIndexed { index, face ->
          onProgress("Running GFPGAN on face ${index + 1}/${faces.size}...")
          val cx = face.bounds.centerX()
          val cy = face.bounds.centerY()
          val side = max(face.bounds.width(), face.bounds.height()) * 1.55f
          val half = side / 2f
          val cropRect =
            Rect(
              (cx - half).roundToInt().coerceIn(0, source.width - 1),
              (cy - half).roundToInt().coerceIn(0, source.height - 1),
              (cx + half).roundToInt().coerceIn(1, source.width),
              (cy + half).roundToInt().coerceIn(1, source.height),
            )
          val cropW = (cropRect.width()).coerceAtLeast(16)
          val cropH = (cropRect.height()).coerceAtLeast(16)

          val crop = Bitmap.createBitmap(source, cropRect.left, cropRect.top, cropW, cropH)
          val resizedInput = Bitmap.createScaledBitmap(crop, modelW, modelH, true)

          val floatBuf = bitmapToNchwFloatBuffer(resizedInput, normalizeMinusOneToOne = true)
          val tensorShape = longArrayOf(1, 3, modelH.toLong(), modelW.toLong())
          val inputTensor = OnnxTensor.createTensor(env, floatBuf, tensorShape)

          val restored512 =
            inputTensor.use { tensor ->
              session.run(mapOf(inputName to tensor)).use { result ->
                val outTensor = result[0] as OnnxTensor
                nchwTensorToBitmap(outTensor, modelW, modelH, denormalizeFromMinusOne = true)
              }
            }

          val restoredCrop = Bitmap.createScaledBitmap(restored512, cropW, cropH, true)
          val cropPixels = IntArray(cropW * cropH)
          restoredCrop.getPixels(cropPixels, 0, cropW, 0, 0, cropW, cropH)

          // Feathered elliptical alpha blend preserves surrounding hair/background & natural boundaries
          val cRx = cropW * 0.48f
          val cRy = cropH * 0.48f
          for (y in 0 until cropH) {
            val destY = cropRect.top + y
            for (x in 0 until cropW) {
              val destX = cropRect.left + x
              val nx = (x - cropW * 0.5f) / cRx
              val ny = (y - cropH * 0.5f) / cRy
              val dist = sqrt(nx * nx + ny * ny)
              val alpha = (1f - ((dist - 0.55f) / 0.45f).coerceIn(0f, 1f)).coerceIn(0f, 1f)
              if (alpha > 0.01f) {
                val destIdx = destY * outputBitmap.width + destX
                val origP = outPixels[destIdx]
                val newP = cropPixels[y * cropW + x]
                outPixels[destIdx] = blendPixels(origP, newP, alpha)
              }
            }
          }
        }

        outputBitmap.setPixels(
          outPixels,
          0,
          outputBitmap.width,
          0,
          0,
          outputBitmap.width,
          outputBitmap.height,
        )
        OnnxRunResult(outputBitmap, computeTarget)
      } finally {
        session.close()
      }
    }

  suspend fun upscaleWithRealEsrgan(
    source: Bitmap,
    scale: Int,
    modelPath: String,
    preferHardwareAcceleration: Boolean,
    lowRamTiledMode: Boolean,
    onProgress: (String) -> Unit,
  ): OnnxRunResult =
    withContext(Dispatchers.Default) {
      val env = OrtEnvironment.getEnvironment()
      val (session, computeTarget) = createSession(modelPath, preferHardwareAcceleration)

      try {
        val inputName = session.inputNames.first()
        val srcW = source.width
        val srcH = source.height
        val tileSize = if (lowRamTiledMode) 128 else 192
        val overlap = 8

        val outW = srcW * scale
        val outH = srcH * scale
        val outPixels = IntArray(outW * outH)

        val cols = ceil(srcW.toFloat() / tileSize).toInt()
        val rows = ceil(srcH.toFloat() / tileSize).toInt()
        val totalTiles = cols * rows
        var tileCount = 0

        for (row in 0 until rows) {
          for (col in 0 until cols) {
            tileCount++
            onProgress("Real-ESRGAN ${scale}× tile $tileCount/$totalTiles...")

            val x0 = col * tileSize
            val y0 = row * tileSize
            val x1 = min(x0 + tileSize, srcW)
            val y1 = min(y0 + tileSize, srcH)

            val padX0 = max(0, x0 - overlap)
            val padY0 = max(0, y0 - overlap)
            val padX1 = min(srcW, x1 + overlap)
            val padY1 = min(srcH, y1 + overlap)

            val padW = padX1 - padX0
            val padH = padY1 - padY0
            val tileBmp = Bitmap.createBitmap(source, padX0, padY0, padW, padH)

            val floatBuf = bitmapToNchwFloatBuffer(tileBmp, normalizeMinusOneToOne = false)
            val shape = longArrayOf(1, 3, padH.toLong(), padW.toLong())
            val inputTensor = OnnxTensor.createTensor(env, floatBuf, shape)

            val upPadBmp =
              inputTensor.use { tensor ->
                session.run(mapOf(inputName to tensor)).use { result ->
                  val outTensor = result[0] as OnnxTensor
                  val outInfo = outTensor.info
                  val outShape = outInfo.shape
                  val oH = outShape[2].toInt()
                  val oW = outShape[3].toInt()
                  nchwTensorToBitmap(outTensor, oW, oH, denormalizeFromMinusOne = false)
                }
              }

            val upPadPixels = IntArray(upPadBmp.width * upPadBmp.height)
            upPadBmp.getPixels(upPadPixels, 0, upPadBmp.width, 0, 0, upPadBmp.width, upPadBmp.height)

            val cropOffX = (x0 - padX0) * scale
            val cropOffY = (y0 - padY0) * scale
            val validW = (x1 - x0) * scale
            val validH = (y1 - y0) * scale

            for (vy in 0 until validH) {
              val destY = y0 * scale + vy
              val srcY = cropOffY + vy
              if (destY < outH && srcY < upPadBmp.height) {
                for (vx in 0 until validW) {
                  val destX = x0 * scale + vx
                  val srcX = cropOffX + vx
                  if (destX < outW && srcX < upPadBmp.width) {
                    outPixels[destY * outW + destX] = upPadPixels[srcY * upPadBmp.width + srcX]
                  }
                }
              }
            }
          }
        }

        val finalBmp = Bitmap.createBitmap(outPixels, outW, outH, Bitmap.Config.ARGB_8888)
        OnnxRunResult(finalBmp, computeTarget)
      } finally {
        session.close()
      }
    }

  private fun bitmapToNchwFloatBuffer(
    bitmap: Bitmap,
    normalizeMinusOneToOne: Boolean,
  ): FloatBuffer {
    val w = bitmap.width
    val h = bitmap.height
    val pixels = IntArray(w * h)
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

    val planeSize = w * h
    val buffer = FloatBuffer.allocate(3 * planeSize)
    val rArr = FloatArray(planeSize)
    val gArr = FloatArray(planeSize)
    val bArr = FloatArray(planeSize)

    for (i in 0 until planeSize) {
      val p = pixels[i]
      val r = ((p ushr 16) and 0xFF) / 255f
      val g = ((p ushr 8) and 0xFF) / 255f
      val b = (p and 0xFF) / 255f
      if (normalizeMinusOneToOne) {
        rArr[i] = r * 2f - 1f
        gArr[i] = g * 2f - 1f
        bArr[i] = b * 2f - 1f
      } else {
        rArr[i] = r
        gArr[i] = g
        bArr[i] = b
      }
    }
    buffer.put(rArr)
    buffer.put(gArr)
    buffer.put(bArr)
    buffer.rewind()
    return buffer
  }

  private fun nchwTensorToBitmap(
    tensor: OnnxTensor,
    w: Int,
    h: Int,
    denormalizeFromMinusOne: Boolean,
  ): Bitmap {
    val buf = tensor.floatBuffer
    val planeSize = w * h
    val total = buf.remaining()
    val data = FloatArray(total)
    buf.get(data)

    val pixels = IntArray(planeSize)
    for (i in 0 until planeSize) {
      val rRaw = data[i]
      val gRaw = data[planeSize + i]
      val bRaw = data[2 * planeSize + i]

      val rNorm = if (denormalizeFromMinusOne) (rRaw + 1f) * 0.5f else rRaw
      val gNorm = if (denormalizeFromMinusOne) (gRaw + 1f) * 0.5f else gRaw
      val bNorm = if (denormalizeFromMinusOne) (bRaw + 1f) * 0.5f else bRaw

      val r = (rNorm * 255f).roundToInt().coerceIn(0, 255)
      val g = (gNorm * 255f).roundToInt().coerceIn(0, 255)
      val b = (bNorm * 255f).roundToInt().coerceIn(0, 255)
      pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
    return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
  }

  private fun blendPixels(orig: Int, overlay: Int, alpha: Float): Int {
    val inv = 1f - alpha
    val r = (((orig ushr 16) and 0xFF) * inv + ((overlay ushr 16) and 0xFF) * alpha).roundToInt()
    val g = (((orig ushr 8) and 0xFF) * inv + ((overlay ushr 8) and 0xFF) * alpha).roundToInt()
    val b = ((orig and 0xFF) * inv + (overlay and 0xFF) * alpha).roundToInt()
    return (0xFF shl 24) or
      (r.coerceIn(0, 255) shl 16) or
      (g.coerceIn(0, 255) shl 8) or
      b.coerceIn(0, 255)
  }
}
