package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Deblur
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.Hd
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Portrait
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.CompanionHealthState
import com.example.domain.EnhancementMode
import com.example.domain.EnhancementOutput
import com.example.domain.ModelId
import com.example.domain.ModelInstallState
import com.example.domain.SamplePhoto
import com.example.ui.NexoraUiState
import com.example.ui.components.BeforeAfterViewport
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.OpticalCyanContainer
import com.example.ui.theme.RoseAlert
import com.example.ui.theme.RoseContainer
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceElevated
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioAmberContainer
import kotlin.math.roundToInt

@Composable
fun StudioScreen(
  state: NexoraUiState,
  isExpandedWidth: Boolean,
  onPickPhoto: (Uri) -> Unit,
  onSelectSample: (SamplePhoto) -> Unit,
  onSelectMode: (EnhancementMode) -> Unit,
  onToggleFaceOverlay: () -> Unit,
  onResetOriginal: () -> Unit,
  onRunEnhancement: (Boolean) -> Unit,
  onUpdateUpscaleFactor: (Int) -> Unit,
  onUpdateDeblur: (Float, Float, Float) -> Unit,
  onUpdateOldPhoto: (Float, Float, Float, Float) -> Unit,
  onUpdatePortrait: (Float, Float, Float) -> Unit,
  onUpdateFaceClarity: (Float) -> Unit,
  onExport: () -> Unit,
  onShare: () -> Unit,
  onNavigateToModels: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val photoPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickVisualMedia(),
      onResult = { uri -> uri?.let(onPickPhoto) },
    )

  Column(
    modifier =
      modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            colors = listOf(ObsidianCanvas, SlateSurface.copy(alpha = 0.7f), ObsidianCanvas)
          )
        )
        .padding(horizontal = 16.dp)
  ) {
    // Top Brand & Photo Actions Bar
    StudioHeaderBar(
      hasOutput = state.enhancementOutput != null,
      showFaceOverlay = state.showFaceOverlay,
      facesCount = state.detectedFaces.size,
      onPickPhotoClick = {
        photoPickerLauncher.launch(
          PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
      },
      onToggleFaceOverlay = onToggleFaceOverlay,
      onResetOriginal = onResetOriginal,
      onExport = onExport,
      onShare = onShare,
    )

    if (isExpandedWidth) {
      // Side-by-side layout for Tablets / Foldables
      Row(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Column(modifier = Modifier.weight(1.15f).fillMaxSize()) {
          SampleSelectorStrip(
            selectedSample = state.selectedSample,
            sourceLabel = state.sourceLabel,
            onSelectSample = onSelectSample,
          )
          Spacer(modifier = Modifier.height(8.dp))
          BeforeAfterViewport(
            sourceBitmap = state.sourceBitmap,
            enhancementOutput = state.enhancementOutput,
            detectedFaces = state.detectedFaces,
            showFaceOverlay = state.showFaceOverlay,
            isProcessing = state.isProcessing,
            processingStage = state.processingStage,
            modifier = Modifier.weight(1f),
          )
          Spacer(modifier = Modifier.height(8.dp))
          TelemetrySummaryBar(state = state)
        }

        Column(
          modifier =
            Modifier.weight(0.85f)
              .fillMaxSize()
              .verticalScroll(rememberScrollState())
              .padding(bottom = 16.dp)
        ) {
          ModeSelectorStrip(activeMode = state.activeMode, onSelectMode = onSelectMode)
          Spacer(modifier = Modifier.height(12.dp))
          ActiveModePanel(
            state = state,
            onRunEnhancement = onRunEnhancement,
            onUpdateUpscaleFactor = onUpdateUpscaleFactor,
            onUpdateDeblur = onUpdateDeblur,
            onUpdateOldPhoto = onUpdateOldPhoto,
            onUpdatePortrait = onUpdatePortrait,
            onUpdateFaceClarity = onUpdateFaceClarity,
            onNavigateToModels = onNavigateToModels,
            onResetOriginal = onResetOriginal,
          )
        }
      }
    } else {
      // Mobile Vertical Layout
      Column(
        modifier =
          Modifier.weight(1f)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 16.dp)
      ) {
        SampleSelectorStrip(
          selectedSample = state.selectedSample,
          sourceLabel = state.sourceLabel,
          onSelectSample = onSelectSample,
        )
        Spacer(modifier = Modifier.height(8.dp))
        BeforeAfterViewport(
          sourceBitmap = state.sourceBitmap,
          enhancementOutput = state.enhancementOutput,
          detectedFaces = state.detectedFaces,
          showFaceOverlay = state.showFaceOverlay,
          isProcessing = state.isProcessing,
          processingStage = state.processingStage,
          modifier = Modifier.height(330.dp),
        )
        Spacer(modifier = Modifier.height(10.dp))
        TelemetrySummaryBar(state = state)
        Spacer(modifier = Modifier.height(12.dp))
        ModeSelectorStrip(activeMode = state.activeMode, onSelectMode = onSelectMode)
        Spacer(modifier = Modifier.height(12.dp))
        ActiveModePanel(
          state = state,
          onRunEnhancement = onRunEnhancement,
          onUpdateUpscaleFactor = onUpdateUpscaleFactor,
          onUpdateDeblur = onUpdateDeblur,
          onUpdateOldPhoto = onUpdateOldPhoto,
          onUpdatePortrait = onUpdatePortrait,
          onUpdateFaceClarity = onUpdateFaceClarity,
          onNavigateToModels = onNavigateToModels,
          onResetOriginal = onResetOriginal,
        )
      }
    }
  }
}

