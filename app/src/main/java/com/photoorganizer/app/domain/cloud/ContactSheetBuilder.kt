package com.photoorganizer.app.domain.cloud

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.util.Base64
import androidx.exifinterface.media.ExifInterface
import com.photoorganizer.app.data.db.PhotoEntity
import com.photoorganizer.app.domain.classifier.RuleClassifier
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.roundToInt

enum class ContactSheetMode(
    val gridCols: Int,
    val maxBatchSize: Int,
    val tileSize: Int,
    val displayLabel: String
) {
    GRID_4X4(gridCols = 4, maxBatchSize = 16, tileSize = 320, displayLabel = "4×4 网格"),
    GRID_2X2(gridCols = 2, maxBatchSize = 4, tileSize = 720, displayLabel = "2×2 网格"),
    SINGLE(gridCols = 1, maxBatchSize = 1, tileSize = 1024, displayLabel = "单图高清")
}

data class AspectFitRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

/**
 * Composes non-private photos into aspect-fit labeled JPEG contact sheets or single images
 * with EXIF orientation normalization so tall mobile screenshots never lose headers or footers.
 */
object ContactSheetBuilder {

    const val MAX_BATCH_SIZE = 16

    data class ContactSheetItem(
        val slotNumber: Int,
        val mediaId: Long,
        val filePath: String,
        val contentUri: String
    )

    data class BuiltContactSheet(
        val items: List<ContactSheetItem>,
        val jpegBase64: String,
        val byteSize: Int,
        val mode: ContactSheetMode = ContactSheetMode.GRID_4X4,
        val width: Int = 0,
        val height: Int = 0
    )

    /**
     * Dynamically chooses the optimal contact sheet grid mode:
     * - SINGLE (maxSide=1024): ultra-long scrolling screenshots (aspectRatio > 2.5f)
     * - GRID_2X2 (720px/tile): screenshots, text-dense images (ocrText >= 20), or tall images (1.8f..2.5f)
     * - GRID_4X4 (320px/tile): normal non-screenshot photos (!isScreenshot && ocrText < 20 && aspectRatio < 1.8f)
     */
    fun selectMode(
        isScreenshot: Boolean,
        ocrTextLength: Int,
        width: Int,
        height: Int
    ): ContactSheetMode {
        val aspectRatio = computeAspectRatio(width, height)
        return when {
            aspectRatio > 2.5f -> ContactSheetMode.SINGLE
            isScreenshot || ocrTextLength >= 20 || aspectRatio >= 1.8f -> ContactSheetMode.GRID_2X2
            else -> ContactSheetMode.GRID_4X4
        }
    }

    fun selectMode(photo: PhotoEntity): ContactSheetMode {
        val isScreenshot = RuleClassifier.analyze(photo.fileName, photo.filePath).isScreenshot
        return selectMode(
            isScreenshot = isScreenshot,
            ocrTextLength = photo.ocrText.trim().length,
            width = photo.width,
            height = photo.height
        )
    }

    fun computeAspectRatio(width: Int, height: Int): Float {
        if (width <= 0 || height <= 0) return 1.0f
        val longSide = maxOf(width, height).toFloat()
        val shortSide = minOf(width, height).toFloat()
        return longSide / shortSide
    }

    /**
     * Pure geometry helper for letterbox aspect-fit placement inside a destination tile.
     * Guarantees 100% of source pixels remain visible with zero top/bottom/side cropping.
     */
    fun computeAspectFitRect(
        srcWidth: Int,
        srcHeight: Int,
        dstLeft: Float,
        dstTop: Float,
        dstWidth: Float,
        dstHeight: Float
    ): AspectFitRect {
        if (srcWidth <= 0 || srcHeight <= 0 || dstWidth <= 0f || dstHeight <= 0f) {
            return AspectFitRect(dstLeft, dstTop, dstLeft + dstWidth, dstTop + dstHeight)
        }
        val scale = minOf(dstWidth / srcWidth.toFloat(), dstHeight / srcHeight.toFloat())
        val drawW = srcWidth * scale
        val drawH = srcHeight * scale
        val offsetX = (dstWidth - drawW) / 2f
        val offsetY = (dstHeight - drawH) / 2f
        return AspectFitRect(
            left = dstLeft + offsetX,
            top = dstTop + offsetY,
            right = dstLeft + offsetX + drawW,
            bottom = dstTop + offsetY + drawH
        )
    }

    fun build(
        context: Context,
        items: List<ContactSheetItem>,
        mode: ContactSheetMode = ContactSheetMode.GRID_4X4
    ): BuiltContactSheet? {
        if (items.isEmpty()) return null
        val batch = items.take(mode.maxBatchSize)
        val rendered = renderBitmap(context, batch, mode) ?: return null

        val out = ByteArrayOutputStream()
        val width = rendered.width
        val height = rendered.height
        rendered.compress(Bitmap.CompressFormat.JPEG, 84, out)
        rendered.recycle()

        val bytes = out.toByteArray()
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        return BuiltContactSheet(
            items = batch,
            jpegBase64 = b64,
            byteSize = bytes.size,
            mode = mode,
            width = width,
            height = height
        )
    }

