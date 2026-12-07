package com.example.logging

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import com.example.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Global crash-proof Developer Logging & Crash Reporting facade for ImageConv.
 *
 * Initialized once at Application startup inside private internal storage (`filesDir/dev_logs`).
 * Never logs personal image contents, file contents, or sensitive credentials, and never
 * uploads data off-device.
 */
object AppLogger {

    private const val LOGS_ROOT_DIR = "dev_logs"

    @Volatile
    private var engine: LogStorageEngine? = null

    private val initialized = AtomicBoolean(false)
    private val crashHandlerInstalled = AtomicBoolean(false)
    private val handlingUncaughtCrash = AtomicBoolean(false)

    private val fallbackLogs = MutableStateFlow<List<LogEntry>>(emptyList())
    private val fallbackCrashes = MutableStateFlow<List<CrashReport>>(emptyList())
    private val fallbackStorageLimit = MutableStateFlow(LogStorageLimit.DEFAULT)
    private val fallbackStorageUsage = MutableStateFlow(0L)

    val logs: StateFlow<List<LogEntry>>
        get() = engine?.logs ?: fallbackLogs

    val crashReports: StateFlow<List<CrashReport>>
        get() = engine?.crashReports ?: fallbackCrashes

    val storageLimit: StateFlow<LogStorageLimit>
        get() = engine?.storageLimit ?: fallbackStorageLimit

    val storageUsageBytes: StateFlow<Long>
        get() = engine?.storageUsageBytes ?: fallbackStorageUsage

    fun init(context: Context) {
        if (!initialized.compareAndSet(false, true)) return
        try {
            val appContext = context.applicationContext
            val diagnostics = collectDeviceDiagnostics(appContext)
            val baseDir = File(appContext.filesDir, LOGS_ROOT_DIR)
            val storageEngine = LogStorageEngine(
                baseDir = baseDir,
                diagnostics = diagnostics
            )
            engine = storageEngine

            installUncaughtExceptionHandler(storageEngine)

            val previousCrashes = storageEngine.crashReports.value.size
            i(
                tag = "AppLifecycle",
                message = "ImageConv v${diagnostics.appVersion} (${diagnostics.versionCode}) started on " +
                    "${diagnostics.deviceDisplayName}, Android ${diagnostics.androidVersion} (API ${diagnostics.sdkInt})."
            )
            if (previousCrashes > 0) {
                w(
                    tag = "CrashRecovery",
                    message = "Recovered $previousCrashes saved local crash report(s) from previous sessions."
                )
            }
        } catch (_: Throwable) {
            // Never allow logger initialization to prevent app startup.
        }
    }

    fun getDiagnostics(): DeviceDiagnostics {
        return engine?.getDiagnostics() ?: DeviceDiagnostics(
            appVersion = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE,
            androidVersion = Build.VERSION.RELEASE ?: "unknown",
            sdkInt = Build.VERSION.SDK_INT,
            deviceManufacturer = Build.MANUFACTURER ?: "",
            deviceModel = Build.MODEL ?: "Android",
            supportedAbis = Build.SUPPORTED_ABIS?.joinToString(", ").orEmpty()
        )
    }

    fun d(tag: String, message: String) {
        try {
            engine?.log(LogLevel.DEBUG, tag, message)
        } catch (_: Throwable) {
        }
    }

    fun i(tag: String, message: String) {
        try {
            engine?.log(LogLevel.INFO, tag, message)
        } catch (_: Throwable) {
        }
    }

    fun w(tag: String, message: String, throwable: Throwable? = null) {
        try {
            engine?.log(LogLevel.WARNING, tag, message, throwable)
        } catch (_: Throwable) {
        }
    }

    fun e(tag: String, message: String, throwable: Throwable? = null) {
        try {
            engine?.log(LogLevel.ERROR, tag, message, throwable)
        } catch (_: Throwable) {
        }
    }

    /**
     * Wraps any ImageConv tool operation to automatically log start (DEBUG), success with
     * duration (INFO), and any caught failure with exception & stack trace (ERROR), without
     * altering the exception contract of the wrapped operation.
     */
    inline fun <T> traceOperation(
        tag: String,
        operation: String,
        details: String = "",
        crossinline onSuccessDetails: (T) -> String = { "" },
        block: () -> T
    ): T {
        val startMs = SystemClock.elapsedRealtime()
        d(tag, buildString {
            append("Start $operation")
            if (details.isNotBlank()) append(" ($details)")
        })
        return try {
            val result = block()
            val elapsedMs = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(0L)
            val extra = runCatching { onSuccessDetails(result) }.getOrDefault("")
            i(tag, buildString {
                append("Completed $operation in ${elapsedMs}ms")
                if (extra.isNotBlank()) append(" — $extra")
                else if (details.isNotBlank()) append(" ($details)")
            })
            result
        } catch (t: Throwable) {
            val elapsedMs = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(0L)
            e(
                tag = tag,
                message = buildString {
                    append("Failed $operation after ${elapsedMs}ms")
                    if (details.isNotBlank()) append(" ($details)")
                },
                throwable = t
            )
            throw t
        }
    }

