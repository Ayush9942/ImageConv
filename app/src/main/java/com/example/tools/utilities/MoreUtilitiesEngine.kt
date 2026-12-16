package com.example.tools.utilities

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.util.Base64
import com.caverock.androidsvg.SVG
import com.example.converter.ImageConverter
import com.example.data.ExportableFile
import com.example.data.OutputFormat
import com.example.data.ToolkitExportHelper
import com.example.logging.AppLogger
import com.example.tools.image.ImageToolkitEngine
import com.example.tools.pdf.PdfToolkitEngine
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class SampledColorInfo(
    val colorInt: Int,
    val hex: String,
    val rgbLabel: String,
    val hslLabel: String
)

data class SvgMetadata(
    val widthPx: Float,
    val heightPx: Float,
    val viewBoxLabel: String,
    val aspectRatio: Float
)

data class UploadedTextFile(
    val fileName: String,
    val content: String,
    val byteSize: Long
)

/**
 * Offline engine backing the 6 More Utilities in ImageConv v2.0:
 * - On-device ML Kit OCR (Images & PDFs)
 * - Base64 Image Encoder / Decoder
 * - Pixel Color Picker & Dominant Palette Extractor
 * - Image Contact Sheet Generator
 * - AndroidSVG Vector Renderer & Raster Exporter
 */
object MoreUtilitiesEngine {

    // 1. OCR TEXT EXTRACTOR (On-device ML Kit)
    suspend fun extractTextFromBitmap(bitmap: Bitmap): String = AppLogger.traceSuspendOperation(
        tag = "Utilities",
        operation = "ocrBitmap",
        details = "${bitmap.width}x${bitmap.height}",
        onSuccessDetails = { text -> "chars=${text.length}" }
    ) {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val input = InputImage.fromBitmap(bitmap, 0)
        try {
            suspendCancellableCoroutine { cont ->
                recognizer.process(input)
                    .addOnSuccessListener { visionText ->
                        if (cont.isActive) cont.resume(visionText.text.trim())
                    }
                    .addOnFailureListener { error ->
                        if (cont.isActive) cont.resumeWithException(error)
                    }
            }
        } finally {
            recognizer.close()
        }
    }

    suspend fun extractTextFromPdf(
        pdfFile: File,
        onProgress: (Float) -> Unit = {}
    ): String = AppLogger.traceSuspendOperation(
        tag = "Utilities",
        operation = "ocrPdf",
        details = "size=${pdfFile.length()}B",
        onSuccessDetails = { text -> "chars=${text.length}" }
    ) {
        val pageCount = PdfToolkitEngine.getPageCount(pdfFile)
        if (pageCount <= 0) return@traceSuspendOperation ""
        val builder = StringBuilder()

        for (idx in 0 until pageCount) {
            val bmp = PdfToolkitEngine.renderPageBitmap(pdfFile, idx, targetWidthPx = 1500)
            try {
                val pageText = extractTextFromBitmap(bmp)
                if (pageCount > 1) {
                    if (builder.isNotEmpty()) builder.append("\n\n")
                    builder.append("--- Page ${idx + 1} ---\n")
                }
                builder.append(pageText.ifBlank { "(No text detected on this page)" })
            } finally {
                if (!bmp.isRecycled) bmp.recycle()
            }
            onProgress((idx + 1f) / pageCount.toFloat())
        }
        builder.toString().trim()
    }

    @Throws(IOException::class)
    fun saveTextToExportFile(
        context: Context,
        text: String,
        baseName: String,
        subfolder: String = "text_out"
    ): ExportableFile {
        ToolkitExportHelper.clearExportsSubfolder(context, subfolder)
        val file = ToolkitExportHelper.createTempExportFile(
            context = context,
            baseName = baseName.ifBlank { "ImageConv_Text" },
            extension = "txt",
            cleanSubfolder = subfolder
        )
        file.writeText(text, Charsets.UTF_8)
        return ExportableFile(
            file = file,
            fileName = file.name,
            mimeType = "text/plain",
            isImage = false,
            sizeBytes = file.length()
        )
    }

