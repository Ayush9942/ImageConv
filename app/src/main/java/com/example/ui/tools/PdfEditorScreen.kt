package com.example.ui.tools

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import com.example.data.ExportableFile
import com.example.data.ImageStorageRepository
import com.example.data.ToolkitExportHelper
import com.example.tools.pdf.DetectedPdfFontInfo
import com.example.tools.pdf.PdfEditOverlaySpec
import com.example.tools.pdf.PdfLinkOverlaySpec
import com.example.tools.pdf.PdfToolkitEngine
import com.example.tools.pdf.PdfWatermarkLayout
import com.example.tools.pdf.PdfWatermarkPageScope
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.ProcessingBanner
import com.example.ui.components.ToolScaffold
import com.example.ui.components.ToolSectionCard
import com.example.ui.components.UnifiedExportCard
import com.example.ui.glass.GlassTone
import com.example.ui.glass.LiquidGlassButton
import com.example.ui.glass.LiquidGlassCard
import com.example.ui.glass.LiquidGlassChip
import com.example.ui.glass.LiquidGlassFloatingBar
import com.example.ui.glass.LiquidGlassIconButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

private enum class PdfEditTab(val label: String) {
    TEXT("Text"),
    LINKS("Link"),
    SIGN("Sign"),
    WATERMARK("Watermark")
}

/**
 * Interactive Liquid Glass PDF Editor screen:
 * Floating glass editing mode bar, glass page navigation capsule refracting the live PDF page,
 * text overlays (tap preview to position), highlight annotations, hand-drawn signatures,
 * and single/all-page watermarks.
 */