    suspend inline fun <T> traceSuspendOperation(
        tag: String,
        operation: String,
        details: String = "",
        crossinline onSuccessDetails: (T) -> String = { "" },
        block: suspend () -> T
    ): T {
        val startMs = SystemClock.elapsedRealtime()
        d(tag, buildString {
            append("Start $operation")
            if (details.isNotBlank()) append(" ($details)")
        })
        return try {
            val result = block()
            val elapsedMs = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(0L)
            val extra = runCatching { onSuccessDetails(result) }.getOrDefault("")
            i(tag, buildString {
                append("Completed $operation in ${elapsedMs}ms")
                if (extra.isNotBlank()) append(" — $extra")
                else if (details.isNotBlank()) append(" ($details)")
            })
            result
        } catch (t: Throwable) {
            val elapsedMs = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(0L)
            e(
                tag = tag,
                message = buildString {
                    append("Failed $operation after ${elapsedMs}ms")
                    if (details.isNotBlank()) append(" ($details)")
                },
                throwable = t
            )
            throw t
        }
    }

    fun setStorageLimit(limit: LogStorageLimit) {
        try {
            engine?.setStorageLimit(limit)
            i("DevLogs", "Updated log storage limit to ${limit.label}.")
        } catch (_: Throwable) {
        }
    }

    fun clearLogs() {
        try {
            engine?.clearLogs()
        } catch (_: Throwable) {
        }
    }

    fun clearCrashReports() {
        try {
            engine?.clearCrashReports()
        } catch (_: Throwable) {
        }
    }

    fun deleteCrashReport(reportId: String) {
        try {
            engine?.deleteCrashReport(reportId)
        } catch (_: Throwable) {
        }
    }

    fun refreshFromDisk() {
        try {
            engine?.refreshFromDisk()
        } catch (_: Throwable) {
        }
    }

    fun flushSync() {
        try {
            engine?.flushSync()
        } catch (_: Throwable) {
        }
    }

    fun buildExportText(
        entries: List<LogEntry> = logs.value,
        includeCrashReports: Boolean = true,
        filterSummary: String = "All levels"
    ): String {
        return try {
            engine?.buildExportText(
                entries = entries,
                includeCrashReports = includeCrashReports,
                filterSummary = filterSummary
            ).orEmpty()
        } catch (_: Throwable) {
            ""
        }
    }

    fun exportLogsToStream(
        outputStream: OutputStream,
        entries: List<LogEntry> = logs.value,
        includeCrashReports: Boolean = true,
        filterSummary: String = "All levels"
    ): Boolean {
        return try {
            engine?.exportLogsToStream(
                outputStream = outputStream,
                entries = entries,
                includeCrashReports = includeCrashReports,
                filterSummary = filterSummary
            ) ?: false
        } catch (_: Throwable) {
            false
        }
    }

    fun suggestedExportFileName(): String {
        return "ImageConv_logs_${LogTimeFormatter.formatFileTimestamp()}.txt"
    }

    fun suggestedCrashExportFileName(report: CrashReport): String {
        return "ImageConv_crash_${LogTimeFormatter.formatFileTimestamp(report.timestampMs)}.txt"
    }

    private fun installUncaughtExceptionHandler(storageEngine: LogStorageEngine) {
        if (!crashHandlerInstalled.compareAndSet(false, true)) return
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            if (handlingUncaughtCrash.compareAndSet(false, true)) {
                try {
                    storageEngine.recordCrashSync(thread.name, throwable)
                } catch (_: Throwable) {
                    // Never interfere with default crash handoff
                }
            }
            previousHandler?.uncaughtException(thread, throwable)
        }
    }

    private fun collectDeviceDiagnostics(context: Context): DeviceDiagnostics {
        val versionName = runCatching {
            val pkg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            pkg.versionName?.takeIf { it.isNotBlank() } ?: BuildConfig.VERSION_NAME
        }.getOrDefault(BuildConfig.VERSION_NAME)

        val versionCode = runCatching {
            val pkg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkg.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                pkg.versionCode
            }
        }.getOrDefault(BuildConfig.VERSION_CODE)

        return DeviceDiagnostics(
            appVersion = versionName,
            versionCode = versionCode,
            androidVersion = Build.VERSION.RELEASE ?: "unknown",
            sdkInt = Build.VERSION.SDK_INT,
            deviceManufacturer = Build.MANUFACTURER ?: "",
            deviceModel = Build.MODEL ?: "Android",
            supportedAbis = Build.SUPPORTED_ABIS?.joinToString(", ").orEmpty()
        )
    }
}
