package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Hardware
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceElevated
import com.example.ui.theme.StudioAmber

private const val WINDOWS_PYTHON_SETUP_SNIPPET =
  """# Windows 10 + Python 3.12 Local Nexora Companion (Zero Paid APIs)
python -m venv nexora_env
nexora_env\Scripts\activate
pip install fastapi uvicorn python-multipart pillow numpy onnxruntime
# Optional GPU on Windows 10 (AMD/Intel/NVIDIA): pip install onnxruntime-directml
# Optional PyTorch models: pip install gfpgan realesrgan basicsr
uvicorn nexora_server:app --host 0.0.0.0 --port 8000"""

@Composable
fun SpecsScreen(
  onCopiedSnippet: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val clipboard = LocalClipboardManager.current

  Column(
    modifier =
      modifier
        .fillMaxSize()
        .background(ObsidianCanvas)
        .verticalScroll(rememberScrollState())
        .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Column {
      Text(
        text = "Capabilities, Licensing & Specs",
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onBackground,
      )
      Text(
        text = "Transparent architecture across Android on-device & Windows 10 / Python 3.12.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    SpecSectionCard(
      icon = Icons.Rounded.VerifiedUser,
      title = "Transparent AI vs Computational DSP",
      tint = OpticalCyan,
    ) {
      SpecBullet(
        "AI Face Enhancement",
        "Uses Google ML Kit for real face detection and GFPGAN v1.4 (.onnx or local Python 3.12) when installed. Preserves natural identity, shape, skin tone, and expression where possible, and never claims exact identity preservation.",
      )
      SpecBullet(
        "AI HD Enhancement (2× / 4×)",
        "Uses Real-ESRGAN (x2plus / x4plus) for neural super-resolution when installed. Conventional 2× / 4× Lanczos-3 resizing is kept strictly separate and labeled Non-AI.",
      )
      SpecBullet(
        "Blur & Detail, Old Photo, Portrait",
        "Always available offline without external model weights via deconvolution residuals, percentile fade recovery, scratch outlier medians, bilateral denoising, and face-aware frequency separation.",
      )
    }

    SpecSectionCard(
      icon = Icons.Rounded.Terminal,
      title = "Windows 10 & Python 3.12 Setup",
      tint = StudioAmber,
    ) {
      Text(
        text =
          "Run a local zero-cost Nexora companion on Windows 10 with Python 3.12 (CPU-only supported; optional DirectML/CUDA GPU acceleration). No paid cloud API keys are ever required.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Surface(
        color = SlateSurfaceElevated,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = WINDOWS_PYTHON_SETUP_SNIPPET,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.padding(12.dp),
        )
      }

      FilledTonalButton(
        onClick = {
          clipboard.setText(AnnotatedString(WINDOWS_PYTHON_SETUP_SNIPPET))
          onCopiedSnippet("Copied Python 3.12 setup commands")
        },
        modifier = Modifier.minimumInteractiveComponentSize().testTag("copy_python_setup_btn"),
      ) {
        Icon(
          imageVector = Icons.Rounded.ContentCopy,
          contentDescription = null,
          modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text("Copy Windows 10 / Python 3.12 Setup")
      }
    }

    SpecSectionCard(
      icon = Icons.Rounded.Hardware,
      title = "Hardware & Limited-RAM Guidelines",
      tint = OpticalCyan,
    ) {
      SpecBullet(
        "CPU-Only & Limited RAM",
        "Android ONNX inference runs with 128px tiled cropping in Low-RAM mode; Windows 10 CPU-only mode executes in <4 GB RAM with tiled Real-ESRGAN.",
      )
      SpecBullet(
        "Optional GPU Acceleration",
        "Android uses NNAPI delegate when supported; Windows 10 supports DirectML (AMD/Intel/NVIDIA) or CUDA 12.x with automatic CPU fallback.",
      )
      SpecBullet(
        "Zero Paid APIs & Zero Broad Storage Permissions",
        "Uses Android Photo Picker (PickVisualMedia) and internal ONNX storage—no cloud subscriptions or broad media permissions.",
      )
    }

    SpecSectionCard(
      icon = Icons.Rounded.Gavel,
      title = "Open Model Licensing",
      tint = StudioAmber,
    ) {
      SpecBullet(
        "GFPGAN v1.4",
        "Apache-2.0 License (TencentARC). Used for blind face restoration; weights supplied separately by user.",
      )
      SpecBullet(
        "Real-ESRGAN (x2plus / x4plus)",
        "BSD-3-Clause License (xinntao). Used for 2× and 4× super-resolution; weights supplied separately by user.",
      )
      SpecBullet(
        "ONNX Runtime & ML Kit",
        "ONNX Runtime (MIT License) for cross-platform inference; Google ML Kit Face Detection (on-device bundled/Play Services) for facial bounding boxes & landmarks.",
      )
    }
  }
}

@Composable
private fun SpecSectionCard(
  icon: ImageVector,
  title: String,
  tint: androidx.compose.ui.graphics.Color,
  content: @Composable () -> Unit,
) {
  Surface(
    color = SlateSurface,
    shape = RoundedCornerShape(16.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      content()
    }
  }
}

@Composable
private fun SpecBullet(title: String, body: String) {
  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleSmall,
      color = MaterialTheme.colorScheme.onSurface,
    )
    Text(
      text = body,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}
