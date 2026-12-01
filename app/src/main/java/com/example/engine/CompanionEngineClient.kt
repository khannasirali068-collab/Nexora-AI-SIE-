package com.example.engine

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.domain.CompanionHealthState
import com.example.domain.EnhancementMode
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/**
 * Optional client for the free, self-hosted Nexora Windows 10 / Python 3.12 local engine.
 * Requires zero paid APIs and runs entirely on the user's LAN hardware (CPU or GPU).
 */
class CompanionEngineClient {

  private val client =
    OkHttpClient.Builder()
      .connectTimeout(5, TimeUnit.SECONDS)
      .readTimeout(120, TimeUnit.SECONDS)
      .writeTimeout(30, TimeUnit.SECONDS)
      .build()

  suspend fun checkHealth(baseUrl: String): CompanionHealthState =
    withContext(Dispatchers.IO) {
      val cleanUrl = baseUrl.trim().trimEnd('/')
      if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
        return@withContext CompanionHealthState.Error("URL must start with http:// or https://")
      }
      try {
        val request = Request.Builder().url("$cleanUrl/health").get().build()
        client.newCall(request).execute().use { response ->
          if (!response.isSuccessful) {
            return@withContext CompanionHealthState.Error("HTTP ${response.code}: ${response.message}")
          }
          val bodyStr = response.body?.string().orEmpty()
          val json = JSONObject(bodyStr)
          CompanionHealthState.Connected(
            pythonVersion = json.optString("python", "3.12"),
            device = json.optString("device", "CPU"),
            hasGfpgan = json.optBoolean("gfpgan", false),
            hasRealEsrgan = json.optBoolean("realesrgan", false),
          )
        }
      } catch (e: Exception) {
        CompanionHealthState.Error(e.localizedMessage ?: "Connection refused")
      }
    }

  data class CompanionEnhanceResult(
    val bitmap: Bitmap,
    val method: String,
    val device: String,
  )

  suspend fun enhanceRemotely(
    baseUrl: String,
    bitmap: Bitmap,
    mode: EnhancementMode,
    scale: Int,
  ): CompanionEnhanceResult =
    withContext(Dispatchers.IO) {
      val cleanUrl = baseUrl.trim().trimEnd('/')
      val stream = ByteArrayOutputStream()
      bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
      val imageBytes = stream.toByteArray()

      val modeKey =
        when (mode) {
          EnhancementMode.AI_FACE -> "face"
          EnhancementMode.AI_HD -> "hd"
          EnhancementMode.BLUR_DETAIL -> "deblur"
          EnhancementMode.OLD_PHOTO -> "restore"
          EnhancementMode.PORTRAIT -> "portrait"
        }

      val multipart =
        MultipartBody.Builder()
          .setType(MultipartBody.FORM)
          .addFormDataPart(
            "image",
            "input.png",
            imageBytes.toRequestBody("image/png".toMediaType()),
          )
          .addFormDataPart("mode", modeKey)
          .addFormDataPart("scale", scale.toString())
          .build()

      val request = Request.Builder().url("$cleanUrl/enhance").post(multipart).build()
      client.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
          val msg = response.body?.string().orEmpty().ifBlank { response.message }
          throw IllegalStateException("Companion server error (${response.code}): $msg")
        }
        val bytes = response.body?.bytes() ?: throw IllegalStateException("Empty image response")
        val decoded =
          BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: throw IllegalStateException("Failed to decode enhanced PNG from companion server")

        val method = response.header("X-Nexora-Method") ?: "Python 3.12 Companion"
        val device = response.header("X-Nexora-Device") ?: "Local PC"
        CompanionEnhanceResult(bitmap = decoded, method = method, device = device)
      }
    }
}
