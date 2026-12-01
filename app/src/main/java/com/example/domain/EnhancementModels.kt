package com.example.domain

import android.graphics.Bitmap
import android.graphics.PointF
import android.graphics.RectF

enum class EnhancementMode(
  val title: String,
  val shortLabel: String,
  val subtitle: String,
  val requiresExternalModelForAi: Boolean,
) {
  AI_FACE(
    title = "AI Face Enhancement",
    shortLabel = "AI Face",
    subtitle = "Detect faces and restore facial clarity with GFPGAN when available.",
    requiresExternalModelForAi = true,
  ),
  AI_HD(
    title = "AI HD Enhancement",
    shortLabel = "AI HD",
    subtitle = "2× and 4× super-resolution via Real-ESRGAN, distinct from classic resizing.",
    requiresExternalModelForAi = true,
  ),
  BLUR_DETAIL(
    title = "Blur & Detail",
    shortLabel = "Deblur",
    subtitle = "Reduce moderate blur with edge-aware sharpening that avoids halos.",
    requiresExternalModelForAi = false,
  ),
  OLD_PHOTO(
    title = "Old Photo Restoration",
    shortLabel = "Restore",
    subtitle = "Recover faded contrast, reduce grain noise, and repair fine scratches.",
    requiresExternalModelForAi = false,
  ),
  PORTRAIT(
    title = "Portrait Enhancement",
    shortLabel = "Portrait",
    subtitle = "Enhance facial lighting and clarity while preserving natural skin texture.",
    requiresExternalModelForAi = false,
  ),
}

enum class EngineType(val badgeText: String, val isGenuineAi: Boolean) {
  GENUINE_ONNX_AI("GENUINE AI • ONNX", true),
  COMPANION_PYTHON_AI("GENUINE AI • PYTHON", true),
  COMPUTATIONAL_DSP("NON-AI • DSP", false),
  CONVENTIONAL_RESIZE("NON-AI • RESIZE", false),
}

enum class ModelId(
  val fileName: String,
  val displayName: String,
  val purpose: String,
  val license: String,
  val minRamHint: String,
  val inputSpec: String,
) {
  GFPGAN_V14(
    fileName = "gfpgan_v1.4.onnx",
    displayName = "GFPGAN v1.4 (Face Restoration)",
    purpose = "Pretrained face restoration prior for 512×512 aligned face crops.",
    license = "Apache-2.0 License (TencentARC / GFPGAN)",
    minRamHint = "~170–340 MB weights • 4 GB+ RAM recommended",
    inputSpec = "NCHW Float32 [1, 3, 512, 512] normalized [-1, 1]",
  ),
  REALESRGAN_X2(
    fileName = "realesrgan_x2plus.onnx",
    displayName = "Real-ESRGAN x2plus",
    purpose = "2× learned super-resolution reconstructing fine textures.",
    license = "BSD-3-Clause License (xinntao / Real-ESRGAN)",
    minRamHint = "~64 MB weights • Tiled inference for low RAM",
    inputSpec = "NCHW Float32 [1, 3, H, W] normalized [0, 1] → 2×",
  ),
  REALESRGAN_X4(
    fileName = "realesrgan_x4plus.onnx",
    displayName = "Real-ESRGAN x4plus",
    purpose = "4× learned super-resolution for low-res prints and crops.",
    license = "BSD-3-Clause License (xinntao / Real-ESRGAN)",
    minRamHint = "~64 MB weights • Tiled inference (128px tiles)",
    inputSpec = "NCHW Float32 [1, 3, H, W] normalized [0, 1] → 4×",
  ),
}

sealed interface ModelInstallState {
  data object Missing : ModelInstallState

  data class Installed(val sizeBytes: Long, val absolutePath: String) : ModelInstallState
}

data class ModelRecord(val spec: ModelId, val state: ModelInstallState)

data class DetectedFaceInfo(
  val id: Int,
  val bounds: RectF,
  val leftEye: PointF?,
  val rightEye: PointF?,
  val noseBase: PointF?,
  val mouthLeft: PointF?,
  val mouthRight: PointF?,
  val yawAngle: Float,
  val rollAngle: Float,
)

data class EnhancementParams(
  val upscaleFactor: Int = 2,
  val deblurStrength: Float = 0.55f,
  val sharpenAmount: Float = 0.45f,
  val textureThreshold: Float = 0.35f,
  val fadeRecovery: Float = 0.70f,
  val denoiseLevel: Float = 0.45f,
  val scratchRepair: Float = 0.55f,
  val colorRestore: Float = 0.50f,
  val portraitLighting: Float = 0.55f,
  val skinTexturePreserve: Float = 0.85f,
  val eyeClarity: Float = 0.45f,
  val faceClarityStrength: Float = 0.50f,
)

data class EnhancementOutput(
  val originalBitmap: Bitmap,
  val enhancedBitmap: Bitmap,
  val mode: EnhancementMode,
  val methodDescription: String,
  val engineType: EngineType,
  val inputWidth: Int,
  val inputHeight: Int,
  val outputWidth: Int,
  val outputHeight: Int,
  val elapsedMs: Long,
  val computeTarget: String,
  val facesDetected: Int,
  val transparencyNote: String,
)

data class EnginePreferences(
  val preferHardwareAcceleration: Boolean = true,
  val lowRamTiledMode: Boolean = true,
  val useCompanionServer: Boolean = false,
  val companionServerUrl: String = "http://192.168.1.100:8000",
)

sealed interface CompanionHealthState {
  data object Idle : CompanionHealthState

  data object Checking : CompanionHealthState

  data class Connected(
    val pythonVersion: String,
    val device: String,
    val hasGfpgan: Boolean,
    val hasRealEsrgan: Boolean,
  ) : CompanionHealthState

  data class Error(val message: String) : CompanionHealthState
}

enum class SamplePhoto(val title: String, val tag: String) {
  PORTRAIT("Studio Portrait", "Face & Skin"),
  VINTAGE("1970s Archival", "Old Photo"),
  CITYSCAPE("Twilight Skyline", "Blur & 2×/4×"),
}
