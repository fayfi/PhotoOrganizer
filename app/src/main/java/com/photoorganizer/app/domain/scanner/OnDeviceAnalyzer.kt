package com.photoorganizer.app.domain.scanner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.photoorganizer.app.domain.dedup.SimilarityGrouper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.security.MessageDigest

data class LocalAnalysisResult(
    val ocrText: String,
    val imageLabels: List<String>,
    val hasCameraExif: Boolean,
    val md5Hash: String?,
    val dHash: Long?
)

/**
 * Offline on-device analyzer (0 token):
 * - Google ML Kit Chinese Text Recognition (OCR)
 * - Google ML Kit Image Labeling
 * - ExifInterface camera detection
 * - MD5 exact hash + 64-bit dHash perceptual hash
 */
class OnDeviceAnalyzer(private val context: Context) {

    private val textRecognizer by lazy {
        TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
    }

    private val imageLabeler by lazy {
        ImageLabeling.getClient(
            ImageLabelerOptions.Builder()
                .setConfidenceThreshold(0.55f)
                .build()
        )
    }

    suspend fun analyze(filePath: String, contentUri: String): LocalAnalysisResult = withContext(Dispatchers.Default) {
        val md5 = computeMd5(filePath, contentUri)
        val hasCameraExif = detectCameraExif(filePath, contentUri)
        val bitmap = decodeScaledBitmap(filePath, contentUri, maxDimension = 1280)

        if (bitmap == null) {
            return@withContext LocalAnalysisResult(
                ocrText = "",
                imageLabels = emptyList(),
                hasCameraExif = hasCameraExif,
                md5Hash = md5,
                dHash = null
            )
        }

        try {
            val dHash = computeDHash(bitmap)
            val inputImage = InputImage.fromBitmap(bitmap, 0)

            val ocrText = runCatching {
                textRecognizer.process(inputImage).await().text.trim()
            }.getOrDefault("")

            val labels = runCatching {
                imageLabeler.process(inputImage).await()
                    .sortedByDescending { it.confidence }
                    .take(8)
                    .map { it.text }
            }.getOrDefault(emptyList())

            LocalAnalysisResult(
                ocrText = ocrText,
                imageLabels = labels,
                hasCameraExif = hasCameraExif,
                md5Hash = md5,
                dHash = dHash
            )
        } finally {
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }

    private fun computeDHash(source: Bitmap): Long {
        val scaled = Bitmap.createScaledBitmap(source, 9, 8, true)
        return try {
            val pixels9x8 = IntArray(72)
            var idx = 0
            for (y in 0 until 8) {
                for (x in 0 until 9) {
                    val px = scaled.getPixel(x, y)
                    val r = Color.red(px)
                    val g = Color.green(px)
                    val b = Color.blue(px)
                    pixels9x8[idx++] = (0.299 * r + 0.587 * g + 0.114 * b).toInt()
                }
            }
            SimilarityGrouper.computeDHashFromGrayscale9x8(pixels9x8)
        } finally {
            if (scaled !== source && !scaled.isRecycled) {
                scaled.recycle()
            }
        }
    }

    private fun computeMd5(filePath: String, contentUri: String): String? {
        return runCatching {
            val digest = MessageDigest.getInstance("MD5")
            val buffer = ByteArray(16 * 1024)
            openStream(filePath, contentUri)?.use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                }
            } ?: return null
            digest.digest().joinToString("") { "%02x".format(it) }
        }.getOrNull()
    }

    private fun detectCameraExif(filePath: String, contentUri: String): Boolean {
        return runCatching {
            openStream(filePath, contentUri)?.use { stream ->
                val exif = ExifInterface(stream)
                val make = exif.getAttribute(ExifInterface.TAG_MAKE)
                val model = exif.getAttribute(ExifInterface.TAG_MODEL)
                val exposure = exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME)
                !make.isNullOrBlank() || !model.isNullOrBlank() || !exposure.isNullOrBlank()
            } ?: false
        }.getOrDefault(false)
    }

    private fun decodeScaledBitmap(filePath: String, contentUri: String, maxDimension: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openStream(filePath, contentUri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sample = 1
            while (bounds.outWidth / (sample * 2) >= maxDimension || bounds.outHeight / (sample * 2) >= maxDimension) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            openStream(filePath, contentUri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        }.getOrNull()
    }

    private fun openStream(filePath: String, contentUri: String): InputStream? {
        val file = File(filePath)
        if (file.exists() && file.canRead()) {
            return runCatching { file.inputStream() }.getOrNull()
        }
        if (contentUri.isNotBlank()) {
            return runCatching { context.contentResolver.openInputStream(Uri.parse(contentUri)) }.getOrNull()
        }
        return null
    }
}
