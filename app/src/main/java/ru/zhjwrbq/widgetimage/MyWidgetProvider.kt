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
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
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
        newOptions: Bundle
    ) {
        // Размер виджета изменился (пользователь растянул его на экране) —
        // пересчитываем рамку и перерисовываем картинку под новый размер
        enqueueSingleUpdate(context, appWidgetId)
    }

    companion object {

        /**
         * Размеры в пикселях: [0] и [1] — виджет целиком,
         * [2] и [3] — поле картинки (виджет минус margins лончера).
         */
        fun computeSizePx(context: Context, widgetId: Int): IntArray {
            val manager = AppWidgetManager.getInstance(context)
            val opts = manager.getAppWidgetOptions(widgetId)
            val density = context.resources.displayMetrics.density

            // Портретная ориентация: ширина — MIN_WIDTH, высота — MAX_HEIGHT (в dp)
            val minW = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
            val maxH = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)

            val widgetW: Int
            val widgetH: Int
            if (minW > 0 && maxH > 0) {
                widgetW = (minW * density).roundToInt()
                widgetH = (maxH * density).roundToInt()
            } else {
                // Опций ещё нет (виджет не привязан) — ориентируемся на дефолт из widget_info (110dp)
                val d = (110 * density).roundToInt()
                widgetW = d
                widgetH = d
            }

            val marginPx = (WidgetSettings.WIDGET_MARGIN_DP * density).roundToInt()
            val frameW = (widgetW - 2 * marginPx).coerceAtLeast(1)
            val frameH = (widgetH - 2 * marginPx).coerceAtLeast(1)

            WidgetSettings.setSizesPx(context, widgetW, widgetH, frameW, frameH)
            return intArrayOf(widgetW, widgetH, frameW, frameH)
        }

        private fun buildViews(context: Context, widgetId: Int, bgColor: Int): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_layout)
            views.setInt(R.id.widget_image, "setBackgroundColor", bgColor)
            views.setInt(R.id.widget_container, "setBackgroundColor", bgColor)

            // Тап по виджету — разовое обновление картинки.
            // Система вызывает onUpdate по стандартному ACTION_APPWIDGET_UPDATE,
            // отдельный action в манифесте не нужен.
            val tapIntent = Intent(context, MyWidgetProvider::class.java).apply {
                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(widgetId))
            }
            views.setOnClickPendingIntent(
                R.id.widget_container,
                PendingIntent.getBroadcast(
                    context,
                    widgetId, // requestCode по widgetId: несколько виджетов обновляются независимо
                    tapIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            return views
        }

        private fun pipelineTransform(context: Context, frameW: Int, frameH: Int, bgColor: Int) =
            ImageProcessor.transformation(
                WidgetSettings.getCropTop(context),
                WidgetSettings.getCropBottom(context),
                WidgetSettings.getCropLeft(context),
                WidgetSettings.getCropRight(context),
                frameW, frameH,
                bgColor,
                WidgetSettings.isStretch(context)
            )

        /** Асинхронное обновление (Glide сам выведет картинку в RemoteViews). */
        fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            widgetId: Int
        ) {
            val sizes = computeSizePx(context, widgetId)
            val bgColor = WidgetSettings.getBackgroundColor(context)
            val views = buildViews(context, widgetId, bgColor)

            val target = AppWidgetTarget(
                context.applicationContext,
                R.id.widget_image,
                views,
                widgetId
            )

            Glide.with(context.applicationContext)
                .asBitmap()
                .load(WidgetSettings.getUrl(context))
                .transform(pipelineTransform(context, sizes[2], sizes[3], bgColor))
                .diskCacheStrategy(DiskCacheStrategy.NONE) // без кэша: URL может отдавать новую картинку
                .skipMemoryCache(true)
                .into(target)
        }

        /**
         * Синхронное обновление одного виджета — используется воркером,
         * чтобы загрузка не обрывалась вместе с завершением doWork().
         */
        fun updateWidgetSync(context: Context, widgetId: Int) {
            val manager = AppWidgetManager.getInstance(context)
            val sizes = computeSizePx(context, widgetId)
            val bgColor = WidgetSettings.getBackgroundColor(context)
            val views = buildViews(context, widgetId, bgColor)

            val bitmap = try {
                Glide.with(context.applicationContext)
                    .asBitmap()
                    .load(WidgetSettings.getUrl(context))
                    .transform(pipelineTransform(context, sizes[2], sizes[3], bgColor))
                    .diskCacheStrategy(DiskCacheStrategy.NONE) // без кэша: URL может отдавать новую картинку
                    .skipMemoryCache(true)
                    .submit()
                    .get()
            } catch (e: Exception) {
                null // сеть недоступна или картинка битая — оставляем прошлый вид
            }

            if (bitmap != null) {
                views.setImageViewBitmap(R.id.widget_image, bitmap)
            }
            manager.updateAppWidget(widgetId, views)
        }

        /** Синхронно обновить все экземпляры виджета (вызывается из воркера). */
        fun updateAllSync(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, MyWidgetProvider::class.java)
            manager.getAppWidgetIds(component).forEach { widgetId ->
                updateWidgetSync(context, widgetId)
            }
        }

        /** Разовое обновление одного виджета через воркер (по тапу или смене размера). */
        fun enqueueSingleUpdate(context: Context, widgetId: Int) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "widget_single_update_$widgetId",
                ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<WidgetUpdateWorker>()
                    .setConstraints(constraints)
                    .build()
            )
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

            // KEEP, если интервал не менялся: тапы и сохранения настроек не сбрасывают таймер.
            // REPLACE — только когда интервал действительно изменился.
            val policy =
                if (WidgetSettings.getScheduledIntervalMinutes(context) == intervalMinutes)
                    ExistingPeriodicWorkPolicy.KEEP
                else
                    ExistingPeriodicWorkPolicy.REPLACE
            WidgetSettings.setScheduledIntervalMinutes(context, intervalMinutes)

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "widget_image_update",
                policy,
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
