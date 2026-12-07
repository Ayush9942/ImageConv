package com.example.logging

import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class LogLevel(
    val shortCode: String,
    val label: String,
    val priority: Int
) {
    DEBUG("D", "DEBUG", 1),
    INFO("I", "INFO", 2),
    WARNING("W", "WARNING", 3),
    ERROR("E", "ERROR", 4);

    companion object {
        fun fromShortOrLabel(raw: String): LogLevel {
            val upper = raw.trim().uppercase(Locale.ROOT)
            return entries.firstOrNull { it.shortCode == upper || it.label == upper } ?: INFO
        }
    }
}

/**
 * Configurable maximum local storage cap for rotated logs and crash reports
 * stored inside the app's private internal storage.
 */
enum class LogStorageLimit(
    val label: String,
    val maxTotalBytes: Long,
    val maxSegmentBytes: Long
) {
    KB_512("512 KB", 512L * 1024L, 128L * 1024L),
    MB_1("1 MB", 1024L * 1024L, 256L * 1024L),
    MB_2("2 MB", 2L * 1024L * 1024L, 512L * 1024L),
    MB_5("5 MB", 5L * 1024L * 1024L, 1024L * 1024L),
    MB_10("10 MB", 10L * 1024L * 1024L, 2L * 1024L * 1024L);

    companion object {
        val DEFAULT = MB_1

        fun fromNameOrDefault(name: String?): LogStorageLimit {
            if (name.isNullOrBlank()) return DEFAULT
            return entries.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) } ?: DEFAULT
        }
    }
}

data class DeviceDiagnostics(
    val appVersion: String,
    val versionCode: Int,
    val androidVersion: String,
    val sdkInt: Int,
    val deviceManufacturer: String,
    val deviceModel: String,
    val supportedAbis: String
) {
    val deviceDisplayName: String
        get() {
            val mfr = deviceManufacturer.trim()
            val model = deviceModel.trim()
            return if (mfr.isBlank() || model.startsWith(mfr, ignoreCase = true)) {
                model.ifBlank { "Unknown Device" }
            } else {
                "$mfr $model"
            }
        }

    fun toHeaderBlock(): String = buildString {
        appendLine("App Version     : ImageConv v$appVersion (code $versionCode)")
        appendLine("Android Version : Android $androidVersion (API $sdkInt)")
        appendLine("Device Model    : $deviceDisplayName")
        if (supportedAbis.isNotBlank()) {
            appendLine("ABI             : $supportedAbis")
        }
    }.trimEnd()
}

data class LogEntry(
    val id: Long,
    val timestampMs: Long,
    val level: LogLevel,
    val tag: String,
    val message: String,
    val throwableSummary: String? = null,
    val stackTrace: String? = null
) {
    fun formattedTimeShort(): String = LogTimeFormatter.formatShortTime(timestampMs)

    fun formattedTimestampFull(): String = LogTimeFormatter.formatFullTimestamp(timestampMs)

    fun toSingleLineSummary(): String {
        val base = "[${formattedTimestampFull()}] [${level.label}] [$tag] $message"
        return if (!throwableSummary.isNullOrBlank()) "$base | $throwableSummary" else base
    }

    fun toDetailedText(): String = buildString {
        append(toSingleLineSummary())
        if (!stackTrace.isNullOrBlank()) {
            appendLine()
            append(stackTrace.trimEnd())
        }
    }

    fun serializeRecord(): String {
        val parts = listOf(
            id.toString(),
            timestampMs.toString(),
            level.shortCode,
            escapeField(tag),
            escapeField(message),
            escapeField(throwableSummary.orEmpty()),
            escapeField(stackTrace.orEmpty())
        )
        return parts.joinToString("\t")
    }

    companion object {
        fun parseRecord(line: String, fallbackId: Long): LogEntry? {
            if (line.isBlank()) return null
            val parts = line.split('\t')
            if (parts.size < 5) return null
            val id = parts[0].toLongOrNull() ?: fallbackId
            val timestamp = parts[1].toLongOrNull() ?: return null
            val level = LogLevel.fromShortOrLabel(parts[2])
            val tag = unescapeField(parts[3]).ifBlank { "App" }
            val message = unescapeField(parts[4])
            val summary = parts.getOrNull(5)?.let { unescapeField(it) }?.takeIf { it.isNotBlank() }
            val trace = parts.getOrNull(6)?.let { unescapeField(it) }?.takeIf { it.isNotBlank() }
            return LogEntry(
                id = id,
                timestampMs = timestamp,
                level = level,
                tag = tag,
                message = message,
                throwableSummary = summary,
                stackTrace = trace
            )
        }

        private fun escapeField(raw: String): String {
            if (raw.isEmpty()) return ""
            val sb = StringBuilder(raw.length + 16)
            for (ch in raw) {
                when (ch) {
                    '\\' -> sb.append("\\\\")
                    '\t' -> sb.append("\\t")
                    '\n' -> sb.append("\\n")
                    '\r' -> sb.append("\\r")
                    else -> sb.append(ch)
                }
            }
            return sb.toString()
        }

        private fun unescapeField(escaped: String): String {
            if (escaped.isEmpty() || !escaped.contains('\\')) return escaped
            val sb = StringBuilder(escaped.length)
            var i = 0
            while (i < escaped.length) {
                val ch = escaped[i]
                if (ch == '\\' && i + 1 < escaped.length) {
                    when (escaped[i + 1]) {
                        '\\' -> sb.append('\\')
                        't' -> sb.append('\t')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        else -> {
                            sb.append('\\')
                            sb.append(escaped[i + 1])
                        }
                    }
                    i += 2
                } else {
                    sb.append(ch)
                    i++
                }
            }
            return sb.toString()
        }
    }
}

