package com.example.tools.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.example.converter.ImageConverter
import com.example.data.ExportableFile
import com.example.data.ImageStorageRepository
import com.example.data.OutputFormat
import com.example.data.ToolkitExportHelper
import com.example.logging.AppLogger
import com.example.R
import com.example.tools.image.ImageToolkitEngine
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionURI
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDBorderStyleDictionary
import com.tom_roush.pdfbox.util.Matrix
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

enum class PdfPageSizeOption(val label: String) {
    FIT_IMAGE("Fit Image"),
    A4("A4"),
    LETTER("Letter")
}

enum class PageNumberPosition(val label: String) {
    BOTTOM_CENTER("Bottom Center"),
    BOTTOM_RIGHT("Bottom Right"),
    BOTTOM_LEFT("Bottom Left"),
    TOP_CENTER("Top Center"),
    TOP_RIGHT("Top Right")
}

enum class PageNumberFormat(val label: String) {
    NUMBER_ONLY("1"),
    NUMBER_OF_TOTAL("1 / N"),
    PAGE_X_OF_Y("Page 1 of N")
}

data class PdfMetadataInfo(
    val fileName: String,
    val fileSizeBytes: Long,
    val pageCount: Int,
    val pdfVersion: String,
    val isEncrypted: Boolean,
    val title: String,
    val author: String,
    val subject: String,
    val keywords: String,
    val creator: String,
    val producer: String,
    val creationDate: String,
    val modificationDate: String
)

enum class PdfWatermarkFont(
    val label: String,
    val category: String,
    val fontResId: Int? = null
) {
    SANS_BOLD("Bold Sans", "Classic", null),
    SANS_REGULAR("Clean Sans", "Classic", null),
    SERIF_BOLD("Classic Serif", "Serif", null),
    MONO_BOLD("Courier Mono", "Mono", null),
    MONTSERRAT("Montserrat", "Geometric", R.font.montserrat),
    PLUS_JAKARTA("Jakarta Sans", "Modern", R.font.plus_jakarta_sans),
    SPACE_GROTESK("Space Grotesk", "Display", R.font.space_grotesk),
    OSWALD("Oswald Stamp", "Stamp", R.font.oswald),
    BEBAS_NEUE("Bebas Caps", "Stamp", R.font.bebas_neue),
    PLAYFAIR("Playfair", "Editorial", R.font.playfair_display),
    CINZEL("Cinzel Engraved", "Editorial", R.font.cinzel),
    LORA("Lora Serif", "Serif", R.font.lora),
    PACIFICO("Pacifico Brush", "Script", R.font.pacifico),
    DANCING_SCRIPT("Dancing Script", "Script", R.font.dancing_script),
    CAVEAT("Caveat Marker", "Handwritten", R.font.caveat),
    JETBRAINS_MONO("JetBrains Mono", "Mono", R.font.jetbrains_mono)
}

enum class PdfWatermarkLayout(val label: String) {
    SINGLE("Single"),
    TILED("Tiled Grid")
}

enum class PdfWatermarkPageScope(val label: String) {
    ALL_PAGES("All Pages"),
    CURRENT_PAGE("Current Page"),
    CUSTOM_RANGE("Page Range")
}

data class DetectedPdfFontInfo(
    val cosKey: String,
    val rawName: String,
    val cleanName: String,
    val matchedFont: PdfWatermarkFont,
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val foundOnCurrentPage: Boolean = true
)

data class PdfLinkOverlaySpec(
    val id: String,
    val pageIndex: Int = 0,
    val url: String = "",
    val displayText: String = "",
    val normX: Float = 0.5f,
    val normY: Float = 0.5f,
    val hotspotNormW: Float = 0.30f,
    val hotspotNormH: Float = 0.055f,
    val fontSizePt: Float = 14f,
    val colorRgb: Triple<Int, Int, Int> = Triple(29, 78, 216),
    val underline: Boolean = true,
    val usePdfFont: Boolean = true,
    val detectedPdfFontRawName: String? = null,
    val customFont: PdfWatermarkFont = PdfWatermarkFont.SANS_REGULAR
)

data class PdfEditOverlaySpec(
    val pageIndex: Int = 0,
    val textContent: String = "",
    val textNormX: Float = 0.15f,
    val textNormY: Float = 0.25f,
    val textSizePt: Float = 18f,
    val textColorRgb: Triple<Int, Int, Int> = Triple(20, 40, 140),
    val addHighlight: Boolean = false,
    val highlightNormX: Float = 0.12f,
    val highlightNormY: Float = 0.35f,
    val highlightNormW: Float = 0.55f,
    val highlightNormH: Float = 0.05f,
    val signatureBitmap: Bitmap? = null,
    val sigNormX: Float = 0.55f,
    val sigNormY: Float = 0.78f,
    val sigNormWidth: Float = 0.32f,
    val watermarkText: String = "",
    val watermarkLogoBitmap: Bitmap? = null,
    val watermarkNormX: Float = 0.5f,
    val watermarkNormY: Float = 0.5f,
    val watermarkOpacity: Float = 0.24f,
    val watermarkRotationDeg: Float = 42f,
    val watermarkFontSizePt: Float = 42f,
    val watermarkLogoWidthFraction: Float = 0.28f,
    val watermarkColorRgb: Triple<Int, Int, Int> = Triple(37, 99, 235),
    val watermarkFont: PdfWatermarkFont = PdfWatermarkFont.SANS_BOLD,
    val watermarkLayout: PdfWatermarkLayout = PdfWatermarkLayout.SINGLE,
    val watermarkTileDensity: Int = 3,
    val watermarkBehindContent: Boolean = false,
    val watermarkPageScope: PdfWatermarkPageScope = PdfWatermarkPageScope.ALL_PAGES,
    val watermarkPageRangeText: String = "",
    val watermarkAllPages: Boolean = true,
    val links: List<PdfLinkOverlaySpec> = emptyList()
)

/**
 * Production PDF engine powered by PDFBox-Android and Android's native PdfRenderer.
 * Supports all 13 PDF operations reliably offline without modifying original files.
 */
object PdfToolkitEngine {

    @Volatile
    private var initialized = false

