package com.example.data

import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.net.Uri
import com.example.domain.ModelId
import com.example.domain.ModelInstallState
import com.example.domain.ModelRecord
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ModelRepository(private val context: Context) {

  private val modelsDir: File
    get() = File(context.filesDir, "models").apply { if (!exists()) mkdirs() }

  fun inspectModels(): List<ModelRecord> =
    ModelId.entries.map { spec ->
      val file = File(modelsDir, spec.fileName)
      val state =
        if (file.exists() && file.length() > 1024L) {
          ModelInstallState.Installed(sizeBytes = file.length(), absolutePath = file.absolutePath)
        } else {
          ModelInstallState.Missing
        }
      ModelRecord(spec = spec, state = state)
    }

  fun getModelPathIfInstalled(modelId: ModelId): String? {
    val file = File(modelsDir, modelId.fileName)
    return if (file.exists() && file.length() > 1024L) file.absolutePath else null
  }

  suspend fun importModelFromUri(modelId: ModelId, uri: Uri): Result<ModelRecord> =
    withContext(Dispatchers.IO) {
      val destFile = File(modelsDir, modelId.fileName)
      val tempFile = File(modelsDir, "${modelId.fileName}.tmp")
      try {
        context.contentResolver.openInputStream(uri)?.use { input ->
          tempFile.outputStream().use { output -> input.copyTo(output) }
        } ?: return@withContext Result.failure(IllegalStateException("Unable to open selected file"))

        if (tempFile.length() < 1024L) {
          tempFile.delete()
          return@withContext Result.failure(
            IllegalArgumentException("File is too small to be a valid ONNX model weight file")
          )
        }

        // Validate ONNX structure without executing anything untrusted
        val env = OrtEnvironment.getEnvironment()
        val opts = OrtSession.SessionOptions()
        opts.setIntraOpNumThreads(1)
        val session = env.createSession(tempFile.absolutePath, opts)
        val hasInputs = session.inputNames.isNotEmpty()
        val hasOutputs = session.outputNames.isNotEmpty()
        session.close()

        if (!hasInputs || !hasOutputs) {
          tempFile.delete()
          return@withContext Result.failure(
            IllegalArgumentException("ONNX graph has missing input or output tensors")
          )
        }

        if (destFile.exists()) destFile.delete()
        if (!tempFile.renameTo(destFile)) {
          tempFile.copyTo(destFile, overwrite = true)
          tempFile.delete()
        }

        Result.success(
          ModelRecord(
            spec = modelId,
            state = ModelInstallState.Installed(destFile.length(), destFile.absolutePath),
          )
        )
      } catch (t: Throwable) {
        tempFile.delete()
        Result.failure(
          IllegalArgumentException(
            "Invalid ONNX file for ${modelId.displayName}: ${t.localizedMessage ?: "parse error"}"
          )
        )
      }
    }

  suspend fun deleteModel(modelId: ModelId): List<ModelRecord> =
    withContext(Dispatchers.IO) {
      val file = File(modelsDir, modelId.fileName)
      if (file.exists()) file.delete()
      inspectModels()
    }
}
