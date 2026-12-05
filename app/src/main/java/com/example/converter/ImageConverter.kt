package com.example.converter

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import com.example.data.ConversionRequest
import com.example.data.ConversionResult
import com.example.data.ConversionStage
import com.example.data.DetectedImageFormat
import com.example.data.ImageStorageRepository
import com.example.data.OutputFormat
import com.example.data.SelectedImageInfo
import java.io.IOException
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
        private const val MAX_SAFE_PIXELS = 80_000_000L // ~80MP guard against impossible heap allocations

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
            // Sample every row for small/medium images, stride gently for massive images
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
     * Inspects the selected image URI: detects true format from magic bytes, reads original dimensions,
     * detects EXIF orientation & alpha transparency, and decodes a memory-safe preview bitmap.
     */
    @Throws(ImageConversionException::class)
    fun inspectImage(uri: Uri): SelectedImageInfo {
        val resolver = context.contentResolver
        val metadata = storageRepository.querySourceMetadata(uri)

        val detectedFormat = try {
            resolver.openInputStream(uri)?.use { stream ->
                ImageFormatDetector.detectFromStream(stream, metadata.mimeType, metadata.displayName)
            } ?: throw ImageConversionException("Could not open the selected image file.")
        } catch (e: ImageConversionException) {
            throw e
        } catch (e: Exception) {
            throw ImageConversionException("Unable to read image file. Please choose a valid image.", e)
        }

        val orientation = readExifOrientation(uri)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        try {
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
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
            val decoded = decodeWithBitmapFactory(uri, sampleSize)
                ?: decodeWithImageDecoderFallback(uri, sampleSize)
                ?: throw ImageConversionException("Unsupported or corrupted image file.")

            previewBitmap = applyExifOrientation(decoded, orientation)
        } else {
            // Some newer formats (e.g., HEIF/AVIF on API 28+) might only decode via ImageDecoder
            val decoded = decodeWithImageDecoderFallback(uri, sampleSize = 1)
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

        return SelectedImageInfo(
            uri = uri,
            displayName = metadata.displayName,
            baseName = metadata.baseName,
            detectedFormat = resolvedFormat,
            width = originalWidth,
            height = originalHeight,
            sizeBytes = metadata.sizeBytes,
            hasTransparency = hasTransparency,
            previewBitmap = previewBitmap
        )
    }

    /**
     * Performs full-resolution decoding, orientation normalization, transparency handling,
     * format encoding, and saving to Pictures/PixelConvert.
     */
    @Throws(ImageConversionException::class)
    fun convertAndSave(
        request: ConversionRequest,
        onStageChanged: (ConversionStage) -> Unit
    ): ConversionResult {
        onStageChanged(ConversionStage.READING)
        val resolver = context.contentResolver
        val orientation = readExifOrientation(request.sourceUri)

        // Probe bounds to enforce safe memory limits before allocating full pixel buffer
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        try {
            resolver.openInputStream(request.sourceUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: throw ImageConversionException("Could not access the source image.")
        } catch (e: ImageConversionException) {
            throw e
        } catch (e: Exception) {
            throw ImageConversionException("Unable to read source image.", e)
        }

        onStageChanged(ConversionStage.DECODING)

        val sampleSize = computeSafeFullDecodeSampleSize(bounds.outWidth, bounds.outHeight)
        val decodedBitmap = try {
            decodeWithBitmapFactory(request.sourceUri, sampleSize)
                ?: decodeWithImageDecoderFallback(request.sourceUri, sampleSize)
                ?: throw ImageConversionException("Corrupted or unsupported image could not be decoded.")
        } catch (oom: OutOfMemoryError) {
            // Retry safely with 2x downsampling rather than crashing the app
            val fallbackSample = (sampleSize * 2).coerceAtLeast(2)
            try {
                decodeWithBitmapFactory(request.sourceUri, fallbackSample)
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

            val savedHandle = storageRepository.saveImage(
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
                onStageChanged(ConversionStage.SAVING)
            }

            return ConversionResult(
                savedUri = savedHandle.uri,
                outputFileName = savedHandle.actualFileName,
                relativePath = savedHandle.relativePath,
                outputFormat = request.outputFormat,
                width = width,
                height = height,
                outputSizeBytes = savedHandle.sizeBytes,
                sourceSizeBytes = request.sourceSizeBytes,
                mimeType = request.outputFormat.mimeType
            )
        } catch (e: ImageConversionException) {
            throw e
        } catch (e: IOException) {
            throw ImageConversionException(e.message ?: "Failed to save converted image.", e)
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

    private fun decodeWithBitmapFactory(uri: Uri, sampleSize: Int): Bitmap? {
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize.coerceAtLeast(1)
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inMutable = false
        }
        return context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, options)
        }
    }

    private fun decodeWithImageDecoderFallback(uri: Uri, sampleSize: Int): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        return runCatching {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                if (sampleSize > 1) {
                    decoder.setTargetSampleSize(sampleSize)
                }
            }
        }.getOrNull()
    }

    private fun readExifOrientation(uri: Uri): Int {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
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
        // Reserve room for source + potential white-flatten copy + encoder buffers
        val safePixelBudget = (maxHeapBytes / 16L).coerceAtMost(MAX_SAFE_PIXELS)
        while ((width.toLong() / sample) * (height.toLong() / sample) > safePixelBudget) {
            sample *= 2
        }
        return sample
    }
}
