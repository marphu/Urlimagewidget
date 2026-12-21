package ru.zhjwrbq.widgetimage

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import com.bumptech.glide.load.Key
import com.bumptech.glide.load.engine.bitmap_recycle.BitmapPool
import com.bumptech.glide.load.resource.bitmap.BitmapTransformation
import java.security.MessageDigest

/** Значения обрезки исходного изображения в пикселях. */
data class CropValues(
    val top: Int = 0,
    val bottom: Int = 0,
    val left: Int = 0,
    val right: Int = 0
) {
    val isEmpty: Boolean
        get() = top <= 0 && bottom <= 0 && left <= 0 && right <= 0
}

/**
 * Конвейер обработки картинки перед отображением:
 * 1) обрезка исходного изображения на заданное число пикселей с каждого края
 *    (до какого-либо масштабирования, чтобы поля были предсказуемыми);
 * 2) вписывание результата в рамку frameW x frameH с сохранением пропорций,
 *    пустое место заливается цветом фона;
 * 3) растягивание полученной композиции до полного размера рамки — для
 *    вписанной в рамку картинки это фактически no-op, шаг оставлен, чтобы
 *    порядок обработки соответствовал требуемому и его можно было расширять
 *    (например, растягивать с иным коэффициентом, чем вписывание).
 */
object ImageProcessor {

    fun process(
        src: Bitmap,
        crop: CropValues,
        frameW: Int,
        frameH: Int,
        bgColor: Int
    ): Bitmap {
        val fw = frameW.coerceAtLeast(1)
        val fh = frameH.coerceAtLeast(1)

        // --- 1. Обрезка (пиксели исходного изображения) ---
        val left = crop.left.coerceIn(0, src.width - 1)
        val top = crop.top.coerceIn(0, src.height - 1)
        val right = crop.right.coerceIn(0, src.width - 1 - left)
        val bottom = crop.bottom.coerceIn(0, src.height - 1 - top)
        val cw = src.width - left - right
        val ch = src.height - top - bottom

        val cropped: Bitmap? = if (cw > 0 && ch > 0) {
            Bitmap.createBitmap(src, left, top, cw, ch)
        } else {
            null // обрезали всё — покажем пустую рамку с фоном
        }

        // --- 2. Вписать в рамку, пустоту залить фоном ---
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        val fitted = Bitmap.createBitmap(fw, fh, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(fitted)
        canvas.drawColor(bgColor)
        if (cropped != null) {
            val scale = minOf(fw.toFloat() / cropped.width, fh.toFloat() / cropped.height)
            val dw = (cropped.width * scale).toInt().coerceAtLeast(1)
            val dh = (cropped.height * scale).toInt().coerceAtLeast(1)
            canvas.drawBitmap(cropped, (fw - dw) / 2f, (fh - dh) / 2f, paint)
            if (cropped !== src) cropped.recycle()
        }

        // --- 3. Растянуть до размера рамки (вписанный результат уже нужного размера) ---
        return fitted
    }

    /** Glide-трансформация, применяющая конвейер process() к загруженной картинке. */
    fun transformation(
        crop: CropValues,
        frameW: Int,
        frameH: Int,
        bgColor: Int
    ): BitmapTransformation = object : BitmapTransformation() {

        override fun transform(
            pool: BitmapPool,
            toTransform: Bitmap,
            outWidth: Int,
            outHeight: Int
        ): Bitmap = process(toTransform, crop, frameW, frameH, bgColor)

        override fun updateDiskCacheKey(messageDigest: MessageDigest) {
            messageDigest.update("cropfit-$crop-$frameW-$frameH-$bgColor".toByteArray(Key.CHARSET))
        }
    }
}
