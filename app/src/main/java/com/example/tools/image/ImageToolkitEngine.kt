package com.example.tools.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.example.converter.ImageConverter
import com.example.data.ExportableFile
import com.example.data.ImageStorageRepository
import com.example.data.OutputFormat
import com.example.data.ToolkitExportHelper
import com.example.logging.AppLogger
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

enum class ImageFilterPreset(val label: String) {
    ORIGINAL("Original"),
    VIVID("Vivid"),
    WARM("Warm"),
    COOL("Cool"),
    VINTAGE("Vintage"),
    BW("B&W"),
    SEPIA("Sepia"),
    INVERT("Invert")
}

data class ImageEditParams(
    val cropLeft: Float = 0f,
    val cropTop: Float = 0f,
    val cropRight: Float = 1f,
    val cropBottom: Float = 1f,
    val rotationDegrees: Int = 0,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val brightness: Float = 0f,     // -100..100
    val contrast: Float = 1f,       // 0.5..2.0
    val saturation: Float = 1f,     // 0.0..2.0
    val filter: ImageFilterPreset = ImageFilterPreset.ORIGINAL
)

data class ExifMetadata(
    val make: String = "",
    val model: String = "",
    val dateTime: String = "",
    val software: String = "",
    val artist: String = "",
    val copyright: String = "",
    val description: String = "",
    val userComment: String = "",
    val gpsLatitude: String = "",
    val gpsLongitude: String = "",
    // Read-only camera telemetry
    val dimensions: String = "",
    val orientation: String = "",
    val iso: String = "",
    val aperture: String = "",
    val exposureTime: String = "",
    val focalLength: String = ""
)

/**
 * Core processing engine for ImageConv v2.0 Image Tools:
 * Compressor (quality & target KB), Resizer, Editor (crop/rotate/flip/adjust/filters), and EXIF Metadata Editor.
 */
object ImageToolkitEngine {

    fun decodeBoundedBitmap(context: Context, uri: Uri, maxEdge: Int): Bitmap? {
        val temp = runCatching { ToolkitExportHelper.copyUriToTempFile(context, uri, "img", "tmp") }.getOrNull()
        val path = temp?.absolutePath
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        if (path != null) {
            BitmapFactory.decodeFile(path, bounds)
        } else {
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            temp?.delete()
            return null
        }

        val sample = ImageConverter.calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxEdge)
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = if (path != null) {
            BitmapFactory.decodeFile(path, opts)
        } else {
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        } ?: run {
            temp?.delete()
            return null
        }

        val orientation = runCatching {
            if (path != null) {
                ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } else {
                context.contentResolver.openInputStream(uri)?.use {
                    ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                } ?: ExifInterface.ORIENTATION_NORMAL
            }
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        temp?.delete()
        return applyOrientation(raw, orientation)
    }

    fun decodeFullBitmap(context: Context, uri: Uri, maxDimension: Int = 0): Pair<Bitmap, Long> {
        val temp = ToolkitExportHelper.copyUriToTempFile(context, uri, "full", "tmp")
        val origSize = temp.length()
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(temp.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                throw IOException("Unsupported or corrupted image file.")
            }
            val maxPixels = 48_000_000L
            var sample = if (maxDimension > 0) {
                ImageConverter.calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
            } else {
                1
            }
            while ((bounds.outWidth.toLong() / sample) * (bounds.outHeight.toLong() / sample) > maxPixels) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeFile(temp.absolutePath, opts)
                ?: throw IOException("Unable to decode image.")
            val orientation = runCatching {
                ExifInterface(temp.absolutePath).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            return applyOrientation(decoded, orientation) to origSize
        } finally {
            runCatching { temp.delete() }
        }
    }