@Composable
fun PdfEditorScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var pdfFile by remember { mutableStateOf<File?>(null) }
    var pdfName by remember { mutableStateOf("") }
    var pageCount by remember { mutableIntStateOf(0) }
    var currentPage by remember { mutableIntStateOf(0) }
    var pageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var activeTab by remember { mutableStateOf(PdfEditTab.TEXT) }

    // Text overlay
    var overlayText by remember { mutableStateOf("") }
    var textNormX by remember { mutableFloatStateOf(0.15f) }
    var textNormY by remember { mutableFloatStateOf(0.25f) }
    var textSize by remember { mutableFloatStateOf(18f) }
    var textColorIdx by remember { mutableIntStateOf(0) }

    // Highlight annotation
    var addHighlight by remember { mutableStateOf(false) }
    var highlightY by remember { mutableFloatStateOf(0.40f) }

    // Hand-drawn signature strokes
    val signatureStrokes = remember { mutableStateListOf<List<Offset>>() }
    var currentStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var sigY by remember { mutableFloatStateOf(0.80f) }

    // Watermark Studio
    var watermarkState by remember { mutableStateOf(PdfWatermarkEditorState()) }

    // Clickable Hyperlinks + In-PDF Font Detection
    var links by remember { mutableStateOf<List<PdfLinkOverlaySpec>>(emptyList()) }
    var selectedLinkId by remember { mutableStateOf<String?>(null) }
    var detectedPdfFonts by remember { mutableStateOf<List<DetectedPdfFontInfo>>(emptyList()) }

    val latestActiveTab by rememberUpdatedState(activeTab)
    val latestWatermarkState by rememberUpdatedState(watermarkState)
    val latestLinks by rememberUpdatedState(links)
    val latestSelectedLinkId by rememberUpdatedState(selectedLinkId)
    val latestCurrentPage by rememberUpdatedState(currentPage)
    val latestDetectedPdfFonts by rememberUpdatedState(detectedPdfFonts)
    val latestPageBitmap by rememberUpdatedState(pageBitmap)

    var customName by remember { mutableStateOf("edited_document") }
    var processing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<ExportableFile>>(emptyList()) }
    var fullScreenPage by remember { mutableStateOf(false) }
    var fullScreenSignature by remember { mutableStateOf(false) }

    LaunchedEffect(pdfFile, currentPage) {
        val file = pdfFile ?: return@LaunchedEffect
        val (rendered, fonts) = withContext(Dispatchers.IO) {
            val bmp = runCatching { PdfToolkitEngine.renderPageBitmap(file, currentPage, 900) }.getOrNull()
            val detected = runCatching { PdfToolkitEngine.inspectPdfFonts(context, file, currentPage) }.getOrDefault(emptyList())
            bmp to detected
        }
        if (rendered != null) {
            pageBitmap = rendered
        }
        detectedPdfFonts = fonts
    }

    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                processing = true; error = null; results = emptyList()
                try {
                    val (file, name, count) = withContext(Dispatchers.IO) {
                        val f = ToolkitExportHelper.copyUriToTempFile(context, uri, "edit_pdf", "pdf")
                        val n = ToolkitExportHelper.queryDisplayName(context, uri, "document.pdf")
                        Triple(f, n, PdfToolkitEngine.getPageCount(f))
                    }
                    pdfFile = file; pdfName = name; pageCount = count; currentPage = 0
                    links = emptyList(); selectedLinkId = null; detectedPdfFonts = emptyList()
                    customName = "${ImageStorageRepository.stripExtension(name)}_edited"
                } catch (e: Exception) {
                    error = e.message ?: "Unable to open PDF."
                } finally { processing = false }
            }
        }
    }

    val colorChoices = listOf(
        "Blue" to Triple(25, 65, 190),
        "Black" to Triple(20, 20, 25),
        "Red" to Triple(190, 30, 30),
        "Green" to Triple(18, 125, 85)
    )

    val applyAndSavePdf: () -> Unit = {
        val file = pdfFile
        if (file != null && !processing) {
            scope.launch {
                processing = true; error = null
                try {
                    val sigBmp = if (signatureStrokes.isNotEmpty()) {
                        renderSignatureToBitmap(signatureStrokes.toList())
                    } else null

                    val out = withContext(Dispatchers.IO) {
                        try {
                            PdfToolkitEngine.applyPdfEdits(
                                context = context,
                                pdfFile = file,
                                spec = PdfEditOverlaySpec(
                                    pageIndex = currentPage,
                                    textContent = overlayText,
                                    textNormX = textNormX,
                                    textNormY = textNormY,
                                    textSizePt = textSize,
                                    textColorRgb = colorChoices[textColorIdx].second,
                                    addHighlight = addHighlight,
                                    highlightNormY = highlightY,
                                    signatureBitmap = sigBmp,
                                    sigNormY = sigY,
                                    watermarkText = watermarkState.effectiveText,
                                    watermarkLogoBitmap = watermarkState.effectiveLogo,
                                    watermarkNormX = watermarkState.normX,
                                    watermarkNormY = watermarkState.normY,
                                    watermarkOpacity = watermarkState.opacity,
                                    watermarkRotationDeg = watermarkState.rotationDeg,
                                    watermarkFontSizePt = watermarkState.fontSizePt,
                                    watermarkLogoWidthFraction = watermarkState.logoWidthFraction,
                                    watermarkColorRgb = watermarkState.colorRgb,
                                    watermarkFont = watermarkState.font,
                                    watermarkLayout = watermarkState.layout,
                                    watermarkTileDensity = watermarkState.tileDensity,
                                    watermarkBehindContent = watermarkState.behindContent,
                                    watermarkPageScope = watermarkState.pageScope,
                                    watermarkPageRangeText = watermarkState.pageRangeText,
                                    watermarkAllPages = watermarkState.pageScope == PdfWatermarkPageScope.ALL_PAGES,
                                    links = links
                                ),
                                customName = customName
                            )
                        } finally {
                            sigBmp?.takeIf { !it.isRecycled }?.recycle()
                        }
                    }
                    results = listOf(out)
                    val updatedBmp = withContext(Dispatchers.IO) {
                        runCatching { PdfToolkitEngine.renderPageBitmap(out.file, currentPage, 900) }.getOrNull()
                    }
                    if (updatedBmp != null) {
                        pageBitmap = updatedBmp
                    }
                } catch (e: Exception) {
                    error = e.message ?: "Failed to apply PDF edits."
                } finally { processing = false }
            }
        }
    }

    val addLinkAtPoint: (Float, Float) -> Unit = { nx, ny ->
        val newId = "link_${System.nanoTime()}"
        val defaultPdfFont = detectedPdfFonts.firstOrNull()?.rawName
        val newLink = PdfLinkOverlaySpec(
            id = newId,
            pageIndex = currentPage,
            url = "https://",
            displayText = "Open Link",
            normX = nx,
            normY = ny,
            usePdfFont = true,
            detectedPdfFontRawName = defaultPdfFont
        )
        links = links + newLink
        selectedLinkId = newId
    }

    ToolScaffold(
        title = "PDF Editor",
        subtitle = "Text, links, signatures & watermarks",
        onNavigateBack = onNavigateBack,
        snackbarHostState = snackbar,
        bottomContentPadding = if (pdfFile != null) 108.dp else 28.dp,
        floatingBottomOverlay = if (pdfFile != null) {
            { backdrop ->
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    LiquidGlassFloatingBar(
                        backdrop = backdrop,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("pdf_editor_floating_toolbar")
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PdfEditTab.entries.forEach { tab ->
                                LiquidGlassChip(
                                    selected = activeTab == tab,
                                    onClick = { activeTab = tab },
                                    label = tab.label,
                                    backdrop = backdrop
                                )
                            }
                        }
                        Spacer(Modifier.width(4.dp))
                        LiquidGlassButton(
                            onClick = applyAndSavePdf,
                            enabled = !processing,
                            tone = GlassTone.Amber,
                            cornerRadius = 16.dp,
                            backdrop = backdrop,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = "Apply PDF edits", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        } else {
            null
        }
    ) {
        ErrorBannerCard(message = error, onDismiss = { error = null })

        ToolSectionCard(title = "Select PDF", icon = Icons.Outlined.PictureAsPdf) {
            LiquidGlassButton(
                onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                tone = GlassTone.Cobalt,
                cornerRadius = 16.dp,
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Icon(Icons.Outlined.FolderOpen, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (pdfFile == null) "Choose PDF File" else "Change PDF ($pdfName)")
            }
        }

        if (pdfFile != null) {
            // Interactive PDF Page Preview with Floating Glass Page Navigation Capsule
            LiquidGlassCard(
                cornerRadius = 26.dp,
                tone = GlassTone.Neutral,
                elevatedShadow = true,
                contentPadding = PaddingValues(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val previewHint = when (activeTab) {
                        PdfEditTab.TEXT -> "Tap anywhere on the page to position text"
                        PdfEditTab.LINKS -> "Tap or drag anywhere on the page to place a clickable link"
                        PdfEditTab.SIGN -> "Tap vertically on the page to move signature position"
                        PdfEditTab.WATERMARK -> if (watermarkState.layout == PdfWatermarkLayout.SINGLE) {
                            "Tap or drag anywhere on the page to position watermark"
                        } else {
                            "Live tiled watermark preview — customize spacing & angle below"
                        }
                    }
                    Text(
                        text = previewHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )

                    val updatePointOnPage: (Offset, Int, Int, Boolean) -> Unit = { offset, boxW, boxH, createLinkIfNone ->
                        val bmp = latestPageBitmap
                        val bounds = computeFittedPageBounds(
                            containerWidth = boxW.toFloat(),
                            containerHeight = boxH.toFloat(),
                            bitmapWidth = bmp?.width ?: boxW,
                            bitmapHeight = bmp?.height ?: boxH
                        )
                        val nx = ((offset.x - bounds.left) / bounds.width().coerceAtLeast(1f)).coerceIn(0.05f, 0.95f)
                        val ny = ((offset.y - bounds.top) / bounds.height().coerceAtLeast(1f)).coerceIn(0.05f, 0.95f)
                        when (latestActiveTab) {
                            PdfEditTab.TEXT -> {
                                textNormX = nx.coerceIn(0.05f, 0.85f)
                                textNormY = ny.coerceIn(0.08f, 0.92f)
                            }
                            PdfEditTab.LINKS -> {
                                val pg = latestCurrentPage
                                val curList = latestLinks
                                val target = curList.firstOrNull { it.id == latestSelectedLinkId && it.pageIndex == pg }
                                    ?: curList.firstOrNull { it.pageIndex == pg }
                                if (target != null) {
                                    links = curList.map { if (it.id == target.id) it.copy(normX = nx, normY = ny) else it }
                                    selectedLinkId = target.id
                                } else if (createLinkIfNone) {
                                    val newId = "link_${System.nanoTime()}"
                                    val defaultFont = latestDetectedPdfFonts.firstOrNull()?.rawName
                                    links = curList + PdfLinkOverlaySpec(
                                        id = newId,
                                        pageIndex = pg,
                                        url = "https://",
                                        displayText = "Open Link",
                                        normX = nx,
                                        normY = ny,
                                        usePdfFont = true,
                                        detectedPdfFontRawName = defaultFont
                                    )
                                    selectedLinkId = newId
                                }
                            }
                            PdfEditTab.SIGN -> {
                                sigY = ny.coerceIn(0.10f, 0.92f)
                            }
                            PdfEditTab.WATERMARK -> {
                                if (latestWatermarkState.layout == PdfWatermarkLayout.SINGLE) {
                                    watermarkState = latestWatermarkState.copy(normX = nx, normY = ny)
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(290.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.Black.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    detectTapGestures { offset ->
                                        updatePointOnPage(offset, size.width, size.height, true)
                                    }
                                }
                                .pointerInput(Unit) {
                                    detectDragGestures { change, _ ->
                                        if (latestActiveTab == PdfEditTab.LINKS ||
                                            (latestActiveTab == PdfEditTab.WATERMARK &&
                                                latestWatermarkState.layout == PdfWatermarkLayout.SINGLE)
                                        ) {
                                            change.consume()
                                            updatePointOnPage(change.position, size.width, size.height, false)
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            pageBitmap?.let { bmp ->
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "PDF page preview",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                                PdfWatermarkPreviewOverlay(
                                    state = watermarkState,
                                    pageBitmapWidth = bmp.width,
                                    pageBitmapHeight = bmp.height,
                                    showTargetHandle = activeTab == PdfEditTab.WATERMARK,
                                    modifier = Modifier.fillMaxSize()
                                )
                                PdfLinkPreviewOverlay(
                                    links = links,
                                    selectedLinkId = selectedLinkId,
                                    currentPageIndex = currentPage,
                                    detectedPdfFonts = detectedPdfFonts,
                                    pageBitmapWidth = bmp.width,
                                    pageBitmapHeight = bmp.height,
                                    highlightInteractiveBoxes = activeTab == PdfEditTab.LINKS,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Canvas(Modifier.fillMaxSize()) {
                                val bmp = pageBitmap
                                val bounds = computeFittedPageBounds(
                                    size.width,
                                    size.height,
                                    bmp?.width ?: size.width.roundToInt(),
                                    bmp?.height ?: size.height.roundToInt()
                                )
                                if (addHighlight) {
                                    drawRect(
                                        color = Color(0x55FFE040),
                                        topLeft = Offset(
                                            bounds.left + 0.12f * bounds.width(),
                                            bounds.top + highlightY * bounds.height()
                                        ),
                                        size = androidx.compose.ui.geometry.Size(
                                            0.55f * bounds.width(),
                                            0.05f * bounds.height()
                                        )
                                    )
                                }
                                if (overlayText.isNotBlank()) {
                                    val tx = bounds.left + textNormX * bounds.width()
                                    val ty = bounds.top + textNormY * bounds.height()
                                    drawCircle(
                                        color = Color(0xFF1D4ED8),
                                        radius = 7.dp.toPx(),
                                        center = Offset(tx, ty)
                                    )
                                    drawCircle(
                                        color = Color.White,
                                        radius = 3.dp.toPx(),
                                        center = Offset(tx, ty)
                                    )
                                }
                            }
                        }

                        // Top-right Full-Screen Page View Button
                        LiquidGlassIconButton(
                            onClick = { fullScreenPage = true },
                            backdrop = null,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                                .testTag("pdf_fullscreen_page_button")
                        ) {
                            Icon(
                                Icons.Outlined.Fullscreen,
                                contentDescription = "Open PDF page full screen",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        // Floating Glass Page Switcher over the PDF page
                        LiquidGlassFloatingBar(
                            backdrop = null,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 10.dp)
                        ) {
                            LiquidGlassIconButton(
                                onClick = { if (currentPage > 0) currentPage-- },
                                enabled = currentPage > 0,
                                backdrop = null
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Previous page",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = "Page ${currentPage + 1} / $pageCount",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp)
                            )
                            LiquidGlassIconButton(
                                onClick = { if (currentPage < pageCount - 1) currentPage++ },
                                enabled = currentPage < pageCount - 1,
                                backdrop = null
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = "Next page",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Smooth Animated Glass Editing Mode Panel
            AnimatedContent(
                targetState = activeTab,
                label = "pdfEditorPanel"
            ) { tab ->
                when (tab) {
                    PdfEditTab.TEXT -> {
                        ToolSectionCard(title = "Text & Highlight Annotation", icon = Icons.Outlined.TextFields) {
                            OutlinedTextField(
                                value = overlayText,
                                onValueChange = { overlayText = it },
                                label = { Text("Text to add on page ${currentPage + 1}") },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                colorChoices.forEachIndexed { idx, (lbl, _) ->
                                    LiquidGlassChip(
                                        selected = textColorIdx == idx,
                                        onClick = { textColorIdx = idx },
                                        label = lbl,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            Text("Font Size: ${textSize.roundToInt()} pt", style = MaterialTheme.typography.labelSmall)
                            Slider(value = textSize, onValueChange = { textSize = it }, valueRange = 10f..44f)

                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Add yellow highlight annotation", style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = addHighlight, onCheckedChange = { addHighlight = it })
                            }
                            if (addHighlight) {
                                Text("Highlight vertical position", style = MaterialTheme.typography.labelSmall)
                                Slider(value = highlightY, onValueChange = { highlightY = it }, valueRange = 0.08f..0.90f)
                            }
                        }
                    }

                    PdfEditTab.LINKS -> {
                        PdfLinkEditorPanel(
                            links = links,
                            selectedLinkId = selectedLinkId,
                            currentPageIndex = currentPage,
                            detectedPdfFonts = detectedPdfFonts,
                            onAddLink = { addLinkAtPoint(0.50f, 0.50f) },
                            onSelectLink = { item ->
                                selectedLinkId = item.id
                                if (item.pageIndex != currentPage && item.pageIndex in 0 until pageCount) {
                                    currentPage = item.pageIndex
                                }
                            },
                            onUpdateSelectedLink = { updated ->
                                links = links.map { if (it.id == updated.id) updated else it }
                                selectedLinkId = updated.id
                            },
                            onDeleteSelectedLink = {
                                val targetId = selectedLinkId ?: links.firstOrNull { it.pageIndex == currentPage }?.id
                                if (targetId != null) {
                                    links = links.filterNot { it.id == targetId }
                                    selectedLinkId = links.firstOrNull { it.pageIndex == currentPage }?.id ?: links.firstOrNull()?.id
                                }
                            },
                            onOpenFullScreenStudio = { fullScreenPage = true }
                        )
                    }

                    PdfEditTab.SIGN -> {
                        ToolSectionCard(title = "Signature Stamp", icon = Icons.Outlined.Draw) {
                            Text(
                                "Draw your signature below to stamp onto page ${currentPage + 1}:",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.White)
                                    .pointerInput(Unit) {
                                        detectDragGestures(
                                            onDragStart = { pos ->
                                                currentStroke = listOf(Offset(pos.x / size.width, pos.y / size.height))
                                            },
                                            onDrag = { change, _ ->
                                                change.consume()
                                                val p = change.position
                                                currentStroke = currentStroke + Offset(
                                                    (p.x / size.width).coerceIn(0f, 1f),
                                                    (p.y / size.height).coerceIn(0f, 1f)
                                                )
                                            },
                                            onDragEnd = {
                                                if (currentStroke.size > 1) signatureStrokes.add(currentStroke)
                                                currentStroke = emptyList()
                                            }
                                        )
                                    }
                            ) {
                                Canvas(Modifier.fillMaxSize()) {
                                    val allStrokes = signatureStrokes + listOfNotNull(currentStroke.takeIf { it.size > 1 })
                                    allStrokes.forEach { pts ->
                                        val path = Path().apply {
                                            moveTo(pts.first().x * size.width, pts.first().y * size.height)
                                            pts.drop(1).forEach { lineTo(it.x * size.width, it.y * size.height) }
                                        }
                                        drawPath(
                                            path = path,
                                            color = Color(0xFF0F2167),
                                            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                                        )
                                    }
                                }
                            }
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                LiquidGlassButton(
                                    onClick = { fullScreenSignature = true },
                                    tone = GlassTone.Cobalt,
                                    cornerRadius = 14.dp,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    modifier = Modifier.weight(1f).testTag("pdf_fullscreen_sign_button")
                                ) {
                                    Icon(Icons.Outlined.Fullscreen, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Full Screen Sign", style = MaterialTheme.typography.labelMedium)
                                }
                                LiquidGlassButton(
                                    onClick = { signatureStrokes.clear(); currentStroke = emptyList() },
                                    tone = GlassTone.Neutral,
                                    cornerRadius = 14.dp,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Text("Clear", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            Text("Vertical placement", style = MaterialTheme.typography.labelSmall)
                            Slider(value = sigY, onValueChange = { sigY = it }, valueRange = 0.10f..0.92f)
                        }
                    }

                    PdfEditTab.WATERMARK -> {
                        PdfWatermarkEditorPanel(
                            state = watermarkState,
                            onStateChange = { watermarkState = it },
                            currentPageNumber = currentPage + 1,
                            pageCount = pageCount,
                            customFileName = customName,
                            onCustomFileNameChange = { customName = it },
                            onOpenFullScreenStudio = { fullScreenPage = true }
                        )
                    }
                }
            }

            LiquidGlassButton(
                onClick = applyAndSavePdf,
                enabled = !processing,
                tone = GlassTone.Cobalt,
                cornerRadius = 18.dp,
                modifier = Modifier.fillMaxWidth().height(54.dp)
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Apply Edits & Save PDF")
            }
        }

        if (processing) ProcessingBanner("Applying edits to PDF…")
        UnifiedExportCard(results, snackbar)
    }

    // ── FULL-SCREEN WATERMARK STUDIO, LINK STUDIO, OR PDF PAGE VIEWER ────────────
    val currentBmp = pageBitmap
    if (fullScreenPage && currentBmp != null && activeTab == PdfEditTab.WATERMARK) {
        FullScreenPdfWatermarkStudio(
            pageBitmap = currentBmp,
            currentPage = currentPage,
            pageCount = pageCount,
            onPreviousPage = { if (currentPage > 0) currentPage-- },
            onNextPage = { if (currentPage < pageCount - 1) currentPage++ },
            state = watermarkState,
            onStateChange = { watermarkState = it },
            processing = processing,
            onSavePdf = {
                applyAndSavePdf()
                fullScreenPage = false
            },
            onDismiss = { fullScreenPage = false }
        )
    } else if (fullScreenPage && currentBmp != null && activeTab == PdfEditTab.LINKS) {
        FullScreenPdfLinkStudio(
            pageBitmap = currentBmp,
            currentPage = currentPage,
            pageCount = pageCount,
            onPreviousPage = { if (currentPage > 0) currentPage-- },
            onNextPage = { if (currentPage < pageCount - 1) currentPage++ },
            links = links,
            selectedLinkId = selectedLinkId,
            detectedPdfFonts = detectedPdfFonts,
            onAddLink = { addLinkAtPoint(0.50f, 0.50f) },
            onSelectLink = { item ->
                selectedLinkId = item.id
                if (item.pageIndex != currentPage && item.pageIndex in 0 until pageCount) {
                    currentPage = item.pageIndex
                }
            },
            onUpdateSelectedLink = { updated ->
                links = links.map { if (it.id == updated.id) updated else it }
                selectedLinkId = updated.id
            },
            onDeleteSelectedLink = {
                val targetId = selectedLinkId ?: links.firstOrNull { it.pageIndex == currentPage }?.id
                if (targetId != null) {
                    links = links.filterNot { it.id == targetId }
                    selectedLinkId = links.firstOrNull { it.pageIndex == currentPage }?.id ?: links.firstOrNull()?.id
                }
            },
            processing = processing,
            onSavePdf = {
                applyAndSavePdf()
                fullScreenPage = false
            },
            onDismiss = { fullScreenPage = false }
        )
    } else if (fullScreenPage && currentBmp != null) {
        Dialog(
            onDismissRequest = { fullScreenPage = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF060911))
                    .testTag("pdf_fullscreen_page_dialog")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LiquidGlassIconButton(
                        onClick = { fullScreenPage = false },
                        backdrop = null
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Close full screen PDF", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Page ${currentPage + 1} of $pageCount",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White
                        )
                        Text(
                            text = when (activeTab) {
                                PdfEditTab.WATERMARK -> "Tap or drag to move watermark"
                                PdfEditTab.LINKS -> "Tap or drag to place link"
                                PdfEditTab.SIGN -> "Tap vertically to set signature height"
                                PdfEditTab.TEXT -> "Tap anywhere on the page to place text marker"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                val bmp = latestPageBitmap
                                val bounds = computeFittedPageBounds(
                                    size.width.toFloat(),
                                    size.height.toFloat(),
                                    bmp?.width ?: size.width,
                                    bmp?.height ?: size.height
                                )
                                val nx = ((offset.x - bounds.left) / bounds.width().coerceAtLeast(1f)).coerceIn(0.05f, 0.95f)
                                val ny = ((offset.y - bounds.top) / bounds.height().coerceAtLeast(1f)).coerceIn(0.05f, 0.95f)
                                when (latestActiveTab) {
                                    PdfEditTab.WATERMARK -> {
                                        if (latestWatermarkState.layout == PdfWatermarkLayout.SINGLE) {
                                            watermarkState = latestWatermarkState.copy(normX = nx, normY = ny)
                                        }
                                    }
                                    PdfEditTab.LINKS -> {
                                        val pg = latestCurrentPage
                                        val curList = latestLinks
                                        val target = curList.firstOrNull { it.id == latestSelectedLinkId && it.pageIndex == pg }
                                            ?: curList.firstOrNull { it.pageIndex == pg }
                                        if (target != null) {
                                            links = curList.map { if (it.id == target.id) it.copy(normX = nx, normY = ny) else it }
                                            selectedLinkId = target.id
                                        }
                                    }
                                    PdfEditTab.SIGN -> sigY = ny.coerceIn(0.10f, 0.92f)
                                    PdfEditTab.TEXT -> {
                                        textNormX = nx.coerceIn(0.05f, 0.85f)
                                        textNormY = ny.coerceIn(0.08f, 0.92f)
                                    }
                                }
                            }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                if (latestActiveTab == PdfEditTab.WATERMARK &&
                                    latestWatermarkState.layout == PdfWatermarkLayout.SINGLE
                                ) {
                                    change.consume()
                                    val bmp = latestPageBitmap
                                    val bounds = computeFittedPageBounds(
                                        size.width.toFloat(),
                                        size.height.toFloat(),
                                        bmp?.width ?: size.width,
                                        bmp?.height ?: size.height
                                    )
                                    val nx = ((change.position.x - bounds.left) / bounds.width().coerceAtLeast(1f)).coerceIn(0.05f, 0.95f)
                                    val ny = ((change.position.y - bounds.top) / bounds.height().coerceAtLeast(1f)).coerceIn(0.05f, 0.95f)
                                    watermarkState = latestWatermarkState.copy(normX = nx, normY = ny)
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    pageBitmap?.takeIf { !it.isRecycled }?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Full screen PDF page preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                        PdfWatermarkPreviewOverlay(
                            state = watermarkState,
                            pageBitmapWidth = bmp.width,
                            pageBitmapHeight = bmp.height,
                            showTargetHandle = activeTab == PdfEditTab.WATERMARK,
                            modifier = Modifier.fillMaxSize()
                        )
                        PdfLinkPreviewOverlay(
                            links = links,
                            selectedLinkId = selectedLinkId,
                            currentPageIndex = currentPage,
                            detectedPdfFonts = detectedPdfFonts,
                            pageBitmapWidth = bmp.width,
                            pageBitmapHeight = bmp.height,
                            highlightInteractiveBoxes = false,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Canvas(Modifier.fillMaxSize()) {
                        val bmp = pageBitmap
                        val bounds = computeFittedPageBounds(
                            size.width,
                            size.height,
                            bmp?.width ?: size.width.roundToInt(),
                            bmp?.height ?: size.height.roundToInt()
                        )
                        if (addHighlight) {
                            drawRect(
                                color = Color(0x55FFE040),
                                topLeft = Offset(
                                    bounds.left + 0.12f * bounds.width(),
                                    bounds.top + highlightY * bounds.height()
                                ),
                                size = androidx.compose.ui.geometry.Size(
                                    0.55f * bounds.width(),
                                    0.05f * bounds.height()
                                )
                            )
                        }
                        if (overlayText.isNotBlank()) {
                            val tx = bounds.left + textNormX * bounds.width()
                            val ty = bounds.top + textNormY * bounds.height()
                            drawCircle(
                                color = Color(0xFF1D4ED8),
                                radius = 9.dp.toPx(),
                                center = Offset(tx, ty)
                            )
                            drawCircle(
                                color = Color.White,
                                radius = 4.dp.toPx(),
                                center = Offset(tx, ty)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    LiquidGlassFloatingBar(
                        backdrop = null,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        LiquidGlassIconButton(
                            onClick = { if (currentPage > 0) currentPage-- },
                            enabled = currentPage > 0,
                            backdrop = null
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Previous page", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                        Text(
                            text = "Page ${currentPage + 1} / $pageCount",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                        LiquidGlassIconButton(
                            onClick = { if (currentPage < pageCount - 1) currentPage++ },
                            enabled = currentPage < pageCount - 1,
                            backdrop = null
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Next page", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }

    // ── FULL-SCREEN SIGNATURE DRAWING PAD ─────────────────────────────────────────
    if (fullScreenSignature) {
        Dialog(
            onDismissRequest = { fullScreenSignature = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF060911))
                    .testTag("pdf_fullscreen_signature_dialog")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LiquidGlassIconButton(
                        onClick = { fullScreenSignature = false },
                        backdrop = null
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Close signature pad", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    Text(
                        text = "Draw Signature",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                    LiquidGlassButton(
                        onClick = { signatureStrokes.clear(); currentStroke = emptyList() },
                        tone = GlassTone.Neutral,
                        cornerRadius = 14.dp,
                        backdrop = null,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text("Clear", style = MaterialTheme.typography.labelMedium)
                    }
                    LiquidGlassButton(
                        onClick = { fullScreenSignature = false },
                        tone = GlassTone.Cobalt,
                        cornerRadius = 14.dp,
                        backdrop = null,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Done", style = MaterialTheme.typography.labelMedium)
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(16.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color.White)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { pos ->
                                    currentStroke = listOf(Offset(pos.x / size.width, pos.y / size.height))
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val p = change.position
                                    currentStroke = currentStroke + Offset(
                                        (p.x / size.width).coerceIn(0f, 1f),
                                        (p.y / size.height).coerceIn(0f, 1f)
                                    )
                                },
                                onDragEnd = {
                                    if (currentStroke.size > 1) signatureStrokes.add(currentStroke)
                                    currentStroke = emptyList()
                                }
                            )
                        }
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        // Subtle baseline guide
                        drawLine(
                            color = Color(0x220F2167),
                            start = Offset(size.width * 0.08f, size.height * 0.72f),
                            end = Offset(size.width * 0.92f, size.height * 0.72f),
                            strokeWidth = 2.dp.toPx()
                        )
                        val allStrokes = signatureStrokes + listOfNotNull(currentStroke.takeIf { it.size > 1 })
                        allStrokes.forEach { pts ->
                            val path = Path().apply {
                                moveTo(pts.first().x * size.width, pts.first().y * size.height)
                                pts.drop(1).forEach { lineTo(it.x * size.width, it.y * size.height) }
                            }
                            drawPath(
                                path = path,
                                color = Color(0xFF0F2167),
                                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun renderSignatureToBitmap(strokes: List<List<Offset>>): Bitmap {
    val w = 640
    val h = 240
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    bitmap.eraseColor(AndroidColor.TRANSPARENT)
    val canvas = AndroidCanvas(bitmap)
    val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.rgb(15, 33, 103)
        style = AndroidPaint.Style.STROKE
        strokeWidth = 7f
        strokeCap = AndroidPaint.Cap.ROUND
        strokeJoin = AndroidPaint.Join.ROUND
    }
    strokes.forEach { pts ->
        if (pts.size > 1) {
            val path = AndroidPath().apply {
                moveTo(pts.first().x * w, pts.first().y * h)
                pts.drop(1).forEach { lineTo(it.x * w, it.y * h) }
            }
            canvas.drawPath(path, paint)
        }
    }
    return bitmap
}
