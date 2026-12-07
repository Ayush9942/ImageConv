package com.example.tools.scanner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import com.example.converter.ImageConverter
import com.example.data.ExportableFile
import com.example.data.OutputFormat
import com.example.data.ToolkitExportHelper
import com.example.logging.AppLogger
import java.io.FileOutputStream
import java.io.IOException
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Normalized 2D coordinate in [0f, 1f] relative to the source bitmap dimensions.
 * Order for document quads is always: Top-Left, Top-Right, Bottom-Right, Bottom-Left.
 */
data class NormalizedPoint(
    val x: Float,
    val y: Float
)

enum class ScanFilter(val label: String) {
    MAGIC_COLOR("Magic Color"),
    BLACK_AND_WHITE("B&W"),
    GRAYSCALE("Grayscale"),
    ORIGINAL("Original")
}

/**
 * Pure Kotlin / Android graphics Document Scanner engine:
 * - Automatic document edge & corner detection
 * - 4-point homography perspective correction via Matrix.setPolyToPoly
 * - Background illumination estimation for shadow removal & paper whitening
 * - Document enhancement filters (Magic Color, B&W, Grayscale, Original)
 */
object DocumentScannerEngine {

    fun defaultCorners(): List<NormalizedPoint> = listOf(
        NormalizedPoint(0.08f, 0.08f),
        NormalizedPoint(0.92f, 0.08f),
        NormalizedPoint(0.92f, 0.92f),
        NormalizedPoint(0.08f, 0.92f)
    )

    fun fullFrameCorners(): List<NormalizedPoint> = listOf(
        NormalizedPoint(0.0f, 0.0f),
        NormalizedPoint(1.0f, 0.0f),
        NormalizedPoint(1.0f, 1.0f),
        NormalizedPoint(0.0f, 1.0f)
    )