    /**
     * Compresses an image by fixed quality OR binary-searches compression to meet a target size in KB.
     */
    @Throws(IOException::class)
    fun compressImage(
        context: Context,
        uri: Uri,
        outputFormat: OutputFormat,
        quality: Int,
        targetSizeKb: Int?,
        customName: String?
    ): ExportableFile = AppLogger.traceOperation(
        tag = "ImageTools",
        operation = "compressImage",
        details = "format=${outputFormat.displayName}, quality=$quality, targetKb=${targetSizeKb ?: "auto"}",
        onSuccessDetails = { out -> "${out.width}x${out.height}, ${out.originalSizeBytes}B -> ${out.sizeBytes}B" }
    ) {
        val (source, origSize) = decodeFullBitmap(context, uri)
        val displayName = ToolkitExportHelper.queryDisplayName(context, uri, "compressed")
        val base = customName?.takeIf { it.isNotBlank() }
            ?: "${ImageStorageRepository.stripExtension(displayName)}_compressed"

        var working = source
        try {
            val finalBytes: ByteArray
            if (targetSizeKb != null && targetSizeKb > 0) {
                val targetBytes = targetSizeKb.toLong() * 1024L
                finalBytes = compressToTargetBytes(working, outputFormat, targetBytes) { resized ->
                    if (working !== source && !working.isRecycled) working.recycle()
                    working = resized
                }
            } else {
                finalBytes = encodeToByteArray(working, outputFormat, quality)
            }

            val outFile = ToolkitExportHelper.createTempExportFile(
                context = context,
                baseName = base,
                extension = outputFormat.extension,
                cleanSubfolder = "compressor"
            )
            FileOutputStream(outFile).use { it.write(finalBytes) }

            return@traceOperation ExportableFile(
                file = outFile,
                fileName = outFile.name,
                mimeType = outputFormat.mimeType,
                isImage = true,
                outputFormat = outputFormat,
                width = working.width,
                height = working.height,
                sizeBytes = outFile.length(),
                originalSizeBytes = origSize
            )
        } finally {
            if (working !== source && !working.isRecycled) working.recycle()
            if (!source.isRecycled) source.recycle()
        }
    }

    private fun compressToTargetBytes(
        initialBitmap: Bitmap,
        format: OutputFormat,
        targetBytes: Long,
        onBitmapReplaced: (Bitmap) -> Unit
    ): ByteArray {
        var current = initialBitmap
        val hasAlpha = ImageConverter.detectActualTransparency(current)

        for (scaleStep in 0..4) {
            var low = 5
            var high = 98
            var bestBytes: ByteArray? = null

            while (low <= high) {
                val mid = (low + high) / 2
                val candidate = encodeToByteArray(current, format, mid, hasAlpha)
                if (candidate.size <= targetBytes) {
                    bestBytes = candidate
                    low = mid + 1
                } else {
                    high = mid - 1
                }
            }

            if (bestBytes != null) {
                return bestBytes
            }

            // Even at quality 5 it exceeded targetBytes; gently downscale by 20% and retry
            val nextW = (current.width * 0.8f).roundToInt().coerceAtLeast(64)
            val nextH = (current.height * 0.8f).roundToInt().coerceAtLeast(64)
            if (nextW == current.width && nextH == current.height) break
            val scaled = Bitmap.createScaledBitmap(current, nextW, nextH, true)
            current = scaled
            onBitmapReplaced(scaled)
        }

        return encodeToByteArray(current, format, 10, hasAlpha)
    }

    private fun encodeToByteArray(
        bitmap: Bitmap,
        format: OutputFormat,
        quality: Int,
        hasAlpha: Boolean = ImageConverter.detectActualTransparency(bitmap)
    ): ByteArray {
        return ByteArrayOutputStream().use { baos ->
            ImageConverter.encodeBitmap(bitmap, format, quality, hasAlpha, baos)
            baos.toByteArray()
        }
    }

