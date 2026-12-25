package com.photoorganizer.app.domain.scanner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.photoorganizer.app.domain.classifier.LabeledTag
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
    val labeledTags: List<LabeledTag> = emptyList(),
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

    suspend fun analyze(
        filePath: String,
        contentUri: String,
        precomputedMd5: String? = null
    ): LocalAnalysisResult = withContext(Dispatchers.Default) {
        val md5 = precomputedMd5 ?: computeMd5(filePath, contentUri)
        val exifInfo = readExifInfo(filePath, contentUri)
        val bitmap = decodeScaledBitmap(
            filePath = filePath,
            contentUri = contentUri,
            maxDimension = 1280,
            exifOrientation = exifInfo.orientation
        )

        if (bitmap == null) {
            return@withContext LocalAnalysisResult(
                ocrText = "",
                imageLabels = emptyList(),
                labeledTags = emptyList(),
                hasCameraExif = exifInfo.hasCameraExif,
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

            val labeledTags = runCatching {
                imageLabeler.process(inputImage).await()
                    .sortedByDescending { it.confidence }
                    .take(8)
                    .map { LabeledTag(text = it.text, confidence = it.confidence) }
            }.getOrDefault(emptyList())

            LocalAnalysisResult(
                ocrText = ocrText,
                imageLabels = labeledTags.map { it.text },
                labeledTags = labeledTags,
                hasCameraExif = exifInfo.hasCameraExif,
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

    fun computeMd5(filePath: String, contentUri: String): String? {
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

    private data class ExifInfo(
        val hasCameraExif: Boolean,
        val orientation: Int
    )

    private fun readExifInfo(filePath: String, contentUri: String): ExifInfo {
        return runCatching {
            openStream(filePath, contentUri)?.use { stream ->
                val exif = ExifInterface(stream)
                val make = exif.getAttribute(ExifInterface.TAG_MAKE)
                val model = exif.getAttribute(ExifInterface.TAG_MODEL)
                val exposure = exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME)
                val orientation = exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
                ExifInfo(
                    hasCameraExif = !make.isNullOrBlank() || !model.isNullOrBlank() || !exposure.isNullOrBlank(),
                    orientation = orientation
                )
            } ?: ExifInfo(false, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInfo(false, ExifInterface.ORIENTATION_NORMAL))
    }

    private fun decodeScaledBitmap(
        filePath: String,
        contentUri: String,
        maxDimension: Int,
        exifOrientation: Int = ExifInterface.ORIENTATION_NORMAL
    ): Bitmap? {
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
            val raw = openStream(filePath, contentUri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                ?: return null
            applyExifOrientation(raw, exifOrientation)
        }.getOrNull()
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        val transformed = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (transformed !== bitmap && !bitmap.isRecycled) {
            bitmap.recycle()
        }
        return transformed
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
