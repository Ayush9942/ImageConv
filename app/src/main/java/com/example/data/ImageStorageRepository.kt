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

data class SavedOutputHandle(
    val uri: Uri,
    val actualFileName: String,
    val relativePath: String,
    val sizeBytes: Long
)

/**
 * Handles reading metadata for picked image URIs and saving converted output files
 * into Pictures/PixelConvert using Scoped Storage (API 29+) or MediaScanner + FileProvider (API 26–28).
 */
class ImageStorageRepository(private val context: Context) {

    companion object {
        const val OUTPUT_SUBFOLDER = "ImageConv"
        val RELATIVE_PICTURES_PATH: String = "${Environment.DIRECTORY_PICTURES}/$OUTPUT_SUBFOLDER"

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

            // Strip trailing known image extension if user accidentally included one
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
     * Creates an output file in Pictures/PixelConvert, streams encoded bytes into it via [writeContent],
     * finalizes MediaStore visibility, and returns the saved URI and final file size.
     */
    @Throws(IOException::class)
    fun saveImage(
        baseFileName: String,
        outputFormat: OutputFormat,
        writeContent: (OutputStream) -> Unit
    ): SavedOutputHandle {
        val sanitizedBase = sanitizeBaseFileName(baseFileName)
        val desiredFileName = "$sanitizedBase.${outputFormat.extension}"

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveWithMediaStore(desiredFileName, outputFormat, writeContent)
        } else {
            saveLegacyExternalPictures(sanitizedBase, outputFormat, writeContent)
        }
    }

    private fun saveWithMediaStore(
        desiredFileName: String,
        outputFormat: OutputFormat,
        writeContent: (OutputStream) -> Unit
    ): SavedOutputHandle {
        val resolver = context.contentResolver
        val contentValues = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, desiredFileName)
            put(MediaStore.Images.Media.MIME_TYPE, outputFormat.mimeType)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, RELATIVE_PICTURES_PATH)
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }

        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }

        val uri = resolver.insert(collection, contentValues)
            ?: throw IOException("Unable to create entry in Pictures/ImageConv.")

        var bytesWritten = 0L
        try {
            val rawOut = resolver.openOutputStream(uri)
                ?: throw IOException("Unable to open output stream for converted image.")
            CountingOutputStream(rawOut).use { countingOut ->
                writeContent(countingOut)
                countingOut.flush()
                bytesWritten = countingOut.bytesWritten
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val finalizeValues = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                resolver.update(uri, finalizeValues, null, null)
            }

            val finalName = queryDisplayName(uri) ?: desiredFileName
            return SavedOutputHandle(
                uri = uri,
                actualFileName = finalName,
                relativePath = "$RELATIVE_PICTURES_PATH/$finalName",
                sizeBytes = bytesWritten
            )
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            if (t is IOException) throw t
            throw IOException("Failed to save converted image: ${t.message}", t)
        }
    }

    @Suppress("DEPRECATION")
    private fun saveLegacyExternalPictures(
        sanitizedBase: String,
        outputFormat: OutputFormat,
        writeContent: (OutputStream) -> Unit
    ): SavedOutputHandle {
        val picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        val targetDir = File(picturesDir, OUTPUT_SUBFOLDER)
        if (!targetDir.exists() && !targetDir.mkdirs()) {
            throw IOException("Unable to create folder Pictures/$OUTPUT_SUBFOLDER.")
        }

        var candidate = File(targetDir, "$sanitizedBase.${outputFormat.extension}")
        var suffix = 1
        while (candidate.exists()) {
            candidate = File(targetDir, "${sanitizedBase}_$suffix.${outputFormat.extension}")
            suffix++
        }

        var bytesWritten = 0L
        try {
            CountingOutputStream(FileOutputStream(candidate)).use { countingOut ->
                writeContent(countingOut)
                countingOut.flush()
                bytesWritten = countingOut.bytesWritten
            }
        } catch (t: Throwable) {
            runCatching { if (candidate.exists()) candidate.delete() }
            if (t is IOException) throw t
            throw IOException("Failed to write converted image: ${t.message}", t)
        }

        MediaScannerConnection.scanFile(
            context,
            arrayOf(candidate.absolutePath),
            arrayOf(outputFormat.mimeType),
            null
        )

        val shareableUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            candidate
        )

        return SavedOutputHandle(
            uri = shareableUri,
            actualFileName = candidate.name,
            relativePath = "$RELATIVE_PICTURES_PATH/${candidate.name}",
            sizeBytes = bytesWritten
        )
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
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
                } else {
                    null
                }
            }
        }.getOrNull()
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