    // 2. BASE64 IMAGE CONVERTER
    @Throws(IOException::class)
    fun encodeImageUriToBase64(
        context: Context,
        uri: Uri,
        includeDataUriPrefix: Boolean
    ): Pair<String, Long> = AppLogger.traceOperation(
        tag = "Utilities",
        operation = "encodeBase64",
        details = "dataUriPrefix=$includeDataUriPrefix",
        onSuccessDetails = { (out, bytesLen) -> "raw=${bytesLen}B, encodedChars=${out.length}" }
    ) {
        val mime = context.contentResolver.getType(uri) ?: "image/png"
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IOException("Could not read selected image.")
        val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
        val output = if (includeDataUriPrefix) "data:$mime;base64,$encoded" else encoded
        output to bytes.size.toLong()
    }

    @Throws(IOException::class)
    fun encodeTextFileUriToBase64(
        context: Context,
        uri: Uri,
        includeDataUriPrefix: Boolean,
        maxBytes: Long = 20L * 1024L * 1024L
    ): UploadedTextFile = AppLogger.traceOperation(
        tag = "Utilities",
        operation = "encodeTextFileBase64",
        details = "dataUriPrefix=$includeDataUriPrefix",
        onSuccessDetails = { res -> "raw=${res.byteSize}B, encodedChars=${res.content.length}" }
    ) {
        val fileName = ToolkitExportHelper.queryDisplayName(context, uri, "document.txt")
        val declaredSize = ToolkitExportHelper.querySizeBytes(context, uri)
        if (declaredSize > maxBytes) {
            throw IOException("Text file is too large (max ${maxBytes / (1024 * 1024)} MB).")
        }
        val bytes = readBoundedBytes(context, uri, maxBytes, "Could not read selected text file.")
        if (bytes.isEmpty()) throw IllegalArgumentException("The selected text file is empty.")
        val mime = context.contentResolver.getType(uri)?.takeIf { it.isNotBlank() } ?: "text/plain"
        val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
        val output = if (includeDataUriPrefix) "data:$mime;base64,$encoded" else encoded
        UploadedTextFile(
            fileName = fileName,
            content = output,
            byteSize = bytes.size.toLong()
        )
    }

    @Throws(IOException::class)
    fun readTextFileFromUri(
        context: Context,
        uri: Uri,
        maxBytes: Long = 20L * 1024L * 1024L
    ): UploadedTextFile = AppLogger.traceOperation(
        tag = "Utilities",
        operation = "readBase64TextFile",
        details = "uri=$uri",
        onSuccessDetails = { res -> "size=${res.byteSize}B, chars=${res.content.length}" }
    ) {
        val fileName = ToolkitExportHelper.queryDisplayName(context, uri, "base64.txt")
        val declaredSize = ToolkitExportHelper.querySizeBytes(context, uri)
        if (declaredSize > maxBytes) {
            throw IOException("Text file is too large (max ${maxBytes / (1024 * 1024)} MB).")
        }
        val bytes = readBoundedBytes(context, uri, maxBytes, "Could not read selected text file.")
        val text = bytes.toString(Charsets.UTF_8)
            .removePrefix("\uFEFF")
            .trim()
        if (text.isEmpty()) {
            throw IllegalArgumentException("The selected text file is empty.")
        }
        UploadedTextFile(
            fileName = fileName,
            content = text,
            byteSize = bytes.size.toLong()
        )
    }

