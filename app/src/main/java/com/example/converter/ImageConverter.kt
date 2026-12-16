package com.example.converter

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import android.net.Uri
import android.os.Build
import com.example.data.ConversionRequest
import com.example.data.ConversionResult
import com.example.data.ConversionStage
import com.example.data.DetectedImageFormat
import com.example.data.ImageStorageRepository
import com.example.data.OutputFormat
import com.example.data.SelectedImageInfo
import com.example.logging.AppLogger
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlin.math.max

class ImageConversionException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Core offline image inspection, decoding, pixel processing, and format encoding engine.
 * Separated cleanly from UI code and safe to invoke from background coroutine dispatchers.
 */
class ImageConverter(
    private val context: Context,
    private val storageRepository: ImageStorageRepository = ImageStorageRepository(context)
) {

    companion object {
        private const val PREVIEW_MAX_EDGE_PX = 1440
        private const val MAX_SAFE_PIXELS = 80_000_000L

        /**
         * Composites [source] onto a solid opaque white background so transparent regions
         * render cleanly when encoding to non-alpha formats like JPG/JPEG.
         */
        fun flattenTransparencyToWhite(source: Bitmap): Bitmap {
            val flattened = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
            flattened.eraseColor(Color.WHITE)
            val canvas = Canvas(flattened)
            canvas.drawColor(Color.WHITE)
            canvas.drawBitmap(source, 0f, 0f, null)
            return flattened
        }

        /**
         * Inspects a bitmap to determine whether any pixel actually has alpha < 255.
         */
        fun detectActualTransparency(bitmap: Bitmap): Boolean {
            if (!bitmap.hasAlpha()) return false
            val width = bitmap.width
            val height = bitmap.height
            if (width <= 0 || height <= 0) return false

            val rowBuffer = IntArray(width)
            val yStep = if (height > 1024) 2 else 1
            var y = 0
            while (y < height) {
                bitmap.getPixels(rowBuffer, 0, width, 0, y, width, 1)
                for (x in 0 until width) {
                    if (((rowBuffer[x] ushr 24) and 0xFF) < 255) {
                        return true
                    }
                }
                y += yStep
            }
            return false
        }

        /**
         * Encodes [bitmap] into [outputStream] using the requested [format] and [quality] (0–100).
         */
        @Throws(IOException::class)
        fun encodeBitmap(
            bitmap: Bitmap,
            format: OutputFormat,
            quality: Int,
            hasTransparency: Boolean,
            outputStream: OutputStream
        ) {
            val clampedQuality = quality.coerceIn(0, 100)
            when (format) {
                OutputFormat.JPG, OutputFormat.JPEG -> {
                    val opaqueBitmap = flattenTransparencyToWhite(bitmap)
                    try {
                        val success = opaqueBitmap.compress(
                            Bitmap.CompressFormat.JPEG,
                            clampedQuality,
                            outputStream
                        )
                        if (!success) {
                            throw IOException("Failed to encode image as ${format.displayName}.")
                        }
                    } finally {
                        opaqueBitmap.recycle()
                    }
                }

                OutputFormat.PNG -> {
                    val success = bitmap.compress(Bitmap.CompressFormat.PNG, 100, outputStream)
                    if (!success) {
                        throw IOException("Failed to encode image as PNG.")
                    }
                }

                OutputFormat.WEBP -> {
                    val compressFormat = resolveWebpCompressFormat(clampedQuality)
                    val success = bitmap.compress(compressFormat, clampedQuality, outputStream)
                    if (!success) {
                        throw IOException("Failed to encode image as WEBP.")
                    }
                }

                OutputFormat.BMP -> {
                    BmpCodec.encode(
                        bitmap = bitmap,
                        preserveAlpha = hasTransparency,
                        outputStream = outputStream
                    )
                }
            }
        }

        private fun resolveWebpCompressFormat(quality: Int): Bitmap.CompressFormat {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                if (quality >= 100) {
                    Bitmap.CompressFormat.WEBP_LOSSLESS
                } else {
                    Bitmap.CompressFormat.WEBP_LOSSY
                }
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
        }

        internal fun calculateInSampleSize(
            rawWidth: Int,
            rawHeight: Int,
            maxEdgePx: Int
        ): Int {
            var inSampleSize = 1
            val longestEdge = max(rawWidth, rawHeight)
            while ((longestEdge / inSampleSize) > maxEdgePx) {
                inSampleSize *= 2
            }
            return inSampleSize.coerceAtLeast(1)
        }
    }

    /**
     * Inspects the selected image URI: caches the source stream locally in temporary cache so
     * conversion never loses access, detects true format from magic bytes, reads dimensions &
     * EXIF orientation, checks alpha transparency, and decodes a memory-safe preview bitmap.
     */
    @Throws(ImageConversionException::class)
    fun inspectImage(uri: Uri): SelectedImageInfo = AppLogger.traceOperation(
        tag = "ImageConverter",
        operation = "inspectImage",
        onSuccessDetails = { info ->
            "format=${info.detectedFormat.label}, ${info.width}x${info.height}, " +
                "size=${info.sizeBytes}B, alpha=${info.hasTransparency}"
        }
    ) {
        val metadata = storageRepository.querySourceMetadata(uri)
        val cachedFile = runCatching { storageRepository.copySourceToTempCache(uri) }.getOrNull()
        val cachedPath = cachedFile?.absolutePath
        val actualSizeBytes = if (metadata.sizeBytes > 0L) {
            metadata.sizeBytes
        } else {
            cachedFile?.length() ?: 0L
        }

        val detectedFormat = try {
            openSourceStream(uri, cachedPath).use { stream ->
                ImageFormatDetector.detectFromStream(stream, metadata.mimeType, metadata.displayName)
            }
        } catch (e: ImageConversionException) {
            throw e
        } catch (e: Exception) {
            throw ImageConversionException("Unable to read image file. Please choose a valid image.", e)
        }

        val orientation = readExifOrientation(uri, cachedPath)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        try {
            openSourceStream(uri, cachedPath).use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
        } catch (e: ImageConversionException) {
            throw e
        } catch (e: Exception) {
            throw ImageConversionException("The selected image appears corrupted or unreadable.", e)
        }

        val previewBitmap: Bitmap
        val originalWidth: Int
        val originalHeight: Int

        if (bounds.outWidth > 0 && bounds.outHeight > 0) {
            val swapped = isSwappedOrientation(orientation)
            originalWidth = if (swapped) bounds.outHeight else bounds.outWidth
            originalHeight = if (swapped) bounds.outWidth else bounds.outHeight

            val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, PREVIEW_MAX_EDGE_PX)
            val decoded = decodeWithBitmapFactory(uri, cachedPath, sampleSize)
                ?: decodeWithImageDecoderFallback(uri, cachedPath, sampleSize)
                ?: throw ImageConversionException("Unsupported or corrupted image file.")

            previewBitmap = applyExifOrientation(decoded, orientation)
        } else {
            val decoded = decodeWithImageDecoderFallback(uri, cachedPath, sampleSize = 1)
                ?: throw ImageConversionException("Unsupported or corrupted image file. Please choose a valid JPG, PNG, WEBP, or BMP image.")
            originalWidth = decoded.width
            originalHeight = decoded.height
            previewBitmap = scaleDownIfNeeded(decoded, PREVIEW_MAX_EDGE_PX)
        }

        val resolvedFormat = if (detectedFormat == DetectedImageFormat.UNKNOWN) {
            ImageFormatDetector.fromMimeType(bounds.outMimeType ?: metadata.mimeType, metadata.displayName)
        } else {
            detectedFormat
        }

        val hasTransparency = detectActualTransparency(previewBitmap)

        return@traceOperation SelectedImageInfo(
            uri = uri,
            cachedSourcePath = cachedPath,
            displayName = metadata.displayName,
            baseName = metadata.baseName,
            detectedFormat = resolvedFormat,
            width = originalWidth,
            height = originalHeight,
            sizeBytes = actualSizeBytes,
            hasTransparency = hasTransparency,
            previewBitmap = previewBitmap
        )
    }

    /**
     * Performs full-resolution decoding, orientation normalization, transparency handling,
     * and real format encoding into temporary app cache. The user can then immediately open,
     * share, or transfer the converted image to their device Gallery.
     */
    @Throws(ImageConversionException::class)
    fun convertToTempOutput(
        request: ConversionRequest,
        onStageChanged: (ConversionStage) -> Unit
    ): ConversionResult = AppLogger.traceOperation(
        tag = "ImageConverter",
        operation = "convertImage",
        details = "target=${request.outputFormat.displayName}, quality=${request.quality}, srcSize=${request.sourceSizeBytes}B",
        onSuccessDetails = { res ->
            "out=${res.outputFormat.displayName}, ${res.width}x${res.height}, size=${res.outputSizeBytes}B"
        }
    ) {
        onStageChanged(ConversionStage.READING)
        val orientation = readExifOrientation(request.sourceUri, request.cachedSourcePath)

        // Probe bounds safely without relying on decodeStream's null return when inJustDecodeBounds=true
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        try {
            openSourceStream(request.sourceUri, request.cachedSourcePath).use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
        } catch (e: ImageConversionException) {
            throw e
        } catch (e: Exception) {
            throw ImageConversionException("Unable to read source image.", e)
        }

        onStageChanged(ConversionStage.DECODING)

        val sampleSize = computeSafeFullDecodeSampleSize(bounds.outWidth, bounds.outHeight)
        val decodedBitmap = try {
            decodeWithBitmapFactory(request.sourceUri, request.cachedSourcePath, sampleSize)
                ?: decodeWithImageDecoderFallback(request.sourceUri, request.cachedSourcePath, sampleSize)
                ?: throw ImageConversionException("Corrupted or unsupported image could not be decoded.")
        } catch (oom: OutOfMemoryError) {
            val fallbackSample = (sampleSize * 2).coerceAtLeast(2)
            AppLogger.w("ImageConverter", "OOM during full decode (sample=$sampleSize); retrying with sample=$fallbackSample", oom)
            try {
                decodeWithBitmapFactory(request.sourceUri, request.cachedSourcePath, fallbackSample)
                    ?: throw ImageConversionException(
                        "This image is too large for available device memory.",
                        oom
                    )
            } catch (oom2: OutOfMemoryError) {
                throw ImageConversionException(
                    "This image exceeds available memory and cannot be converted.",
                    oom2
                )
            }
        }

        val orientedBitmap = try {
            applyExifOrientation(decodedBitmap, orientation)
        } catch (oom: OutOfMemoryError) {
            decodedBitmap.recycle()
            throw ImageConversionException(
                "Not enough memory to rotate this large image.",
                oom
            )
        }

        try {
            onStageChanged(ConversionStage.PROCESSING)
            val hasTransparency = detectActualTransparency(orientedBitmap)
            val width = orientedBitmap.width
            val height = orientedBitmap.height

            val tempHandle = storageRepository.writeConvertedToTempCache(
                baseFileName = request.customFileName,
                outputFormat = request.outputFormat
            ) { outputStream ->
                onStageChanged(ConversionStage.ENCODING)
                encodeBitmap(
                    bitmap = orientedBitmap,
                    format = request.outputFormat,
                    quality = request.quality,
                    hasTransparency = hasTransparency,
                    outputStream = outputStream
                )
                onStageChanged(ConversionStage.FINALIZING)
            }

            return@traceOperation ConversionResult(
                tempFilePath = tempHandle.file.absolutePath,
                shareUri = tempHandle.shareUri,
                outputFileName = tempHandle.actualFileName,
                outputFormat = request.outputFormat,
                width = width,
                height = height,
                outputSizeBytes = tempHandle.sizeBytes,
                sourceSizeBytes = request.sourceSizeBytes,
                mimeType = request.outputFormat.mimeType,
                savedToGallery = false,
                isSavingToGallery = false
            )
        } catch (e: ImageConversionException) {
            throw e
        } catch (e: IOException) {
            throw ImageConversionException(e.message ?: "Failed to encode converted image.", e)
        } catch (oom: OutOfMemoryError) {
            throw ImageConversionException("Not enough device memory to encode this image.", oom)
        } catch (e: Exception) {
            throw ImageConversionException("Unexpected error while converting image: ${e.message}", e)
        } finally {
            if (!orientedBitmap.isRecycled) {
                orientedBitmap.recycle()
            }
        }
    }

    /**
     * Transfers a converted image from temporary cache into the device Gallery.
     */
    @Throws(ImageConversionException::class)
    fun transferResultToGallery(result: ConversionResult): Uri = AppLogger.traceOperation(
        tag = "ImageConverter",
        operation = "transferResultToGallery",
        details = "format=${result.outputFormat.displayName}, size=${result.outputSizeBytes}B"
    ) {
        try {
            storageRepository.transferToGallery(
                tempFile = File(result.tempFilePath),
                fileName = result.outputFileName,
                outputFormat = result.outputFormat
            )
        } catch (e: IOException) {
            throw ImageConversionException(e.message ?: "Failed to transfer image to Gallery.", e)
        } catch (e: Exception) {
            throw ImageConversionException("Could not save image to Gallery: ${e.message}", e)
        }
    }

    fun clearTemporaryCache() {
        storageRepository.clearTempFiles()
    }

    @Throws(ImageConversionException::class)
    private fun openSourceStream(uri: Uri, cachedPath: String?): InputStream {
        if (!cachedPath.isNullOrBlank()) {
            val file = File(cachedPath)
            if (file.exists() && file.canRead() && file.length() > 0L) {
                return FileInputStream(file)
            }
        }
        return try {
            context.contentResolver.openInputStream(uri)
                ?: throw ImageConversionException("Could not access the source image.")
        } catch (e: ImageConversionException) {
            throw e
        } catch (e: Exception) {
            throw ImageConversionException("Could not access the source image.", e)
        }
    }

    private fun decodeWithBitmapFactory(uri: Uri, cachedPath: String?, sampleSize: Int): Bitmap? {
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize.coerceAtLeast(1)
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inMutable = false
        }
        return runCatching {
            openSourceStream(uri, cachedPath).use { stream ->
                BitmapFactory.decodeStream(stream, null, options)
            }
        }.getOrNull()
    }

    private fun decodeWithImageDecoderFallback(
        uri: Uri,
        cachedPath: String?,
        sampleSize: Int
    ): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        return runCatching {
            val source = if (!cachedPath.isNullOrBlank() && File(cachedPath).exists()) {
                ImageDecoder.createSource(File(cachedPath))
            } else {
                ImageDecoder.createSource(context.contentResolver, uri)
            }
            ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                if (sampleSize > 1) {
                    decoder.setTargetSampleSize(sampleSize)
                }
            }
        }.getOrNull()
    }

    private fun readExifOrientation(uri: Uri, cachedPath: String?): Int {
        return runCatching {
            openSourceStream(uri, cachedPath).use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    }

    private fun isSwappedOrientation(orientation: Int): Boolean {
        return orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
            orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
            orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
            orientation == ExifInterface.ORIENTATION_TRANSVERSE
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }

        val transformed = Bitmap.createBitmap(
            bitmap,
            0,
            0,
            bitmap.width,
            bitmap.height,
            matrix,
            true
        )
        if (transformed !== bitmap) {
            bitmap.recycle()
        }
        return transformed
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxEdgePx: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxEdgePx) return bitmap
        val ratio = maxEdgePx.toFloat() / longest.toFloat()
        val targetW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        if (scaled !== bitmap) {
            bitmap.recycle()
        }
        return scaled
    }

    private fun computeSafeFullDecodeSampleSize(width: Int, height: Int): Int {
        if (width <= 0 || height <= 0) return 1
        var sample = 1
        val maxHeapBytes = Runtime.getRuntime().maxMemory()
        val safePixelBudget = (maxHeapBytes / 16L).coerceAtMost(MAX_SAFE_PIXELS)
        while ((width.toLong() / sample) * (height.toLong() / sample) > safePixelBudget) {
            sample *= 2
        }
        return sample
    }
}
