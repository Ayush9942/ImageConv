package com.example.data

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.logging.AppLogger
import com.example.logging.LogSanitizer
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException

data class ExportableFile(
    val file: File,
    val fileName: String,
    val mimeType: String,
    val isImage: Boolean,
    val outputFormat: OutputFormat? = null,
    val width: Int = 0,
    val height: Int = 0,
    val sizeBytes: Long = file.length(),
    val originalSizeBytes: Long = 0L
)

/**
 * Shared file I/O, SAF export, Gallery transfer, Open, and Share helper used consistently
 * across all ImageConv v2.0 tools. Never modifies or overwrites original user files.
 */
object ToolkitExportHelper {

    private const val EXPORTS_DIR = "exports"
    private const val SCANNER_DIR = "scanner"

    fun exportsDir(context: Context): File {
        return File(context.cacheDir, EXPORTS_DIR).apply { mkdirs() }
    }

    fun scannerDir(context: Context): File {
        return File(context.cacheDir, SCANNER_DIR).apply { mkdirs() }
    }

    fun createTempExportFile(
        context: Context,
        baseName: String,
        extension: String,
        cleanSubfolder: String? = null
    ): File {
        val dir = if (cleanSubfolder != null) {
            File(exportsDir(context), cleanSubfolder).apply { mkdirs() }
        } else {
            exportsDir(context)
        }
        val cleanBase = ImageStorageRepository.sanitizeBaseFileName(baseName)
        val ext = extension.trimStart('.').lowercase()
        var candidate = File(dir, "$cleanBase.$ext")
        var idx = 1
        while (candidate.exists()) {
            candidate = File(dir, "${cleanBase}_$idx.$ext")
            idx++
        }
        return candidate
    }

    fun clearExportsSubfolder(context: Context, subfolder: String) {
        runCatching {
            File(exportsDir(context), subfolder).listFiles()?.forEach { it.delete() }
        }
    }

    fun clearAllToolCache(context: Context) {
        AppLogger.i("FileIO", "Clearing temporary tool cache directories")
        runCatching {
            exportsDir(context).deleteRecursively()
            scannerDir(context).deleteRecursively()
            ImageStorageRepository(context).clearTempFiles()
        }.onFailure { t ->
            AppLogger.w("FileIO", "Partial failure while clearing tool cache", t)
        }
    }

    fun copyUriToTempFile(context: Context, uri: Uri, prefix: String, extension: String): File =
        AppLogger.traceOperation(
            tag = "FileIO",
            operation = "loadFile",
            details = "type=.$extension, prefix=$prefix",
            onSuccessDetails = { f -> "loaded ${f.length()}B" }
        ) {
            val dir = File(exportsDir(context), "inputs").apply { mkdirs() }
            val file = File(dir, "${prefix}_${System.currentTimeMillis()}.${extension.trimStart('.')}")
            val input = context.contentResolver.openInputStream(uri)
                ?: throw IOException("Could not open selected file.")
            input.use { src ->
                FileOutputStream(file).use { dst ->
                    src.copyTo(dst, 32 * 1024)
                    dst.flush()
                }
            }
            file
        }

    fun queryDisplayName(context: Context, uri: Uri, fallback: String = "document"): String {
        val fromCursor = runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && !cursor.isNull(idx)) cursor.getString(idx) else null
                } else null
            }
        }.getOrNull()
        return fromCursor?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: fallback
    }

    fun querySizeBytes(context: Context, uri: Uri): Long {
        val fromCursor: Long = runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else -1L
                } else -1L
            } ?: -1L
        }.getOrDefault(-1L)
        if (fromCursor >= 0L) return fromCursor
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: 0L
        }.getOrDefault(0L).coerceAtLeast(0L)
    }

    fun getShareUri(context: Context, file: File): Uri {
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    @Throws(IOException::class)
    fun copyFileToDocumentUri(context: Context, sourceFile: File, destUri: Uri) {
        AppLogger.traceOperation(
            tag = "FileIO",
            operation = "saveDocument",
            details = LogSanitizer.safeFileDescriptor(sourceFile.name, sourceFile.length())
        ) {
            val out = context.contentResolver.openOutputStream(destUri)
                ?: throw IOException("Unable to open destination file.")
            out.use { dst ->
                FileInputStream(sourceFile).use { src ->
                    src.copyTo(dst, 32 * 1024)
                    dst.flush()
                }
            }
        }
    }

    @Throws(IOException::class)
    fun saveExportableImageToGallery(context: Context, item: ExportableFile): Uri =
        AppLogger.traceOperation(
            tag = "FileIO",
            operation = "saveImageToGallery",
            details = "mime=${item.mimeType}, size=${item.sizeBytes}B"
        ) {
            val format = item.outputFormat ?: guessOutputFormat(item.fileName, item.mimeType)
            ImageStorageRepository(context).transferToGallery(
                tempFile = item.file,
                fileName = item.fileName,
                outputFormat = format
            )
        }

    fun guessOutputFormat(fileName: String, mimeType: String): OutputFormat {
        val lower = fileName.lowercase()
        return when {
            lower.endsWith(".png") || mimeType.contains("png") -> OutputFormat.PNG
            lower.endsWith(".webp") || mimeType.contains("webp") -> OutputFormat.WEBP
            lower.endsWith(".bmp") || mimeType.contains("bmp") -> OutputFormat.BMP
            lower.endsWith(".jpeg") -> OutputFormat.JPEG
            else -> OutputFormat.JPG
        }
    }

    fun shareFile(context: Context, item: ExportableFile, chooserTitle: String = "Share file"): Boolean {
        return runCatching {
            val uri = getShareUri(context, item.file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = item.mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                clipData = ClipData.newRawUri(item.fileName, uri)
            }
            context.startActivity(Intent.createChooser(intent, chooserTitle))
            AppLogger.i("FileIO", "Opened share sheet for ${item.mimeType} (${item.sizeBytes}B)")
            true
        }.onFailure { t ->
            AppLogger.e("FileIO", "Failed to share file (${item.mimeType})", t)
        }.getOrDefault(false)
    }

    fun shareMultipleFiles(
        context: Context,
        items: List<ExportableFile>,
        chooserTitle: String = "Share files"
    ): Boolean {
        if (items.isEmpty()) return false
        if (items.size == 1) return shareFile(context, items.first(), chooserTitle)
        return runCatching {
            val uris = ArrayList(items.map { getShareUri(context, it.file) })
            val mime = if (items.all { it.isImage }) "image/*" else "*/*"
            val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = mime
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, chooserTitle))
            AppLogger.i("FileIO", "Opened share sheet for ${items.size} files ($mime)")
            true
        }.onFailure { t ->
            AppLogger.e("FileIO", "Failed to share ${items.size} files", t)
        }.getOrDefault(false)
    }

    fun openFile(context: Context, item: ExportableFile, chooserTitle: String = "Open file"): Boolean {
        return runCatching {
            val uri = getShareUri(context, item.file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, item.mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                clipData = ClipData.newRawUri(item.fileName, uri)
            }
            context.startActivity(Intent.createChooser(intent, chooserTitle))
            AppLogger.i("FileIO", "Opened external viewer for ${item.mimeType} (${item.sizeBytes}B)")
            true
        }.onFailure { t ->
            AppLogger.e("FileIO", "Failed to open external viewer (${item.mimeType})", t)
        }.getOrDefault(false)
    }
}