    /**
     * Resizes an image to exact [targetWidth] x [targetHeight] pixels with bilinear filtering.
     */
    @Throws(IOException::class)
    fun resizeImage(
        context: Context,
        uri: Uri,
        targetWidth: Int,
        targetHeight: Int,
        outputFormat: OutputFormat,
        quality: Int,
        customName: String?
    ): ExportableFile = AppLogger.traceOperation(
        tag = "ImageTools",
        operation = "resizeImage",
        details = "target=${targetWidth}x${targetHeight}, format=${outputFormat.displayName}, quality=$quality",
        onSuccessDetails = { out -> "${out.width}x${out.height}, size=${out.sizeBytes}B" }
    ) {
        val (source, origSize) = decodeFullBitmap(context, uri)
        val safeW = targetWidth.coerceIn(1, 10000)
        val safeH = targetHeight.coerceIn(1, 10000)
        val displayName = ToolkitExportHelper.queryDisplayName(context, uri, "resized")
        val base = customName?.takeIf { it.isNotBlank() }
            ?: "${ImageStorageRepository.stripExtension(displayName)}_${safeW}x${safeH}"

        val resized = Bitmap.createScaledBitmap(source, safeW, safeH, true)
        try {
            val hasAlpha = ImageConverter.detectActualTransparency(resized)
            val outFile = ToolkitExportHelper.createTempExportFile(
                context = context,
                baseName = base,
                extension = outputFormat.extension,
                cleanSubfolder = "resizer"
            )
            FileOutputStream(outFile).use { out ->
                ImageConverter.encodeBitmap(resized, outputFormat, quality, hasAlpha, out)
            }
            return@traceOperation ExportableFile(
                file = outFile,
                fileName = outFile.name,
                mimeType = outputFormat.mimeType,
                isImage = true,
                outputFormat = outputFormat,
                width = resized.width,
                height = resized.height,
                sizeBytes = outFile.length(),
                originalSizeBytes = origSize
            )
        } finally {
            if (resized !== source && !resized.isRecycled) resized.recycle()
            if (!source.isRecycled) source.recycle()
        }
    }

