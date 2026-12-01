package com.example.engine

import android.graphics.Bitmap
import android.graphics.RectF
import com.example.domain.DetectedFaceInfo
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class FaceDetectorService {
  private val options =
    FaceDetectorOptions.Builder()
      .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
      .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
      .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_NONE)
      .setMinFaceSize(0.06f)
      .build()

  private val detector by lazy { FaceDetection.getClient(options) }

  suspend fun detectFaces(bitmap: Bitmap): List<DetectedFaceInfo> =
    suspendCancellableCoroutine { cont ->
      val image = InputImage.fromBitmap(bitmap, 0)
      detector
        .process(image)
        .addOnSuccessListener { faces ->
          val w = bitmap.width.toFloat().coerceAtLeast(1f)
          val h = bitmap.height.toFloat().coerceAtLeast(1f)
          val mapped =
            faces.mapIndexed { index, face ->
              val box = face.boundingBox
              val clampedRect =
                RectF(
                  box.left.toFloat().coerceIn(0f, w),
                  box.top.toFloat().coerceIn(0f, h),
                  box.right.toFloat().coerceIn(0f, w),
                  box.bottom.toFloat().coerceIn(0f, h),
                )
              DetectedFaceInfo(
                id = face.trackingId ?: index,
                bounds = clampedRect,
                leftEye = face.getLandmark(FaceLandmark.LEFT_EYE)?.position,
                rightEye = face.getLandmark(FaceLandmark.RIGHT_EYE)?.position,
                noseBase = face.getLandmark(FaceLandmark.NOSE_BASE)?.position,
                mouthLeft = face.getLandmark(FaceLandmark.MOUTH_LEFT)?.position,
                mouthRight = face.getLandmark(FaceLandmark.MOUTH_RIGHT)?.position,
                yawAngle = face.headEulerAngleY,
                rollAngle = face.headEulerAngleZ,
              )
            }
          if (cont.isActive) cont.resume(mapped)
        }
        .addOnFailureListener { e ->
          if (cont.isActive) cont.resumeWithException(e)
        }
    }
}
