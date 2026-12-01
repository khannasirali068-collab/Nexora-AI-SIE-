package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import androidx.test.core.app.ApplicationProvider
import com.example.data.ModelRepository
import com.example.domain.DetectedFaceInfo
import com.example.domain.EnhancementParams
import com.example.domain.ModelInstallState
import com.example.engine.ComputationalImageProcessor
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `app name matches Nexora branding`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Nexora", appName)
  }

  @Test
  fun `model repository accurately reports missing weights by default`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = ModelRepository(context)
    val models = repo.inspectModels()
    assertEquals(3, models.size)
    assertTrue(models.all { it.state is ModelInstallState.Missing })
  }

  @Test
  fun `conventional lanczos upscaler scales 2x and 4x accurately`() = runTest {
    val processor = ComputationalImageProcessor()
    val src = Bitmap.createBitmap(24, 18, Bitmap.Config.ARGB_8888)
    src.eraseColor(Color.rgb(90, 130, 180))

    val up2x = processor.conventionalLanczosUpscale(src, scale = 2, lowRamMode = true) {}
    assertEquals(48, up2x.width)
    assertEquals(36, up2x.height)

    val up4x = processor.conventionalLanczosUpscale(src, scale = 4, lowRamMode = true) {}
    assertEquals(96, up4x.width)
    assertEquals(72, up4x.height)
  }

  @Test
  fun `old photo restoration stretches faded dynamic range and repairs outlier pixel`() = runTest {
    val processor = ComputationalImageProcessor()
    val src = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
    for (y in 0 until 16) {
      for (x in 0 until 16) {
        val v = 95 + ((x + y) % 30)
        src.setPixel(x, y, Color.rgb(v, v, v - 10))
      }
    }
    // Simulate a bright white scratch speck in the center
    src.setPixel(8, 8, Color.WHITE)

    val restored = processor.restoreOldPhoto(src, EnhancementParams()) {}
    assertEquals(16, restored.width)
    assertEquals(16, restored.height)
    val centerRed = Color.red(restored.getPixel(8, 8))
    assertTrue("Scratch outlier should be suppressed", centerRed < 245)
  }

  @Test
  fun `blur detail and portrait enhancement preserve dimensions`() = runTest {
    val processor = ComputationalImageProcessor()
    val src = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
    src.eraseColor(Color.rgb(120, 100, 90))
    val face =
      DetectedFaceInfo(
        id = 1,
        bounds = RectF(6f, 6f, 26f, 26f),
        leftEye = null,
        rightEye = null,
        noseBase = null,
        mouthLeft = null,
        mouthRight = null,
        yawAngle = 0f,
        rollAngle = 0f,
      )

    val deblurred = processor.enhanceBlurAndDetail(src, EnhancementParams()) {}
    val portrait = processor.enhancePortrait(src, listOf(face), EnhancementParams()) {}

    assertEquals(32, deblurred.width)
    assertEquals(32, portrait.width)
  }
}
