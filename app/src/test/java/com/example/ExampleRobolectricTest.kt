package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import com.example.converter.BmpCodec
import com.example.converter.ImageConverter
import com.example.converter.ImageFormatDetector
import com.example.data.ConversionRequest
import com.example.data.DetectedImageFormat
import com.example.data.ImageStorageRepository
import com.example.data.OutputFormat
import com.example.tools.image.ImageEditParams
import com.example.tools.image.ImageFilterPreset
import com.example.tools.image.ImageToolkitEngine
import com.example.tools.pdf.PdfToolkitEngine
import com.example.tools.scanner.DocumentScannerEngine
import com.example.tools.scanner.NormalizedPoint
import com.example.tools.scanner.ScanFilter
import com.example.tools.utilities.MoreUtilitiesEngine
import com.example.update.AppUpdateChecker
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
        assertEquals("Images", context.getString(R.string.nav_images))
        assertEquals("PDF", context.getString(R.string.nav_pdf))
        assertEquals("Utilities", context.getString(R.string.nav_utilities))
        assertEquals("Tools", context.getString(R.string.nav_tools))
        assertEquals("Settings", context.getString(R.string.nav_settings))
        assertEquals("Developed by Ayush Ranjan", context.getString(R.string.developer_credit))
        assertEquals("@ayush9942", context.getString(R.string.developer_telegram_handle))
        assertEquals("t.me/Ayuuu_Release", context.getString(R.string.developer_release_channel_handle))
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

    @Test
    fun `v2 image editor applies crop rotation and filter accurately`() {
        val source = Bitmap.createBitmap(100, 80, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.rgb(200, 80, 40))

        val edited = ImageToolkitEngine.applyEdits(
            source = source,
            params = ImageEditParams(
                rotationDegrees = 90,
                cropLeft = 0.1f,
                cropTop = 0.1f,
                cropRight = 0.9f,
                cropBottom = 0.9f,
                filter = ImageFilterPreset.BW
            )
        )

        // Cropped 80x64 rotated 90 degrees => 64x80
        assertEquals(64, edited.width)
        assertEquals(80, edited.height)
        val px = edited.getPixel(32, 40)
        assertEquals(Color.red(px), Color.green(px))
        assertEquals(Color.green(px), Color.blue(px))

        source.recycle()
        edited.recycle()
    }

    @Test
    fun `v2 pdf page range parser handles ranges commas and bounds`() {
        val parsed = PdfToolkitEngine.parsePageRange("1-3, 5, 8-7", totalPages = 10)
        assertEquals(listOf(0, 1, 2, 4, 7, 6), parsed)
    }

    @Test
    fun `v2 document scanner detects corners warps perspective and enhances scan`() {
        val canvasBmp = Bitmap.createBitmap(200, 260, Bitmap.Config.ARGB_8888)
        canvasBmp.eraseColor(Color.rgb(30, 30, 35))
        // Draw bright white paper sheet inside dark desk background
        for (y in 30 until 230) {
            for (x in 24 until 176) {
                canvasBmp.setPixel(x, y, Color.rgb(238, 236, 230))
            }
        }

        val detected = DocumentScannerEngine.detectDocumentCorners(canvasBmp)
        assertEquals(4, detected.size)

        val warped = DocumentScannerEngine.perspectiveCorrect(
            source = canvasBmp,
            corners = listOf(
                NormalizedPoint(0.12f, 0.12f),
                NormalizedPoint(0.88f, 0.12f),
                NormalizedPoint(0.88f, 0.88f),
                NormalizedPoint(0.12f, 0.88f)
            )
        )
        assertTrue(warped.width >= 100)
        assertTrue(warped.height >= 140)

        val enhanced = DocumentScannerEngine.enhanceScan(
            source = warped,
            filter = ScanFilter.BLACK_AND_WHITE,
            removeShadows = true
        )
        assertEquals(warped.width, enhanced.width)
        assertEquals(warped.height, enhanced.height)
        // Bright paper center should whiten cleanly
        assertEquals(255, Color.red(enhanced.getPixel(enhanced.width / 2, enhanced.height / 2)))

        canvasBmp.recycle()
        warped.recycle()
        enhanced.recycle()
    }

    @Test
    fun `v2 base64 decode and color descriptor work accurately`() {
        val bmp = Bitmap.createBitmap(12, 12, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.rgb(255, 0, 128))
        val pngBytes = ByteArrayOutputStream().use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            out.toByteArray()
        }
        val dataUri = "data:image/png;base64," + Base64.encodeToString(pngBytes, Base64.NO_WRAP)
        val decoded = MoreUtilitiesEngine.decodeBase64ToBitmap(dataUri)
        assertEquals(12, decoded.width)
        assertEquals(12, decoded.height)

        val info = MoreUtilitiesEngine.describeColor(Color.rgb(255, 0, 128))
        assertEquals("#FF0080", info.hex)
        assertEquals("rgb(255, 0, 128)", info.rgbLabel)

        val txtFile = File(ApplicationProvider.getApplicationContext<Context>().cacheDir, "sample_b64.txt")
        txtFile.writeText("\uFEFF  $dataUri  ", Charsets.UTF_8)
        val appCtx = ApplicationProvider.getApplicationContext<Context>()
        val uploaded = MoreUtilitiesEngine.readTextFileFromUri(appCtx, Uri.fromFile(txtFile))
        assertEquals("sample_b64.txt", uploaded.fileName)
        assertEquals(dataUri, uploaded.content)
        val encodedTxt = MoreUtilitiesEngine.encodeTextFileUriToBase64(appCtx, Uri.fromFile(txtFile), includeDataUriPrefix = false)
        assertTrue(encodedTxt.content.isNotBlank())
        txtFile.delete()

        bmp.recycle()
        decoded.recycle()
    }

    @Test
    fun `app update checker compares semantic versions and parses github release json`() {
        assertTrue(AppUpdateChecker.isNewerVersion("v2.1", "2.0"))
        assertTrue(AppUpdateChecker.isNewerVersion("2.0.1", "2.0"))
        assertTrue(AppUpdateChecker.isNewerVersion("v2.10", "v2.2"))
        assertTrue(AppUpdateChecker.isNewerVersion("3.0", "2.9.9"))
        assertFalse(AppUpdateChecker.isNewerVersion("v2.0", "2.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("1.9.5", "2.0"))

        val sampleJson = """
            {
              "tag_name": "v2.1",
              "name": "ImageConv v2.1",
              "body": "Faster PDF compression and UI polish.",
              "html_url": "https://github.com/Ayush9942/ImageConv/releases/tag/v2.1",
              "draft": false,
              "assets": [
                {"name": "ImageConv-v2.1.apk"}
              ]
            }
        """.trimIndent()

        val parsed = AppUpdateChecker.parseLatestReleaseJson(sampleJson)
        assertNotNull(parsed)
        assertEquals("2.1", parsed!!.latestVersion)
        assertEquals("https://github.com/Ayush9942/ImageConv/releases/tag/v2.1", parsed.releasePageUrl)
        assertEquals("ImageConv-v2.1.apk", parsed.apkAssetName)
    }
}
