package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ModelRepository
import com.example.data.PhotoExportRepository
import com.example.data.SettingsRepository
import com.example.domain.CompanionHealthState
import com.example.domain.DetectedFaceInfo
import com.example.domain.EnginePreferences
import com.example.domain.EngineType
import com.example.domain.EnhancementMode
import com.example.domain.EnhancementOutput
import com.example.domain.EnhancementParams
import com.example.domain.ModelId
import com.example.domain.ModelInstallState
import com.example.domain.ModelRecord
import com.example.domain.SamplePhoto
import com.example.engine.CompanionEngineClient
import com.example.engine.ComputationalImageProcessor
import com.example.engine.FaceDetectorService
import com.example.engine.OnnxEnhancementEngine
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NexoraUiState(
  val sourceBitmap: Bitmap? = null,
  val sourceLabel: String = SamplePhoto.PORTRAIT.title,
  val selectedSample: SamplePhoto? = SamplePhoto.PORTRAIT,
  val detectedFaces: List<DetectedFaceInfo> = emptyList(),
  val showFaceOverlay: Boolean = true,
  val isDetectingFaces: Boolean = false,
  val activeMode: EnhancementMode = EnhancementMode.AI_FACE,
  val params: EnhancementParams = EnhancementParams(),
  val enhancementOutput: EnhancementOutput? = null,
  val isProcessing: Boolean = false,
  val processingStage: String = "",
  val modelRecords: List<ModelRecord> = emptyList(),
  val preferences: EnginePreferences = EnginePreferences(),
  val companionHealth: CompanionHealthState = CompanionHealthState.Idle,
  val importingModelId: ModelId? = null,
)

sealed interface NexoraEvent {
  data class ShowSnackbar(val message: String) : NexoraEvent

  data class ShareImage(val uri: Uri) : NexoraEvent
}

class NexoraViewModel(application: Application) : AndroidViewModel(application) {

  private val modelRepo = ModelRepository(application)
  private val settingsRepo = SettingsRepository(application)
  private val photoRepo = PhotoExportRepository(application)
  private val faceDetector = FaceDetectorService()
  private val dspProcessor = ComputationalImageProcessor()
  private val onnxEngine = OnnxEnhancementEngine()
  private val companionClient = CompanionEngineClient()

  private val _uiState = MutableStateFlow(NexoraUiState())
  val uiState: StateFlow<NexoraUiState> = _uiState.asStateFlow()

  private val _events = MutableSharedFlow<NexoraEvent>()
  val events: SharedFlow<NexoraEvent> = _events.asSharedFlow()

  private var processingJob: Job? = null

  init {
    refreshModels()
    viewModelScope.launch {
      settingsRepo.preferencesFlow.collect { prefs ->
        _uiState.update { it.copy(preferences = prefs) }
      }
    }
    loadSample(SamplePhoto.PORTRAIT)
  }

  fun refreshModels() {
    val records = modelRepo.inspectModels()
    _uiState.update { it.copy(modelRecords = records) }
  }

  fun selectMode(mode: EnhancementMode) {
    _uiState.update { it.copy(activeMode = mode) }
  }

  fun updateParams(transform: (EnhancementParams) -> EnhancementParams) {
    _uiState.update { it.copy(params = transform(it.params)) }
  }

  fun toggleFaceOverlay() {
    _uiState.update { it.copy(showFaceOverlay = !it.showFaceOverlay) }
  }

  fun resetToOriginal() {
    _uiState.update { it.copy(enhancementOutput = null) }
  }

  fun loadSample(sample: SamplePhoto) {
    viewModelScope.launch {
      try {
        val maxDim = if (_uiState.value.preferences.lowRamTiledMode) 960 else 1280
        val bmp = photoRepo.loadSampleBitmap(sample, maxDimension = maxDim)
        setLoadedBitmap(bmp, sample.title, sample)
      } catch (t: Throwable) {
        _events.emit(NexoraEvent.ShowSnackbar("Failed to load sample: ${t.localizedMessage}"))
      }
    }
  }