    fun ensureInit(context: Context) {
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    PDFBoxResourceLoader.init(context.applicationContext)
                    initialized = true
                    AppLogger.d("PdfTools", "PDFBoxResourceLoader initialized")
                }
            }
        }
    }

    fun getPageCount(file: File): Int {
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer -> renderer.pageCount }
        }
    }

    /**
     * Renders a single PDF page (0-based index) to an opaque white-backed ARGB_8888 Bitmap.
     */
    @Throws(IOException::class)
    fun renderPageBitmap(file: File, pageIndex: Int, targetWidthPx: Int = 900): Bitmap {
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                if (pageIndex !in 0 until renderer.pageCount) {
                    throw IOException("Page ${pageIndex + 1} is out of range.")
                }
                renderer.openPage(pageIndex).use { page ->
                    val scale = targetWidthPx.toFloat() / page.width.coerceAtLeast(1).toFloat()
                    val w = (page.width * scale).roundToInt().coerceIn(64, 3600)
                    val h = (page.height * scale).roundToInt().coerceIn(64, 4800)
                    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmap
                }
            }
        }
    }

    // 1. IMAGE TO PDF
    @Throws(IOException::class)
    fun imagesToPdf(
        context: Context,
        imageUris: List<Uri>,
        pageSizeOption: PdfPageSizeOption,
        marginPt: Float,
        customName: String,
        onProgress: (Float) -> Unit = {}
    ): ExportableFile = AppLogger.traceOperation(
        tag = "PdfTools",
        operation = "imagesToPdf",
        details = "images=${imageUris.size}, pageSize=${pageSizeOption.name}",
        onSuccessDetails = { out -> "size=${out.sizeBytes}B" }
    ) {
        ensureInit(context)
        require(imageUris.isNotEmpty()) { "Select at least one image." }
        var totalSourceBytes = 0L

        val outFile = ToolkitExportHelper.createTempExportFile(
            context = context,
            baseName = customName.ifBlank { "ImageConv_Document" },
            extension = "pdf",
            cleanSubfolder = "pdf_out"
        )

        PDDocument().use { document ->
            imageUris.forEachIndexed { idx, uri ->
                val (rawBitmap, srcSize) = ImageToolkitEngine.decodeFullBitmap(context, uri)
                totalSourceBytes += srcSize
                val bitmap = ImageConverter.flattenTransparencyToWhite(rawBitmap)
                if (bitmap !== rawBitmap && !rawBitmap.isRecycled) rawBitmap.recycle()

                try {
                    val pageRect = when (pageSizeOption) {
                        PdfPageSizeOption.FIT_IMAGE -> PDRectangle(bitmap.width.toFloat(), bitmap.height.toFloat())
                        PdfPageSizeOption.A4 -> PDRectangle.A4
                        PdfPageSizeOption.LETTER -> PDRectangle.LETTER
                    }
                    val page = PDPage(pageRect)
                    document.addPage(page)

                    val pdImage = JPEGFactory.createFromImage(document, bitmap, 0.90f)
                    val effectiveMargin = if (pageSizeOption == PdfPageSizeOption.FIT_IMAGE) 0f else marginPt
                    val availW = (pageRect.width - 2f * effectiveMargin).coerceAtLeast(10f)
                    val availH = (pageRect.height - 2f * effectiveMargin).coerceAtLeast(10f)
                    val scale = min(availW / bitmap.width.toFloat(), availH / bitmap.height.toFloat())
                    val drawW = bitmap.width * scale
                    val drawH = bitmap.height * scale
                    val drawX = (pageRect.width - drawW) / 2f
                    val drawY = (pageRect.height - drawH) / 2f

                    PDPageContentStream(document, page).use { cs ->
                        cs.drawImage(pdImage, drawX, drawY, drawW, drawH)
                    }
                } finally {
                    if (!bitmap.isRecycled) bitmap.recycle()
                }
                onProgress((idx + 1f) / imageUris.size.toFloat())
            }
            document.save(outFile)
        }

        ExportableFile(
            file = outFile,
            fileName = outFile.name,
            mimeType = "application/pdf",
            isImage = false,
            sizeBytes = outFile.length(),
            originalSizeBytes = totalSourceBytes
        )
    }

    /**
     * Convenience overload for Document Scanner: exports already-processed Bitmaps directly into a crisp multi-page PDF.
     */
    @Throws(IOException::class)
    fun bitmapsToPdf(
        context: Context,
        bitmaps: List<Bitmap>,
        customName: String,
        onProgress: (Float) -> Unit = {}
    ): ExportableFile = AppLogger.traceOperation(
        tag = "PdfTools",
        operation = "scanBitmapsToPdf",
        details = "pages=${bitmaps.size}",
        onSuccessDetails = { out -> "size=${out.sizeBytes}B" }
    ) {
        ensureInit(context)
        require(bitmaps.isNotEmpty()) { "No scanned pages to export." }

        val outFile = ToolkitExportHelper.createTempExportFile(
            context = context,
            baseName = customName.ifBlank { "ImageConv_Scan" },
            extension = "pdf",
            cleanSubfolder = "scanner_pdf"
        )

        PDDocument().use { document ->
            bitmaps.forEachIndexed { idx, raw ->
                val bmp = ImageConverter.flattenTransparencyToWhite(raw)
                try {
                    val pageRect = PDRectangle.A4
                    val page = PDPage(pageRect)
                    document.addPage(page)
                    val pdImage = JPEGFactory.createFromImage(document, bmp, 0.90f)
                    val margin = 16f
                    val availW = pageRect.width - 2f * margin
                    val availH = pageRect.height - 2f * margin
                    val scale = min(availW / bmp.width.toFloat(), availH / bmp.height.toFloat())
                    val drawW = bmp.width * scale
                    val drawH = bmp.height * scale
                    val drawX = (pageRect.width - drawW) / 2f
                    val drawY = (pageRect.height - drawH) / 2f
                    PDPageContentStream(document, page).use { cs ->
                        cs.drawImage(pdImage, drawX, drawY, drawW, drawH)
                    }
                } finally {
                    if (bmp !== raw && !bmp.isRecycled) bmp.recycle()
                }
                onProgress((idx + 1f) / bitmaps.size.toFloat())
            }
            document.save(outFile)
        }

        ExportableFile(
            file = outFile,
            fileName = outFile.name,
            mimeType = "application/pdf",
            isImage = false,
            sizeBytes = outFile.length()
        )
    }

    // 2. PDF TO IMAGE
    @Throws(IOException::class)
    fun pdfToImages(
        context: Context,
        pdfFile: File,
        pageIndices: List<Int>,
        outputFormat: OutputFormat,
        renderWidthPx: Int,
        baseName: String,
        onProgress: (Float) -> Unit = {}
    ): List<ExportableFile> = AppLogger.traceOperation(
        tag = "PdfTools",
        operation = "pdfToImages",
        details = "pages=${pageIndices.size}, format=${outputFormat.displayName}, width=${renderWidthPx}px",
        onSuccessDetails = { list -> "rendered=${list.size} images" }
    ) {
        ToolkitExportHelper.clearExportsSubfolder(context, "pdf_to_img")
        val results = mutableListOf<ExportableFile>()

        ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                val validIndices = pageIndices.filter { it in 0 until renderer.pageCount }
                if (validIndices.isEmpty()) throw IOException("No valid pages selected.")

                validIndices.forEachIndexed { pos, pageIdx ->
                    renderer.openPage(pageIdx).use { page ->
                        val scale = renderWidthPx.toFloat() / page.width.coerceAtLeast(1).toFloat()
                        val w = (page.width * scale).roundToInt().coerceIn(100, 3200)
                        val h = (page.height * scale).roundToInt().coerceIn(100, 4200)
                        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(Color.WHITE)
                        try {
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                            val outFile = ToolkitExportHelper.createTempExportFile(
                                context = context,
                                baseName = "${baseName}_page_${pageIdx + 1}",
                                extension = outputFormat.extension,
                                cleanSubfolder = "pdf_to_img"
                            )
                            FileOutputStream(outFile).use { out ->
                                ImageConverter.encodeBitmap(bitmap, outputFormat, 92, false, out)
                            }
                            results.add(
                                ExportableFile(
                                    file = outFile,
                                    fileName = outFile.name,
                                    mimeType = outputFormat.mimeType,
                                    isImage = true,
                                    outputFormat = outputFormat,
                                    width = w,
                                    height = h,
                                    sizeBytes = outFile.length()
                                )
                            )
                        } finally {
                            if (!bitmap.isRecycled) bitmap.recycle()
                        }
                    }
                    onProgress((pos + 1f) / validIndices.size.toFloat())
                }
            }
        }
        results
    }

    // 3. PDF COMPRESSOR
    @Throws(IOException::class)
    fun compressPdf(
        context: Context,
        pdfFile: File,
        jpegQuality: Float,
        targetWidthPx: Int,
        customName: String,
        onProgress: (Float) -> Unit = {}
    ): ExportableFile = AppLogger.traceOperation(
        tag = "PdfTools",
        operation = "compressPdf",
        details = "srcSize=${pdfFile.length()}B, quality=${(jpegQuality * 100).roundToInt()}%, width=${targetWidthPx}px",
        onSuccessDetails = { out -> "${out.originalSizeBytes}B -> ${out.sizeBytes}B" }
    ) {
        ensureInit(context)
        val origSize = pdfFile.length()
        val outFile = ToolkitExportHelper.createTempExportFile(
            context = context,
            baseName = customName.ifBlank { "compressed_document" },
            extension = "pdf",
            cleanSubfolder = "pdf_out"
        )

        ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                val count = renderer.pageCount
                PDDocument().use { outDoc ->
                    for (i in 0 until count) {
                        renderer.openPage(i).use { page ->
                            val pageW = page.width.toFloat()
                            val pageH = page.height.toFloat()
                            val scale = targetWidthPx.toFloat() / pageW.coerceAtLeast(1f)
                            val bmpW = (pageW * scale).roundToInt().coerceIn(200, 2400)
                            val bmpH = (pageH * scale).roundToInt().coerceIn(200, 3200)
                            val bmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(Color.WHITE)
                            try {
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                                val pdPage = PDPage(PDRectangle(pageW, pageH))
                                outDoc.addPage(pdPage)
                                val pdImg = JPEGFactory.createFromImage(outDoc, bmp, jpegQuality.coerceIn(0.25f, 0.92f))
                                PDPageContentStream(outDoc, pdPage).use { cs ->
                                    cs.drawImage(pdImg, 0f, 0f, pageW, pageH)
                                }
                            } finally {
                                if (!bmp.isRecycled) bmp.recycle()
                            }
                        }
                        onProgress((i + 1f) / count.coerceAtLeast(1).toFloat())
                    }
                    outDoc.save(outFile)
                }
            }
        }

        ExportableFile(
            file = outFile,
            fileName = outFile.name,
            mimeType = "application/pdf",
            isImage = false,
            sizeBytes = outFile.length(),
            originalSizeBytes = origSize
        )
    }

    // 4. MERGE PDF
    @Throws(IOException::class)
    fun mergePdfs(
        context: Context,
        pdfFiles: List<File>,
        customName: String
    ): ExportableFile = AppLogger.traceOperation(
        tag = "PdfTools",
        operation = "mergePdfs",
        details = "files=${pdfFiles.size}",
        onSuccessDetails = { out -> "mergedSize=${out.sizeBytes}B" }
    ) {
        ensureInit(context)
        require(pdfFiles.size >= 2) { "Select at least two PDF files to merge." }

        val outFile = ToolkitExportHelper.createTempExportFile(
            context = context,
            baseName = customName.ifBlank { "merged_document" },
            extension = "pdf",
            cleanSubfolder = "pdf_out"
        )
        val totalSrc = pdfFiles.sumOf { it.length() }

        val merger = PDFMergerUtility()
        merger.destinationFileName = outFile.absolutePath
        pdfFiles.forEach { merger.addSource(it) }
        merger.mergeDocuments(MemoryUsageSetting.setupTempFileOnly())

        ExportableFile(
            file = outFile,
            fileName = outFile.name,
            mimeType = "application/pdf",
            isImage = false,
            sizeBytes = outFile.length(),
            originalSizeBytes = totalSrc
        )
    }

    // 5. SPLIT PDF (Extract range OR split each page into separate PDFs)
    @Throws(IOException::class)
    fun splitPdf(
        context: Context,
        pdfFile: File,
        rangeExpression: String,
        splitEachPageSeparately: Boolean,
        baseName: String
    ): List<ExportableFile> = AppLogger.traceOperation(
        tag = "PdfTools",
        operation = "splitPdf",
        details = "separate=$splitEachPageSeparately, range='${rangeExpression.ifBlank { "all" }}'",
        onSuccessDetails = { list -> "outputs=${list.size}" }
    ) {
        ensureInit(context)
        ToolkitExportHelper.clearExportsSubfolder(context, "pdf_split")
        val outputs = mutableListOf<ExportableFile>()

        PDDocument.load(pdfFile).use { srcDoc ->
            val total = srcDoc.numberOfPages
            val indices = if (rangeExpression.isBlank()) {
                (0 until total).toList()
            } else {
                parsePageRange(rangeExpression, total)
            }
            if (indices.isEmpty()) throw IOException("No valid page numbers found for 1–$total.")

            if (splitEachPageSeparately) {
                indices.forEach { pageIdx ->
                    val outFile = ToolkitExportHelper.createTempExportFile(
                        context = context,
                        baseName = "${baseName}_page_${pageIdx + 1}",
                        extension = "pdf",
                        cleanSubfolder = "pdf_split"
                    )
                    PDDocument().use { singleDoc ->
                        singleDoc.importPage(srcDoc.getPage(pageIdx))
                        singleDoc.save(outFile)
                    }
                    outputs.add(
                        ExportableFile(
                            file = outFile,
                            fileName = outFile.name,
                            mimeType = "application/pdf",
                            isImage = false,
                            sizeBytes = outFile.length()
                        )
                    )
                }
            } else {
                val outFile = ToolkitExportHelper.createTempExportFile(
                    context = context,
                    baseName = "${baseName}_split",
                    extension = "pdf",
                    cleanSubfolder = "pdf_split"
                )
                PDDocument().use { extractedDoc ->
                    indices.forEach { pageIdx ->
                        extractedDoc.importPage(srcDoc.getPage(pageIdx))
                    }
                    extractedDoc.save(outFile)
                }
                outputs.add(
                    ExportableFile(
                        file = outFile,
                        fileName = outFile.name,
                        mimeType = "application/pdf",
                        isImage = false,
                        sizeBytes = outFile.length(),
                        originalSizeBytes = pdfFile.length()
                    )
                )
            }
        }
        outputs
    }

    // 6. ADD PAGES TO PDF (Insert images or pages from another PDF at chosen position)
    @Throws(IOException::class)
    fun addPagesToPdf(
        context: Context,
        basePdf: File,
        additionalPdf: File?,
        additionalImages: List<Uri>,
        insertAtOneBased: Int,
        customName: String
    ): ExportableFile = AppLogger.traceOperation(
        tag = "PdfTools",
        operation = "addPagesToPdf",
        details = "extraPdf=${additionalPdf != null}, extraImages=${additionalImages.size}, atPage=$insertAtOneBased",
        onSuccessDetails = { out -> "size=${out.sizeBytes}B" }
    ) {
        ensureInit(context)
        val outFile = ToolkitExportHelper.createTempExportFile(
            context = context,
            baseName = customName.ifBlank { "updated_document" },
            extension = "pdf",
            cleanSubfolder = "pdf_out"
        )

        PDDocument.load(basePdf).use { baseDoc ->
            val extraDoc = additionalPdf?.let { PDDocument.load(it) }
            try {
                val insertIndex = (insertAtOneBased - 1).coerceIn(0, baseDoc.numberOfPages)
                val newPages = mutableListOf<PDPage>()

                if (extraDoc != null) {
                    for (i in 0 until extraDoc.numberOfPages) {
                        newPages.add(baseDoc.importPage(extraDoc.getPage(i)))
                    }
                }

                additionalImages.forEach { uri ->
                    val (raw, _) = ImageToolkitEngine.decodeFullBitmap(context, uri)
                    val bmp = ImageConverter.flattenTransparencyToWhite(raw)
                    if (bmp !== raw && !raw.isRecycled) raw.recycle()
                    try {
                        val pageRect = PDRectangle.A4
                        val page = PDPage(pageRect)
                        val pdImg = JPEGFactory.createFromImage(baseDoc, bmp, 0.90f)
                        val margin = 24f
                        val scale = min(
                            (pageRect.width - 2f * margin) / bmp.width.toFloat(),
                            (pageRect.height - 2f * margin) / bmp.height.toFloat()
                        )
                        val dw = bmp.width * scale
                        val dh = bmp.height * scale
                        PDPageContentStream(baseDoc, page).use { cs ->
                            cs.drawImage(pdImg, (pageRect.width - dw) / 2f, (pageRect.height - dh) / 2f, dw, dh)
                        }
                        newPages.add(page)
                    } finally {
                        if (!bmp.isRecycled) bmp.recycle()
                    }
                }

                // Rebuild ordered document cleanly so page tree order matches exact insertion index
                PDDocument().use { finalDoc ->
                    val originalCount = baseDoc.numberOfPages - (extraDoc?.numberOfPages ?: 0)
                    val safeIdx = insertIndex.coerceIn(0, originalCount.coerceAtLeast(0))
                    for (i in 0 until safeIdx) {
                        finalDoc.importPage(baseDoc.getPage(i))
                    }
                    newPages.forEach { p -> finalDoc.addPage(p) }
                    for (i in safeIdx until originalCount) {
                        finalDoc.importPage(baseDoc.getPage(i))
                    }
                    finalDoc.save(outFile)
                }
            } finally {
                runCatching { extraDoc?.close() }
            }
        }

        ExportableFile(
            file = outFile,
            fileName = outFile.name,
            mimeType = "application/pdf",
            isImage = false,
            sizeBytes = outFile.length(),
            originalSizeBytes = basePdf.length()
        )
    }

    // 7. REMOVE PAGES
    @Throws(IOException::class)
    fun removePages(
        context: Context,
        pdfFile: File,
        pagesToRemoveZeroBased: Set<Int>,
        customName: String
    ): ExportableFile = AppLogger.traceOperation(
        tag = "PdfTools",
        operation = "removePages",
        details = "removing=${pagesToRemoveZeroBased.size} pages",
        onSuccessDetails = { out -> "size=${out.sizeBytes}B" }
    ) {
        ensureInit(context)
        val outFile = ToolkitExportHelper.createTempExportFile(
            context = context,
            baseName = customName.ifBlank { "trimmed_document" },
            extension = "pdf",
            cleanSubfolder = "pdf_out"
        )

        PDDocument.load(pdfFile).use { src ->
            val keep = (0 until src.numberOfPages).filter { it !in pagesToRemoveZeroBased }
            if (keep.isEmpty()) throw IOException("Cannot remove every page from the PDF.")
            PDDocument().use { dst ->
                keep.forEach { idx -> dst.importPage(src.getPage(idx)) }
                dst.save(outFile)
            }
        }

        ExportableFile(
            file = outFile,
            fileName = outFile.name,
            mimeType = "application/pdf",
            isImage = false,
            sizeBytes = outFile.length(),
            originalSizeBytes = pdfFile.length()
        )
    }

    // 8. REORDER PAGES
    @Throws(IOException::class)
    fun reorderPages(
        context: Context,
        pdfFile: File,
        newZeroBasedOrder: List<Int>,
        customName: String
    ): ExportableFile = AppLogger.traceOperation(
        tag = "PdfTools",
        operation = "reorderPages",
        details = "pages=${newZeroBasedOrder.size}",
        onSuccessDetails = { out -> "size=${out.sizeBytes}B" }
    ) {
        ensureInit(context)
        val outFile = ToolkitExportHelper.createTempExportFile(
            context = context,
            baseName = customName.ifBlank { "reordered_document" },
            extension = "pdf",
            cleanSubfolder = "pdf_out"
        )

        PDDocument.load(pdfFile).use { src ->
            PDDocument().use { dst ->
                newZeroBasedOrder.filter { it in 0 until src.numberOfPages }.forEach { idx ->
                    dst.importPage(src.getPage(idx))
                }
                dst.save(outFile)
            }
        }

        ExportableFile(
            file = outFile,
            fileName = outFile.name,
            mimeType = "application/pdf",
            isImage = false,
            sizeBytes = outFile.length(),
            originalSizeBytes = pdfFile.length()
        )
    }

    // 9. ROTATE PDF PAGES
    @Throws(IOException::class)
    fun rotatePdfPages(
        context: Context,
        pdfFile: File,
        targetPagesZeroBased: Set<Int>,
        rotationDegrees: Int,
        customName: String
    ): ExportableFile = AppLogger.traceOperation(
        tag = "PdfTools",
        operation = "rotatePdfPages",
        details = "degrees=$rotationDegrees, targetCount=${if (targetPagesZeroBased.isEmpty()) "all" else targetPagesZeroBased.size}",
        onSuccessDetails = { out -> "size=${out.sizeBytes}B" }
    ) {
        ensureInit(context)
        val outFile = ToolkitExportHelper.createTempExportFile(
            context = context,
            baseName = customName.ifBlank { "rotated_document" },
            extension = "pdf",
            cleanSubfolder = "pdf_out"
        )

        PDDocument.load(pdfFile).use { doc ->
            for (i in 0 until doc.numberOfPages) {
                if (targetPagesZeroBased.isEmpty() || i in targetPagesZeroBased) {
                    val page = doc.getPage(i)
                    page.rotation = (page.rotation + rotationDegrees) % 360
                }
            }
            doc.save(outFile)
        }

        ExportableFile(
            file = outFile,
            fileName = outFile.name,
            mimeType = "application/pdf",
            isImage = false,
            sizeBytes = outFile.length(),
            originalSizeBytes = pdfFile.length()
        )
    }

    // 10. PDF EDITOR (Text, Highlight Annotation, Signature Stamp, Watermark)
    @Throws(IOException::class)
    fun applyPdfEdits(
        context: Context,
        pdfFile: File,
        spec: PdfEditOverlaySpec,
        customName: String
    ): ExportableFile = AppLogger.traceOperation(
        tag = "PdfTools",
        operation = "applyPdfEdits",
        details = "page=${spec.pageIndex + 1}, text=${spec.textContent.isNotBlank()}, highlight=${spec.addHighlight}, sig=${spec.signatureBitmap != null}, watermark=${spec.watermarkText.isNotBlank()}",
        onSuccessDetails = { out -> "size=${out.sizeBytes}B" }
    ) {
        ensureInit(context)
        val outFile = ToolkitExportHelper.createTempExportFile(
            context = context,
            baseName = customName.ifBlank { "edited_document" },
            extension = "pdf",
            cleanSubfolder = "pdf_out"
        )

        PDDocument.load(pdfFile).use { doc ->
            val targetIdx = spec.pageIndex.coerceIn(0, (doc.numberOfPages - 1).coerceAtLeast(0))
            val targetPage = doc.getPage(targetIdx)
            val mediaBox = targetPage.mediaBox
            val pageW = mediaBox.width
            val pageH = mediaBox.height

            // Draw page-specific highlight, text, and signature
            PDPageContentStream(doc, targetPage, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                if (spec.addHighlight) {
                    val gs = PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = 0.35f }
                    cs.saveGraphicsState()
                    cs.setGraphicsStateParameters(gs)
                    cs.setNonStrokingColor(255, 224, 64)
                    val hx = spec.highlightNormX * pageW
                    val hw = spec.highlightNormW * pageW
                    val hh = spec.highlightNormH * pageH
                    val hy = pageH - (spec.highlightNormY * pageH) - hh
                    cs.addRect(hx, hy, hw, hh)
                    cs.fill()
                    cs.restoreGraphicsState()
                }

                if (spec.textContent.isNotBlank()) {
                    val cleanText = sanitizePdfAscii(spec.textContent)
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA_BOLD, spec.textSizePt.coerceIn(8f, 64f))
                    cs.setNonStrokingColor(
                        spec.textColorRgb.first.coerceIn(0, 255),
                        spec.textColorRgb.second.coerceIn(0, 255),
                        spec.textColorRgb.third.coerceIn(0, 255)
                    )
                    val tx = (spec.textNormX * pageW).coerceIn(12f, pageW - 24f)
                    val ty = (pageH - (spec.textNormY * pageH)).coerceIn(18f, pageH - 18f)
                    cs.newLineAtOffset(tx, ty)
                    cs.showText(cleanText)
                    cs.endText()
                }

                val sigBmp = spec.signatureBitmap
                if (sigBmp != null && !sigBmp.isRecycled) {
                    val pdSig = LosslessFactory.createFromImage(doc, sigBmp)
                    val drawW = (spec.sigNormWidth * pageW).coerceIn(48f, pageW * 0.7f)
                    val drawH = drawW * (sigBmp.height.toFloat() / sigBmp.width.coerceAtLeast(1).toFloat())
                    val sx = (spec.sigNormX * pageW).coerceIn(8f, (pageW - drawW - 8f).coerceAtLeast(8f))
                    val sy = (pageH - (spec.sigNormY * pageH) - drawH).coerceIn(8f, (pageH - drawH - 8f).coerceAtLeast(8f))
                    cs.drawImage(pdSig, sx, sy, drawW, drawH)
                }
            }

            // Cache embedded TTF fonts per document save so multiple links/watermarks reuse one stream
            val fontCache = mutableMapOf<PdfWatermarkFont, PDFont>()

            // Clickable PDF Hyperlinks (visible label OR invisible hotspot area + PDAnnotationLink)
            if (spec.links.isNotEmpty() && doc.numberOfPages > 0) {
                val detectedInDoc = inspectFontsFromDocument(doc, targetIdx)
                spec.links
                    .filter { normalizeLinkUri(it.url).isNotEmpty() }
                    .groupBy { it.pageIndex.coerceIn(0, doc.numberOfPages - 1) }
                    .forEach { (pgIdx, pageLinks) ->
                        val pg = doc.getPage(pgIdx)
                        val box = pg.cropBox ?: pg.mediaBox
                        val pgW = box.width.coerceAtLeast(1f)
                        val pgH = box.height.coerceAtLeast(1f)
                        val fontScale = (min(pgW, pgH) / 595f).coerceIn(0.65f, 2.0f)

                        PDPageContentStream(doc, pg, PDPageContentStream.AppendMode.APPEND, true, true).use { linkCs ->
                            pageLinks.forEach { link ->
                                val uriString = normalizeLinkUri(link.url)
                                val cx = box.lowerLeftX + link.normX.coerceIn(0.05f, 0.95f) * pgW
                                val cy = box.lowerLeftY + (1f - link.normY.coerceIn(0.05f, 0.95f)) * pgH
                                val visibleLabel = link.displayText.trim()

                                val annotRect: PDRectangle
                                if (visibleLabel.isNotEmpty()) {
                                    val fontSize = (link.fontSizePt * fontScale).coerceIn(8f, 72f)
                                    val (linkFont, drawableLabel) = resolveLinkPdfFont(
                                        context = context,
                                        doc = doc,
                                        page = pg,
                                        link = link,
                                        detectedInDoc = detectedInDoc,
                                        rawText = visibleLabel,
                                        fontCache = fontCache
                                    )
                                    val finalText = drawableLabel.ifEmpty { visibleLabel }
                                    val textWidth = runCatching {
                                        linkFont.getStringWidth(finalText) / 1000f * fontSize
                                    }.getOrDefault(finalText.length * fontSize * 0.52f).coerceAtLeast(18f)
                                    val textHeight = fontSize * 0.74f

                                    val textLeft = (cx - textWidth * 0.5f).coerceIn(
                                        box.lowerLeftX + 6f,
                                        (box.lowerLeftX + pgW - textWidth - 6f).coerceAtLeast(box.lowerLeftX + 6f)
                                    )
                                    val textBaseline = (cy - textHeight * 0.42f).coerceIn(
                                        box.lowerLeftY + 10f,
                                        (box.lowerLeftY + pgH - fontSize - 6f).coerceAtLeast(box.lowerLeftY + 10f)
                                    )

                                    val lr = link.colorRgb.first.coerceIn(0, 255)
                                    val lg = link.colorRgb.second.coerceIn(0, 255)
                                    val lb = link.colorRgb.third.coerceIn(0, 255)
                                    linkCs.setNonStrokingColor(lr, lg, lb)
                                    linkCs.setStrokingColor(lr, lg, lb)

                                    linkCs.beginText()
                                    linkCs.setFont(linkFont, fontSize)
                                    linkCs.newLineAtOffset(textLeft, textBaseline)
                                    linkCs.showText(finalText)
                                    linkCs.endText()

                                    if (link.underline) {
                                        val underlineY = textBaseline - (fontSize * 0.14f).coerceAtLeast(1.2f)
                                        linkCs.setLineWidth((fontSize * 0.065f).coerceIn(0.75f, 2.5f))
                                        linkCs.moveTo(textLeft, underlineY)
                                        linkCs.lineTo(textLeft + textWidth, underlineY)
                                        linkCs.stroke()
                                    }

                                    val padX = 6f
                                    val padY = (fontSize * 0.32f).coerceAtLeast(4f)
                                    annotRect = PDRectangle(
                                        (textLeft - padX).coerceAtLeast(box.lowerLeftX),
                                        (textBaseline - padY).coerceAtLeast(box.lowerLeftY),
                                        (textWidth + padX * 2f).coerceAtMost(pgW),
                                        (fontSize + padY * 1.4f).coerceAtLeast(18f)
                                    )
                                } else {
                                    val boxW = (link.hotspotNormW.coerceIn(0.08f, 0.90f) * pgW).coerceAtLeast(24f)
                                    val boxH = (link.hotspotNormH.coerceIn(0.03f, 0.35f) * pgH).coerceAtLeast(18f)
                                    val left = (cx - boxW * 0.5f).coerceIn(
                                        box.lowerLeftX,
                                        (box.lowerLeftX + pgW - boxW).coerceAtLeast(box.lowerLeftX)
                                    )
                                    val bottom = (cy - boxH * 0.5f).coerceIn(
                                        box.lowerLeftY,
                                        (box.lowerLeftY + pgH - boxH).coerceAtLeast(box.lowerLeftY)
                                    )
                                    annotRect = PDRectangle(left, bottom, boxW, boxH)
                                }

                                val annotation = PDAnnotationLink().apply {
                                    rectangle = annotRect
                                    action = PDActionURI().apply { uri = uriString }
                                    borderStyle = PDBorderStyleDictionary().apply { width = 0f }
                                }
                                pg.annotations.add(annotation)
                            }
                        }
                    }
            }

            // Optional Watermark (Text, Logo, or Both) with full positioning, rotation, color, opacity & tiling
            val hasWmText = spec.watermarkText.isNotBlank()
            val wmLogoBmp = spec.watermarkLogoBitmap?.takeIf { !it.isRecycled }
            if (hasWmText || wmLogoBmp != null) {
                val targetPages: List<Int> = when (spec.watermarkPageScope) {
                    PdfWatermarkPageScope.ALL_PAGES -> {
                        if (spec.watermarkAllPages) (0 until doc.numberOfPages).toList() else listOf(targetIdx)
                    }
                    PdfWatermarkPageScope.CURRENT_PAGE -> listOf(targetIdx)
                    PdfWatermarkPageScope.CUSTOM_RANGE -> {
                        val parsed = parsePageRange(spec.watermarkPageRangeText, doc.numberOfPages)
                        if (parsed.isEmpty()) {
                            throw IOException("Enter a valid page range (e.g. 1-${doc.numberOfPages}) for the watermark.")
                        }
                        parsed
                    }
                }

                val pdLogo = wmLogoBmp?.let { srcLogo ->
                    val maxEdge = maxOf(srcLogo.width, srcLogo.height)
                    if (maxEdge > 1024) {
                        val s = 1024f / maxEdge.toFloat()
                        val scaled = Bitmap.createScaledBitmap(
                            srcLogo,
                            (srcLogo.width * s).roundToInt().coerceAtLeast(1),
                            (srcLogo.height * s).roundToInt().coerceAtLeast(1),
                            true
                        )
                        try {
                            LosslessFactory.createFromImage(doc, scaled)
                        } finally {
                            if (scaled !== srcLogo && !scaled.isRecycled) scaled.recycle()
                        }
                    } else {
                        LosslessFactory.createFromImage(doc, srcLogo)
                    }
                }
                val loadedFontPair = if (hasWmText) {
                    resolveWatermarkPdfFont(context, doc, spec.watermarkFont, spec.watermarkText, fontCache)
                } else {
                    PDType1Font.HELVETICA_BOLD to ""
                }
                val wmFont: PDFont = loadedFontPair.first
                val drawableWmText: String = loadedFontPair.second
                val wmOpacity = spec.watermarkOpacity.coerceIn(0.05f, 1.0f)
                val wmRed = spec.watermarkColorRgb.first.coerceIn(0, 255)
                val wmGreen = spec.watermarkColorRgb.second.coerceIn(0, 255)
                val wmBlue = spec.watermarkColorRgb.third.coerceIn(0, 255)
                val rad = Math.toRadians(spec.watermarkRotationDeg.toDouble())
                val cosR = kotlin.math.cos(rad).toFloat()
                val sinR = kotlin.math.sin(rad).toFloat()
                val appendMode = if (spec.watermarkBehindContent) {
                    PDPageContentStream.AppendMode.PREPEND
                } else {
                    PDPageContentStream.AppendMode.APPEND
                }

                targetPages.forEach { idx ->
                    val pg = doc.getPage(idx)
                    val box = pg.cropBox ?: pg.mediaBox
                    val pageWidth = box.width.coerceAtLeast(1f)
                    val pageHeight = box.height.coerceAtLeast(1f)
                    val fontScale = (min(pageWidth, pageHeight) / 595f).coerceIn(0.55f, 2.2f)
                    val effectiveFontSize = (spec.watermarkFontSizePt * fontScale).coerceIn(8f, 180f)

                    val logoDrawW: Float
                    val logoDrawH: Float
                    if (pdLogo != null) {
                        val baseFrac = spec.watermarkLogoWidthFraction.coerceIn(0.06f, 0.85f)
                        val scaledFrac = if (spec.watermarkLayout == PdfWatermarkLayout.TILED) {
                            (baseFrac * 0.58f).coerceAtLeast(0.08f)
                        } else {
                            baseFrac
                        }
                        logoDrawW = pageWidth * scaledFrac
                        val aspect = wmLogoBmp.height.toFloat() / wmLogoBmp.width.coerceAtLeast(1).toFloat()
                        logoDrawH = (logoDrawW * aspect).coerceAtMost(pageHeight * 0.78f)
                    } else {
                        logoDrawW = 0f
                        logoDrawH = 0f
                    }

                    val centers: List<Pair<Float, Float>> = if (spec.watermarkLayout == PdfWatermarkLayout.TILED) {
                        val count = spec.watermarkTileDensity.coerceIn(2, 5)
                        buildList {
                            for (row in 0 until count) {
                                val ny = (row + 0.5f) / count.toFloat()
                                for (col in 0 until count) {
                                    val nx = (col + 0.5f) / count.toFloat()
                                    add(
                                        (box.lowerLeftX + nx * pageWidth) to
                                            (box.lowerLeftY + (1f - ny) * pageHeight)
                                    )
                                }
                            }
                        }
                    } else {
                        val nx = spec.watermarkNormX.coerceIn(0.04f, 0.96f)
                        val ny = spec.watermarkNormY.coerceIn(0.04f, 0.96f)
                        listOf(
                            (box.lowerLeftX + nx * pageWidth) to
                                (box.lowerLeftY + (1f - ny) * pageHeight)
                        )
                    }

                    PDPageContentStream(doc, pg, appendMode, true, true).use { cs ->
                        val gs = PDExtendedGraphicsState().apply {
                            nonStrokingAlphaConstant = wmOpacity
                        }
                        cs.saveGraphicsState()
                        cs.setGraphicsStateParameters(gs)
                        cs.setNonStrokingColor(wmRed, wmGreen, wmBlue)

                        val tileTextSize = if (spec.watermarkLayout == PdfWatermarkLayout.TILED) {
                            (effectiveFontSize * 0.62f).coerceIn(8f, 110f)
                        } else {
                            effectiveFontSize
                        }
                        val tileTextWidth = if (hasWmText && drawableWmText.isNotEmpty()) {
                            runCatching { wmFont.getStringWidth(drawableWmText) / 1000f * tileTextSize }
                                .getOrDefault(drawableWmText.length * tileTextSize * 0.55f)
                        } else {
                            0f
                        }
                        val tileTextHeight = tileTextSize * 0.72f
                        val gap = if (pdLogo != null && hasWmText && drawableWmText.isNotEmpty()) {
                            (tileTextSize * 0.45f).coerceIn(6f, 22f)
                        } else {
                            0f
                        }

                        centers.forEach { (cx, cy) ->
                            // Local Y-up offsets so combined Logo + Text stay locked together at any angle
                            val logoLocalY = if (hasWmText && drawableWmText.isNotEmpty()) (gap + tileTextHeight) * 0.5f else 0f
                            val textLocalY = if (pdLogo != null) -(gap + logoDrawH) * 0.5f else 0f

                            if (pdLogo != null && logoDrawW > 0f && logoDrawH > 0f) {
                                val logoCx = cx - logoLocalY * sinR
                                val logoCy = cy + logoLocalY * cosR
                                val halfW = logoDrawW * 0.5f
                                val halfH = logoDrawH * 0.5f
                                val imgTx = logoCx - halfW * cosR + halfH * sinR
                                val imgTy = logoCy - halfW * sinR - halfH * cosR
                                cs.saveGraphicsState()
                                cs.transform(Matrix.getRotateInstance(rad, imgTx, imgTy))
                                cs.drawImage(pdLogo, 0f, 0f, logoDrawW, logoDrawH)
                                cs.restoreGraphicsState()
                            }

                            if (hasWmText && drawableWmText.isNotEmpty()) {
                                val textCx = cx - textLocalY * sinR
                                val textCy = cy + textLocalY * cosR
                                val halfW = tileTextWidth * 0.5f
                                val halfH = tileTextHeight * 0.5f
                                val txtTx = textCx - halfW * cosR + halfH * sinR
                                val txtTy = textCy - halfW * sinR - halfH * cosR
                                cs.beginText()
                                cs.setFont(wmFont, tileTextSize)
                                cs.setTextMatrix(Matrix.getRotateInstance(rad, txtTx, txtTy))
                                cs.showText(drawableWmText)
                                cs.endText()
                            }
                        }

                        cs.restoreGraphicsState()
                    }
                }
            }

            doc.save(outFile)
        }

        ExportableFile(
            file = outFile,
            fileName = outFile.name,
            mimeType = "application/pdf",
            isImage = false,
            sizeBytes = outFile.length(),
            originalSizeBytes = pdfFile.length()
        )
    }

    // 11. PDF METADATA VIEWER
    @Throws(IOException::class)
    fun readPdfMetadata(context: Context, pdfFile: File, displayName: String): PdfMetadataInfo =
        AppLogger.traceOperation(
            tag = "PdfTools",
            operation = "readPdfMetadata",
            details = "size=${pdfFile.length()}B",
            onSuccessDetails = { meta -> "pages=${meta.pageCount}, pdfVersion=${meta.pdfVersion}, encrypted=${meta.isEncrypted}" }
        ) {
            ensureInit(context)
            val df = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
            PDDocument.load(pdfFile).use { doc ->
                val info = doc.documentInformation
                PdfMetadataInfo(
                    fileName = displayName,
                    fileSizeBytes = pdfFile.length(),
                    pageCount = doc.numberOfPages,
                    pdfVersion = doc.version.toString(),
                    isEncrypted = doc.isEncrypted,
                    title = info?.title.orEmpty().ifBlank { "—" },
                    author = info?.author.orEmpty().ifBlank { "—" },
                    subject = info?.subject.orEmpty().ifBlank { "—" },
                    keywords = info?.keywords.orEmpty().ifBlank { "—" },
                    creator = info?.creator.orEmpty().ifBlank { "—" },
                    producer = info?.producer.orEmpty().ifBlank { "—" },
                    creationDate = info?.creationDate?.time?.let { df.format(it) } ?: "—",
                    modificationDate = info?.modificationDate?.time?.let { df.format(it) } ?: "—"
                )
            }
        }

    // 12. PAGE NUMBERING
    @Throws(IOException::class)
    fun addPageNumbers(
        context: Context,
        pdfFile: File,
        position: PageNumberPosition,
        format: PageNumberFormat,
        fontSize: Float,
        customName: String
    ): ExportableFile = AppLogger.traceOperation(
        tag = "PdfTools",
        operation = "addPageNumbers",
        details = "pos=${position.name}, format=${format.name}",
        onSuccessDetails = { out -> "size=${out.sizeBytes}B" }
    ) {
        ensureInit(context)
        val outFile = ToolkitExportHelper.createTempExportFile(
            context = context,
            baseName = customName.ifBlank { "numbered_document" },
            extension = "pdf",
            cleanSubfolder = "pdf_out"
        )

        PDDocument.load(pdfFile).use { doc ->
            val total = doc.numberOfPages
            val font = PDType1Font.HELVETICA
            val safeFontSize = fontSize.coerceIn(8f, 24f)

            for (i in 0 until total) {
                val page = doc.getPage(i)
                val box = page.mediaBox
                val label = when (format) {
                    PageNumberFormat.NUMBER_ONLY -> "${i + 1}"
                    PageNumberFormat.NUMBER_OF_TOTAL -> "${i + 1} / $total"
                    PageNumberFormat.PAGE_X_OF_Y -> "Page ${i + 1} of $total"
                }
                val textWidth = font.getStringWidth(label) / 1000f * safeFontSize
                val margin = 28f
                val x = when (position) {
                    PageNumberPosition.BOTTOM_LEFT -> margin
                    PageNumberPosition.BOTTOM_CENTER, PageNumberPosition.TOP_CENTER -> (box.width - textWidth) / 2f
                    PageNumberPosition.BOTTOM_RIGHT, PageNumberPosition.TOP_RIGHT -> box.width - textWidth - margin
                }
                val y = when (position) {
                    PageNumberPosition.TOP_CENTER, PageNumberPosition.TOP_RIGHT -> box.height - margin
                    else -> margin
                }

                PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    cs.beginText()
                    cs.setFont(font, safeFontSize)
                    cs.setNonStrokingColor(45, 45, 55)
                    cs.newLineAtOffset(x, y)
                    cs.showText(label)
                    cs.endText()
                }
            }
            doc.save(outFile)
        }

        ExportableFile(
            file = outFile,
            fileName = outFile.name,
            mimeType = "application/pdf",
            isImage = false,
            sizeBytes = outFile.length(),
            originalSizeBytes = pdfFile.length()
        )
    }

    // 13. PDF PASSWORD PROTECTION
    @Throws(IOException::class)
    fun protectPdfWithPassword(
        context: Context,
        pdfFile: File,
        userPassword: String,
        ownerPassword: String,
        allowPrinting: Boolean,
        allowCopying: Boolean,
        customName: String
    ): ExportableFile = AppLogger.traceOperation(
        tag = "PdfTools",
        operation = "protectPdfWithPassword",
        details = "print=$allowPrinting, copy=$allowCopying, ownerPassSet=${ownerPassword.isNotBlank()}",
        onSuccessDetails = { out -> "size=${out.sizeBytes}B" }
    ) {
        ensureInit(context)
        require(userPassword.isNotBlank()) { "Please enter a password." }
        val outFile = ToolkitExportHelper.createTempExportFile(
            context = context,
            baseName = customName.ifBlank { "protected_document" },
            extension = "pdf",
            cleanSubfolder = "pdf_out"
        )

        PDDocument.load(pdfFile).use { doc ->
            val ap = AccessPermission().apply {
                setCanPrint(allowPrinting)
                setCanExtractContent(allowCopying)
                setCanModify(false)
            }
            val effectiveOwner = ownerPassword.ifBlank { userPassword }
            val policy = StandardProtectionPolicy(effectiveOwner, userPassword, ap).apply {
                encryptionKeyLength = 128
            }
            doc.protect(policy)
            doc.save(outFile)
        }

        ExportableFile(
            file = outFile,
            fileName = outFile.name,
            mimeType = "application/pdf",
            isImage = false,
            sizeBytes = outFile.length(),
            originalSizeBytes = pdfFile.length()
        )
    }

    /**
     * Parses a human-friendly 1-based page range string (e.g., "1-3, 5, 8-10") into 0-based page indices.
     */
    fun parsePageRange(expression: String, totalPages: Int): List<Int> {
        val result = mutableListOf<Int>()
        val parts = expression.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
        for (part in parts) {
            if ('-' in part) {
                val bounds = part.split('-').map { it.trim().toIntOrNull() }
                val start = bounds.getOrNull(0) ?: continue
                val end = bounds.getOrNull(1) ?: continue
                val step = if (start <= end) 1 else -1
                var p = start
                while (true) {
                    if (p in 1..totalPages) result.add(p - 1)
                    if (p == end) break
                    p += step
                }
            } else {
                val num = part.toIntOrNull() ?: continue
                if (num in 1..totalPages) result.add(num - 1)
            }
        }
        return result.distinct()
    }

    /**
     * Inspects all embedded and standard fonts declared in the imported PDF (prioritizing [pageIndex],
     * then scanning other pages so cover pages still reveal the document's body typography).
     */
    fun inspectPdfFonts(
        context: Context,
        pdfFile: File,
        pageIndex: Int = 0
    ): List<DetectedPdfFontInfo> {
        ensureInit(context)
        return runCatching {
            PDDocument.load(pdfFile).use { doc ->
                inspectFontsFromDocument(doc, pageIndex)
            }
        }.getOrDefault(emptyList())
    }

    private fun inspectFontsFromDocument(
        doc: PDDocument,
        priorityPageIndex: Int
    ): List<DetectedPdfFontInfo> {
        if (doc.numberOfPages <= 0) return emptyList()
        val safeIdx = priorityPageIndex.coerceIn(0, doc.numberOfPages - 1)
        val orderedPages = buildList {
            add(safeIdx)
            val limit = min(doc.numberOfPages, 12)
            for (i in 0 until limit) {
                if (i != safeIdx) add(i)
            }
        }
        val seenByCleanName = LinkedHashMap<String, DetectedPdfFontInfo>()
        for (pgIdx in orderedPages) {
            val res = doc.getPage(pgIdx).resources ?: continue
            val fontNames = res.fontNames ?: continue
            for (cosName in fontNames) {
                val font = runCatching { res.getFont(cosName) }.getOrNull() ?: continue
                val raw = font.name.orEmpty().trim()
                if (raw.isEmpty()) continue
                val stripped = raw.replace(Regex("^[A-Z]{6}\\+"), "")
                val clean = formatHumanFontName(stripped)
                val descriptor = runCatching { font.fontDescriptor }.getOrNull()
                val isBold = stripped.contains("Bold", ignoreCase = true) ||
                    stripped.contains("Black", ignoreCase = true) ||
                    stripped.contains("Heavy", ignoreCase = true) ||
                    (descriptor?.fontWeight ?: 400f) >= 600f
                val isItalic = stripped.contains("Italic", ignoreCase = true) ||
                    stripped.contains("Oblique", ignoreCase = true) ||
                    (descriptor?.isItalic == true)
                val isSerif = descriptor?.isSerif == true
                val isFixedPitch = descriptor?.isFixedPitch == true
                val matched = mapPdfFontToWatermarkFont(stripped, isSerif, isFixedPitch, isBold)

                val info = DetectedPdfFontInfo(
                    cosKey = cosName.name,
                    rawName = raw,
                    cleanName = clean,
                    matchedFont = matched,
                    isBold = isBold,
                    isItalic = isItalic,
                    foundOnCurrentPage = pgIdx == safeIdx
                )
                val existing = seenByCleanName[clean]
                if (existing == null || (!existing.foundOnCurrentPage && info.foundOnCurrentPage)) {
                    seenByCleanName[clean] = info
                }
            }
        }
        return seenByCleanName.values.toList()
    }

    private fun formatHumanFontName(strippedName: String): String {
        return strippedName
            .replace("PSMT", "")
            .replace("MT", "")
            .replace("-", " ")
            .replace("_", " ")
            .replace(Regex("([a-z])([A-Z])"), "$1 $2")
            .replace(Regex("\\s+"), " ")
            .trim()
            .ifBlank { strippedName }
    }

    private fun mapPdfFontToWatermarkFont(
        name: String,
        isSerif: Boolean,
        isFixedPitch: Boolean,
        isBold: Boolean
    ): PdfWatermarkFont {
        val lower = name.lowercase(Locale.ROOT)
        return when {
            "montserrat" in lower -> PdfWatermarkFont.MONTSERRAT
            "jakarta" in lower -> PdfWatermarkFont.PLUS_JAKARTA
            "spacegrotesk" in lower || "space grotesk" in lower -> PdfWatermarkFont.SPACE_GROTESK
            "oswald" in lower -> PdfWatermarkFont.OSWALD
            "bebas" in lower -> PdfWatermarkFont.BEBAS_NEUE
            "playfair" in lower -> PdfWatermarkFont.PLAYFAIR
            "cinzel" in lower -> PdfWatermarkFont.CINZEL
            "lora" in lower -> PdfWatermarkFont.LORA
            "pacifico" in lower -> PdfWatermarkFont.PACIFICO
            "dancing" in lower -> PdfWatermarkFont.DANCING_SCRIPT
            "caveat" in lower -> PdfWatermarkFont.CAVEAT
            "jetbrains" in lower -> PdfWatermarkFont.JETBRAINS_MONO
            isFixedPitch || "courier" in lower || "mono" in lower || "consolas" in lower -> {
                if ("jetbrains" in lower || "fira" in lower) PdfWatermarkFont.JETBRAINS_MONO else PdfWatermarkFont.MONO_BOLD
            }
            isSerif || "times" in lower || "georgia" in lower || "garamond" in lower || "cambria" in lower -> {
                if (isBold) PdfWatermarkFont.SERIF_BOLD else PdfWatermarkFont.LORA
            }
            else -> if (isBold) PdfWatermarkFont.SANS_BOLD else PdfWatermarkFont.SANS_REGULAR
        }
    }

    private fun resolveLinkPdfFont(
        context: Context,
        doc: PDDocument,
        page: PDPage,
        link: PdfLinkOverlaySpec,
        detectedInDoc: List<DetectedPdfFontInfo>,
        rawText: String,
        fontCache: MutableMap<PdfWatermarkFont, PDFont>
    ): Pair<PDFont, String> {
        if (!link.usePdfFont) {
            return resolveWatermarkPdfFont(context, doc, link.customFont, rawText, fontCache)
        }
        val cleanText = rawText.replace('\n', ' ').replace('\r', ' ').trim()
        val targetInfo = detectedInDoc.firstOrNull { it.rawName == link.detectedPdfFontRawName }
            ?: detectedInDoc.firstOrNull()

        if (targetInfo != null) {
            val resFontNames = page.resources?.fontNames
            val pageFont = resFontNames?.firstNotNullOfOrNull { cos ->
                val candidate = runCatching { page.resources.getFont(cos) }.getOrNull()
                if (candidate != null && candidate.name == targetInfo.rawName) candidate else null
            }
            val isSubsetted = targetInfo.rawName.matches(Regex("^[A-Z]{6}\\+.*"))
            if (pageFont != null && !isSubsetted) {
                val canMeasure = runCatching { pageFont.getStringWidth(cleanText) }.isSuccess
                if (canMeasure) {
                    return pageFont to cleanText
                }
            }
            return resolveWatermarkPdfFont(context, doc, targetInfo.matchedFont, rawText, fontCache)
        }
        return resolveWatermarkPdfFont(context, doc, link.customFont, rawText, fontCache)
    }

    fun normalizeLinkUri(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return ""
        val lower = trimmed.lowercase(Locale.ROOT)
        return when {
            lower.startsWith("http://") ||
                lower.startsWith("https://") ||
                lower.startsWith("mailto:") ||
                lower.startsWith("tel:") -> trimmed
            "@" in trimmed && " " !in trimmed && "/" !in trimmed -> "mailto:$trimmed"
            else -> "https://$trimmed"
        }
    }

    private fun resolveWatermarkPdfFont(
        context: Context,
        doc: PDDocument,
        fontChoice: PdfWatermarkFont,
        rawText: String,
        fontCache: MutableMap<PdfWatermarkFont, PDFont>
    ): Pair<PDFont, String> {
        val cleanText = rawText.replace('\n', ' ').replace('\r', ' ').trim()
        val asciiFallback = sanitizePdfAscii(rawText)
        val resId = fontChoice.fontResId
        if (resId != null) {
            val loaded = fontCache.getOrPut(fontChoice) {
                runCatching {
                    context.resources.openRawResource(resId).use { stream ->
                        PDType0Font.load(doc, stream)
                    }
                }.getOrNull() ?: resolveFallbackType1Font(fontChoice)
            }
            if (loaded is PDType0Font) {
                if (cleanText.isEmpty()) return loaded to ""
                if (runCatching { loaded.getStringWidth(cleanText) }.isSuccess) {
                    return loaded to cleanText
                }
                if (asciiFallback.isNotEmpty() && runCatching { loaded.getStringWidth(asciiFallback) }.isSuccess) {
                    return loaded to asciiFallback
                }
            }
        }
        return resolveFallbackType1Font(fontChoice) to asciiFallback
    }

    private fun resolveFallbackType1Font(fontChoice: PdfWatermarkFont): PDFont {
        return when (fontChoice) {
            PdfWatermarkFont.SANS_REGULAR, PdfWatermarkFont.PLUS_JAKARTA -> PDType1Font.HELVETICA
            PdfWatermarkFont.SERIF_BOLD, PdfWatermarkFont.PLAYFAIR, PdfWatermarkFont.CINZEL -> PDType1Font.TIMES_BOLD
            PdfWatermarkFont.LORA -> PDType1Font.TIMES_ROMAN
            PdfWatermarkFont.MONO_BOLD, PdfWatermarkFont.JETBRAINS_MONO -> PDType1Font.COURIER_BOLD
            PdfWatermarkFont.PACIFICO, PdfWatermarkFont.CAVEAT -> PDType1Font.HELVETICA_OBLIQUE
            PdfWatermarkFont.DANCING_SCRIPT -> PDType1Font.TIMES_ITALIC
            else -> PDType1Font.HELVETICA_BOLD
        }
    }

    private fun sanitizePdfAscii(input: String): String {
        return input.replace('\n', ' ').map { ch ->
            if (ch.code in 32..126) ch else ' '
        }.joinToString("").trim()
    }
}
