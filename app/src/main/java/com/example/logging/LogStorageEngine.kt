package com.example.logging

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.Properties
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Lightweight, crash-safe local logging and crash-report storage engine.
 *
 * Design highlights:
 * - Stores all logs and crash reports strictly in app-private internal storage ([baseDir]).
 * - Maintains a fast in-memory ring buffer exposed via [logs] StateFlow for the live UI viewer.
 * - Batches disk writes on a single low-priority background writer thread to avoid excessive I/O.
 * - Performs automatic log rotation and enforces a configurable maximum storage limit.
 * - Provides synchronous crash persistence ([recordCrashSync]) guaranteed to flush before termination.
 * - Never throws uncaught exceptions out of logging paths.
 */
class LogStorageEngine(
    private val baseDir: File,
    private val diagnostics: DeviceDiagnostics,
    private val maxInMemoryEntries: Int = 1000,
    private val flushBatchThreshold: Int = 16,
    private val flushIntervalMs: Long = 750L,
    private val maxCrashReportsToRetain: Int = 25
) {
    private val logsDir: File = File(baseDir, "logs")
    private val crashesDir: File = File(baseDir, "crashes")
    private val activeLogFile: File = File(logsDir, ACTIVE_LOG_FILE_NAME)
    private val configFile: File = File(baseDir, "logger_config.properties")

    private val ioLock = Any()
    private val memoryLock = Any()
    private val pendingQueue = ConcurrentLinkedQueue<LogEntry>()
    private val idGenerator = AtomicLong(1L)
    private val memoryRing = ArrayDeque<LogEntry>(maxInMemoryEntries.coerceAtLeast(64))
    private val scheduledFlushPending = AtomicBoolean(false)

    private val _logs = MutableStateFlow<List<LogEntry>>(emptyList())
    val logs: StateFlow<List<LogEntry>> = _logs.asStateFlow()

    private val _crashReports = MutableStateFlow<List<CrashReport>>(emptyList())
    val crashReports: StateFlow<List<CrashReport>> = _crashReports.asStateFlow()

    private val _storageLimit = MutableStateFlow(LogStorageLimit.DEFAULT)
    val storageLimit: StateFlow<LogStorageLimit> = _storageLimit.asStateFlow()

    private val _storageUsageBytes = MutableStateFlow(0L)
    val storageUsageBytes: StateFlow<Long> = _storageUsageBytes.asStateFlow()

    private val writerExecutor: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, "ImageConv-LogWriter").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY
        }
    }

    init {
        safeRun {
            logsDir.mkdirs()
            crashesDir.mkdirs()
            _storageLimit.value = readConfiguredStorageLimit()
            reloadLogsFromDiskLocked()
            reloadCrashReportsFromDiskLocked()
            refreshStorageUsageLocked()
        }
    }

    fun getDiagnostics(): DeviceDiagnostics = diagnostics

    fun log(
        level: LogLevel,
        tag: String,
        message: String,
        throwable: Throwable? = null
    ): LogEntry? {
        return safeRunOrNull {
            val sanitizedTag = LogSanitizer.sanitize(tag, maxLength = 48).ifBlank { "App" }
            val sanitizedMessage = LogSanitizer.sanitize(message)
            val summary = throwable?.let {
                val msg = it.message?.takeIf { m -> m.isNotBlank() }?.let { m -> ": ${LogSanitizer.sanitize(m, 240)}" }.orEmpty()
                "${it.javaClass.simpleName}$msg"
            }
            val trace = throwable?.let { CrashReport.formatThrowableStackTrace(it) }

            val entry = LogEntry(
                id = idGenerator.getAndIncrement(),
                timestampMs = System.currentTimeMillis(),
                level = level,
                tag = sanitizedTag,
                message = sanitizedMessage,
                throwableSummary = summary,
                stackTrace = trace
            )

            appendToMemory(entry)
            pendingQueue.add(entry)

            if (level == LogLevel.ERROR || pendingQueue.size >= flushBatchThreshold) {
                scheduleFlush(delayMs = 0L)
            } else {
                scheduleFlush(delayMs = flushIntervalMs)
            }
            entry
        }
    }

    /**
     * Synchronously drains pending log entries to disk. Safe to invoke from crash handlers or tests.
     */
    fun flushSync() {
        safeRun {
            drainPendingToDisk()
        }
    }

    /**
     * Synchronously records an uncaught crash before process termination.
     * Flushes any pending buffered logs first so crash breadcrumbs are up to date,
     * appends an ERROR entry to the log stream, and persists a standalone crash report file.
     */
    fun recordCrashSync(threadName: String, throwable: Throwable): CrashReport? {
        return safeRunOrNull {
            val now = System.currentTimeMillis()
            val reportId = "CR-${LogTimeFormatter.formatFileTimestamp(now)}-${UUID.randomUUID().toString().take(6).uppercase()}"
            val safeThread = LogSanitizer.sanitize(threadName, maxLength = 80).ifBlank { "unknown" }
            val exType = throwable.javaClass.name
            val exMsg = LogSanitizer.sanitize(throwable.message.orEmpty(), maxLength = 400)
            val trace = CrashReport.formatThrowableStackTrace(throwable, maxChars = 24_000)

            val recentBreadcrumbs = synchronized(memoryLock) {
                memoryRing.takeLast(40).map { it.toSingleLineSummary() }
            }

            // Record an ERROR entry in the main log stream too
            val crashLogEntry = LogEntry(
                id = idGenerator.getAndIncrement(),
                timestampMs = now,
                level = LogLevel.ERROR,
                tag = "CrashHandler",
                message = "Uncaught exception on thread '$safeThread': $exType",
                throwableSummary = "$exType${if (exMsg.isNotBlank()) ": $exMsg" else ""}",
                stackTrace = trace
            )
            appendToMemory(crashLogEntry)
            pendingQueue.add(crashLogEntry)

            val fileName = "${CRASH_FILE_PREFIX}${now}_${reportId.takeLast(6)}.txt"
            val report = CrashReport(
                id = reportId,
                timestampMs = now,
                threadName = safeThread,
                exceptionType = exType,
                exceptionMessage = exMsg,
                stackTrace = trace,
                diagnostics = diagnostics,
                recentLogs = recentBreadcrumbs,
                fileName = fileName
            )

            synchronized(ioLock) {
                logsDir.mkdirs()
                crashesDir.mkdirs()

                // Flush all buffered logs + this crash log entry synchronously
                drainPendingToDiskLocked()

                // Write crash report directly with fd.sync() to survive imminent process termination
                val targetFile = File(crashesDir, fileName)
                val reportText = report.toPlainTextReport()
                FileOutputStream(targetFile).use { fos ->
                    fos.write(reportText.toByteArray(Charsets.UTF_8))
                    fos.flush()
                    runCatching { fos.fd.sync() }
                }

                pruneExcessCrashReportsLocked()
                enforceStorageLimitLocked()
                reloadCrashReportsFromDiskLocked()
                refreshStorageUsageLocked()
            }
            report
        }
    }

    fun setStorageLimit(limit: LogStorageLimit) {
        safeRun {
            _storageLimit.value = limit
            synchronized(ioLock) {
                writeConfiguredStorageLimitLocked(limit)
                enforceStorageLimitLocked()
                refreshStorageUsageLocked()
            }
        }
    }

    fun clearLogs() {
        safeRun {
            pendingQueue.clear()
            synchronized(memoryLock) {
                memoryRing.clear()
                _logs.value = emptyList()
            }
            synchronized(ioLock) {
                logsDir.listFiles()?.forEach { runCatching { it.delete() } }
                refreshStorageUsageLocked()
            }
        }
    }

    fun clearCrashReports() {
        safeRun {
            synchronized(ioLock) {
                crashesDir.listFiles()?.forEach { runCatching { it.delete() } }
                _crashReports.value = emptyList()
                refreshStorageUsageLocked()
            }
        }
    }

    fun deleteCrashReport(reportId: String) {
        safeRun {
            synchronized(ioLock) {
                val target = _crashReports.value.firstOrNull { it.id == reportId }
                if (target != null) {
                    runCatching { File(crashesDir, target.fileName).delete() }
                }
                reloadCrashReportsFromDiskLocked()
                refreshStorageUsageLocked()
            }
        }
    }

    fun refreshFromDisk() {
        safeRun {
            flushSync()
            synchronized(ioLock) {
                reloadLogsFromDiskLocked()
                reloadCrashReportsFromDiskLocked()
                refreshStorageUsageLocked()
            }
        }
    }

    fun buildExportText(
        entries: List<LogEntry> = _logs.value,
        includeCrashReports: Boolean = true,
        filterSummary: String = "All levels"
    ): String {
        return safeRunOrNull {
            val exportedAt = LogTimeFormatter.formatFullTimestamp(System.currentTimeMillis())
            val crashes = if (includeCrashReports) _crashReports.value else emptyList()
            val errorCount = entries.count { it.level == LogLevel.ERROR }
            val warnCount = entries.count { it.level == LogLevel.WARNING }

            buildString {
                appendLine("============================================================")
                appendLine("IMAGECONV DEVELOPER DIAGNOSTIC LOG EXPORT")
                appendLine("============================================================")
                appendLine("Exported At     : $exportedAt")
                appendLine(diagnostics.toHeaderBlock())
                appendLine("Filter Applied  : $filterSummary")
                appendLine("Log Entries     : ${entries.size} (Errors: $errorCount, Warnings: $warnCount)")
                appendLine("Crash Reports   : ${crashes.size}")
                appendLine("Privacy Notice  : Local diagnostics only. No personal images or file contents.")
                appendLine("============================================================")

                if (crashes.isNotEmpty()) {
                    appendLine()
                    appendLine("---------------- SAVED CRASH REPORTS (${crashes.size}) ----------------")
                    crashes.forEach { crash ->
                        appendLine()
                        append(crash.toPlainTextReport())
                    }
                }

                appendLine()
                appendLine("-------------------- LOG ENTRIES (${entries.size}) --------------------")
                if (entries.isEmpty()) {
                    appendLine("(No log entries matching the selected criteria)")
                } else {
                    entries.forEach { entry ->
                        appendLine(entry.toDetailedText())
                    }
                }
            }
        }.orEmpty()
    }

    fun exportLogsToStream(
        outputStream: OutputStream,
        entries: List<LogEntry> = _logs.value,
        includeCrashReports: Boolean = true,
        filterSummary: String = "All levels"
    ): Boolean {
        return safeRunOrNull {
            flushSync()
            val text = buildExportText(
                entries = entries,
                includeCrashReports = includeCrashReports,
                filterSummary = filterSummary
            )
            outputStream.write(text.toByteArray(Charsets.UTF_8))
            outputStream.flush()
            true
        } ?: false
    }

    fun exportLogsToFile(
        targetFile: File,
        entries: List<LogEntry> = _logs.value,
        includeCrashReports: Boolean = true,
        filterSummary: String = "All levels"
    ): Boolean {
        return safeRunOrNull {
            targetFile.parentFile?.mkdirs()
            FileOutputStream(targetFile).use { fos ->
                exportLogsToStream(
                    outputStream = fos,
                    entries = entries,
                    includeCrashReports = includeCrashReports,
                    filterSummary = filterSummary
                )
            }
        } ?: false
    }

    fun shutdown() {
        safeRun {
            flushSync()
            writerExecutor.shutdown()
        }
    }

    private fun appendToMemory(entry: LogEntry) {
        synchronized(memoryLock) {
            while (memoryRing.size >= maxInMemoryEntries) {
                memoryRing.removeFirst()
            }
            memoryRing.addLast(entry)
            _logs.value = memoryRing.toList()
        }
    }

    private fun scheduleFlush(delayMs: Long) {
        if (writerExecutor.isShutdown) return
        if (!scheduledFlushPending.compareAndSet(false, true)) return
        safeRun {
            writerExecutor.schedule(
                {
                    scheduledFlushPending.set(false)
                    safeRun { drainPendingToDisk() }
                },
                delayMs,
                TimeUnit.MILLISECONDS
            )
        }
    }

    private fun drainPendingToDisk() {
        synchronized(ioLock) {
            drainPendingToDiskLocked()
        }
    }

    private fun drainPendingToDiskLocked() {
        if (pendingQueue.isEmpty()) return
        logsDir.mkdirs()

        val batch = ArrayList<LogEntry>(32)
        while (true) {
            val next = pendingQueue.poll() ?: break
            batch.add(next)
        }
        if (batch.isEmpty()) return

        val limit = _storageLimit.value
        if (activeLogFile.exists() && activeLogFile.length() >= limit.maxSegmentBytes) {
            rotateActiveLogLocked()
        }

        BufferedOutputStream(FileOutputStream(activeLogFile, true), 16 * 1024).use { out ->
            for (entry in batch) {
                out.write(entry.serializeRecord().toByteArray(Charsets.UTF_8))
                out.write('\n'.code)
            }
            out.flush()
        }

        if (activeLogFile.length() >= limit.maxSegmentBytes) {
            rotateActiveLogLocked()
        }

        enforceStorageLimitLocked()
        refreshStorageUsageLocked()
    }

    private fun rotateActiveLogLocked() {
        if (!activeLogFile.exists() || activeLogFile.length() <= 0L) return
        val stamp = System.currentTimeMillis()
        var rotated = File(logsDir, "${ROTATED_LOG_PREFIX}${stamp}.log")
        var suffix = 1
        while (rotated.exists()) {
            rotated = File(logsDir, "${ROTATED_LOG_PREFIX}${stamp}_${suffix}.log")
            suffix++
        }
        if (!activeLogFile.renameTo(rotated)) {
            runCatching {
                activeLogFile.copyTo(rotated, overwrite = true)
                activeLogFile.delete()
            }
        }
    }

    private fun enforceStorageLimitLocked() {
        val maxTotal = _storageLimit.value.maxTotalBytes

        // 1. Prune oldest rotated log segments first until under maxTotal
        var total = computeTotalStorageBytesLocked()
        if (total > maxTotal) {
            val rotatedFiles = listRotatedLogFilesLocked() // oldest first
            for (file in rotatedFiles) {
                if (total <= maxTotal) break
                val len = file.length()
                if (file.delete()) {
                    total = (total - len).coerceAtLeast(0L)
                }
            }
        }

        // 2. If active log file alone exceeds maxSegmentBytes or maxTotal, rotate/trim it
        if (activeLogFile.exists() && activeLogFile.length() > maxTotal) {
            trimFileTailLocked(activeLogFile, (maxTotal / 2L).coerceAtLeast(32L * 1024L))
            total = computeTotalStorageBytesLocked()
        }

        // 3. If still over limit due to crash reports, delete oldest crash reports (always keep at least 3 newest)
        if (total > maxTotal) {
            val crashFiles = listCrashFilesOldestFirstLocked()
            val removableCount = (crashFiles.size - 3).coerceAtLeast(0)
            for (i in 0 until removableCount) {
                if (total <= maxTotal) break
                val file = crashFiles[i]
                val len = file.length()
                if (file.delete()) {
                    total = (total - len).coerceAtLeast(0L)
                }
            }
        }
    }

    private fun trimFileTailLocked(file: File, targetBytes: Long) {
        safeRun {
            val lines = file.readLines(Charsets.UTF_8)
            val kept = ArrayList<String>()
            var accBytes = 0L
            for (i in lines.lastIndex downTo 0) {
                val line = lines[i]
                val lineBytes = line.toByteArray(Charsets.UTF_8).size + 1L
                if (accBytes + lineBytes > targetBytes && kept.isNotEmpty()) break
                kept.add(line)
                accBytes += lineBytes
            }
            kept.reverse()
            file.writeText(kept.joinToString("\n", postfix = if (kept.isNotEmpty()) "\n" else ""), Charsets.UTF_8)
        }
    }

    private fun pruneExcessCrashReportsLocked() {
        val crashFiles = listCrashFilesOldestFirstLocked()
        if (crashFiles.size <= maxCrashReportsToRetain) return
        val excess = crashFiles.size - maxCrashReportsToRetain
        for (i in 0 until excess) {
            runCatching { crashFiles[i].delete() }
        }
    }

    private fun reloadLogsFromDiskLocked() {
        val orderedFiles = ArrayList<File>()
        orderedFiles.addAll(listRotatedLogFilesLocked())
        if (activeLogFile.exists()) {
            orderedFiles.add(activeLogFile)
        }

        val loaded = ArrayDeque<LogEntry>(maxInMemoryEntries.coerceAtLeast(64))
        var maxId = 0L
        var fallbackId = 1L

        for (file in orderedFiles) {
            safeRun {
                file.bufferedReader(Charsets.UTF_8).useLines { seq ->
                    seq.forEach { line ->
                        val parsed = LogEntry.parseRecord(line, fallbackId++)
                        if (parsed != null) {
                            if (parsed.id > maxId) maxId = parsed.id
                            while (loaded.size >= maxInMemoryEntries) {
                                loaded.removeFirst()
                            }
                            loaded.addLast(parsed)
                        }
                    }
                }
            }
        }

        idGenerator.set(maxOf(idGenerator.get(), maxId + 1L))
        synchronized(memoryLock) {
            memoryRing.clear()
            memoryRing.addAll(loaded)
            _logs.value = memoryRing.toList()
        }
    }

    private fun reloadCrashReportsFromDiskLocked() {
        val files = listCrashFilesOldestFirstLocked().reversed() // newest first
        val parsedReports = files.mapNotNull { file -> parseCrashReportFile(file) }
        _crashReports.value = parsedReports
    }

    private fun parseCrashReportFile(file: File): CrashReport? {
        return safeRunOrNull {
            val content = file.readText(Charsets.UTF_8)
            if (content.isBlank()) return@safeRunOrNull null
            val lines = content.lines()

            fun findField(prefix: String): String {
                return lines.firstOrNull { it.startsWith(prefix) }
                    ?.substringAfter(prefix)
                    ?.trim()
                    .orEmpty()
            }

            val id = findField("Report ID       :").ifBlank { file.nameWithoutExtension }
            val timestampMs = findField("Timestamp (ms)  :").toLongOrNull() ?: file.lastModified()
            val threadName = findField("Thread          :").ifBlank { "unknown" }
            val exceptionType = findField("Exception Type  :").ifBlank { "Throwable" }
            val exceptionMsg = findField("Exception Msg   :").let { if (it == "(none)") "" else it }

            val appVersionLine = findField("App Version     :")
            val androidVersionLine = findField("Android Version :")
            val deviceModelLine = findField("Device Model    :")
            val abiLine = findField("ABI             :")

            val parsedVersion = appVersionLine
                .removePrefix("ImageConv v")
                .substringBefore(" (code")
                .trim()
                .ifBlank { diagnostics.appVersion }
            val parsedCode = appVersionLine
                .substringAfter("(code ", "")
                .substringBefore(")")
                .toIntOrNull()
                ?: diagnostics.versionCode
            val parsedAndroid = androidVersionLine
                .removePrefix("Android ")
                .substringBefore(" (API")
                .trim()
                .ifBlank { diagnostics.androidVersion }
            val parsedSdk = androidVersionLine
                .substringAfter("(API ", "")
                .substringBefore(")")
                .toIntOrNull()
                ?: diagnostics.sdkInt

            val stackStart = lines.indexOfFirst { it.trim() == "STACK TRACE" }
            val breadcrumbsStart = lines.indexOfFirst { it.trim().startsWith("RECENT LOG BREADCRUMBS") }
            val footerIdx = lines.indexOfLast { it.startsWith("====") }

            val stackTrace = if (stackStart >= 0) {
                val from = (stackStart + 2).coerceAtMost(lines.size)
                val to = when {
                    breadcrumbsStart > from -> (breadcrumbsStart - 1).coerceAtLeast(from)
                    footerIdx > from -> footerIdx
                    else -> lines.size
                }
                lines.subList(from, to).joinToString("\n").trim()
            } else {
                content.trim()
            }

            val breadcrumbs = if (breadcrumbsStart >= 0) {
                val from = (breadcrumbsStart + 2).coerceAtMost(lines.size)
                val to = if (footerIdx > from) footerIdx else lines.size
                lines.subList(from, to).filter { it.isNotBlank() }
            } else {
                emptyList()
            }

            CrashReport(
                id = id,
                timestampMs = timestampMs,
                threadName = threadName,
                exceptionType = exceptionType,
                exceptionMessage = exceptionMsg,
                stackTrace = stackTrace,
                diagnostics = DeviceDiagnostics(
                    appVersion = parsedVersion,
                    versionCode = parsedCode,
                    androidVersion = parsedAndroid,
                    sdkInt = parsedSdk,
                    deviceManufacturer = "",
                    deviceModel = deviceModelLine.ifBlank { diagnostics.deviceDisplayName },
                    supportedAbis = abiLine
                ),
                recentLogs = breadcrumbs,
                fileName = file.name
            )
        }
    }

    private fun listRotatedLogFilesLocked(): List<File> {
        return logsDir.listFiles { f ->
            f.isFile &&
                f.name != ACTIVE_LOG_FILE_NAME &&
                f.name.startsWith(ROTATED_LOG_PREFIX) &&
                f.name.endsWith(".log")
        }?.sortedBy { it.name } ?: emptyList()
    }

    private fun listCrashFilesOldestFirstLocked(): List<File> {
        return crashesDir.listFiles { f ->
            f.isFile && f.name.startsWith(CRASH_FILE_PREFIX) && f.name.endsWith(".txt")
        }?.sortedBy { it.name } ?: emptyList()
    }

    private fun computeTotalStorageBytesLocked(): Long {
        val logBytes = logsDir.listFiles()?.sumOf { if (it.isFile) it.length() else 0L } ?: 0L
        val crashBytes = crashesDir.listFiles()?.sumOf { if (it.isFile) it.length() else 0L } ?: 0L
        return logBytes + crashBytes
    }

    private fun refreshStorageUsageLocked() {
        _storageUsageBytes.value = computeTotalStorageBytesLocked()
    }

    private fun readConfiguredStorageLimit(): LogStorageLimit {
        return safeRunOrNull {
            if (!configFile.exists()) return@safeRunOrNull LogStorageLimit.DEFAULT
            val props = Properties()
            configFile.inputStream().use { props.load(it) }
            LogStorageLimit.fromNameOrDefault(props.getProperty(PROP_STORAGE_LIMIT))
        } ?: LogStorageLimit.DEFAULT
    }

    private fun writeConfiguredStorageLimitLocked(limit: LogStorageLimit) {
        safeRun {
            baseDir.mkdirs()
            val props = Properties().apply {
                setProperty(PROP_STORAGE_LIMIT, limit.name)
            }
            FileOutputStream(configFile).use { fos ->
                props.store(fos, "ImageConv Developer Logging Config")
            }
        }
    }

    private inline fun safeRun(block: () -> Unit) {
        try {
            block()
        } catch (_: Throwable) {
            // Logging must never crash the application.
        }
    }

    private inline fun <T> safeRunOrNull(block: () -> T): T? {
        return try {
            block()
        } catch (_: Throwable) {
            null
        }
    }

    companion object {
        private const val ACTIVE_LOG_FILE_NAME = "app_log_current.log"
        private const val ROTATED_LOG_PREFIX = "app_log_"
        private const val CRASH_FILE_PREFIX = "crash_"
        private const val PROP_STORAGE_LIMIT = "max_storage_limit"
    }
}