  fun loadUserPhoto(uri: Uri) {
    viewModelScope.launch {
      try {
        val maxDim = if (_uiState.value.preferences.lowRamTiledMode) 960 else 1280
        val bmp = photoRepo.loadBitmapFromUri(uri, maxDimension = maxDim)
        setLoadedBitmap(bmp, "Custom Photo", null)
      } catch (t: Throwable) {
        _events.emit(NexoraEvent.ShowSnackbar("Could not load photo: ${t.localizedMessage}"))
      }
    }
  }

  private fun setLoadedBitmap(bitmap: Bitmap, label: String, sample: SamplePhoto?) {
    processingJob?.cancel()
    _uiState.update {
      it.copy(
        sourceBitmap = bitmap,
        sourceLabel = label,
        selectedSample = sample,
        enhancementOutput = null,
        detectedFaces = emptyList(),
        isDetectingFaces = true,
        isProcessing = false,
      )
    }
    viewModelScope.launch {
      val faces =
        try {
          faceDetector.detectFaces(bitmap)
        } catch (_: Throwable) {
          emptyList()
        }
      _uiState.update { it.copy(detectedFaces = faces, isDetectingFaces = false) }
    }
  }

  /**
   * Executes genuine AI enhancement when required ONNX weights or Companion Python server are available.
   * For Blur/Detail, Old Photo, and Portrait modes, executes real offline Computational DSP pipelines.
   * Never silently substitutes DSP and labels it AI.
   */
  fun runActiveEnhancement(explicitNonAiPreview: Boolean = false) {
    val state = _uiState.value
    val source = state.sourceBitmap ?: return
    val mode = state.activeMode
    val prefs = state.preferences

    processingJob?.cancel()
    processingJob =
      viewModelScope.launch {
        _uiState.update {
          it.copy(isProcessing = true, processingStage = "Initializing pipeline...")
        }
        val startMs = SystemClock.elapsedRealtime()

        try {
          val output =
            when (mode) {
              EnhancementMode.AI_FACE -> {
                if (explicitNonAiPreview) {
                  val faces = ensureFacesDetected(source, state.detectedFaces)
                  val resultBmp =
                    dspProcessor.computationalFaceClarity(
                      source = source,
                      faces = faces,
                      strength = state.params.faceClarityStrength,
                      onProgress = { msg -> _uiState.update { it.copy(processingStage = msg) } },
                    )
                  EnhancementOutput(
                    originalBitmap = source,
                    enhancedBitmap = resultBmp,
                    mode = mode,
                    methodDescription = "Face-Masked Local Contrast (Non-AI DSP)",
                    engineType = EngineType.COMPUTATIONAL_DSP,
                    inputWidth = source.width,
                    inputHeight = source.height,
                    outputWidth = resultBmp.width,
                    outputHeight = resultBmp.height,
                    elapsedMs = SystemClock.elapsedRealtime() - startMs,
                    computeTarget = "CPU (On-Device DSP)",
                    facesDetected = faces.size,
                    transparencyNote =
                      "GFPGAN weights not active. Executed transparent non-AI local clarity using ML Kit face bounds.",
                  )
                } else {
                  runGenuineAiFace(source, state, prefs, startMs)
                }
              }

              EnhancementMode.AI_HD -> {
                val scale = state.params.upscaleFactor
                if (explicitNonAiPreview) {
                  val resultBmp =
                    dspProcessor.conventionalLanczosUpscale(
                      source = source,
                      scale = scale,
                      lowRamMode = prefs.lowRamTiledMode,
                      onProgress = { msg -> _uiState.update { it.copy(processingStage = msg) } },
                    )
                  EnhancementOutput(
                    originalBitmap = source,
                    enhancedBitmap = resultBmp,
                    mode = mode,
                    methodDescription = "Conventional ${scale}× Lanczos-3 Resampling",
                    engineType = EngineType.CONVENTIONAL_RESIZE,
                    inputWidth = source.width,
                    inputHeight = source.height,
                    outputWidth = resultBmp.width,
                    outputHeight = resultBmp.height,
                    elapsedMs = SystemClock.elapsedRealtime() - startMs,
                    computeTarget = "CPU (Separable Kernel)",
                    facesDetected = state.detectedFaces.size,
                    transparencyNote =
                      "Conventional mathematical interpolation (${scale}× Lanczos-3). Unlike Real-ESRGAN AI, it does not synthesize new micro-textures.",
                  )
                } else {
                  runGenuineAiHd(source, scale, prefs, state.detectedFaces.size, startMs)
                }
              }

              EnhancementMode.BLUR_DETAIL -> {
                val resultBmp =
                  dspProcessor.enhanceBlurAndDetail(
                    source = source,
                    params = state.params,
                    onProgress = { msg -> _uiState.update { it.copy(processingStage = msg) } },
                  )
                EnhancementOutput(
                  originalBitmap = source,
                  enhancedBitmap = resultBmp,
                  mode = mode,
                  methodDescription = "Deconvolution Residual + Edge-Masked Sharpening",
                  engineType = EngineType.COMPUTATIONAL_DSP,
                  inputWidth = source.width,
                  inputHeight = source.height,
                  outputWidth = resultBmp.width,
                  outputHeight = resultBmp.height,
                  elapsedMs = SystemClock.elapsedRealtime() - startMs,
                  computeTarget = "CPU (On-Device DSP)",
                  facesDetected = state.detectedFaces.size,
                  transparencyNote =
                    "Controlled non-AI deblur & sharpening with gradient threshold masking to preserve natural textures and avoid halos.",
                )
              }

              EnhancementMode.OLD_PHOTO -> {
                val resultBmp =
                  dspProcessor.restoreOldPhoto(
                    source = source,
                    params = state.params,
                    onProgress = { msg -> _uiState.update { it.copy(processingStage = msg) } },
                  )
                EnhancementOutput(
                  originalBitmap = source,
                  enhancedBitmap = resultBmp,
                  mode = mode,
                  methodDescription = "Histogram Stretch + Scratch Median + Bilateral Denoise",
                  engineType = EngineType.COMPUTATIONAL_DSP,
                  inputWidth = source.width,
                  inputHeight = source.height,
                  outputWidth = resultBmp.width,
                  outputHeight = resultBmp.height,
                  elapsedMs = SystemClock.elapsedRealtime() - startMs,
                  computeTarget = "CPU (On-Device DSP)",
                  facesDetected = state.detectedFaces.size,
                  transparencyNote =
                    "Multi-stage archival restoration. Original photograph remains preserved in memory for instant comparison.",
                )
              }

              EnhancementMode.PORTRAIT -> {
                val faces = ensureFacesDetected(source, state.detectedFaces)
                val resultBmp =
                  dspProcessor.enhancePortrait(
                    source = source,
                    faces = faces,
                    params = state.params,
                    onProgress = { msg -> _uiState.update { it.copy(processingStage = msg) } },
                  )
                EnhancementOutput(
                  originalBitmap = source,
                  enhancedBitmap = resultBmp,
                  mode = mode,
                  methodDescription = "ML Kit Face-Aware Frequency Separation",
                  engineType = EngineType.COMPUTATIONAL_DSP,
                  inputWidth = source.width,
                  inputHeight = source.height,
                  outputWidth = resultBmp.width,
                  outputHeight = resultBmp.height,
                  elapsedMs = SystemClock.elapsedRealtime() - startMs,
                  computeTarget = "ML Kit + On-Device DSP",
                  facesDetected = faces.size,
                  transparencyNote =
                    "Separates lighting from high-frequency skin pores to lift facial clarity without plastic skin smoothing or altering identity.",
                )
              }
            }

          _uiState.update {
            it.copy(
              enhancementOutput = output,
              isProcessing = false,
              processingStage = "",
            )
          }
        } catch (t: Throwable) {
          _uiState.update { it.copy(isProcessing = false, processingStage = "") }
          _events.emit(
            NexoraEvent.ShowSnackbar(t.localizedMessage ?: "Processing failed")
          )
        }
      }
  }