    /**
     * Automatically detects the 4 corners of a document page within a camera photo.
     * Combines luminance foreground segmentation with Sobel edge magnitude and extremal quad projection.
     */
    fun detectDocumentCorners(source: Bitmap): List<NormalizedPoint> = AppLogger.traceOperation(
        tag = "DocScanner",
        operation = "detectDocumentCorners",
        details = "src=${source.width}x${source.height}"
    ) {
        val maxDim = 260
        val scale = min(1f, maxDim.toFloat() / max(source.width, source.height).coerceAtLeast(1))
        val w = (source.width * scale).roundToInt().coerceAtLeast(32)
        val h = (source.height * scale).roundToInt().coerceAtLeast(32)

        val small = if (w == source.width && h == source.height) {
            source
        } else {
            Bitmap.createScaledBitmap(source, w, h, true)
        }

        try {
            val pixels = IntArray(w * h)
            small.getPixels(pixels, 0, w, 0, 0, w, h)

            val luma = IntArray(w * h)
            var borderSum = 0L
            var borderCount = 0
            var centerSum = 0L
            var centerCount = 0

            for (y in 0 until h) {
                for (x in 0 until w) {
                    val p = pixels[y * w + x]
                    val r = (p shr 16) and 0xFF
                    val g = (p shr 8) and 0xFF
                    val b = p and 0xFF
                    val l = (77 * r + 150 * g + 29 * b) shr 8
                    luma[y * w + x] = l

                    if (x < 4 || x >= w - 4 || y < 4 || y >= h - 4) {
                        borderSum += l
                        borderCount++
                    } else if (x in (w / 4)..(3 * w / 4) && y in (h / 4)..(3 * h / 4)) {
                        centerSum += l
                        centerCount++
                    }
                }
            }

            val borderAvg = if (borderCount > 0) (borderSum / borderCount).toInt() else 80
            val centerAvg = if (centerCount > 0) (centerSum / centerCount).toInt() else 180

            // Candidate points on document perimeter
            val candidatesX = ArrayList<Int>(2048)
            val candidatesY = ArrayList<Int>(2048)

            // Strategy A: If center is noticeably brighter than border (paper on desk), segment paper mask
            if (centerAvg - borderAvg >= 22) {
                val threshold = borderAvg + ((centerAvg - borderAvg) * 0.45f).roundToInt()
                for (y in 2 until h - 2) {
                    for (x in 2 until w - 2) {
                        val v = luma[y * w + x]
                        if (v >= threshold) {
                            // Keep perimeter pixels of the bright region
                            val isEdge = luma[(y - 1) * w + x] < threshold ||
                                luma[(y + 1) * w + x] < threshold ||
                                luma[y * w + (x - 1)] < threshold ||
                                luma[y * w + (x + 1)] < threshold
                            if (isEdge) {
                                candidatesX.add(x)
                                candidatesY.add(y)
                            }
                        }
                    }
                }
            }

            // Strategy B: Fallback to strong Sobel gradient edges
            if (candidatesX.size < 40) {
                candidatesX.clear()
                candidatesY.clear()
                val mag = IntArray(w * h)
                var maxMag = 1
                for (y in 2 until h - 2) {
                    for (x in 2 until w - 2) {
                        val gx = -luma[(y - 1) * w + (x - 1)] - 2 * luma[y * w + (x - 1)] - luma[(y + 1) * w + (x - 1)] +
                            luma[(y - 1) * w + (x + 1)] + 2 * luma[y * w + (x + 1)] + luma[(y + 1) * w + (x + 1)]
                        val gy = -luma[(y - 1) * w + (x - 1)] - 2 * luma[(y - 1) * w + x] - luma[(y - 1) * w + (x + 1)] +
                            luma[(y + 1) * w + (x - 1)] + 2 * luma[(y + 1) * w + x] + luma[(y + 1) * w + (x + 1)]
                        val m = abs(gx) + abs(gy)
                        mag[y * w + x] = m
                        if (m > maxMag) maxMag = m
                    }
                }
                val edgeThreshold = max(90, (maxMag * 0.28f).roundToInt())
                for (y in 3 until h - 3) {
                    for (x in 3 until w - 3) {
                        if (mag[y * w + x] >= edgeThreshold) {
                            candidatesX.add(x)
                            candidatesY.add(y)
                        }
                    }
                }
            }

            if (candidatesX.size < 20) {
                AppLogger.d("DocScanner", "Insufficient edge candidates (${candidatesX.size}); using default frame")
                return@traceOperation defaultCorners()
            }

            // Find 4 extremal corners of the candidate point cloud:
            // TL minimizes (x + y), TR maximizes (x - y), BR maximizes (x + y), BL minimizes (x - y)
            var tlIdx = 0
            var trIdx = 0
            var brIdx = 0
            var blIdx = 0
            var minSum = Int.MAX_VALUE
            var maxSum = Int.MIN_VALUE
            var minDiff = Int.MAX_VALUE
            var maxDiff = Int.MIN_VALUE

            for (i in candidatesX.indices) {
                val x = candidatesX[i]
                val y = candidatesY[i]
                val sum = x + y
                val diff = x - y
                if (sum < minSum) { minSum = sum; tlIdx = i }
                if (sum > maxSum) { maxSum = sum; brIdx = i }
                if (diff > maxDiff) { maxDiff = diff; trIdx = i }
                if (diff < minDiff) { minDiff = diff; blIdx = i }
            }

            val tl = NormalizedPoint(candidatesX[tlIdx].toFloat() / w, candidatesY[tlIdx].toFloat() / h)
            val tr = NormalizedPoint(candidatesX[trIdx].toFloat() / w, candidatesY[trIdx].toFloat() / h)
            val br = NormalizedPoint(candidatesX[brIdx].toFloat() / w, candidatesY[brIdx].toFloat() / h)
            val bl = NormalizedPoint(candidatesX[blIdx].toFloat() / w, candidatesY[blIdx].toFloat() / h)

            // Validate geometric sanity (reasonable area & non-crossing edges)
            val quadArea = polygonArea(tl, tr, br, bl)
            val validOrder = tl.x < tr.x - 0.1f && bl.x < br.x - 0.1f &&
                tl.y < bl.y - 0.1f && tr.y < br.y - 0.1f

            return@traceOperation if (validOrder && quadArea in 0.12f..0.96f) {
                listOf(tl, tr, br, bl)
            } else {
                AppLogger.d("DocScanner", "Detected quad rejected (area=${"%.2f".format(quadArea)}); using default frame")
                defaultCorners()
            }
        } finally {
            if (small !== source && !small.isRecycled) small.recycle()
        }
    }