    @Throws(IOException::class)
    private fun readBoundedBytes(
        context: Context,
        uri: Uri,
        maxBytes: Long,
        errorMessage: String
    ): ByteArray {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IOException(errorMessage)
        return stream.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0L
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                total += read
                if (total > maxBytes) {
                    throw IOException("Text file is too large (max ${maxBytes / (1024 * 1024)} MB).")
                }
                out.write(buf, 0, read)
            }
            out.toByteArray()
        }
    }

    @Throws(IllegalArgumentException::class)
    fun decodeBase64ToBitmap(rawInput: String): Bitmap = AppLogger.traceOperation(
        tag = "Utilities",
        operation = "decodeBase64",
        details = "inputChars=${rawInput.length}",
        onSuccessDetails = { bmp -> "${bmp.width}x${bmp.height}" }
    ) {
        val cleaned = rawInput.trim().let { input ->
            val commaIdx = input.indexOf(',')
            if (input.startsWith("data:", ignoreCase = true) && commaIdx >= 0) {
                input.substring(commaIdx + 1)
            } else {
                input
            }
        }.replace("\\s+".toRegex(), "")

        if (cleaned.isEmpty()) throw IllegalArgumentException("Paste a valid Base64 image string.")
        val bytes = try {
            Base64.decode(cleaned, Base64.DEFAULT)
        } catch (e: Exception) {
            throw IllegalArgumentException("Invalid Base64 data: ${e.message}")
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: throw IllegalArgumentException("Decoded bytes are not a supported image format.")
    }

    @Throws(IOException::class)
    fun saveBitmapAsExportable(
        context: Context,
        bitmap: Bitmap,
        format: OutputFormat,
        baseName: String,
        subfolder: String = "util_img",
        quality: Int = 94
    ): ExportableFile {
        ToolkitExportHelper.clearExportsSubfolder(context, subfolder)
        val file = ToolkitExportHelper.createTempExportFile(
            context = context,
            baseName = baseName.ifBlank { "ImageConv_Export" },
            extension = format.extension,
            cleanSubfolder = subfolder
        )
        val prepared = if (!format.supportsTransparency) {
            ImageConverter.flattenTransparencyToWhite(bitmap)
        } else {
            bitmap
        }
        try {
            FileOutputStream(file).use { out ->
                when (format) {
                    OutputFormat.PNG -> prepared.compress(Bitmap.CompressFormat.PNG, 100, out)
                    OutputFormat.WEBP -> {
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                            prepared.compress(Bitmap.CompressFormat.WEBP_LOSSY, quality, out)
                        } else {
                            @Suppress("DEPRECATION")
                            prepared.compress(Bitmap.CompressFormat.WEBP, quality, out)
                        }
                    }
                    else -> prepared.compress(Bitmap.CompressFormat.JPEG, quality, out)
                }
                out.flush()
            }
            return ExportableFile(
                file = file,
                fileName = file.name,
                mimeType = format.mimeType,
                isImage = true,
                outputFormat = format,
                width = prepared.width,
                height = prepared.height,
                sizeBytes = file.length()
            )
        } finally {
            if (prepared !== bitmap && !prepared.isRecycled) prepared.recycle()
        }
    }

    // 3. COLOR PICKER & DOMINANT PALETTE
    fun describeColor(colorInt: Int): SampledColorInfo {
        val r = Color.red(colorInt)
        val g = Color.green(colorInt)
        val b = Color.blue(colorInt)
        val hex = String.format(Locale.US, "#%02X%02X%02X", r, g, b)
        val rgb = "rgb($r, $g, $b)"

        val rf = r / 255f
        val gf = g / 255f
        val bf = b / 255f
        val cMax = max(rf, max(gf, bf))
        val cMin = min(rf, min(gf, bf))
        val delta = cMax - cMin

        val l = (cMax + cMin) / 2f
        val s = if (delta == 0f) 0f else delta / (1f - kotlin.math.abs(2f * l - 1f))
        val hDeg = when {
            delta == 0f -> 0f
            cMax == rf -> 60f * (((gf - bf) / delta) % 6f)
            cMax == gf -> 60f * (((bf - rf) / delta) + 2f)
            else -> 60f * (((rf - gf) / delta) + 4f)
        }.let { if (it < 0f) it + 360f else it }

        val hsl = "hsl(${hDeg.roundToInt()}°, ${(s * 100f).roundToInt()}%, ${(l * 100f).roundToInt()}%)"
        return SampledColorInfo(
            colorInt = Color.rgb(r, g, b),
            hex = hex,
            rgbLabel = rgb,
            hslLabel = hsl
        )
    }

    fun extractDominantPalette(bitmap: Bitmap, count: Int = 6): List<SampledColorInfo> {
        val small = Bitmap.createScaledBitmap(bitmap, 48, 48, true)
        val pixels = IntArray(48 * 48)
        small.getPixels(pixels, 0, 48, 0, 0, 48, 48)
        if (small !== bitmap && !small.isRecycled) small.recycle()

        // 4-bit per channel histogram bucketing (4096 bins)
        val buckets = HashMap<Int, LongArray>()
        for (p in pixels) {
            if (((p ushr 24) and 0xFF) < 64) continue
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val key = ((r shr 4) shl 8) or ((g shr 4) shl 4) or (b shr 4)
            val stats = buckets.getOrPut(key) { LongArray(4) }
            stats[0] += 1L
            stats[1] += r.toLong()
            stats[2] += g.toLong()
            stats[3] += b.toLong()
        }

        val sorted = buckets.values
            .sortedByDescending { it[0] }
            .map { stats ->
                Color.rgb(
                    (stats[1] / stats[0]).toInt(),
                    (stats[2] / stats[0]).toInt(),
                    (stats[3] / stats[0]).toInt()
                )
            }

        val distinct = mutableListOf<Int>()
        for (c in sorted) {
            if (distinct.size >= count) break
            val isFarEnough = distinct.none { existing ->
                val dr = Color.red(existing) - Color.red(c)
                val dg = Color.green(existing) - Color.green(c)
                val db = Color.blue(existing) - Color.blue(c)
                dr * dr + dg * dg + db * db < 1800
            }
            if (isFarEnough) distinct += c
        }
        if (distinct.isEmpty()) distinct += Color.GRAY
        return distinct.map { describeColor(it) }
    }

    // 4. IMAGE CONTACT SHEET
    @Throws(IOException::class)
    fun createContactSheet(
        context: Context,
        uris: List<Uri>,
        columns: Int,
        spacingPx: Int,
        darkBackground: Boolean,
        showCaptions: Boolean
    ): Bitmap = AppLogger.traceOperation(
        tag = "Utilities",
        operation = "createContactSheet",
        details = "images=${uris.size}, cols=$columns, darkBg=$darkBackground",
        onSuccessDetails = { out -> "${out.width}x${out.height}" }
    ) {
        require(uris.isNotEmpty()) { "Select at least one image." }
        val cols = columns.coerceIn(1, 6)
        val rows = ceil(uris.size.toDouble() / cols.toDouble()).toInt()
        val cellW = (1800 - spacingPx * (cols + 1)) / cols
        val cellH = (cellW * 0.85f).roundToInt()
        val captionH = if (showCaptions) 44 else 0
        val sheetW = cols * cellW + (cols + 1) * spacingPx
        val sheetH = rows * (cellH + captionH) + (rows + 1) * spacingPx

        val output = Bitmap.createBitmap(sheetW.coerceAtLeast(200), sheetH.coerceAtLeast(200), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(if (darkBackground) Color.rgb(18, 20, 28) else Color.rgb(246, 247, 251))

        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (darkBackground) Color.rgb(30, 34, 46) else Color.WHITE
        }
        val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (darkBackground) Color.rgb(225, 229, 240) else Color.rgb(32, 36, 48)
            textSize = 24f
            textAlign = Paint.Align.CENTER
        }

        uris.forEachIndexed { idx, uri ->
            val r = idx / cols
            val c = idx % cols
            val left = spacingPx + c * (cellW + spacingPx)
            val top = spacingPx + r * (cellH + captionH + spacingPx)

            val cardRect = RectF(left.toFloat(), top.toFloat(), (left + cellW).toFloat(), (top + cellH + captionH).toFloat())
            canvas.drawRoundRect(cardRect, 14f, 14f, cardPaint)

            val decoded = runCatching {
                ImageToolkitEngine.decodeFullBitmap(context, uri, maxDimension = cellW * 2).first
            }.getOrNull()

            if (decoded != null) {
                try {
                    // Center-crop image cleanly into cellW x cellH
                    val srcAspect = decoded.width.toFloat() / decoded.height.coerceAtLeast(1)
                    val dstAspect = cellW.toFloat() / cellH.coerceAtLeast(1)
                    val srcRect = if (srcAspect > dstAspect) {
                        val cropW = (decoded.height * dstAspect).roundToInt()
                        val sx = (decoded.width - cropW) / 2
                        Rect(sx, 0, sx + cropW, decoded.height)
                    } else {
                        val cropH = (decoded.width / dstAspect).roundToInt()
                        val sy = (decoded.height - cropH) / 2
                        Rect(0, sy, decoded.width, sy + cropH)
                    }
                    val dstRect = Rect(left, top, left + cellW, top + cellH)
                    canvas.drawBitmap(decoded, srcRect, dstRect, imgPaint)
                } finally {
                    if (!decoded.isRecycled) decoded.recycle()
                }
            }

            if (showCaptions) {
                val rawName = ToolkitExportHelper.queryDisplayName(context, uri, "Image ${idx + 1}")
                val label = if (rawName.length > 22) rawName.take(19) + "…" else rawName
                canvas.drawText(
                    label,
                    left + cellW / 2f,
                    top + cellH + captionH * 0.68f,
                    textPaint
                )
            }
        }
        output
    }

    // 5. SVG VIEWER & RENDERER
    fun parseSvgFromUri(context: Context, uri: Uri): SVG = AppLogger.traceOperation(
        tag = "Utilities",
        operation = "parseSvgFromUri"
    ) {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Could not open SVG file.")
        stream.use { SVG.getFromInputStream(it) }
    }

    fun parseSvgFromString(svgXml: String): SVG = AppLogger.traceOperation(
        tag = "Utilities",
        operation = "parseSvgFromXml",
        details = "chars=${svgXml.length}"
    ) {
        SVG.getFromString(svgXml)
    }

    fun inspectSvg(svg: SVG): SvgMetadata {
        val vb = svg.documentViewBox
        val w = when {
            svg.documentWidth > 0f -> svg.documentWidth
            vb != null && vb.width() > 0f -> vb.width()
            else -> 512f
        }
        val h = when {
            svg.documentHeight > 0f -> svg.documentHeight
            vb != null && vb.height() > 0f -> vb.height()
            else -> 512f
        }
        val vbLabel = if (vb != null) {
            "${vb.left.roundToInt()} ${vb.top.roundToInt()} ${vb.width().roundToInt()} ${vb.height().roundToInt()}"
        } else {
            "Not specified"
        }
        return SvgMetadata(
            widthPx = w,
            heightPx = h,
            viewBoxLabel = vbLabel,
            aspectRatio = (w / h.coerceAtLeast(1f))
        )
    }

    fun renderSvgToBitmap(
        svg: SVG,
        scaleMultiplier: Float = 1f,
        backgroundColor: Int? = null
    ): Bitmap = AppLogger.traceOperation(
        tag = "Utilities",
        operation = "renderSvgToBitmap",
        details = "scale=${scaleMultiplier}x",
        onSuccessDetails = { bmp -> "${bmp.width}x${bmp.height}" }
    ) {
        val meta = inspectSvg(svg)
        val baseLongest = max(meta.widthPx, meta.heightPx).coerceAtLeast(64f)
        val normScale = if (baseLongest < 256f) 512f / baseLongest else 1f
        val outW = (meta.widthPx * normScale * scaleMultiplier).roundToInt().coerceIn(64, 3200)
        val outH = (meta.heightPx * normScale * scaleMultiplier).roundToInt().coerceIn(64, 3200)

        svg.setDocumentWidth(outW.toFloat())
        svg.setDocumentHeight(outH.toFloat())

        val bitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        if (backgroundColor != null) {
            canvas.drawColor(backgroundColor)
        }
        svg.renderToCanvas(canvas)
        bitmap
    }
}
