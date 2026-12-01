package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.CompanionHealthState
import com.example.domain.ModelId
import com.example.domain.ModelInstallState
import com.example.domain.ModelRecord
import com.example.ui.NexoraUiState
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.RoseAlert
import com.example.ui.theme.RoseContainer
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceElevated
import com.example.ui.theme.StudioAmber

@Composable
fun ModelsScreen(
  state: NexoraUiState,
  onRefreshModels: () -> Unit,
  onImportModel: (ModelId, Uri) -> Unit,
  onDeleteModel: (ModelId) -> Unit,
  onToggleHardwareAccel: (Boolean) -> Unit,
  onToggleLowRamTiled: (Boolean) -> Unit,
  onToggleUseCompanion: (Boolean) -> Unit,
  onUpdateCompanionUrl: (String) -> Unit,
  onTestCompanion: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var pendingImportModel by remember { mutableStateOf<ModelId?>(null) }
  var urlDraft by remember(state.preferences.companionServerUrl) {
    mutableStateOf(state.preferences.companionServerUrl)
  }

  val onnxPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocument(),
      onResult = { uri ->
        val target = pendingImportModel
        pendingImportModel = null
        if (uri != null && target != null) {
          onImportModel(target, uri)
        }
      },
    )

  Column(
    modifier =
      modifier
        .fillMaxSize()
        .background(ObsidianCanvas)
        .verticalScroll(rememberScrollState())
        .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "AI Model Management",
          style = MaterialTheme.typography.headlineSmall,
          color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
          text = "Inspect on-device ONNX weights or link a free local Python 3.12 engine.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      IconButton(
        onClick = onRefreshModels,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("refresh_models_btn"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Refresh,
          contentDescription = "Rescan model weights",
          tint = StudioAmber,
        )
      }
    }

    // Transparency guarantee card
    Surface(
      color = SlateSurfaceElevated,
      shape = RoundedCornerShape(14.dp),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = "Strict AI Honesty Policy",
          style = MaterialTheme.typography.titleSmall,
          color = StudioAmber,
        )
        Text(
          text =
            "Nexora checks for genuine pretrained weights before enabling AI Face or AI HD modes. Missing weights are never masked behind basic sharpening or bicubic resizing. Blur & Detail, Old Photo Restoration, and Portrait Enhancement remain 100% functional offline using transparent DSP.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    // On-device ONNX Model Cards
    state.modelRecords.forEach { record ->
      ModelWeightCard(
        record = record,
        isImporting = state.importingModelId == record.spec,
        onImportClick = {
          pendingImportModel = record.spec
          onnxPickerLauncher.launch(arrayOf("*/*"))
        },
        onDeleteClick = { onDeleteModel(record.spec) },
      )
    }

    // Hardware & RAM Constraints Card
    Surface(
      color = SlateSurface,
      shape = RoundedCornerShape(16.dp),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.Memory,
            contentDescription = null,
            tint = OpticalCyan,
            modifier = Modifier.size(20.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "Compute & Memory Constraints",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }

        PreferenceSwitchRow(
          title = "Hardware Acceleration (NNAPI / GPU)",
          subtitle =
            "Use NPU/GPU delegate when supported; automatically falls back to CPU if unsupported.",
          checked = state.preferences.preferHardwareAcceleration,
          onCheckedChange = onToggleHardwareAccel,
          testTag = "switch_hw_accel",
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        PreferenceSwitchRow(
          title = "Low-RAM Tiled Execution (CPU Safe)",
          subtitle =
            "Caps working image edges & processes Real-ESRGAN in 128px tiles to prevent OOM on limited RAM.",
          checked = state.preferences.lowRamTiledMode,
          onCheckedChange = onToggleLowRamTiled,
          testTag = "switch_low_ram",
        )
      }
    }

    // Windows 10 / Python 3.12 Local Companion Engine Card
    Surface(
      color = SlateSurface,
      shape = RoundedCornerShape(16.dp),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.Computer,
            contentDescription = null,
            tint = StudioAmber,
            modifier = Modifier.size(20.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "Local Windows 10 / Python 3.12 Engine",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }

        Text(
          text =
            "Optional zero-cost LAN bridge: run GFPGAN & Real-ESRGAN on your Windows 10 PC (Python 3.12 CPU or DirectML/CUDA GPU) without any paid cloud API.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        OutlinedTextField(
          value = urlDraft,
          onValueChange = {
            urlDraft = it
            onUpdateCompanionUrl(it)
          },
          label = { Text("Companion LAN URL") },
          placeholder = { Text("http://192.168.1.100:8000") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("companion_url_input"),
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedButton(
            onClick = onTestCompanion,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("test_companion_btn"),
          ) {
            Text("Test /health")
          }

          when (val health = state.companionHealth) {
            CompanionHealthState.Idle -> {
              Text(
                text = "Not tested",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            CompanionHealthState.Checking -> {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            }
            is CompanionHealthState.Connected -> {
              Text(
                text =
                  "Connected (Py ${health.pythonVersion}, ${health.device}) • GFPGAN:${health.hasGfpgan} ESRGAN:${health.hasRealEsrgan}",
                style = MaterialTheme.typography.bodySmall,
                color = EmeraldVerified,
              )
            }
            is CompanionHealthState.Error -> {
              Text(
                text = health.message,
                style = MaterialTheme.typography.bodySmall,
                color = RoseAlert,
              )
            }
          }
        }

        PreferenceSwitchRow(
          title = "Route AI Face & AI HD to Companion",
          subtitle = "Used when on-device .onnx weights are not imported locally.",
          checked = state.preferences.useCompanionServer,
          onCheckedChange = onToggleUseCompanion,
          testTag = "switch_use_companion",
        )
      }
    }
  }
}

@Composable
private fun ModelWeightCard(
  record: ModelRecord,
  isImporting: Boolean,
  onImportClick: () -> Unit,
  onDeleteClick: () -> Unit,
) {
  val isInstalled = record.state is ModelInstallState.Installed
  val sizeLabel =
    when (val s = record.state) {
      is ModelInstallState.Installed -> "${String.format("%.1f", s.sizeBytes / (1024f * 1024f))} MB"
      ModelInstallState.Missing -> "Missing"
    }

  Surface(
    color = SlateSurface,
    shape = RoundedCornerShape(16.dp),
    border =
      BorderStroke(
        1.dp,
        if (isInstalled) EmeraldVerified.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline,
      ),
    modifier = Modifier.fillMaxWidth().testTag("model_card_${record.spec.name.lowercase()}"),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = record.spec.displayName,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = record.spec.fileName,
            style = MaterialTheme.typography.labelSmall,
            color = OpticalCyan,
          )
        }

        Surface(
          color = if (isInstalled) EmeraldContainer else RoseContainer,
          shape = RoundedCornerShape(8.dp),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector =
                if (isInstalled) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
              contentDescription = null,
              tint = if (isInstalled) EmeraldVerified else RoseAlert,
              modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = if (isInstalled) "INSTALLED ($sizeLabel)" else "MISSING",
              style = MaterialTheme.typography.labelSmall,
              color = if (isInstalled) EmeraldVerified else RoseAlert,
            )
          }
        }
      }

      Text(
        text = record.spec.purpose,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Text(
        text = "Tensor: ${record.spec.inputSpec} • ${record.spec.minRamHint}",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Text(
        text = "License: ${record.spec.license}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      if (!isInstalled) {
        Surface(
          color = SlateSurfaceElevated,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text =
              "Setup: Download or export ${record.spec.fileName} (Apache/BSD open weights), then tap Import .onnx below to verify & store it privately on device.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(10.dp),
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Button(
          onClick = onImportClick,
          enabled = !isImporting,
          colors = ButtonDefaults.buttonColors(containerColor = StudioAmber, contentColor = ObsidianCanvas),
          modifier =
            Modifier.weight(1f)
              .minimumInteractiveComponentSize()
              .testTag("import_${record.spec.name.lowercase()}_btn"),
        ) {
          if (isImporting) {
            CircularProgressIndicator(
              modifier = Modifier.size(16.dp),
              color = ObsidianCanvas,
              strokeWidth = 2.dp,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Validating ONNX...")
          } else {
            Icon(
              imageVector = Icons.Rounded.FileUpload,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (isInstalled) "Replace .onnx" else "Import .onnx", fontWeight = FontWeight.Bold)
          }
        }

        if (isInstalled) {
          OutlinedButton(
            onClick = onDeleteClick,
            modifier =
              Modifier.minimumInteractiveComponentSize()
                .testTag("delete_${record.spec.name.lowercase()}_btn"),
          ) {
            Icon(
              imageVector = Icons.Rounded.DeleteOutline,
              contentDescription = "Remove model",
              tint = RoseAlert,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun PreferenceSwitchRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  testTag: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      colors =
        SwitchDefaults.colors(
          checkedThumbColor = ObsidianCanvas,
          checkedTrackColor = StudioAmber,
        ),
      modifier = Modifier.testTag(testTag),
    )
  }
}