    private fun polygonArea(
        p0: NormalizedPoint,
        p1: NormalizedPoint,
        p2: NormalizedPoint,
        p3: NormalizedPoint
    ): Float {
        val cross = (p0.x * p1.y - p1.x * p0.y) +
            (p1.x * p2.y - p2.x * p1.y) +
            (p2.x * p3.y - p3.x * p2.y) +
            (p3.x * p0.y - p0.x * p3.y)
        return abs(cross) * 0.5f
    }

    /**
     * Checks whether the 4 normalized points form a strictly convex, non-self-intersecting
     * clockwise quadrilateral (TL -> TR -> BR -> BL) with reasonable area.
     */
    fun isValidConvexQuad(
        pts: List<NormalizedPoint>,
        minArea: Float = 0.008f
    ): Boolean {
        if (pts.size != 4) return false
        for (i in 0 until 4) {
            val a = pts[i]
            val b = pts[(i + 1) % 4]
            val c = pts[(i + 2) % 4]
            // Screen coordinates (Y down): clockwise turn has positive 2D cross product (b-a) x (c-b)
            val cross = (b.x - a.x) * (c.y - b.y) - (b.y - a.y) * (c.x - b.x)
            if (cross <= 1e-4f) return false
        }
        return polygonArea(pts[0], pts[1], pts[2], pts[3]) >= minArea
    }

    /**
     * Clamps 4 normalized points to [0, 1] and arranges them in canonical clockwise order
     * starting from Top-Left (TL, TR, BR, BL) so Matrix.setPolyToPoly always receives
     * a consistent vertex winding.
     */
    fun canonicalizeCorners(corners: List<NormalizedPoint>): List<NormalizedPoint> {
        if (corners.size != 4) return defaultCorners()
        val clamped = corners.map { NormalizedPoint(it.x.coerceIn(0f, 1f), it.y.coerceIn(0f, 1f)) }
        if (isValidConvexQuad(clamped)) return clamped

        val cx = clamped.sumOf { it.x.toDouble() }.toFloat() / 4f
        val cy = clamped.sumOf { it.y.toDouble() }.toFloat() / 4f
        // Sort clockwise in Y-down screen coordinates using atan2(y - cy, x - cx)
        val sorted = clamped.sortedBy { pt ->
            kotlin.math.atan2((pt.y - cy).toDouble(), (pt.x - cx).toDouble())
        }
        // Rotate list so index 0 is Top-Left (minimum x + y)
        var tlIdx = 0
        var bestSum = Float.MAX_VALUE
        sorted.forEachIndexed { idx, pt ->
            val sum = pt.x + pt.y
            if (sum < bestSum) {
                bestSum = sum
                tlIdx = idx
            }
        }
        return List(4) { i -> sorted[(tlIdx + i) % 4] }
    }