    /**
     * Applies crop, rotation, flips, brightness, contrast, saturation, and preset color filter to a bitmap.
     */
    fun applyEdits(source: Bitmap, params: ImageEditParams): Bitmap {
        // 1. Crop
        val l = (params.cropLeft.coerceIn(0f, 0.95f) * source.width).roundToInt()
        val t = (params.cropTop.coerceIn(0f, 0.95f) * source.height).roundToInt()
        val r = (params.cropRight.coerceIn(params.cropLeft + 0.05f, 1f) * source.width).roundToInt().coerceAtLeast(l + 1)
        val b = (params.cropBottom.coerceIn(params.cropTop + 0.05f, 1f) * source.height).roundToInt().coerceAtLeast(t + 1)
        val cropped = Bitmap.createBitmap(source, l, t, (r - l).coerceAtLeast(1), (b - t).coerceAtLeast(1))

        // 2. Rotate & Flip
        val matrix = Matrix().apply {
            if (params.rotationDegrees % 360 != 0) {
                postRotate((params.rotationDegrees % 360).toFloat())
            }
            if (params.flipHorizontal || params.flipVertical) {
                postScale(
                    if (params.flipHorizontal) -1f else 1f,
                    if (params.flipVertical) -1f else 1f
                )
            }
        }
        val transformed = if (!matrix.isIdentity) {
            Bitmap.createBitmap(cropped, 0, 0, cropped.width, cropped.height, matrix, true).also {
                if (cropped !== source && cropped !== it) cropped.recycle()
            }
        } else {
            cropped
        }

        // 3. Color adjustments & Filter ColorMatrix
        val result = Bitmap.createBitmap(transformed.width, transformed.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val cm = buildColorMatrix(params)
        paint.colorFilter = ColorMatrixColorFilter(cm)
        canvas.drawBitmap(transformed, 0f, 0f, paint)

        if (transformed !== source && transformed !== result) {
            transformed.recycle()
        }
        return result
    }

    fun buildColorMatrix(params: ImageEditParams): ColorMatrix {
        val combined = ColorMatrix()

        // Preset filter matrix first
        when (params.filter) {
            ImageFilterPreset.ORIGINAL -> Unit
            ImageFilterPreset.VIVID -> {
                val sat = ColorMatrix().apply { setSaturation(1.45f) }
                combined.postConcat(sat)
            }
            ImageFilterPreset.WARM -> {
                combined.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            1.12f, 0f, 0f, 0f, 8f,
                            0f, 1.03f, 0f, 0f, 2f,
                            0f, 0f, 0.88f, 0f, -6f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
            ImageFilterPreset.COOL -> {
                combined.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            0.90f, 0f, 0f, 0f, -4f,
                            0f, 1.01f, 0f, 0f, 2f,
                            0f, 0f, 1.15f, 0f, 10f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
            ImageFilterPreset.VINTAGE -> {
                combined.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            0.92f, 0.18f, 0.08f, 0f, 12f,
                            0.08f, 0.88f, 0.06f, 0f, 8f,
                            0.05f, 0.10f, 0.72f, 0f, 6f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
            ImageFilterPreset.BW -> {
                combined.postConcat(ColorMatrix().apply { setSaturation(0f) })
            }
            ImageFilterPreset.SEPIA -> {
                combined.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            0.393f, 0.769f, 0.189f, 0f, 0f,
                            0.349f, 0.686f, 0.168f, 0f, 0f,
                            0.272f, 0.534f, 0.131f, 0f, 0f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
            ImageFilterPreset.INVERT -> {
                combined.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            -1f, 0f, 0f, 0f, 255f,
                            0f, -1f, 0f, 0f, 255f,
                            0f, 0f, -1f, 0f, 255f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
        }

        // Saturation
        if (params.saturation != 1f) {
            combined.postConcat(ColorMatrix().apply { setSaturation(params.saturation) })
        }

        // Contrast + Brightness
        val c = params.contrast
        val translate = (-0.5f * c + 0.5f) * 255f + params.brightness
        combined.postConcat(
            ColorMatrix(
                floatArrayOf(
                    c, 0f, 0f, 0f, translate,
                    0f, c, 0f, 0f, translate,
                    0f, 0f, c, 0f, translate,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )

        return combined
    }

    @Throws(IOException::class)
    fun exportEditedImage(
        context: Context,
        uri: Uri,
        params: ImageEditParams,
        outputFormat: OutputFormat,
        quality: Int,
        customName: String?
    ): ExportableFile = AppLogger.traceOperation(
        tag = "ImageTools",
        operation = "exportEditedImage",
        details = "filter=${params.filter.name}, rot=${params.rotationDegrees}, format=${outputFormat.displayName}",
        onSuccessDetails = { out -> "${out.width}x${out.height}, size=${out.sizeBytes}B" }
    ) {
        val (source, origSize) = decodeFullBitmap(context, uri)
        val edited = applyEdits(source, params)
        val displayName = ToolkitExportHelper.queryDisplayName(context, uri, "edited")
        val base = customName?.takeIf { it.isNotBlank() }
            ?: "${ImageStorageRepository.stripExtension(displayName)}_edited"
        try {
            val hasAlpha = ImageConverter.detectActualTransparency(edited)
            val outFile = ToolkitExportHelper.createTempExportFile(
                context = context,
                baseName = base,
                extension = outputFormat.extension,
                cleanSubfolder = "editor"
            )
            FileOutputStream(outFile).use { out ->
                ImageConverter.encodeBitmap(edited, outputFormat, quality, hasAlpha, out)
            }
            return@traceOperation ExportableFile(
                file = outFile,
                fileName = outFile.name,
                mimeType = outputFormat.mimeType,
                isImage = true,
                outputFormat = outputFormat,
                width = edited.width,
                height = edited.height,
                sizeBytes = outFile.length(),
                originalSizeBytes = origSize
            )
        } finally {
            if (edited !== source && !edited.isRecycled) edited.recycle()
            if (!source.isRecycled) source.recycle()
        }
    }

    /**
     * Reads EXIF tags using AndroidX ExifInterface.
     */
    fun readExifMetadata(context: Context, uri: Uri): ExifMetadata = AppLogger.traceOperation(
        tag = "ImageTools",
        operation = "readExifMetadata",
        onSuccessDetails = { meta -> "dimensions=${meta.dimensions}, orientation=${meta.orientation}" }
    ) {
        val temp = ToolkitExportHelper.copyUriToTempFile(context, uri, "exif_read", "tmp")
        try {
            val exif = ExifInterface(temp.absolutePath)
            val latLong = exif.latLong
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(temp.absolutePath, bounds)
            val w = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, bounds.outWidth)
            val h = exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, bounds.outHeight)
            val orientInt = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)

            ExifMetadata(
                make = exif.getAttribute(ExifInterface.TAG_MAKE).orEmpty(),
                model = exif.getAttribute(ExifInterface.TAG_MODEL).orEmpty(),
                dateTime = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                    ?: exif.getAttribute(ExifInterface.TAG_DATETIME).orEmpty(),
                software = exif.getAttribute(ExifInterface.TAG_SOFTWARE).orEmpty(),
                artist = exif.getAttribute(ExifInterface.TAG_ARTIST).orEmpty(),
                copyright = exif.getAttribute(ExifInterface.TAG_COPYRIGHT).orEmpty(),
                description = exif.getAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION).orEmpty(),
                userComment = exif.getAttribute(ExifInterface.TAG_USER_COMMENT).orEmpty(),
                gpsLatitude = latLong?.getOrNull(0)?.toString().orEmpty(),
                gpsLongitude = latLong?.getOrNull(1)?.toString().orEmpty(),
                dimensions = if (w > 0 && h > 0) "$w × $h px" else "Unknown",
                orientation = orientationLabel(orientInt),
                iso = exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY).orEmpty(),
                aperture = exif.getAttribute(ExifInterface.TAG_F_NUMBER)?.let { "f/$it" }.orEmpty(),
                exposureTime = exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME)?.let { "${it}s" }.orEmpty(),
                focalLength = exif.getAttribute(ExifInterface.TAG_FOCAL_LENGTH).orEmpty()
            )
        } finally {
            runCatching { temp.delete() }
        }
    }

    /**
     * Saves modified EXIF metadata (or strips all EXIF when [stripAll] is true) into a brand-new JPEG copy,
     * preserving the original file untouched.
     */
    @Throws(IOException::class)
    fun saveExifCopy(
        context: Context,
        uri: Uri,
        metadata: ExifMetadata,
        stripAll: Boolean,
        customName: String?
    ): ExportableFile = AppLogger.traceOperation(
        tag = "ImageTools",
        operation = if (stripAll) "stripExifMetadata" else "saveExifMetadata",
        onSuccessDetails = { out -> "${out.width}x${out.height}, size=${out.sizeBytes}B" }
    ) {
        val displayName = ToolkitExportHelper.queryDisplayName(context, uri, "metadata")
        val base = customName?.takeIf { it.isNotBlank() }
            ?: "${ImageStorageRepository.stripExtension(displayName)}_${if (stripAll) "clean" else "exif"}"

        val outFile = ToolkitExportHelper.createTempExportFile(
            context = context,
            baseName = base,
            extension = "jpg",
            cleanSubfolder = "exif"
        )

        val tempSource = ToolkitExportHelper.copyUriToTempFile(context, uri, "exif_src", "tmp")
        val origSize = tempSource.length()
        var width = 0
        var height = 0

        try {
            // Check if source is already a JPEG; if so copy raw bytes to preserve 100% original JPEG compression
            val header = ByteArray(4)
            val isJpeg = tempSource.inputStream().use { it.read(header) >= 3 } &&
                header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() && header[2] == 0xFF.toByte()

            if (isJpeg) {
                tempSource.copyTo(outFile, overwrite = true)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(outFile.absolutePath, bounds)
                width = bounds.outWidth
                height = bounds.outHeight
            } else {
                // Convert non-JPEG image to high-quality JPEG so EXIF attributes can be written reliably
                val (bmp, _) = decodeFullBitmap(context, uri)
                width = bmp.width
                height = bmp.height
                try {
                    FileOutputStream(outFile).use { out ->
                        ImageConverter.encodeBitmap(bmp, OutputFormat.JPG, 96, ImageConverter.detectActualTransparency(bmp), out)
                    }
                } finally {
                    if (!bmp.isRecycled) bmp.recycle()
                }
            }

            val exif = ExifInterface(outFile.absolutePath)
            if (stripAll) {
                val tagsToClear = listOf(
                    ExifInterface.TAG_MAKE,
                    ExifInterface.TAG_MODEL,
                    ExifInterface.TAG_DATETIME,
                    ExifInterface.TAG_DATETIME_ORIGINAL,
                    ExifInterface.TAG_DATETIME_DIGITIZED,
                    ExifInterface.TAG_SOFTWARE,
                    ExifInterface.TAG_ARTIST,
                    ExifInterface.TAG_COPYRIGHT,
                    ExifInterface.TAG_IMAGE_DESCRIPTION,
                    ExifInterface.TAG_USER_COMMENT,
                    ExifInterface.TAG_GPS_LATITUDE,
                    ExifInterface.TAG_GPS_LATITUDE_REF,
                    ExifInterface.TAG_GPS_LONGITUDE,
                    ExifInterface.TAG_GPS_LONGITUDE_REF,
                    ExifInterface.TAG_GPS_ALTITUDE,
                    ExifInterface.TAG_GPS_ALTITUDE_REF,
                    ExifInterface.TAG_GPS_TIMESTAMP,
                    ExifInterface.TAG_GPS_DATESTAMP,
                    ExifInterface.TAG_CAMERA_OWNER_NAME,
                    ExifInterface.TAG_BODY_SERIAL_NUMBER,
                    ExifInterface.TAG_LENS_MAKE,
                    ExifInterface.TAG_LENS_MODEL
                )
                tagsToClear.forEach { exif.setAttribute(it, null) }
            } else {
                exif.setAttribute(ExifInterface.TAG_MAKE, metadata.make.ifBlank { null })
                exif.setAttribute(ExifInterface.TAG_MODEL, metadata.model.ifBlank { null })
                exif.setAttribute(ExifInterface.TAG_DATETIME, metadata.dateTime.ifBlank { null })
                exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, metadata.dateTime.ifBlank { null })
                exif.setAttribute(ExifInterface.TAG_SOFTWARE, metadata.software.ifBlank { null })
                exif.setAttribute(ExifInterface.TAG_ARTIST, metadata.artist.ifBlank { null })
                exif.setAttribute(ExifInterface.TAG_COPYRIGHT, metadata.copyright.ifBlank { null })
                exif.setAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION, metadata.description.ifBlank { null })
                exif.setAttribute(ExifInterface.TAG_USER_COMMENT, metadata.userComment.ifBlank { null })

                val lat = metadata.gpsLatitude.toDoubleOrNull()
                val lng = metadata.gpsLongitude.toDoubleOrNull()
                if (lat != null && lng != null && lat in -90.0..90.0 && lng in -180.0..180.0) {
                    exif.setLatLong(lat, lng)
                } else if (metadata.gpsLatitude.isBlank() && metadata.gpsLongitude.isBlank()) {
                    exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE, null)
                    exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, null)
                    exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE, null)
                    exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF, null)
                }
            }
            exif.saveAttributes()

            return@traceOperation ExportableFile(
                file = outFile,
                fileName = outFile.name,
                mimeType = "image/jpeg",
                isImage = true,
                outputFormat = OutputFormat.JPG,
                width = max(width, 0),
                height = max(height, 0),
                sizeBytes = outFile.length(),
                originalSizeBytes = origSize
            )
        } finally {
            runCatching { tempSource.delete() }
        }
    }

    private fun applyOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.postScale(-1f, 1f) }
            else -> return bitmap
        }
        val out = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, m, true)
        if (out !== bitmap) bitmap.recycle()
        return out
    }

    private fun orientationLabel(orientation: Int): String = when (orientation) {
        ExifInterface.ORIENTATION_NORMAL -> "Normal (0°)"
        ExifInterface.ORIENTATION_ROTATE_90 -> "Rotated 90°"
        ExifInterface.ORIENTATION_ROTATE_180 -> "Rotated 180°"
        ExifInterface.ORIENTATION_ROTATE_270 -> "Rotated 270°"
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> "Flipped Horizontal"
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> "Flipped Vertical"
        else -> "Unspecified"
    }
}