  private suspend fun ensureFacesDetected(
    source: Bitmap,
    cached: List<DetectedFaceInfo>,
  ): List<DetectedFaceInfo> {
    if (cached.isNotEmpty()) return cached
    _uiState.update { it.copy(processingStage = "Detecting faces via ML Kit...") }
    val detected = faceDetector.detectFaces(source)
    _uiState.update { it.copy(detectedFaces = detected) }
    return detected
  }

  private suspend fun runGenuineAiFace(
    source: Bitmap,
    state: NexoraUiState,
    prefs: EnginePreferences,
    startMs: Long,
  ): EnhancementOutput {
    val faces = ensureFacesDetected(source, state.detectedFaces)
    if (faces.isEmpty()) {
      throw IllegalStateException(
        "No faces detected in this photo. Try a portrait or switch to Blur & Detail / Portrait mode."
      )
    }

    val gfpganPath = modelRepo.getModelPathIfInstalled(ModelId.GFPGAN_V14)
    if (gfpganPath != null) {
      val onnxRes =
        onnxEngine.restoreFacesWithGfpgan(
          source = source,
          faces = faces,
          modelPath = gfpganPath,
          preferHardwareAcceleration = prefs.preferHardwareAcceleration,
          onProgress = { msg -> _uiState.update { it.copy(processingStage = msg) } },
        )
      return EnhancementOutput(
        originalBitmap = source,
        enhancedBitmap = onnxRes.bitmap,
        mode = EnhancementMode.AI_FACE,
        methodDescription = "GFPGAN v1.4 Pretrained Face Prior (ONNX)",
        engineType = EngineType.GENUINE_ONNX_AI,
        inputWidth = source.width,
        inputHeight = source.height,
        outputWidth = onnxRes.bitmap.width,
        outputHeight = onnxRes.bitmap.height,
        elapsedMs = SystemClock.elapsedRealtime() - startMs,
        computeTarget = onnxRes.computeTarget,
        facesDetected = faces.size,
        transparencyNote =
          "Restored ${faces.size} face(s) with GFPGAN v1.4 and feathered blending. Generative priors cannot guarantee exact identity preservation.",
      )
    }

    if (prefs.useCompanionServer) {
      _uiState.update { it.copy(processingStage = "Sending to local Python 3.12 Companion...") }
      val remote =
        companionClient.enhanceRemotely(
          baseUrl = prefs.companionServerUrl,
          bitmap = source,
          mode = EnhancementMode.AI_FACE,
          scale = 1,
        )
      return EnhancementOutput(
        originalBitmap = source,
        enhancedBitmap = remote.bitmap,
        mode = EnhancementMode.AI_FACE,
        methodDescription = remote.method,
        engineType = EngineType.COMPANION_PYTHON_AI,
        inputWidth = source.width,
        inputHeight = source.height,
        outputWidth = remote.bitmap.width,
        outputHeight = remote.bitmap.height,
        elapsedMs = SystemClock.elapsedRealtime() - startMs,
        computeTarget = remote.device,
        facesDetected = faces.size,
        transparencyNote =
          "Processed via local Python 3.12 GFPGAN server. Generative restoration approximates detail and never claims perfect identity preservation.",
      )
    }

    throw IllegalStateException(
      "GFPGAN weights (gfpgan_v1.4.onnx) are missing. Import weights in Models tab or choose Non-AI Face Clarity Preview."
    )
  }

