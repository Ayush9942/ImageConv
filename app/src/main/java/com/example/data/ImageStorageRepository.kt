package com.example.data

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SourceFileMetadata(
    val displayName: String,
    val baseName: String,
    val sizeBytes: Long,
    val mimeType: String?
)

data class TempOutputHandle(
    val file: File,
    val shareUri: Uri,
    val actualFileName: String,
    val sizeBytes: Long
)

/**
 * Handles reading metadata for picked image URIs, managing temporary conversion cache files
 * (so the app never creates permanent storage folders on its own), and transferring converted
 * images to the device Gallery on demand.
 */
class ImageStorageRepository(private val context: Context) {

    companion object {
        private const val SOURCE_CACHE_DIR = "source"
        private const val CONVERTED_CACHE_DIR = "converted"

        private val KNOWN_IMAGE_EXTENSIONS = setOf(
            "jpg", "jpeg", "png", "webp", "bmp", "gif", "heic", "heif", "avif"
        )

        /**
         * Sanitizes a user-provided filename base, removing illegal characters and redundant extensions.
         */
        fun sanitizeBaseFileName(rawInput: String): String {
            var cleaned = rawInput
                .trim()
                .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
                .replace(Regex("\\s+"), " ")
                .trim('.', ' ')

            val lastDot = cleaned.lastIndexOf('.')
            if (lastDot > 0) {
                val ext = cleaned.substring(lastDot + 1).lowercase(Locale.ROOT)
                if (ext in KNOWN_IMAGE_EXTENSIONS) {
                    cleaned = cleaned.substring(0, lastDot).trim('.', ' ')
                }
            }

            if (cleaned.isBlank()) {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                return "ImageConv_$stamp"
            }

            return cleaned.take(80)
        }

        fun stripExtension(displayName: String): String {
            val lastDot = displayName.lastIndexOf('.')
            return if (lastDot > 0) displayName.substring(0, lastDot) else displayName
        }

        fun formatFileSize(bytes: Long): String {
            if (bytes <= 0L) return "0 B"
            val kb = 1024.0
            val mb = kb * 1024.0
            val gb = mb * 1024.0
            return when {
                bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
                bytes >= mb -> String.format(Locale.US, "%.2f MB", bytes / mb)
                bytes >= kb -> String.format(Locale.US, "%.1f KB", bytes / kb)
                else -> "$bytes B"
            }
        }
    }

