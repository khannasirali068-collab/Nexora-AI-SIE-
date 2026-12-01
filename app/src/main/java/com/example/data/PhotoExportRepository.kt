package com.example.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.R
import com.example.domain.SamplePhoto
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class PhotoExportRepository(private val context: Context) {

  suspend fun loadSampleBitmap(sample: SamplePhoto, maxDimension: Int = 1080): Bitmap =
    withContext(Dispatchers.IO) {
      val resId =
        when (sample) {
          SamplePhoto.PORTRAIT -> R.drawable.img_sample_portrait
          SamplePhoto.VINTAGE -> R.drawable.img_sample_vintage
          SamplePhoto.CITYSCAPE -> R.drawable.img_sample_cityscape
        }
      val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      BitmapFactory.decodeResource(context.resources, resId, opts)
      val sampleSize = calculateInSampleSize(opts.outWidth, opts.outHeight, maxDimension)
      val decodeOpts =
        BitmapFactory.Options().apply {
          inSampleSize = sampleSize
          inPreferredConfig = Bitmap.Config.ARGB_8888
        }
      val decoded = BitmapFactory.decodeResource(context.resources, resId, decodeOpts)
      scaleDownIfNeeded(decoded, maxDimension)
    }

  suspend fun loadBitmapFromUri(uri: Uri, maxDimension: Int = 1080): Bitmap =
    withContext(Dispatchers.IO) {
      val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, boundsOpts)
      } ?: throw IllegalStateException("Could not read selected image")

      val sampleSize = calculateInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, maxDimension)
      val decodeOpts =
        BitmapFactory.Options().apply {
          inSampleSize = sampleSize
          inPreferredConfig = Bitmap.Config.ARGB_8888
        }
      val decoded =
        context.contentResolver.openInputStream(uri)?.use { stream ->
          BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: throw IllegalStateException("Could not decode selected image")

      scaleDownIfNeeded(decoded, maxDimension)
    }

  suspend fun saveToGallery(bitmap: Bitmap, modeTag: String): Result<String> =
    withContext(Dispatchers.IO) {
      try {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val filename = "Nexora_${modeTag}_$timestamp.png"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          val values =
            ContentValues().apply {
              put(MediaStore.Images.Media.DISPLAY_NAME, filename)
              put(MediaStore.Images.Media.MIME_TYPE, "image/png")
              put(
                MediaStore.Images.Media.RELATIVE_PATH,
                "${Environment.DIRECTORY_PICTURES}/Nexora",
              )
              put(MediaStore.Images.Media.IS_PENDING, 1)
            }
          val uri =
            context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
              ?: return@withContext Result.failure(IllegalStateException("MediaStore insert failed"))

          context.contentResolver.openOutputStream(uri)?.use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
          }
          values.clear()
          values.put(MediaStore.Images.Media.IS_PENDING, 0)
          context.contentResolver.update(uri, values, null, null)
          Result.success("Saved to Pictures/Nexora/$filename")
        } else {
          // Pre-Q fallback into app-specific Pictures directory (zero storage permission required)
          val dir =
            File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "Nexora").apply {
              if (!exists()) mkdirs()
            }
          val file = File(dir, filename)
          file.outputStream().use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
          Result.success("Saved to ${file.name}")
        }
      } catch (t: Throwable) {
        Result.failure(t)
      }
    }

  suspend fun createShareUri(bitmap: Bitmap): Result<Uri> =
    withContext(Dispatchers.IO) {
      try {
        val exportDir = File(context.cacheDir, "exports").apply { if (!exists()) mkdirs() }
        val file = File(exportDir, "nexora_enhanced_${System.currentTimeMillis()}.png")
        file.outputStream().use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
        val uri =
          FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        Result.success(uri)
      } catch (t: Throwable) {
        Result.failure(t)
      }
    }

  private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
    var inSample = 1
    val largest = max(width, height)
    while (largest / inSample > maxDim * 2) {
      inSample *= 2
    }
    return inSample
  }

  private fun scaleDownIfNeeded(bitmap: Bitmap, maxDimension: Int): Bitmap {
    val maxSide = max(bitmap.width, bitmap.height)
    if (maxSide <= maxDimension) {
      return if (bitmap.config == Bitmap.Config.ARGB_8888) bitmap else bitmap.copy(Bitmap.Config.ARGB_8888, false)
    }
    val ratio = maxDimension.toFloat() / maxSide
    val newW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
    val newH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
    val matrix = Matrix().apply { postScale(ratio, ratio) }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
  }
}