  private suspend fun runGenuineAiHd(
    source: Bitmap,
    scale: Int,
    prefs: EnginePreferences,
    facesCount: Int,
    startMs: Long,
  ): EnhancementOutput {
    val targetModel = if (scale >= 4) ModelId.REALESRGAN_X4 else ModelId.REALESRGAN_X2
    val modelPath = modelRepo.getModelPathIfInstalled(targetModel)

    if (modelPath != null) {
      val onnxRes =
        onnxEngine.upscaleWithRealEsrgan(
          source = source,
          scale = scale,
          modelPath = modelPath,
          preferHardwareAcceleration = prefs.preferHardwareAcceleration,
          lowRamTiledMode = prefs.lowRamTiledMode,
          onProgress = { msg -> _uiState.update { it.copy(processingStage = msg) } },
        )
      return EnhancementOutput(
        originalBitmap = source,
        enhancedBitmap = onnxRes.bitmap,
        mode = EnhancementMode.AI_HD,
        methodDescription = "${targetModel.displayName} (${scale}× AI Super-Resolution)",
        engineType = EngineType.GENUINE_ONNX_AI,
        inputWidth = source.width,
        inputHeight = source.height,
        outputWidth = onnxRes.bitmap.width,
        outputHeight = onnxRes.bitmap.height,
        elapsedMs = SystemClock.elapsedRealtime() - startMs,
        computeTarget = onnxRes.computeTarget,
        facesDetected = facesCount,
        transparencyNote =
          "Genuine tiled neural super-resolution (${scale}×) reconstructing high-frequency textures.",
      )
    }

    if (prefs.useCompanionServer) {
      _uiState.update { it.copy(processingStage = "Upscaling ${scale}× on Python 3.12 Companion...") }
      val remote =
        companionClient.enhanceRemotely(
          baseUrl = prefs.companionServerUrl,
          bitmap = source,
          mode = EnhancementMode.AI_HD,
          scale = scale,
        )
      return EnhancementOutput(
        originalBitmap = source,
        enhancedBitmap = remote.bitmap,
        mode = EnhancementMode.AI_HD,
        methodDescription = remote.method,
        engineType = EngineType.COMPANION_PYTHON_AI,
        inputWidth = source.width,
        inputHeight = source.height,
        outputWidth = remote.bitmap.width,
        outputHeight = remote.bitmap.height,
        elapsedMs = SystemClock.elapsedRealtime() - startMs,
        computeTarget = remote.device,
        facesDetected = facesCount,
        transparencyNote = "Genuine ${scale}× AI super-resolution executed on local Python 3.12 server.",
      )
    }

    throw IllegalStateException(
      "${targetModel.fileName} is missing. Import ONNX weights in Models tab or run Conventional ${scale}× Lanczos-3 Resize."
    )
  }