    /**
     * Warps the arbitrary 4-corner document quadrilateral into a flat, upright rectangular Bitmap.
     */
    fun perspectiveCorrect(
        source: Bitmap,
        corners: List<NormalizedPoint>,
        maxLongestSide: Int = 2200
    ): Bitmap = AppLogger.traceOperation(
        tag = "DocScanner",
        operation = "perspectiveCorrect",
        details = "src=${source.width}x${source.height}",
        onSuccessDetails = { out -> "warped=${out.width}x${out.height}" }
    ) {
        val pts = canonicalizeCorners(corners)
        val sw = source.width.toFloat()
        val sh = source.height.toFloat()

        val x0 = pts[0].x.coerceIn(0f, 1f) * sw
        val y0 = pts[0].y.coerceIn(0f, 1f) * sh
        val x1 = pts[1].x.coerceIn(0f, 1f) * sw
        val y1 = pts[1].y.coerceIn(0f, 1f) * sh
        val x2 = pts[2].x.coerceIn(0f, 1f) * sw
        val y2 = pts[2].y.coerceIn(0f, 1f) * sh
        val x3 = pts[3].x.coerceIn(0f, 1f) * sw
        val y3 = pts[3].y.coerceIn(0f, 1f) * sh

        val widthTop = hypot((x1 - x0).toDouble(), (y1 - y0).toDouble()).toFloat()
        val widthBottom = hypot((x2 - x3).toDouble(), (y2 - y3).toDouble()).toFloat()
        val heightLeft = hypot((x3 - x0).toDouble(), (y3 - y0).toDouble()).toFloat()
        val heightRight = hypot((x2 - x1).toDouble(), (y2 - y1).toDouble()).toFloat()

        var outW = max(widthTop, widthBottom).roundToInt().coerceAtLeast(64)
        var outH = max(heightLeft, heightRight).roundToInt().coerceAtLeast(64)

        val longest = max(outW, outH)
        if (longest > maxLongestSide) {
            val factor = maxLongestSide.toFloat() / longest.toFloat()
            outW = (outW * factor).roundToInt().coerceAtLeast(64)
            outH = (outH * factor).roundToInt().coerceAtLeast(64)
        }

        val srcPoly = floatArrayOf(x0, y0, x1, y1, x2, y2, x3, y3)
        val dstPoly = floatArrayOf(
            0f, 0f,
            outW.toFloat(), 0f,
            outW.toFloat(), outH.toFloat(),
            0f, outH.toFloat()
        )

        val matrix = Matrix()
        val mapped = isValidConvexQuad(pts) && matrix.setPolyToPoly(srcPoly, 0, dstPoly, 0, 4)

        val output = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        output.eraseColor(Color.WHITE)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)

