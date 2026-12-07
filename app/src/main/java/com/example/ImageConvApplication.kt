package com.example

import android.app.Application
import com.example.logging.AppLogger

/**
 * Custom Application class that initializes ImageConv's local Developer Logging
 * and Uncaught Crash Reporting system before any Activity or tool runs.
 */
class ImageConvApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        AppLogger.init(this)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_UI_HIDDEN) {
            AppLogger.flushSync()
        }
    }
}