  fun importOnnxModel(modelId: ModelId, uri: Uri) {
    viewModelScope.launch {
      _uiState.update { it.copy(importingModelId = modelId) }
      val res = modelRepo.importModelFromUri(modelId, uri)
      _uiState.update { it.copy(importingModelId = null) }
      refreshModels()
      res
        .onSuccess {
          _events.emit(NexoraEvent.ShowSnackbar("Installed ${modelId.displayName}"))
        }
        .onFailure { err ->
          _events.emit(NexoraEvent.ShowSnackbar(err.localizedMessage ?: "Import failed"))
        }
    }
  }

  fun deleteModel(modelId: ModelId) {
    viewModelScope.launch {
      val updated = modelRepo.deleteModel(modelId)
      _uiState.update { it.copy(modelRecords = updated) }
      _events.emit(NexoraEvent.ShowSnackbar("Removed ${modelId.fileName}"))
    }
  }

  fun setPreferHardwareAcceleration(enabled: Boolean) {
    viewModelScope.launch { settingsRepo.setPreferHardwareAcceleration(enabled) }
  }

  fun setLowRamTiledMode(enabled: Boolean) {
    viewModelScope.launch { settingsRepo.setLowRamTiledMode(enabled) }
  }

  fun setUseCompanionServer(enabled: Boolean) {
    viewModelScope.launch { settingsRepo.setUseCompanionServer(enabled) }
  }

  fun updateCompanionUrl(url: String) {
    viewModelScope.launch { settingsRepo.setCompanionServerUrl(url) }
  }

  fun testCompanionConnection() {
    val url = _uiState.value.preferences.companionServerUrl
    viewModelScope.launch {
      _uiState.update { it.copy(companionHealth = CompanionHealthState.Checking) }
      val health = companionClient.checkHealth(url)
      _uiState.update { it.copy(companionHealth = health) }
    }
  }

  fun exportToGallery() {
    val output = _uiState.value.enhancementOutput
    val bitmap = output?.enhancedBitmap ?: return
    viewModelScope.launch {
      val result = photoRepo.saveToGallery(bitmap, output.mode.shortLabel.replace(" ", "_"))
      result
        .onSuccess { msg -> _events.emit(NexoraEvent.ShowSnackbar(msg)) }
        .onFailure { err ->
          _events.emit(NexoraEvent.ShowSnackbar("Export failed: ${err.localizedMessage}"))
        }
    }
  }

  fun shareEnhancedPhoto() {
    val bitmap = _uiState.value.enhancementOutput?.enhancedBitmap ?: return
    viewModelScope.launch {
      photoRepo
        .createShareUri(bitmap)
        .onSuccess { uri -> _events.emit(NexoraEvent.ShareImage(uri)) }
        .onFailure { err ->
          _events.emit(NexoraEvent.ShowSnackbar("Share failed: ${err.localizedMessage}"))
        }
    }
  }

  fun isModelInstalled(modelId: ModelId): Boolean =
    _uiState.value.modelRecords.any {
      it.spec == modelId && it.state is ModelInstallState.Installed
    }
}