data class CrashReport(
    val id: String,
    val timestampMs: Long,
    val threadName: String,
    val exceptionType: String,
    val exceptionMessage: String,
    val stackTrace: String,
    val diagnostics: DeviceDiagnostics,
    val recentLogs: List<String>,
    val fileName: String
) {
    fun formattedTimestamp(): String = LogTimeFormatter.formatFullTimestamp(timestampMs)

    fun toPlainTextReport(): String = buildString {
        appendLine("============================================================")
        appendLine("IMAGECONV CRASH REPORT")
        appendLine("============================================================")
        appendLine("Report ID       : $id")
        appendLine("Timestamp       : ${formattedTimestamp()}")
        appendLine("Timestamp (ms)  : $timestampMs")
        appendLine("Thread          : $threadName")
        appendLine("Exception Type  : $exceptionType")
        appendLine("Exception Msg   : ${exceptionMessage.ifBlank { "(none)" }}")
        appendLine("------------------------------------------------------------")
        appendLine("DEVICE & APP INFO")
        appendLine("------------------------------------------------------------")
        appendLine(diagnostics.toHeaderBlock())
        appendLine("------------------------------------------------------------")
        appendLine("STACK TRACE")
        appendLine("------------------------------------------------------------")
        appendLine(stackTrace.trimEnd())
        if (recentLogs.isNotEmpty()) {
            appendLine("------------------------------------------------------------")
            appendLine("RECENT LOG BREADCRUMBS (${recentLogs.size})")
            appendLine("------------------------------------------------------------")
            recentLogs.forEach { appendLine(it) }
        }
        appendLine("============================================================")
    }

    companion object {
        fun formatThrowableStackTrace(throwable: Throwable, maxChars: Int = 16_000): String {
            return try {
                val sw = StringWriter()
                PrintWriter(sw).use { pw ->
                    throwable.printStackTrace(pw)
                }
                val sanitized = LogSanitizer.sanitize(sw.toString())
                if (sanitized.length > maxChars) {
                    sanitized.take(maxChars) + "\n... [stack trace truncated]"
                } else {
                    sanitized
                }
            } catch (_: Throwable) {
                "${throwable.javaClass.name}: ${LogSanitizer.sanitize(throwable.message.orEmpty())}"
            }
        }
    }
}

internal object LogTimeFormatter {
    private val shortFmt = ThreadLocal.withInitial {
        SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
    }
    private val fullFmt = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
    }
    private val fileStampFmt = ThreadLocal.withInitial {
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
    }

    fun formatShortTime(timestampMs: Long): String {
        return runCatching { shortFmt.get()?.format(Date(timestampMs)) ?: timestampMs.toString() }
            .getOrDefault(timestampMs.toString())
    }

    fun formatFullTimestamp(timestampMs: Long): String {
        return runCatching { fullFmt.get()?.format(Date(timestampMs)) ?: timestampMs.toString() }
            .getOrDefault(timestampMs.toString())
    }

    fun formatFileTimestamp(timestampMs: Long = System.currentTimeMillis()): String {
        return runCatching { fileStampFmt.get()?.format(Date(timestampMs)) ?: timestampMs.toString() }
            .getOrDefault(timestampMs.toString())
    }
}