@Composable
private fun StudioHeaderBar(
  hasOutput: Boolean,
  showFaceOverlay: Boolean,
  facesCount: Int,
  onPickPhotoClick: () -> Unit,
  onToggleFaceOverlay: () -> Unit,
  onResetOriginal: () -> Unit,
  onExport: () -> Unit,
  onShare: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
          text = "NEXORA",
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Surface(
          color = StudioAmberContainer,
          shape = RoundedCornerShape(6.dp),
        ) {
          Text(
            text = "STUDIO",
            style = MaterialTheme.typography.labelSmall,
            color = StudioAmber,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          )
        }
      }
      Text(
        text = "Transparent Enhancement Lab",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
      IconButton(
        onClick = onToggleFaceOverlay,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("toggle_face_overlay_btn"),
      ) {
        Icon(
          imageVector = Icons.Rounded.CenterFocusStrong,
          contentDescription = "Toggle face detection boxes ($facesCount faces)",
          tint = if (showFaceOverlay) OpticalCyan else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      if (hasOutput) {
        IconButton(
          onClick = onResetOriginal,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("reset_original_btn"),
        ) {
          Icon(
            imageVector = Icons.Rounded.RestartAlt,
            contentDescription = stringResource(R.string.action_reset),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        IconButton(
          onClick = onShare,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("share_photo_btn"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Share,
            contentDescription = stringResource(R.string.action_share),
            tint = MaterialTheme.colorScheme.onSurface,
          )
        }
        IconButton(
          onClick = onExport,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("export_photo_btn"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Download,
            contentDescription = stringResource(R.string.action_export),
            tint = StudioAmber,
          )
        }
      }

      FilledTonalButton(
        onClick = onPickPhotoClick,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        modifier = Modifier.minimumInteractiveComponentSize().testTag("pick_photo_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.AddPhotoAlternate,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(text = stringResource(R.string.action_pick_photo), maxLines = 1)
      }
    }
  }
}

@Composable
private fun SampleSelectorStrip(
  selectedSample: SamplePhoto?,
  sourceLabel: String,
  onSelectSample: (SamplePhoto) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    SamplePhoto.entries.forEach { sample ->
      val selected = sample == selectedSample
      FilterChip(
        selected = selected,
        onClick = { onSelectSample(sample) },
        label = { Text(text = "${sample.title} · ${sample.tag}", maxLines = 1) },
        colors =
          FilterChipDefaults.filterChipColors(
            selectedContainerColor = StudioAmberContainer,
            selectedLabelColor = StudioAmber,
            containerColor = SlateSurface,
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
          ),
        modifier = Modifier.testTag("sample_chip_${sample.name.lowercase()}"),
      )
    }
    if (selectedSample == null) {
      Surface(
        color = OpticalCyanContainer,
        shape = RoundedCornerShape(8.dp),
      ) {
        Text(
          text = sourceLabel,
          style = MaterialTheme.typography.labelSmall,
          color = OpticalCyan,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
      }
    }
  }
}

@Composable
private fun TelemetrySummaryBar(state: NexoraUiState) {
  val output: EnhancementOutput? = state.enhancementOutput
  val src = state.sourceBitmap

  Surface(
    color = SlateSurface,
    shape = RoundedCornerShape(14.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = Modifier.fillMaxWidth().testTag("telemetry_summary_bar"),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      if (output == null) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          val dims = if (src != null) "${src.width}×${src.height} px" else "No image"
          Text(
            text = "SOURCE: $dims",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
          val faceText =
            when {
              state.isDetectingFaces -> "SCANNING FACES..."
              state.detectedFaces.isEmpty() -> "0 FACES DETECTED"
              state.detectedFaces.size == 1 -> "1 FACE DETECTED (ML KIT)"
              else -> "${state.detectedFaces.size} FACES DETECTED (ML KIT)"
            }
          Text(
            text = faceText,
            style = MaterialTheme.typography.labelSmall,
            color = if (state.detectedFaces.isNotEmpty()) OpticalCyan else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Text(
          text = "Select an enhancement mode below to compare Original vs Enhanced.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            color =
              if (output.engineType.isGenuineAi) OpticalCyanContainer else StudioAmberContainer,
            shape = RoundedCornerShape(6.dp),
          ) {
            Text(
              text = output.engineType.badgeText,
              style = MaterialTheme.typography.labelSmall,
              color = if (output.engineType.isGenuineAi) OpticalCyan else StudioAmber,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
          }

          Text(
            text =
              "${output.inputWidth}×${output.inputHeight} → ${output.outputWidth}×${output.outputHeight} px",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = output.methodDescription,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "${output.elapsedMs} ms • ${output.computeTarget}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        Text(
          text = output.transparencyNote,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun ModeSelectorStrip(
  activeMode: EnhancementMode,
  onSelectMode: (EnhancementMode) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    EnhancementMode.entries.forEach { mode ->
      val selected = mode == activeMode
      val icon: ImageVector =
        when (mode) {
          EnhancementMode.AI_FACE -> Icons.Rounded.FaceRetouchingNatural
          EnhancementMode.AI_HD -> Icons.Rounded.Hd
          EnhancementMode.BLUR_DETAIL -> Icons.Rounded.Deblur
          EnhancementMode.OLD_PHOTO -> Icons.Rounded.AutoFixHigh
          EnhancementMode.PORTRAIT -> Icons.Rounded.Portrait
        }

      Surface(
        color = if (selected) StudioAmber else SlateSurfaceElevated,
        shape = RoundedCornerShape(14.dp),
        border =
          BorderStroke(
            1.dp,
            if (selected) StudioAmber else MaterialTheme.colorScheme.outline,
          ),
        modifier =
          Modifier.minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onSelectMode(mode) }
            .testTag("mode_tab_${mode.name.lowercase()}"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = icon,
            contentDescription = mode.title,
            tint = if (selected) ObsidianCanvas else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = mode.shortLabel,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) ObsidianCanvas else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
          )
        }
      }
    }
  }
}

@Composable
private fun ActiveModePanel(
  state: NexoraUiState,
  onRunEnhancement: (Boolean) -> Unit,
  onUpdateUpscaleFactor: (Int) -> Unit,
  onUpdateDeblur: (Float, Float, Float) -> Unit,
  onUpdateOldPhoto: (Float, Float, Float, Float) -> Unit,
  onUpdatePortrait: (Float, Float, Float) -> Unit,
  onUpdateFaceClarity: (Float) -> Unit,
  onNavigateToModels: () -> Unit,
  onResetOriginal: () -> Unit,
) {
  val mode = state.activeMode
  val params = state.params
  val companionConnected = state.companionHealth is CompanionHealthState.Connected

  Surface(
    color = SlateSurface,
    shape = RoundedCornerShape(18.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Column {
        Text(
          text = mode.title,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = mode.subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      when (mode) {
        EnhancementMode.AI_FACE -> {
          val gfpganInstalled =
            state.modelRecords.any {
              it.spec == ModelId.GFPGAN_V14 && it.state is ModelInstallState.Installed
            }
          val companionReady =
            state.preferences.useCompanionServer &&
              (state.companionHealth as? CompanionHealthState.Connected)?.hasGfpgan == true
          val aiReady = gfpganInstalled || companionReady || (state.preferences.useCompanionServer && !companionConnected)

          ModelReadinessBanner(
            isReady = gfpganInstalled || companionReady,
            readyLabel =
              if (gfpganInstalled) "GFPGAN v1.4 ONNX ready on device"
              else "Local Python 3.12 Companion enabled",
            missingTitle = "GFPGAN Face Model Missing (${ModelId.GFPGAN_V14.fileName})",
            missingMessage =
              "Nexora never disguises basic filters as AI. Import gfpgan_v1.4.onnx or connect a local Python 3.12 engine in Models.",
            onSetupModels = onNavigateToModels,
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "ML Kit Faces Detected: ${state.detectedFaces.size}",
              style = MaterialTheme.typography.labelMedium,
              color = if (state.detectedFaces.isNotEmpty()) OpticalCyan else RoseAlert,
            )
            Text(
              text = "Natural identity & tone priority",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          if (gfpganInstalled || companionReady) {
            Button(
              onClick = { onRunEnhancement(false) },
              enabled = !state.isProcessing && state.sourceBitmap != null,
              colors = ButtonDefaults.buttonColors(containerColor = OpticalCyan, contentColor = ObsidianCanvas),
              modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("run_ai_face_btn"),
            ) {
              Text("Restore Faces with GFPGAN AI", fontWeight = FontWeight.Bold)
            }
          } else {
            StudioSlider(
              label = "Non-AI Face Clarity Preview",
              value = params.faceClarityStrength,
              onValueChange = onUpdateFaceClarity,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              OutlinedButton(
                onClick = onNavigateToModels,
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("setup_gfpgan_btn"),
              ) {
                Text("Setup GFPGAN", maxLines = 1)
              }
              FilledTonalButton(
                onClick = { onRunEnhancement(true) },
                enabled = !state.isProcessing && state.sourceBitmap != null,
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("run_non_ai_face_btn"),
              ) {
                Text("Non-AI Clarity", maxLines = 1)
              }
            }
          }

          DisclaimerNoticeRow(text = stringResource(R.string.identity_disclaimer))
        }

        EnhancementMode.AI_HD -> {
          val targetModel =
            if (params.upscaleFactor >= 4) ModelId.REALESRGAN_X4 else ModelId.REALESRGAN_X2
          val modelInstalled =
            state.modelRecords.any {
              it.spec == targetModel && it.state is ModelInstallState.Installed
            }
          val companionReady =
            state.preferences.useCompanionServer &&
              (state.companionHealth as? CompanionHealthState.Connected)?.hasRealEsrgan == true

          // Scale 2x / 4x selector
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            listOf(2, 4).forEach { factor ->
              val selected = params.upscaleFactor == factor
              Surface(
                color = if (selected) OpticalCyanContainer else SlateSurfaceElevated,
                shape = RoundedCornerShape(12.dp),
                border =
                  BorderStroke(
                    1.dp,
                    if (selected) OpticalCyan else MaterialTheme.colorScheme.outline,
                  ),
                modifier =
                  Modifier.weight(1f)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onUpdateUpscaleFactor(factor) }
                    .testTag("upscale_${factor}x_btn"),
              ) {
                Column(
                  modifier = Modifier.padding(12.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                  Text(
                    text = "${factor}× Upscale",
                    style = MaterialTheme.typography.titleSmall,
                    color = if (selected) OpticalCyan else MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = if (factor == 2) "Balanced Detail" else "Max Print Resolution",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }

          ModelReadinessBanner(
            isReady = modelInstalled || companionReady,
            readyLabel =
              if (modelInstalled) "${targetModel.displayName} ready (Tiled ONNX)"
              else "Local Python 3.12 Real-ESRGAN ready",
            missingTitle = "Real-ESRGAN ${params.upscaleFactor}× Weights Missing (${targetModel.fileName})",
            missingMessage =
              "AI super-resolution synthesizes fine textures using neural priors, whereas conventional resizing only interpolates existing pixels.",
            onSetupModels = onNavigateToModels,
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            if (modelInstalled || companionReady) {
              Button(
                onClick = { onRunEnhancement(false) },
                enabled = !state.isProcessing && state.sourceBitmap != null,
                colors = ButtonDefaults.buttonColors(containerColor = OpticalCyan, contentColor = ObsidianCanvas),
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("run_ai_hd_btn"),
              ) {
                Text("AI ${params.upscaleFactor}× Super-Res", fontWeight = FontWeight.Bold, maxLines = 1)
              }
            } else {
              OutlinedButton(
                onClick = onNavigateToModels,
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("setup_esrgan_btn"),
              ) {
                Text("Setup AI Model", maxLines = 1)
              }
            }

            FilledTonalButton(
              onClick = { onRunEnhancement(true) },
              enabled = !state.isProcessing && state.sourceBitmap != null,
              modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("run_conventional_resize_btn"),
            ) {
              Text("${params.upscaleFactor}× Lanczos Resize", maxLines = 1)
            }
          }
        }

        EnhancementMode.BLUR_DETAIL -> {
          StudioSlider(
            label = "Moderate Deblur",
            value = params.deblurStrength,
            onValueChange = { v -> onUpdateDeblur(v, params.sharpenAmount, params.textureThreshold) },
          )
          StudioSlider(
            label = "Controlled Sharpening",
            value = params.sharpenAmount,
            onValueChange = { v -> onUpdateDeblur(params.deblurStrength, v, params.textureThreshold) },
          )
          StudioSlider(
            label = "Texture Protection (Anti-Halo)",
            value = params.textureThreshold,
            onValueChange = { v -> onUpdateDeblur(params.deblurStrength, params.sharpenAmount, v) },
          )
          Button(
            onClick = { onRunEnhancement(false) },
            enabled = !state.isProcessing && state.sourceBitmap != null,
            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("run_deblur_btn"),
          ) {
            Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Enhance Blur & Detail", fontWeight = FontWeight.Bold)
          }
        }

        EnhancementMode.OLD_PHOTO -> {
          StudioSlider(
            label = "Fade & Contrast Recovery",
            value = params.fadeRecovery,
            onValueChange = { v ->
              onUpdateOldPhoto(v, params.scratchRepair, params.denoiseLevel, params.colorRestore)
            },
          )
          StudioSlider(
            label = "Scratch & Dust Repair",
            value = params.scratchRepair,
            onValueChange = { v ->
              onUpdateOldPhoto(params.fadeRecovery, v, params.denoiseLevel, params.colorRestore)
            },
          )
          StudioSlider(
            label = "Grain Noise Reduction",
            value = params.denoiseLevel,
            onValueChange = { v ->
              onUpdateOldPhoto(params.fadeRecovery, params.scratchRepair, v, params.colorRestore)
            },
          )
          StudioSlider(
            label = "Aging Cast Neutralization",
            value = params.colorRestore,
            onValueChange = { v ->
              onUpdateOldPhoto(params.fadeRecovery, params.scratchRepair, params.denoiseLevel, v)
            },
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            if (state.enhancementOutput != null) {
              OutlinedButton(
                onClick = onResetOriginal,
                modifier = Modifier.weight(0.42f).minimumInteractiveComponentSize().testTag("keep_original_btn"),
              ) {
                Text("Original", maxLines = 1)
              }
            }
            Button(
              onClick = { onRunEnhancement(false) },
              enabled = !state.isProcessing && state.sourceBitmap != null,
              modifier = Modifier.weight(0.58f).minimumInteractiveComponentSize().testTag("run_restore_btn"),
            ) {
              Text("Restore Archival Photo", fontWeight = FontWeight.Bold, maxLines = 1)
            }
          }
        }

        EnhancementMode.PORTRAIT -> {
          StudioSlider(
            label = "Facial Lighting Fill",
            value = params.portraitLighting,
            onValueChange = { v ->
              onUpdatePortrait(v, params.skinTexturePreserve, params.eyeClarity)
            },
          )
          StudioSlider(
            label = "Natural Skin Texture Preserve",
            value = params.skinTexturePreserve,
            onValueChange = { v ->
              onUpdatePortrait(params.portraitLighting, v, params.eyeClarity)
            },
          )
          StudioSlider(
            label = "Eye & Lash Micro-Clarity",
            value = params.eyeClarity,
            onValueChange = { v ->
              onUpdatePortrait(params.portraitLighting, params.skinTexturePreserve, v)
            },
          )
          Button(
            onClick = { onRunEnhancement(false) },
            enabled = !state.isProcessing && state.sourceBitmap != null,
            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("run_portrait_btn"),
          ) {
            Text("Enhance Portrait Naturally", fontWeight = FontWeight.Bold)
          }
          DisclaimerNoticeRow(
            text = "Frequency separation protects natural skin pores and avoids plastic smoothing or altering facial features."
          )
        }
      }
    }
  }
}

@Composable
private fun ModelReadinessBanner(
  isReady: Boolean,
  readyLabel: String,
  missingTitle: String,
  missingMessage: String,
  onSetupModels: () -> Unit,
) {
  Surface(
    color = if (isReady) EmeraldContainer else RoseContainer,
    shape = RoundedCornerShape(12.dp),
    border =
      BorderStroke(
        1.dp,
        if (isReady) EmeraldVerified.copy(alpha = 0.45f) else RoseAlert.copy(alpha = 0.45f),
      ),
    modifier =
      Modifier.fillMaxWidth().let {
        if (!isReady) it.clickable { onSetupModels() } else it
      },
  ) {
    Row(
      modifier = Modifier.padding(12.dp),
      verticalAlignment = Alignment.Top,
    ) {
      Icon(
        imageVector = if (isReady) Icons.Rounded.Info else Icons.Rounded.WarningAmber,
        contentDescription = null,
        tint = if (isReady) EmeraldVerified else RoseAlert,
        modifier = Modifier.size(18.dp).padding(top = 1.dp),
      )
      Spacer(modifier = Modifier.width(10.dp))
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = if (isReady) readyLabel else missingTitle,
          style = MaterialTheme.typography.labelMedium,
          color = if (isReady) EmeraldVerified else RoseAlert,
        )
        if (!isReady) {
          Text(
            text = missingMessage,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
private fun StudioSlider(
  label: String,
  value: Float,
  onValueChange: (Float) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = "${(value * 100).roundToInt()}%",
        style = MaterialTheme.typography.labelSmall,
        color = StudioAmber,
      )
    }
    Slider(
      value = value,
      onValueChange = onValueChange,
      colors =
        SliderDefaults.colors(
          thumbColor = StudioAmber,
          activeTrackColor = StudioAmber,
          inactiveTrackColor = SlateSurfaceElevated,
        ),
    )
  }
}

@Composable
private fun DisclaimerNoticeRow(text: String) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
    verticalAlignment = Alignment.Top,
  ) {
    Icon(
      imageVector = Icons.Rounded.Info,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.size(15.dp).padding(top = 2.dp),
    )
    Spacer(modifier = Modifier.width(6.dp))
    Text(
      text = text,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}
