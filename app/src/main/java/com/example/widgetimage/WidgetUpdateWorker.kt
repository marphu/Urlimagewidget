package com.example.widgetimage

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters

class WidgetUpdateWorker(
    appContext: Context,
    params: WorkerParameters
) : Worker(appContext, params) {

    override fun doWork(): Result {
        MyWidgetProvider.refreshAllWidgets(applicationContext)
        return Result.success()
    }
}
