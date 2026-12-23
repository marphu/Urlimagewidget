package ru.zhjwrbq.widgetimage

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.bumptech.glide.load.engine.bitmap_recycle.BitmapPool
import com.bumptech.glide.load.resource.bitmap.BitmapTransformation
import java.security.MessageDigest

/**
 * Конвейер обработки картинки перед отображением:
 * 1) обрезка исходного изображения на заданное число пикселей с каждого края
 *    (выполняется до масштабирования, чтобы поля были предсказуемыми);
 * 2) вписывание результата в рамку frameW x frameH с сохранением пропорций,
 *    пустое место заливается цветом фона;
 * 3) при stretch = true картинка растягивается на всю рамку (без сохранения пропорций),
 *    иначе остаётся вписанной с полями под цвет фона.
 */
object ImageProcessor {

    fun process(
        src: Bitmap,
        cropTop: Int,
        cropBottom: Int,
        cropLeft: Int,
        cropRight: Int,
        frameW: Int,
        frameH: Int,
        bgColor: Int,
        stretch: Boolean
    ): Bitmap {
        val fw = frameW.coerceAtLeast(1)
        val fh = frameH.coerceAtLeast(1)

        val canvas = Bitmap.createBitmap(fw, fh, Bitmap.Config.ARGB_8888)
        val c = Canvas(canvas)
        c.drawColor(bgColor)

        // --- 1. Обрезка (в пикселях исходной картинки) ---
        val left = cropLeft.coerceAtLeast(0)
        val top = cropTop.coerceAtLeast(0)
        val right = cropRight.coerceAtLeast(0)
        val bottom = cropBottom.coerceAtLeast(0)
        val w = src.width - left - right
        val h = src.height - top - bottom
        if (w <= 0 || h <= 0) {
            // Обрезали всё — остаётся пустая рамка с фоном
            return canvas
        }
        val cropped = Bitmap.createBitmap(src, left, top, w, h)

        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        if (stretch) {
            // --- 3. Растянуть: без сохранения пропорций, на всю рамку ---
            c.drawBitmap(cropped, null, RectF(0f, 0f, fw.toFloat(), fh.toFloat()), paint)
        } else {
            // --- 2. Вписать в рамку с сохранением пропорций, фон вокруг ---
            val scale = minOf(fw.toFloat() / w, fh.toFloat() / h)
            val dw = (w * scale).toInt().coerceAtLeast(1)
            val dh = (h * scale).toInt().coerceAtLeast(1)
            c.drawBitmap(cropped, (fw - dw) / 2f, (fh - dh) / 2f, paint)
        }
        if (cropped !== src) cropped.recycle()
        return canvas
    }

    /**
     * Glide-трансформация: прогоняет загружаемую картинку через тот же конвейер.
     * Превью и виджет используют один и тот же вызов, поэтому выглядят одинаково.
     */
    fun transformation(
        cropTop: Int,
        cropBottom: Int,
        cropLeft: Int,
        cropRight: Int,
        frameW: Int,
        frameH: Int,
        bgColor: Int,
        stretch: Boolean
    ): BitmapTransformation =
        PipelineTransformation(cropTop, cropBottom, cropLeft, cropRight, frameW, frameH, bgColor, stretch)

    private class PipelineTransformation(
        private val cropTop: Int,
        private val cropBottom: Int,
        private val cropLeft: Int,
        private val cropRight: Int,
        private val frameW: Int,
        private val frameH: Int,
        private val bgColor: Int,
        private val stretch: Boolean
    ) : BitmapTransformation() {

        override fun transform(
            pool: BitmapPool,
            toTransform: Bitmap,
            outWidth: Int,
            outHeight: Int
        ): Bitmap = process(
            toTransform, cropTop, cropBottom, cropLeft, cropRight,
            frameW, frameH, bgColor, stretch
        )

        override fun equals(other: Any?): Boolean =
            other is PipelineTransformation &&
                other.cropTop == cropTop && other.cropBottom == cropBottom &&
                other.cropLeft == cropLeft && other.cropRight == cropRight &&
                other.frameW == frameW && other.frameH == frameH &&
                other.bgColor == bgColor && other.stretch == stretch

        override fun hashCode(): Int {
            var result = cropTop
            result = 31 * result + cropBottom
            result = 31 * result + cropLeft
            result = 31 * result + cropRight
            result = 31 * result + frameW
            result = 31 * result + frameH
            result = 31 * result + bgColor
            result = 31 * result + if (stretch) 1 else 0
            return result
        }

        override fun updateDiskCacheKey(messageDigest: MessageDigest) {
            messageDigest.update(
                "pipeline:$cropTop,$cropBottom,$cropLeft,$cropRight,$frameW,$frameH,$bgColor,$stretch"
                    .toByteArray(Charsets.UTF_8)
            )
        }
    }
}
