package com.juanvillota.eco.vision

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import com.juanvillota.eco.contract.NormBox
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Bitmap preprocessing that mirrors `app/box_detector.py` and
 * `app/classifier.py` from the Python reference project as closely as the
 * Android graphics stack allows.
 *
 * The one intentional difference is the resampling kernel: OpenCV uses
 * INTER_LANCZOS4 for the 256x256 square pad, while Android only exposes
 * bilinear filtering. Everything else (gray 114 fill, 3% border, letterbox,
 * /255 scaling, planar RGB) is kept identical.
 */
internal object ImageOps {

    const val PAD_GRAY = 114

    private const val BORDER_FRACTION = 0.03f

    /** Border added before the letterbox: 3% of the longest side, minimum 1 px. */
    fun borderFor(width: Int, height: Int): Int =
        max(1, (max(width, height) * BORDER_FRACTION).roundToInt())

    /**
     * Pads [source] with a [border] of gray and letterboxes the padded frame
     * into [target] (a square bitmap), preserving aspect ratio and centering
     * with gray. Returns the geometry needed to map boxes back to the frame.
     */
    fun letterbox(source: Bitmap, target: Bitmap, paint: Paint, border: Int): LetterboxInfo {
        val size = target.width
        val paddedWidth = source.width + 2 * border
        val paddedHeight = source.height + 2 * border
        val scale = min(size.toFloat() / paddedWidth, size.toFloat() / paddedHeight)
        val resizedWidth = (paddedWidth * scale).roundToInt().coerceIn(1, size)
        val resizedHeight = (paddedHeight * scale).roundToInt().coerceIn(1, size)
        val padX = (size - resizedWidth) / 2
        val padY = (size - resizedHeight) / 2

        val contentLeft = padX + (border * scale).roundToInt()
        val contentTop = padY + (border * scale).roundToInt()
        val contentRight = max(contentLeft + 1, padX + ((border + source.width) * scale).roundToInt())
        val contentBottom = max(contentTop + 1, padY + ((border + source.height) * scale).roundToInt())

        val canvas = Canvas(target)
        canvas.drawColor(Color.rgb(PAD_GRAY, PAD_GRAY, PAD_GRAY))
        canvas.drawBitmap(
            source,
            null,
            Rect(contentLeft, contentTop, contentRight, contentBottom),
            paint,
        )
        return LetterboxInfo(scale, padX, padY, border)
    }

    /** Fills [out] with planar RGB in 0..1 using 1/255 scaling, like the Python tensor. */
    fun toChw(bitmap: Bitmap, pixels: IntArray, out: FloatArray) {
        val width = bitmap.width
        val height = bitmap.height
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val plane = width * height
        for (i in 0 until plane) {
            val pixel = pixels[i]
            out[i] = ((pixel shr 16) and 0xFF) / 255f
            out[plane + i] = ((pixel shr 8) and 0xFF) / 255f
            out[2 * plane + i] = (pixel and 0xFF) / 255f
        }
    }

    /**
     * Crop of a normalized box with an optional relative padding, clamped to
     * the frame. Mirrors `classifier.crop_normalized`.
     */
    fun cropNormalized(source: Bitmap, box: NormBox, pad: Float): Bitmap? {
        val width = source.width
        val height = source.height
        if (width <= 0 || height <= 0) return null
        var px1 = box.left * width
        var px2 = box.right * width
        var py1 = box.top * height
        var py2 = box.bottom * height
        val boxWidth = max(1f, px2 - px1)
        val boxHeight = max(1f, py2 - py1)
        px1 = max(0f, px1 - pad * boxWidth)
        px2 = min(width.toFloat(), px2 + pad * boxWidth)
        py1 = max(0f, py1 - pad * boxHeight)
        py2 = min(height.toFloat(), py2 + pad * boxHeight)
        val left = px1.roundToInt().coerceIn(0, width - 1)
        val top = py1.roundToInt().coerceIn(0, height - 1)
        val right = px2.roundToInt().coerceIn(left + 1, width)
        val bottom = py2.roundToInt().coerceIn(top + 1, height)
        if (right - left < 1 || bottom - top < 1) return null
        return Bitmap.createBitmap(source, left, top, right - left, bottom - top)
    }

    /**
     * Square-pads [crop] with gray and scales it into [target] (square),
     * equivalent to `square_pad_resize` followed by a bilinear resize.
     */
    fun squareInto(crop: Bitmap, target: Bitmap, paint: Paint) {
        val size = target.width
        val side = max(crop.width, crop.height)
        if (side <= 0) return
        val scale = size.toFloat() / side
        val scaledWidth = (crop.width * scale).roundToInt().coerceIn(1, size)
        val scaledHeight = (crop.height * scale).roundToInt().coerceIn(1, size)
        val offsetX = (size - scaledWidth) / 2
        val offsetY = (size - scaledHeight) / 2
        val canvas = Canvas(target)
        canvas.drawColor(Color.rgb(PAD_GRAY, PAD_GRAY, PAD_GRAY))
        canvas.drawBitmap(
            crop,
            null,
            Rect(offsetX, offsetY, offsetX + scaledWidth, offsetY + scaledHeight),
            paint,
        )
    }

    /** Plain bilinear resize into [target], like `cv2.resize(..., INTER_LINEAR)`. */
    fun resizeInto(source: Bitmap, target: Bitmap, paint: Paint) {
        val canvas = Canvas(target)
        canvas.drawBitmap(source, null, Rect(0, 0, target.width, target.height), paint)
    }

    /** Promotion to a software ARGB_8888 bitmap when the source is hardware-backed. */
    fun software(bitmap: Bitmap): Bitmap =
        if (bitmap.config == Bitmap.Config.HARDWARE) {
            bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: bitmap
        } else {
            bitmap
        }
}

/** Geometry produced by [ImageOps.letterbox]. */
internal data class LetterboxInfo(
    val scale: Float,
    val padX: Int,
    val padY: Int,
    val border: Int,
)