    fun querySourceMetadata(uri: Uri): SourceFileMetadata {
        val resolver = context.contentResolver
        val mimeType = resolver.getType(uri)
        var displayName: String? = null
        var sizeBytes = -1L

        runCatching {
            resolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        displayName = cursor.getString(nameIdx)
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        sizeBytes = cursor.getLong(sizeIdx)
                    }
                }
            }
        }

        if (sizeBytes < 0L) {
            runCatching {
                resolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                    if (afd.length >= 0L) sizeBytes = afd.length
                }
            }
        }

        val resolvedName = displayName?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "image"

        return SourceFileMetadata(
            displayName = resolvedName,
            baseName = sanitizeBaseFileName(stripExtension(resolvedName)),
            sizeBytes = sizeBytes.coerceAtLeast(0L),
            mimeType = mimeType
        )
    }

    /**
     * Copies a picked image URI into a single temporary cache file so subsequent decoding
     * and conversion remain reliable even if the temporary Picker/Share URI grant expires.
     */
    @Throws(IOException::class)
    fun copySourceToTempCache(uri: Uri): File {
        val dir = File(context.cacheDir, SOURCE_CACHE_DIR).apply { mkdirs() }
        dir.listFiles()?.forEach { runCatching { it.delete() } }

        val target = File(dir, "active_source.tmp")
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Could not open the selected image file.")

        input.use { src ->
            FileOutputStream(target).use { dst ->
                src.copyTo(dst, bufferSize = 32 * 1024)
                dst.flush()
            }
        }
        return target
    }

    /**
     * Writes the encoded converted image to temporary app cache (not permanent device storage)
     * and exposes a shareable FileProvider URI for immediate preview, open, or share.
     */
    @Throws(IOException::class)
    fun writeConvertedToTempCache(
        baseFileName: String,
        outputFormat: OutputFormat,
        writeContent: (OutputStream) -> Unit
    ): TempOutputHandle {
        val dir = File(context.cacheDir, CONVERTED_CACHE_DIR).apply { mkdirs() }
        dir.listFiles()?.forEach { runCatching { it.delete() } }

        val sanitizedBase = sanitizeBaseFileName(baseFileName)
        val fileName = "$sanitizedBase.${outputFormat.extension}"
        val outFile = File(dir, fileName)

        var bytesWritten = 0L
        try {
            CountingOutputStream(FileOutputStream(outFile)).use { countingOut ->
                writeContent(countingOut)
                countingOut.flush()
                bytesWritten = countingOut.bytesWritten
            }
        } catch (t: Throwable) {
            runCatching { if (outFile.exists()) outFile.delete() }
            if (t is IOException) throw t
            throw IOException("Failed to encode converted image: ${t.message}", t)
        }

        val shareUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )

        return TempOutputHandle(
            file = outFile,
            shareUri = shareUri,
            actualFileName = fileName,
            sizeBytes = bytesWritten
        )
    }

    /**
     * Transfers an already-converted temporary image file directly to the device Gallery
     * (standard Pictures collection via MediaStore on Android 10+, or Pictures + MediaScanner on Android 8–9).
     */
    @Throws(IOException::class)
    fun transferToGallery(
        tempFile: File,
        fileName: String,
        outputFormat: OutputFormat
    ): Uri {
        if (!tempFile.exists()) {
            throw IOException("Converted image is no longer available. Please convert again.")
        }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            transferWithMediaStore(tempFile, fileName, outputFormat)
        } else {
            transferLegacyPictures(tempFile, fileName, outputFormat)
        }
    }

    fun clearTempFiles() {
        runCatching {
            File(context.cacheDir, SOURCE_CACHE_DIR).listFiles()?.forEach { it.delete() }
            File(context.cacheDir, CONVERTED_CACHE_DIR).listFiles()?.forEach { it.delete() }
        }
    }

    private fun transferWithMediaStore(
        tempFile: File,
        fileName: String,
        outputFormat: OutputFormat
    ): Uri {
        val resolver = context.contentResolver
        val contentValues = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, outputFormat.mimeType)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES)
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }

        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }

        val uri = resolver.insert(collection, contentValues)
            ?: throw IOException("Unable to transfer image to Gallery.")

        try {
            val out = resolver.openOutputStream(uri)
                ?: throw IOException("Unable to open Gallery output stream.")
            out.use { dst ->
                FileInputStream(tempFile).use { src ->
                    src.copyTo(dst, bufferSize = 32 * 1024)
                    dst.flush()
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val finalizeValues = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                resolver.update(uri, finalizeValues, null, null)
            }
            return uri
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            if (t is IOException) throw t
            throw IOException("Failed to transfer image to Gallery: ${t.message}", t)
        }
    }

    @Suppress("DEPRECATION")
    private fun transferLegacyPictures(
        tempFile: File,
        fileName: String,
        outputFormat: OutputFormat
    ): Uri {
        val picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        if (!picturesDir.exists() && !picturesDir.mkdirs()) {
            throw IOException("Unable to access Pictures directory.")
        }

        val base = stripExtension(fileName)
        var candidate = File(picturesDir, "$base.${outputFormat.extension}")
        var suffix = 1
        while (candidate.exists()) {
            candidate = File(picturesDir, "${base}_$suffix.${outputFormat.extension}")
            suffix++
        }

        try {
            FileInputStream(tempFile).use { src ->
                FileOutputStream(candidate).use { dst ->
                    src.copyTo(dst, bufferSize = 32 * 1024)
                    dst.flush()
                }
            }
        } catch (t: Throwable) {
            runCatching { if (candidate.exists()) candidate.delete() }
            if (t is IOException) throw t
            throw IOException("Failed to save image to Gallery: ${t.message}", t)
        }

        MediaScannerConnection.scanFile(
            context,
            arrayOf(candidate.absolutePath),
            arrayOf(outputFormat.mimeType),
            null
        )

        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            candidate
        )
    }

    private class CountingOutputStream(private val delegate: OutputStream) : OutputStream() {
        var bytesWritten: Long = 0L
            private set

        override fun write(b: Int) {
            delegate.write(b)
            bytesWritten++
        }

        override fun write(b: ByteArray) {
            delegate.write(b)
            bytesWritten += b.size
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            delegate.write(b, off, len)
            bytesWritten += len
        }

        override fun flush() = delegate.flush()
        override fun close() = delegate.close()
    }
}