        if (mapped) {
            canvas.drawBitmap(source, matrix, paint)
        } else {
            AppLogger.w("DocScanner", "Degenerate crop polygon; falling back to bounding-box crop")
            val minX = minOf(x0, x1, x2, x3).roundToInt().coerceIn(0, (source.width - 1).coerceAtLeast(0))
            val minY = minOf(y0, y1, y2, y3).roundToInt().coerceIn(0, (source.height - 1).coerceAtLeast(0))
            val maxX = maxOf(x0, x1, x2, x3).roundToInt().coerceIn(minX + 1, source.width)
            val maxY = maxOf(y0, y1, y2, y3).roundToInt().coerceIn(minY + 1, source.height)
            val srcRect = Rect(minX, minY, maxX, maxY)
            val dstRect = Rect(0, 0, outW, outH)
            canvas.drawBitmap(source, srcRect, dstRect, paint)
        }
        output
    }

    /**
     * Enhances a perspective-corrected document image:
     * - Optional shadow removal via smooth local background illumination estimation & division
     * - Clean paper whitening and ink contrast enhancement per selected ScanFilter
     */
    fun enhanceScan(
        source: Bitmap,
        filter: ScanFilter,
        removeShadows: Boolean
    ): Bitmap = AppLogger.traceOperation(
        tag = "DocScanner",
        operation = "enhanceScan",
        details = "filter=${filter.name}, shadowRemoval=$removeShadows, ${source.width}x${source.height}"
    ) {
        val w = source.width
        val h = source.height
        val output = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)

        if (filter == ScanFilter.ORIGINAL && !removeShadows) {
            val canvas = Canvas(output)
            canvas.drawBitmap(source, 0f, 0f, null)
            return@traceOperation output
        }

        val srcPixels = IntArray(w * h)
        source.getPixels(srcPixels, 0, w, 0, 0, w, h)

        val bgPixels: IntArray? = if (removeShadows) {
            buildBackgroundIlluminationPixels(source, w, h)
        } else {
            null
        }

        val outPixels = IntArray(w * h)

        for (i in srcPixels.indices) {
            val p = srcPixels[i]
            var r = (p shr 16) and 0xFF
            var g = (p shr 8) and 0xFF
            var b = p and 0xFF

            // Step 1: Shadow removal via illumination division
            if (bgPixels != null) {
                val bg = bgPixels[i]
                val bgR = max((bg shr 16) and 0xFF, 28)
                val bgG = max((bg shr 8) and 0xFF, 28)
                val bgB = max(bg and 0xFF, 28)
                r = min(255, (r * 255) / bgR)
                g = min(255, (g * 255) / bgG)
                b = min(255, (b * 255) / bgB)
            }

            // Step 2: Filter enhancement
            when (filter) {
                ScanFilter.ORIGINAL -> {
                    outPixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
                ScanFilter.MAGIC_COLOR -> {
                    // Clean white background clip + rich ink contrast & mild saturation boost
                    r = stretchChannel(r, low = 24, high = 236)
                    g = stretchChannel(g, low = 24, high = 236)
                    b = stretchChannel(b, low = 24, high = 236)
                    val luma = (77 * r + 150 * g + 29 * b) shr 8
                    if (luma > 228) {
                        r = 255; g = 255; b = 255
                    } else {
                        // Gentle saturation lift (1.25x) so colored highlighters/stamps pop
                        r = (luma + ((r - luma) * 5) / 4).coerceIn(0, 255)
                        g = (luma + ((g - luma) * 5) / 4).coerceIn(0, 255)
                        b = (luma + ((b - luma) * 5) / 4).coerceIn(0, 255)
                    }
                    outPixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
                ScanFilter.GRAYSCALE -> {
                    val luma = (77 * r + 150 * g + 29 * b) shr 8
                    val clean = stretchChannel(luma, low = 26, high = 232)
                    outPixels[i] = (0xFF shl 24) or (clean shl 16) or (clean shl 8) or clean
                }
                ScanFilter.BLACK_AND_WHITE -> {
                    val luma = (77 * r + 150 * g + 29 * b) shr 8
                    // High-contrast crisp anti-aliased document ink curve
                    val bw = when {
                        luma >= 198 -> 255
                        luma <= 108 -> 12
                        else -> ((luma - 108) * 243) / 90 + 12
                    }
                    outPixels[i] = (0xFF shl 24) or (bw shl 16) or (bw shl 8) or bw
                }
            }
        }

        output.setPixels(outPixels, 0, w, 0, 0, w, h)
        output
    }

    /**
     * Estimates the smooth paper illumination surface by downscaling, applying a 5x5 local-max
     * morphological dilation (erasing dark ink strokes), and smoothly upscaling back to w x h.
     */
    private fun buildBackgroundIlluminationPixels(source: Bitmap, w: Int, h: Int): IntArray {
        val bgW = (w / 18).coerceIn(24, 96)
        val bgH = (h / 18).coerceIn(24, 96)
        val tiny = Bitmap.createScaledBitmap(source, bgW, bgH, true)
        val tinyPx = IntArray(bgW * bgH)
        tiny.getPixels(tinyPx, 0, bgW, 0, 0, bgW, bgH)
        if (tiny !== source && !tiny.isRecycled) tiny.recycle()

        // 2-pass separable morphological dilation (radius 2) to ignore dark text & keep paper brightness
        val horiz = IntArray(bgW * bgH)
        val dilated = IntArray(bgW * bgH)
        val radius = 2

        for (y in 0 until bgH) {
            for (x in 0 until bgW) {
                var maxR = 0; var maxG = 0; var maxB = 0
                val xStart = max(0, x - radius)
                val xEnd = min(bgW - 1, x + radius)
                for (kx in xStart..xEnd) {
                    val p = tinyPx[y * bgW + kx]
                    val pr = (p shr 16) and 0xFF
                    val pg = (p shr 8) and 0xFF
                    val pb = p and 0xFF
                    if (pr > maxR) maxR = pr
                    if (pg > maxG) maxG = pg
                    if (pb > maxB) maxB = pb
                }
                horiz[y * bgW + x] = (0xFF shl 24) or (maxR shl 16) or (maxG shl 8) or maxB
            }
        }

        for (y in 0 until bgH) {
            for (x in 0 until bgW) {
                var maxR = 0; var maxG = 0; var maxB = 0
                val yStart = max(0, y - radius)
                val yEnd = min(bgH - 1, y + radius)
                for (ky in yStart..yEnd) {
                    val p = horiz[ky * bgW + x]
                    val pr = (p shr 16) and 0xFF
                    val pg = (p shr 8) and 0xFF
                    val pb = p and 0xFF
                    if (pr > maxR) maxR = pr
                    if (pg > maxG) maxG = pg
                    if (pb > maxB) maxB = pb
                }
                dilated[y * bgW + x] = (0xFF shl 24) or (maxR shl 16) or (maxG shl 8) or maxB
            }
        }

        val dilatedBmp = Bitmap.createBitmap(bgW, bgH, Bitmap.Config.ARGB_8888)
        dilatedBmp.setPixels(dilated, 0, bgW, 0, 0, bgW, bgH)
        val upscaled = Bitmap.createScaledBitmap(dilatedBmp, w, h, true)
        dilatedBmp.recycle()

        val result = IntArray(w * h)
        upscaled.getPixels(result, 0, w, 0, 0, w, h)
        upscaled.recycle()
        return result
    }

    private fun stretchChannel(value: Int, low: Int, high: Int): Int {
        if (value <= low) return 0
        if (value >= high) return 255
        return ((value - low) * 255) / (high - low)
    }

    @Throws(IOException::class)
    fun exportPagesAsImages(
        context: Context,
        pages: List<Bitmap>,
        outputFormat: OutputFormat,
        baseName: String
    ): List<ExportableFile> = AppLogger.traceOperation(
        tag = "DocScanner",
        operation = "exportScanPagesAsImages",
        details = "pages=${pages.size}, format=${outputFormat.displayName}",
        onSuccessDetails = { list -> "exported=${list.size} files" }
    ) {
        ToolkitExportHelper.clearExportsSubfolder(context, "scanner_imgs")
        val cleanBase = baseName.ifBlank { "ImageConv_Scan" }
        val results = mutableListOf<ExportableFile>()

        pages.forEachIndexed { idx, raw ->
            val file = ToolkitExportHelper.createTempExportFile(
                context = context,
                baseName = if (pages.size == 1) cleanBase else "${cleanBase}_page_${idx + 1}",
                extension = outputFormat.extension,
                cleanSubfolder = "scanner_imgs"
            )
            val bmp = ImageConverter.flattenTransparencyToWhite(raw)
            try {
                FileOutputStream(file).use { out ->
                    when (outputFormat) {
                        OutputFormat.PNG -> bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                        else -> bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
                    }
                    out.flush()
                }
                results += ExportableFile(
                    file = file,
                    fileName = file.name,
                    mimeType = outputFormat.mimeType,
                    isImage = true,
                    outputFormat = outputFormat,
                    width = bmp.width,
                    height = bmp.height,
                    sizeBytes = file.length()
                )
            } finally {
                if (bmp !== raw && !bmp.isRecycled) bmp.recycle()
            }
        }
        results
    }
}
