package com.photoorganizer.app.domain.cloud

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Composes up to 16 non-private photos into a single 4x4 labeled JPEG contact sheet
 * (1280x1280, 320x320 center-cropped tiles with #01..#16 corner badges) to minimize token usage.
 */
object ContactSheetBuilder {

    const val MAX_BATCH_SIZE = 16
    private const val GRID_COLS = 4
    private const val TILE_SIZE = 320

    data class ContactSheetItem(
        val slotNumber: Int,
        val mediaId: Long,
        val filePath: String,
        val contentUri: String
    )

    data class BuiltContactSheet(
        val items: List<ContactSheetItem>,
        val jpegBase64: String,
        val byteSize: Int
    )

    fun build(context: Context, items: List<ContactSheetItem>): BuiltContactSheet? {
        if (items.isEmpty()) return null
        val batch = items.take(MAX_BATCH_SIZE)
        val rows = ((batch.size - 1) / GRID_COLS) + 1
        val cols = minOf(batch.size, GRID_COLS)
        val sheetWidth = cols * TILE_SIZE
        val sheetHeight = rows * TILE_SIZE

        val sheet = Bitmap.createBitmap(sheetWidth, sheetHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(Color.rgb(24, 24, 28))

        val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(215, 20, 20, 24)
            style = Paint.Style.FILL
        }
        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 30f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val dividerPaint = Paint().apply {
            color = Color.rgb(48, 48, 54)
            strokeWidth = 2f
            style = Paint.Style.STROKE
        }

        batch.forEachIndexed { idx, item ->
            val col = idx % GRID_COLS
            val row = idx / GRID_COLS
            val left = col * TILE_SIZE
            val top = row * TILE_SIZE
            val destRect = Rect(left, top, left + TILE_SIZE, top + TILE_SIZE)

            val tileBitmap = decodeThumbnail(context, item.filePath, item.contentUri, TILE_SIZE)
            if (tileBitmap != null) {
                val srcRect = centerCropRect(tileBitmap.width, tileBitmap.height)
                canvas.drawBitmap(tileBitmap, srcRect, destRect, null)
                tileBitmap.recycle()
            }

            canvas.drawRect(destRect, dividerPaint)

            val label = "#%02d".format(item.slotNumber)
            val badgeRect = RectF(left + 8f, top + 8f, left + 92f, top + 48f)
            canvas.drawRoundRect(badgeRect, 10f, 10f, badgeBgPaint)
            canvas.drawText(label, left + 18f, top + 38f, badgeTextPaint)
        }

        val out = ByteArrayOutputStream()
        sheet.compress(Bitmap.CompressFormat.JPEG, 82, out)
        sheet.recycle()

        val bytes = out.toByteArray()
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        return BuiltContactSheet(items = batch, jpegBase64 = b64, byteSize = bytes.size)
    }

    private fun centerCropRect(w: Int, h: Int): Rect {
        return if (w >= h) {
            val offset = (w - h) / 2
            Rect(offset, 0, offset + h, h)
        } else {
            val offset = (h - w) / 2
            Rect(0, offset, w, offset + w)
        }
    }

    private fun decodeThumbnail(context: Context, filePath: String, contentUri: String, targetSize: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openStream(context, filePath, contentUri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sample = 1
            while (bounds.outWidth / (sample * 2) >= targetSize && bounds.outHeight / (sample * 2) >= targetSize) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            openStream(context, filePath, contentUri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        }.getOrNull()
    }

    private fun openStream(context: Context, filePath: String, contentUri: String) =
        if (contentUri.isNotBlank()) {
            runCatching { context.contentResolver.openInputStream(Uri.parse(contentUri)) }.getOrNull()
                ?: File(filePath).takeIf { it.exists() }?.inputStream()
        } else {
            File(filePath).takeIf { it.exists() }?.inputStream()
        }
}
