package ru.zhjwrbq.widgetimage

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.bumptech.glide.Glide
import com.bumptech.glide.request.target.AppWidgetTarget
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

class MyWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        appWidgetIds.forEach { widgetId ->
            updateWidget(context, appWidgetManager, widgetId)
        }
        schedulePeriodicUpdate(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle?
    ) {
        // Пользователь растянул виджет — пересчитываем рамку и перерисовываем картинку
        updateWidget(context, appWidgetManager, appWidgetId)
    }

    companion object {

        /**
         * Текущий размер поля картинки в пикселях. ImageView занимает весь
         * контейнер виджета, поэтому это размер виджета, переведённый в px.
         * Система отдаёт размеры в dp: MIN_WIDTH и MAX_HEIGHT соответствуют
         * размеру виджета в портретной ориентации.
         */
        fun widgetFrameSizePx(
            context: Context,
            appWidgetManager: AppWidgetManager,
            widgetId: Int
        ): Pair<Int, Int> {
            val density = context.resources.displayMetrics.density
            val opts = appWidgetManager.getAppWidgetOptions(widgetId)
            var wDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
            var hDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
            if (wDp <= 0 || hDp <= 0) {
                // Опций ещё нет (например, configure-режим) — берём минимум из метаданных
                appWidgetManager.getAppWidgetInfo(widgetId)?.let { info ->
                    if (wDp <= 0) wDp = info.minWidth
                    if (hDp <= 0) hDp = info.minHeight
                }
            }
            return Pair(
                (wDp * density).roundToInt().coerceAtLeast(1),
                (hDp * density).roundToInt().coerceAtLeast(1)
            )
        }

        fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            widgetId: Int
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_layout)

            // Цвет фона для случая, когда картинка не полностью заполняет область
            val bgColor = WidgetSettings.getBackgroundColor(context)
            views.setInt(R.id.widget_image, "setBackgroundColor", bgColor)
            views.setInt(R.id.widget_container, "setBackgroundColor", bgColor)

            val url = WidgetSettings.getUrl(context)

            // --- НАЧАЛО: Обработчик клика для открытия настроек ---
            val intent = Intent(context, SettingsActivity::class.java)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_container, pendingIntent)
            // --- КОНЕЦ ---

            // AppWidgetTarget сам обновит RemoteViews после загрузки картинки
            val target = AppWidgetTarget(
                context.applicationContext,
                R.id.widget_image,
                views,
                widgetId
            )

            // Размер рамки в пикселях + конвейер: обрезка -> вписать с фоном -> растянуть
            val (frameW, frameH) = widgetFrameSizePx(context, appWidgetManager, widgetId)
            val crop = WidgetSettings.getCropValues(context)

            Glide.with(context.applicationContext)
                .asBitmap()
                .load(url)
                .transform(ImageProcessor.transformation(crop, frameW, frameH, bgColor))
                .into(target)
        }

        fun schedulePeriodicUpdate(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val intervalMinutes = WidgetSettings.getUpdateIntervalMinutes(context)

            val request = PeriodicWorkRequestBuilder<WidgetUpdateWorker>(
                intervalMinutes, TimeUnit.MINUTES
            )
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "widget_image_update",
                ExistingPeriodicWorkPolicy.REPLACE, // REPLACE, а не KEEP: иначе новая периодичность не применится
                request
            )
        }

        /** Принудительно обновить все экземпляры виджета (используется после сохранения настроек). */
        fun refreshAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, MyWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            ids.forEach { widgetId ->
                updateWidget(context, manager, widgetId)
            }
        }
    }
}
