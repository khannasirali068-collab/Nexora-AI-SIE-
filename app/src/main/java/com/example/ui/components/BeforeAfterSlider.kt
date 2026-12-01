package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.DetectedFaceInfo
import com.example.domain.EnhancementOutput
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.StudioAmber
import kotlin.math.min
import kotlin.math.roundToInt

private class HorizontalSplitClipShape(private val fraction: Float, private val leftSide: Boolean) :
  Shape {
  override fun createOutline(
    size: Size,
    layoutDirection: LayoutDirection,
    density: Density,
  ): Outline {
    val splitX = (size.width * fraction).coerceIn(0f, size.width)
    val rect =
      if (leftSide) {
        Rect(0f, 0f, splitX, size.height)
      } else {
        Rect(splitX, 0f, size.width, size.height)
      }
    val path = Path().apply { addRect(rect) }
    return Outline.Generic(path)
  }
}

@Composable
fun BeforeAfterViewport(
  sourceBitmap: Bitmap?,
  enhancementOutput: EnhancementOutput?,
  detectedFaces: List<DetectedFaceInfo>,
  showFaceOverlay: Boolean,
  isProcessing: Boolean,
  processingStage: String,
  modifier: Modifier = Modifier,
) {
  var splitFraction by remember(enhancementOutput) { mutableFloatStateOf(0.5f) }
  var peekOriginal by remember { mutableStateOf(false) }

  BoxWithConstraints(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(18.dp))
        .background(ObsidianCanvas)
        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp)),
    contentAlignment = Alignment.Center,
  ) {
    val density = LocalDensity.current
    val maxWpx = with(density) { maxWidth.toPx() }
    val maxHpx = with(density) { maxHeight.toPx() }

    if (sourceBitmap == null) {
      Text(
        text = "Select a photo to begin",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    } else {
      val origImg = remember(sourceBitmap) { sourceBitmap.asImageBitmap() }
      val enhancedImg =
        remember(enhancementOutput?.enhancedBitmap) {
          enhancementOutput?.enhancedBitmap?.asImageBitmap()
        }

      // Compute exact aspect-fit box so original and 2x/4x upscaled images overlap identically
      val imgAspect = sourceBitmap.width.toFloat() / sourceBitmap.height.coerceAtLeast(1)
      val boxAspect = if (maxHpx > 0f) maxWpx / maxHpx else 1f
      val fittedWidthPx: Float
      val fittedHeightPx: Float
      if (imgAspect > boxAspect) {
        fittedWidthPx = maxWpx
        fittedHeightPx = maxWpx / imgAspect
      } else {
        fittedHeightPx = maxHpx
        fittedWidthPx = maxHpx * imgAspect
      }

      val fittedWidthDp = with(density) { fittedWidthPx.toDp() }
      val fittedHeightDp = with(density) { fittedHeightPx.toDp() }

      Box(
        modifier =
          Modifier.size(fittedWidthDp, fittedHeightDp)
            .testTag("comparison_viewport")
            .pointerInput(enhancementOutput != null) {
              if (enhancementOutput != null) {
                detectDragGestures { change, _ ->
                  change.consume()
                  val x = change.position.x
                  if (size.width > 0) {
                    splitFraction = (x / size.width.toFloat()).coerceIn(0.04f, 0.96f)
                  }
                }
              }
            }
      ) {
        // Base layer: Original photo (or full peek)
        Image(
          bitmap = origImg,
          contentDescription = "Original photo",
          contentScale = ContentScale.FillBounds,
          modifier = Modifier.fillMaxSize(),
        )

        // Right clipped layer: Enhanced photo
        if (enhancedImg != null && !peekOriginal) {
          Image(
            bitmap = enhancedImg,
            contentDescription = "Enhanced photo",
            contentScale = ContentScale.FillBounds,
            modifier =
              Modifier.fillMaxSize()
                .clip(HorizontalSplitClipShape(splitFraction, leftSide = false)),
          )
        }

        // Optional ML Kit face detection reticle overlay
        if (showFaceOverlay && detectedFaces.isNotEmpty() && !isProcessing) {
          val scaleX = fittedWidthPx / sourceBitmap.width.coerceAtLeast(1)
          val scaleY = fittedHeightPx / sourceBitmap.height.coerceAtLeast(1)
          Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeW = 1.75.dp.toPx()
            val cornerLen = 10.dp.toPx()
            detectedFaces.forEach { face ->
              val l = face.bounds.left * scaleX
              val t = face.bounds.top * scaleY
              val r = face.bounds.right * scaleX
              val b = face.bounds.bottom * scaleY
              val cLen = min(cornerLen, (r - l) * 0.25f)

              // Subtle dashed/translucent box
              drawRect(
                color = OpticalCyan.copy(alpha = 0.28f),
                topLeft = Offset(l, t),
                size = Size(r - l, b - t),
                style = Stroke(width = 1.dp.toPx()),
              )

              // Precision studio corner brackets
              val bracketColor = OpticalCyan
              // Top-left
              drawLine(bracketColor, Offset(l, t), Offset(l + cLen, t), strokeW)
              drawLine(bracketColor, Offset(l, t), Offset(l, t + cLen), strokeW)
              // Top-right
              drawLine(bracketColor, Offset(r, t), Offset(r - cLen, t), strokeW)
              drawLine(bracketColor, Offset(r, t), Offset(r, t + cLen), strokeW)
              // Bottom-left
              drawLine(bracketColor, Offset(l, b), Offset(l + cLen, b), strokeW)
              drawLine(bracketColor, Offset(l, b), Offset(l, b - cLen), strokeW)
              // Bottom-right
              drawLine(bracketColor, Offset(r, b), Offset(r - cLen, b), strokeW)
              drawLine(bracketColor, Offset(r, b), Offset(r, b - cLen), strokeW)
            }
          }
        }

        // Split divider line and handle
        if (enhancedImg != null && !peekOriginal) {
          val dividerX = (fittedWidthPx * splitFraction).roundToInt()
          Box(
            modifier =
              Modifier.offset { IntOffset(dividerX - 1, 0) }
                .width(2.dp)
                .height(fittedHeightDp)
                .background(Color.White.copy(alpha = 0.92f))
          )

          Box(
            modifier =
              Modifier.offset {
                  val handleHalfPx = with(density) { 18.dp.roundToPx() }
                  IntOffset(
                    x = (dividerX - handleHalfPx).coerceIn(0, (fittedWidthPx - handleHalfPx * 2).toInt().coerceAtLeast(0)),
                    y = (fittedHeightPx * 0.5f - handleHalfPx).roundToInt(),
                  )
                }
                .size(36.dp)
                .clip(CircleShape)
                .background(StudioAmber)
                .border(2.dp, Color.White, CircleShape),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.CompareArrows,
              contentDescription = "Drag comparison slider",
              tint = ObsidianCanvas,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }

      // Corner Badges: ORIGINAL / ENHANCED + Peek button
      if (enhancementOutput != null) {
        Row(
          modifier =
            Modifier.align(Alignment.TopStart)
              .fillMaxWidth()
              .padding(10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            color = ObsidianCanvas.copy(alpha = 0.78f),
            shape = RoundedCornerShape(6.dp),
          ) {
            Text(
              text = if (peekOriginal) "PEEKING ORIGINAL" else stringResource(R.string.label_before),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }

          if (!peekOriginal) {
            Surface(
              color =
                if (enhancementOutput.engineType.isGenuineAi) {
                  OpticalCyan.copy(alpha = 0.22f)
                } else {
                  StudioAmber.copy(alpha = 0.22f)
                },
              shape = RoundedCornerShape(6.dp),
            ) {
              Text(
                text = stringResource(R.string.label_after),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color =
                  if (enhancementOutput.engineType.isGenuineAi) OpticalCyan else StudioAmber,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              )
            }
          }
        }

        // Hold-to-peek original button in bottom-right
        Surface(
          color = ObsidianCanvas.copy(alpha = 0.84f),
          shape = RoundedCornerShape(20.dp),
          modifier =
            Modifier.align(Alignment.BottomEnd)
              .padding(10.dp)
              .testTag("peek_original_button")
              .pointerInput(Unit) {
                detectTapGestures(
                  onPress = {
                    peekOriginal = true
                    tryAwaitRelease()
                    peekOriginal = false
                  }
                )
              },
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Rounded.Visibility,
              contentDescription = "Hold to view original",
              tint = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
              text = "Hold Original",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }
    }

    // Processing scrim overlay
    AnimatedVisibility(
      visible = isProcessing,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.matchParentSize(),
    ) {
      Box(
        modifier = Modifier.fillMaxSize().background(ObsidianCanvas.copy(alpha = 0.78f)),
        contentAlignment = Alignment.Center,
      ) {
        Surface(
          color = SlateSurface,
          shape = RoundedCornerShape(16.dp),
          tonalElevation = 4.dp,
          modifier = Modifier.padding(24.dp),
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            CircularProgressIndicator(
              color = StudioAmber,
              strokeWidth = 3.dp,
              modifier = Modifier.size(34.dp),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
              text = processingStage.ifBlank { "Processing..." },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }
    }
  }
}