    fun renderBitmap(
        context: Context,
        items: List<ContactSheetItem>,
        mode: ContactSheetMode = ContactSheetMode.GRID_4X4
    ): Bitmap? {
        if (items.isEmpty()) return null
        val batch = items.take(mode.maxBatchSize)

        val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(215, 20, 20, 24)
            style = Paint.Style.FILL
        }
        val badgeTextSize = when (mode) {
            ContactSheetMode.GRID_4X4 -> 30f
            ContactSheetMode.GRID_2X2 -> 42f
            ContactSheetMode.SINGLE -> 34f
        }
        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = badgeTextSize
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val dividerPaint = Paint().apply {
            color = Color.rgb(48, 48, 54)
            strokeWidth = 2f
            style = Paint.Style.STROKE
        }

        if (mode == ContactSheetMode.SINGLE) {
            val item = batch.first()
            val decoded = decodeOrientedBitmap(context, item.filePath, item.contentUri, mode.tileSize)
                ?: return null
            val scale = minOf(
                1.0f,
                mode.tileSize.toFloat() / maxOf(decoded.width, decoded.height).toFloat()
            )
            val canvasW = (decoded.width * scale).roundToInt().coerceAtLeast(1)
            val canvasH = (decoded.height * scale).roundToInt().coerceAtLeast(1)
            val sheet = Bitmap.createBitmap(canvasW, canvasH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(sheet)
            canvas.drawColor(Color.rgb(24, 24, 28))
            canvas.drawBitmap(decoded, null, RectF(0f, 0f, canvasW.toFloat(), canvasH.toFloat()), bitmapPaint)
            decoded.recycle()
            drawSlotBadge(canvas, 0f, 0f, item.slotNumber, badgeBgPaint, badgeTextPaint)
            return sheet
        }

        val gridCols = mode.gridCols
        val tileSize = mode.tileSize
        val rows = ((batch.size - 1) / gridCols) + 1
        val cols = minOf(batch.size, gridCols)
        val sheetWidth = cols * tileSize
        val sheetHeight = rows * tileSize

        val sheet = Bitmap.createBitmap(sheetWidth, sheetHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(Color.rgb(24, 24, 28))

        batch.forEachIndexed { idx, item ->
            val col = idx % gridCols
            val row = idx / gridCols
            val left = col * tileSize
            val top = row * tileSize
            val tileRect = Rect(left, top, left + tileSize, top + tileSize)

            val tileBitmap = decodeOrientedBitmap(context, item.filePath, item.contentUri, tileSize)
            if (tileBitmap != null) {
                val fit = computeAspectFitRect(
                    srcWidth = tileBitmap.width,
                    srcHeight = tileBitmap.height,
                    dstLeft = left.toFloat(),
                    dstTop = top.toFloat(),
                    dstWidth = tileSize.toFloat(),
                    dstHeight = tileSize.toFloat()
                )
                canvas.drawBitmap(
                    tileBitmap,
                    null,
                    RectF(fit.left, fit.top, fit.right, fit.bottom),
                    bitmapPaint
                )
                tileBitmap.recycle()
            }

            canvas.drawRect(tileRect, dividerPaint)
            drawSlotBadge(canvas, left.toFloat(), top.toFloat(), item.slotNumber, badgeBgPaint, badgeTextPaint)
        }

        return sheet
    }

    private fun drawSlotBadge(
        canvas: Canvas,
        tileLeft: Float,
        tileTop: Float,
        slotNumber: Int,
        bgPaint: Paint,
        textPaint: Paint
    ) {
        val label = "#%02d".format(slotNumber)
        val textWidth = textPaint.measureText(label)
        val padH = 12f
        val padV = 8f
        val textH = textPaint.textSize
        val badgeRect = RectF(
            tileLeft + 8f,
            tileTop + 8f,
            tileLeft + 8f + textWidth + padH * 2f,
            tileTop + 8f + textH + padV * 2f
        )
        canvas.drawRoundRect(badgeRect, 10f, 10f, bgPaint)
        canvas.drawText(label, badgeRect.left + padH, badgeRect.bottom - padV - 2f, textPaint)
    }

    private fun decodeOrientedBitmap(
        context: Context,
        filePath: String,
        contentUri: String,
        targetMaxSide: Int
    ): Bitmap? {
        return runCatching {
            val orientation = openStream(context, filePath, contentUri)?.use { stream ->
                runCatching {
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openStream(context, filePath, contentUri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sample = 1
            while (
                bounds.outWidth / (sample * 2) >= targetMaxSide ||
                bounds.outHeight / (sample * 2) >= targetMaxSide
            ) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = openStream(context, filePath, contentUri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return null

            applyExifOrientation(decoded, orientation)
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

    private fun openStream(context: Context, filePath: String, contentUri: String) =
        if (contentUri.isNotBlank()) {
            runCatching { context.contentResolver.openInputStream(Uri.parse(contentUri)) }.getOrNull()
                ?: File(filePath).takeIf { it.exists() }?.inputStream()
        } else {
            File(filePath).takeIf { it.exists() }?.inputStream()
        }
}
