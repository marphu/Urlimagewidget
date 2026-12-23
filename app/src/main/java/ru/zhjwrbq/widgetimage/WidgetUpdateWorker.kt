package ru.zhjwrbq.widgetimage

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters

class WidgetUpdateWorker(
    appContext: Context,
    params: WorkerParameters
) : Worker(appContext, params) {

    override fun doWork(): Result {
        // Обновление выполняется синхронно: doWork() не завершается,
        // пока картинка не скачана и не выведена на виджет.
        // Раньше здесь вызывался асинхронный refreshAllWidgets — воркер
        // отчитывался об окончании мгновенно, процесс убивался и загрузка
        // Glide обрывалась, поэтому автообновление не срабатывало.
        return try {
            MyWidgetProvider.updateAllSync(applicationContext)
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}
