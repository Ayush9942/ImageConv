package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.converter.BmpCodec
import com.example.converter.ImageConverter
import com.example.converter.ImageFormatDetector
import com.example.data.ConversionRequest
import com.example.data.DetectedImageFormat
import com.example.data.ImageStorageRepository
import com.example.data.OutputFormat
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app branding and developer strings match ImageConv specification`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("ImageConv", context.getString(R.string.app_name))
        assertEquals("Image Format Converter", context.getString(R.string.app_subtitle))
        assertEquals("Convert Images. Effortlessly.", context.getString(R.string.app_tagline))
        assertEquals("Developed by Ayush Ranjan", context.getString(R.string.developer_credit))
        assertEquals("@ayush9942", context.getString(R.string.developer_telegram_handle))
        assertEquals("@ayush9942", context.getString(R.string.developer_github_handle))
    }

    @Test
    fun `format detector identifies magic byte headers accurately`() {
        val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        assertEquals(DetectedImageFormat.PNG, ImageFormatDetector.detect(pngHeader, pngHeader.size))

        val jpgHeader = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        assertEquals(DetectedImageFormat.JPG, ImageFormatDetector.detect(jpgHeader, jpgHeader.size, fileName = "photo.jpg"))
        assertEquals(DetectedImageFormat.JPEG, ImageFormatDetector.detect(jpgHeader, jpgHeader.size, fileName = "photo.jpeg"))

        val bmpHeader = byteArrayOf('B'.code.toByte(), 'M'.code.toByte(), 0, 0)
        assertEquals(DetectedImageFormat.BMP, ImageFormatDetector.detect(bmpHeader, bmpHeader.size))

        val webpHeader = "RIFF1234WEBP".toByteArray(Charsets.US_ASCII)
        assertEquals(DetectedImageFormat.WEBP, ImageFormatDetector.detect(webpHeader, webpHeader.size))

        val gifHeader = "GIF89a".toByteArray(Charsets.US_ASCII)
        assertEquals(DetectedImageFormat.GIF, ImageFormatDetector.detect(gifHeader, gifHeader.size))
    }

    @Test
    fun `sanitizeBaseFileName cleans invalid chars and redundant extensions`() {
        assertEquals("vacation_photo", ImageStorageRepository.sanitizeBaseFileName("vacation:photo.png"))
        assertEquals("my_image", ImageStorageRepository.sanitizeBaseFileName("  my/image.JPEG  "))
        assertTrue(ImageStorageRepository.sanitizeBaseFileName("   ").startsWith("ImageConv_"))
    }

    @Test
    fun `transparent bitmap flattened to white for JPG encoding`() {
        val source = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.TRANSPARENT)
        source.setPixel(8, 8, Color.RED)

        assertTrue(ImageConverter.detectActualTransparency(source))

        val flattened = ImageConverter.flattenTransparencyToWhite(source)
        assertEquals(Color.WHITE, flattened.getPixel(0, 0))
        assertEquals(Color.RED, flattened.getPixel(8, 8))
        assertFalse(ImageConverter.detectActualTransparency(flattened))

        val jpgBytes = ByteArrayOutputStream().use { out ->
            ImageConverter.encodeBitmap(source, OutputFormat.JPG, 92, true, out)
            out.toByteArray()
        }
        assertEquals(DetectedImageFormat.JPG, ImageFormatDetector.detect(jpgBytes, jpgBytes.size))

        source.recycle()
        flattened.recycle()
    }

    @Test
    fun `encodes valid 24-bit and 32-bit BMP headers and PNG output`() {
        val bitmap = Bitmap.createBitmap(10, 8, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.argb(128, 30, 120, 220))

        val bmp24 = ByteArrayOutputStream().use { out ->
            BmpCodec.encode(bitmap, preserveAlpha = false, outputStream = out)
            out.toByteArray()
        }
        assertEquals(DetectedImageFormat.BMP, ImageFormatDetector.detect(bmp24, bmp24.size))
        assertEquals(14 + 40 + (8 * 32), bmp24.size)

        val bmp32 = ByteArrayOutputStream().use { out ->
            BmpCodec.encode(bitmap, preserveAlpha = true, outputStream = out)
            out.toByteArray()
        }
        assertEquals(DetectedImageFormat.BMP, ImageFormatDetector.detect(bmp32, bmp32.size))
        assertEquals(14 + 108 + (8 * 40), bmp32.size)

        val pngBytes = ByteArrayOutputStream().use { out ->
            ImageConverter.encodeBitmap(bitmap, OutputFormat.PNG, 100, true, out)
            out.toByteArray()
        }
        assertEquals(DetectedImageFormat.PNG, ImageFormatDetector.detect(pngBytes, pngBytes.size))
        val decodedPng = BitmapFactory.decodeByteArray(pngBytes, 0, pngBytes.size)
        assertNotNull(decodedPng)

        bitmap.recycle()
        decodedPng?.recycle()
    }

    @Test
    fun `convertToTempOutput converts cached JPG source to valid PNG file end-to-end`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sourceBitmap = Bitmap.createBitmap(32, 24, Bitmap.Config.ARGB_8888)
        sourceBitmap.eraseColor(Color.rgb(45, 90, 210))

        val sourceFile = File(context.cacheDir, "test_input_sample.jpg")
        FileOutputStream(sourceFile).use { out ->
            sourceBitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
        sourceBitmap.recycle()

        val converter = ImageConverter(context)
        val result = converter.convertToTempOutput(
            request = ConversionRequest(
                sourceUri = Uri.fromFile(sourceFile),
                cachedSourcePath = sourceFile.absolutePath,
                outputFormat = OutputFormat.PNG,
                quality = 100,
                customFileName = "converted_sample",
                sourceSizeBytes = sourceFile.length()
            ),
            onStageChanged = {}
        )

        assertEquals("converted_sample.png", result.outputFileName)
        assertEquals(32, result.width)
        assertEquals(24, result.height)
        assertFalse(result.savedToGallery)
        val outputFile = File(result.tempFilePath)
        assertTrue(outputFile.exists())
        assertTrue(outputFile.length() > 0L)

        val header = outputFile.readBytes()
        assertEquals(DetectedImageFormat.PNG, ImageFormatDetector.detect(header, header.size))

        sourceFile.delete()
        converter.clearTemporaryCache()
    }
}
