package ru.zhjwrbq.widgetimage

import android.content.Context

/**
 * Простое хранилище настроек виджета на SharedPreferences.
 */
object WidgetSettings {

    private const val PREFS_NAME = "widget_image_prefs"
    private const val KEY_URL = "url"
    private const val KEY_BG_COLOR = "bg_color"
    private const val KEY_UPDATE_INTERVAL = "update_interval_minutes"
    private const val KEY_SCHEDULED_INTERVAL = "scheduled_interval_minutes"
    private const val KEY_CROP_TOP = "crop_top"
    private const val KEY_CROP_BOTTOM = "crop_bottom"
    private const val KEY_CROP_LEFT = "crop_left"
    private const val KEY_CROP_RIGHT = "crop_right"
    private const val KEY_STRETCH = "stretch"
    private const val KEY_WIDGET_W_PX = "widget_width_px"
    private const val KEY_WIDGET_H_PX = "widget_height_px"
    private const val KEY_FRAME_W_PX = "frame_width_px"
    private const val KEY_FRAME_H_PX = "frame_height_px"

    const val DEFAULT_URL = "https://picsum.photos/600"
    const val DEFAULT_BG_COLOR = 0xFF000000.toInt() // чёрный
    const val DEFAULT_STRETCH = true

    // Резерв под margins, которые лончер накладывает на виджет (на каждую сторону, dp)
    const val WIDGET_MARGIN_DP = 4

    const val DEFAULT_UPDATE_INTERVAL_MINUTES = 15L
    // Минимальный интервал для PeriodicWorkRequest — 15 минут, это ограничение WorkManager
    const val MIN_UPDATE_INTERVAL_MINUTES = 15L

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getUrl(context: Context): String =
        prefs(context).getString(KEY_URL, DEFAULT_URL) ?: DEFAULT_URL

    fun setUrl(context: Context, url: String) {
        prefs(context).edit().putString(KEY_URL, url).apply()
    }

    fun getBackgroundColor(context: Context): Int =
        prefs(context).getInt(KEY_BG_COLOR, DEFAULT_BG_COLOR)

    fun setBackgroundColor(context: Context, color: Int) {
        prefs(context).edit().putInt(KEY_BG_COLOR, color).apply()
    }

    fun getUpdateIntervalMinutes(context: Context): Long =
        prefs(context).getLong(KEY_UPDATE_INTERVAL, DEFAULT_UPDATE_INTERVAL_MINUTES)

    fun setUpdateIntervalMinutes(context: Context, minutes: Long) {
        prefs(context).edit()
            .putLong(KEY_UPDATE_INTERVAL, minutes.coerceAtLeast(MIN_UPDATE_INTERVAL_MINUTES))
            .apply()
    }

    /** Интервал, с которым периодическая задача запланирована сейчас (0 — ещё не планировалась). */
    fun getScheduledIntervalMinutes(context: Context): Long =
        prefs(context).getLong(KEY_SCHEDULED_INTERVAL, 0L)

    fun setScheduledIntervalMinutes(context: Context, minutes: Long) {
        prefs(context).edit().putLong(KEY_SCHEDULED_INTERVAL, minutes).apply()
    }

    // --- Обрезка исходной картинки (пиксели) ---

    fun getCropTop(context: Context): Int =
        prefs(context).getInt(KEY_CROP_TOP, 0)

    fun getCropBottom(context: Context): Int =
        prefs(context).getInt(KEY_CROP_BOTTOM, 0)

    fun getCropLeft(context: Context): Int =
        prefs(context).getInt(KEY_CROP_LEFT, 0)

    fun getCropRight(context: Context): Int =
        prefs(context).getInt(KEY_CROP_RIGHT, 0)

    fun setCrop(context: Context, top: Int, bottom: Int, left: Int, right: Int) {
        prefs(context).edit()
            .putInt(KEY_CROP_TOP, top)
            .putInt(KEY_CROP_BOTTOM, bottom)
            .putInt(KEY_CROP_LEFT, left)
            .putInt(KEY_CROP_RIGHT, right)
            .apply()
    }

    // --- Растяжение на весь виджет ---

    fun isStretch(context: Context): Boolean =
        prefs(context).getBoolean(KEY_STRETCH, DEFAULT_STRETCH)

    fun setStretch(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_STRETCH, value).apply()
    }

    // --- Размеры: виджет целиком и поле картинки (пиксели) ---

    fun getWidgetWidthPx(context: Context): Int =
        prefs(context).getInt(KEY_WIDGET_W_PX, -1)

    fun getWidgetHeightPx(context: Context): Int =
        prefs(context).getInt(KEY_WIDGET_H_PX, -1)

    fun getFrameWidthPx(context: Context): Int =
        prefs(context).getInt(KEY_FRAME_W_PX, -1)

    fun getFrameHeightPx(context: Context): Int =
        prefs(context).getInt(KEY_FRAME_H_PX, -1)

    fun setSizesPx(context: Context, widgetW: Int, widgetH: Int, frameW: Int, frameH: Int) {
        prefs(context).edit()
            .putInt(KEY_WIDGET_W_PX, widgetW)
            .putInt(KEY_WIDGET_H_PX, widgetH)
            .putInt(KEY_FRAME_W_PX, frameW)
            .putInt(KEY_FRAME_H_PX, frameH)
            .apply()
    }
}
