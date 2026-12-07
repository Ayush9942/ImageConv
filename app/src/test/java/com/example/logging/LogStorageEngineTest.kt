package com.example.logging

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File

class LogStorageEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val testDiagnostics = DeviceDiagnostics(
        appVersion = "2.0",
        versionCode = 2,
        androidVersion = "15",
        sdkInt = 35,
        deviceManufacturer = "Google",
        deviceModel = "Pixel 9",
        supportedAbis = "arm64-v8a"
    )

    @Test
    fun logsPersistAcrossRestartAndPreserveLevelsAndStackTraces() {
        val baseDir = tempFolder.newFolder("dev_logs_persist")
        val engine = LogStorageEngine(baseDir = baseDir, diagnostics = testDiagnostics)

        engine.log(LogLevel.DEBUG, "ImageConverter", "Start convertImage (target=WEBP)")
        engine.log(LogLevel.INFO, "PdfTools", "Completed mergePdfs in 120ms")
        engine.log(LogLevel.WARNING, "DocScanner", "Degenerate polygon fallback")
        engine.log(
            level = LogLevel.ERROR,
            tag = "ImageConverter",
            message = "Conversion failed for WEBP",
            throwable = IllegalStateException("Simulated encoder error")
        )
        engine.flushSync()
        engine.shutdown()

        // Simulate app restart by creating a brand-new LogStorageEngine on the same directory
        val restartedEngine = LogStorageEngine(baseDir = baseDir, diagnostics = testDiagnostics)
        val recovered = restartedEngine.logs.value
        restartedEngine.shutdown()

        assertEquals(4, recovered.size)
        assertEquals(LogLevel.DEBUG, recovered[0].level)
        assertEquals(LogLevel.INFO, recovered[1].level)
        assertEquals(LogLevel.WARNING, recovered[2].level)
        assertEquals(LogLevel.ERROR, recovered[3].level)
        assertTrue(recovered[3].throwableSummary?.contains("Simulated encoder error") == true)
        assertTrue(recovered[3].stackTrace?.contains("IllegalStateException") == true)
    }

    @Test
    fun crashRecoverySavesReportSynchronouslyAndRecoversAfterRestart() {
        val baseDir = tempFolder.newFolder("dev_logs_crash_recovery")
        val firstSession = LogStorageEngine(baseDir = baseDir, diagnostics = testDiagnostics)

        // Add breadcrumbs leading up to the crash
        firstSession.log(LogLevel.INFO, "Navigation", "Opened tool route: tool_converter")
        firstSession.log(LogLevel.DEBUG, "ImageConverter", "Start convertImage (target=PNG)")

        val simulatedCrash = RuntimeException("Simulated fatal crash during bitmap encoding")
        val savedReport = firstSession.recordCrashSync(
            threadName = "main",
            throwable = simulatedCrash
        )
        assertNotNull(savedReport)
        firstSession.shutdown()

        // Simulate full process restart and reload from internal storage
        val restartedSession = LogStorageEngine(baseDir = baseDir, diagnostics = testDiagnostics)
        val recoveredReports = restartedSession.crashReports.value
        val recoveredLogs = restartedSession.logs.value
        restartedSession.shutdown()

        assertEquals(1, recoveredReports.size)
        val crash = recoveredReports.first()
        assertEquals("main", crash.threadName)
        assertEquals("java.lang.RuntimeException", crash.exceptionType)
        assertTrue(crash.exceptionMessage.contains("Simulated fatal crash"))
        assertTrue(crash.stackTrace.contains("RuntimeException"))
        assertEquals("2.0", crash.diagnostics.appVersion)
        assertEquals("15", crash.diagnostics.androidVersion)
        assertEquals(35, crash.diagnostics.sdkInt)
        assertTrue(crash.diagnostics.deviceDisplayName.contains("Pixel 9"))
        assertTrue(crash.recentLogs.any { it.contains("Opened tool route: tool_converter") })
        assertTrue(recoveredLogs.any { it.tag == "CrashHandler" && it.level == LogLevel.ERROR })
    }

    @Test
    fun logExportGeneratesCompleteTxtFileWithDiagnosticsLogsAndCrashReports() {
        val baseDir = tempFolder.newFolder("dev_logs_export")
        val engine = LogStorageEngine(baseDir = baseDir, diagnostics = testDiagnostics)

        engine.log(LogLevel.INFO, "PdfTools", "Completed imagesToPdf in 85ms")
        engine.log(LogLevel.WARNING, "FileIO", "Temporary cache cleanup warning")
        engine.recordCrashSync("worker-1", IllegalArgumentException("Bad PDF stream"))

        // 1. Test export to OutputStream (used by Android SAF CreateDocument)
        val streamOut = ByteArrayOutputStream()
        val streamOk = engine.exportLogsToStream(
            outputStream = streamOut,
            entries = engine.logs.value,
            includeCrashReports = true,
            filterSummary = "All levels"
        )
        assertTrue(streamOk)
        val exportedText = streamOut.toString(Charsets.UTF_8.name())

        assertTrue(exportedText.contains("IMAGECONV DEVELOPER DIAGNOSTIC LOG EXPORT"))
        assertTrue(exportedText.contains("ImageConv v2.0 (code 2)"))
        assertTrue(exportedText.contains("Android 15 (API 35)"))
        assertTrue(exportedText.contains("Google Pixel 9"))
        assertTrue(exportedText.contains("Completed imagesToPdf in 85ms"))
        assertTrue(exportedText.contains("IMAGECONV CRASH REPORT"))
        assertTrue(exportedText.contains("Bad PDF stream"))

        // 2. Test export directly to a .txt file
        val txtFile = File(tempFolder.root, "exported_logs.txt")
        val fileOk = engine.exportLogsToFile(txtFile)
        assertTrue(fileOk)
        assertTrue(txtFile.exists())
        assertTrue(txtFile.readText(Charsets.UTF_8).contains("Completed imagesToPdf in 85ms"))

        engine.shutdown()
    }

    @Test
    fun logRotationAndConfigurableStorageLimitKeepDiskUsageBounded() {
        val baseDir = tempFolder.newFolder("dev_logs_rotation")
        val engine = LogStorageEngine(baseDir = baseDir, diagnostics = testDiagnostics)
        engine.setStorageLimit(LogStorageLimit.KB_512)

        // Write ~750 KB of log payload to trigger multiple rotations and old-segment pruning
        val filler = "A".repeat(400)
        repeat(1800) { idx ->
            engine.log(LogLevel.DEBUG, "StressTest", "Entry #$idx $filler")
            if (idx % 60 == 0) {
                engine.flushSync()
            }
        }
        engine.flushSync()

        val logsDir = File(baseDir, "logs")
        val allLogFiles = logsDir.listFiles()?.toList().orEmpty()
        assertTrue("Expected rotated log files to be created", allLogFiles.isNotEmpty())
        assertTrue(
            "Expected total storage usage (${engine.storageUsageBytes.value}) <= ${LogStorageLimit.KB_512.maxTotalBytes}",
            engine.storageUsageBytes.value <= LogStorageLimit.KB_512.maxTotalBytes
        )

        // Verify persisted limit survives restart
        engine.shutdown()
        val restarted = LogStorageEngine(baseDir = baseDir, diagnostics = testDiagnostics)
        assertEquals(LogStorageLimit.KB_512, restarted.storageLimit.value)
        restarted.shutdown()
    }

    @Test
    fun sanitizerRedactsSensitiveBase64PathsUrisAndPasswords() {
        val fakeBase64 = "data:image/png;base64," + "A".repeat(120)
        val fakeRawBase64 = "B".repeat(100) + "=="
        val raw = "Failed opening /storage/emulated/0/DCIM/Camera/private_photo.jpg " +
            "uri=content://media/external/images/media/4291 " +
            "payload=$fakeBase64 raw=$fakeRawBase64 password=MySecretPassword123"

        val sanitized = LogSanitizer.sanitize(raw)

        assertFalse(sanitized.contains("private_photo.jpg"))
        assertFalse(sanitized.contains("4291"))
        assertFalse(sanitized.contains("AAAA"))
        assertFalse(sanitized.contains("BBBB"))
        assertFalse(sanitized.contains("MySecretPassword123"))
        assertTrue(sanitized.contains("[redacted-device-path]"))
        assertTrue(sanitized.contains("[redacted-data-uri]"))
        assertTrue(sanitized.contains("[redacted-base64]"))
        assertTrue(sanitized.contains("password=[redacted]"))
    }

    @Test
    fun clearLogsAndCorruptFilesNeverCrashLoggingEngine() {
        val baseDir = tempFolder.newFolder("dev_logs_resilience")
        val logsDir = File(baseDir, "logs").apply { mkdirs() }
        File(logsDir, "app_log_current.log").writeText("corrupt_line_without_tabs\n\n123\tnot_a_timestamp\tI\ttag\tmsg\n")

        val engine = LogStorageEngine(baseDir = baseDir, diagnostics = testDiagnostics)
        assertEquals(0, engine.logs.value.size)

        engine.log(LogLevel.INFO, "Test", "Healthy entry after corrupt line")
        engine.flushSync()
        assertEquals(1, engine.logs.value.size)

        val report = engine.recordCrashSync("main", IllegalStateException("Test crash"))
        assertNotNull(report)
        assertEquals(1, engine.crashReports.value.size)

        engine.clearLogs()
        assertTrue(engine.logs.value.isEmpty())
        // Clearing logs should preserve saved crash reports
        assertEquals(1, engine.crashReports.value.size)

        engine.deleteCrashReport(report!!.id)
        assertTrue(engine.crashReports.value.isEmpty())
        engine.shutdown()
    }
}
