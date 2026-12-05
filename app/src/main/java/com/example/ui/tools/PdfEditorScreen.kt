package com.example.ui.tools

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.unit.dp
import com.example.data.ExportableFile
import com.example.data.ImageStorageRepository
import com.example.data.ToolkitExportHelper
import com.example.tools.pdf.PdfEditOverlaySpec
import com.example.tools.pdf.PdfToolkitEngine
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.ProcessingBanner
import com.example.ui.components.ToolScaffold
import com.example.ui.components.ToolSectionCard
import com.example.ui.components.UnifiedExportCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/**
 * Interactive PDF Editor screen:
 * Add text overlays (tap preview to position), highlight annotations, hand-drawn signatures,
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

    // Text overlay
    var overlayText by remember { mutableStateOf("") }
    var textNormX by remember { mutableFloatStateOf(0.15f) }
    var textNormY by remember { mutableFloatStateOf(0.25f) }
    var textSize by remember { mutableFloatStateOf(18f) }
    var textColorIdx by remember { mutableIntStateOf(0) } // 0=Navy, 1=Black, 2=Red, 3=Green

    // Highlight annotation
    var addHighlight by remember { mutableStateOf(false) }
    var highlightY by remember { mutableFloatStateOf(0.40f) }

    // Hand-drawn signature strokes (normalized 0..1 inside signature pad)
    val signatureStrokes = remember { mutableStateListOf<List<Offset>>() }
    var currentStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var sigY by remember { mutableFloatStateOf(0.80f) }

    // Watermark
    var watermarkText by remember { mutableStateOf("") }
    var watermarkAllPages by remember { mutableStateOf(true) }

    var customName by remember { mutableStateOf("edited_document") }
    var processing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<ExportableFile>>(emptyList()) }

    DisposableEffect(Unit) { onDispose { pageBitmap?.takeIf { !it.isRecycled }?.recycle() } }

    LaunchedEffect(pdfFile, currentPage) {
        val file = pdfFile ?: return@LaunchedEffect
        val rendered = withContext(Dispatchers.IO) {
            runCatching { PdfToolkitEngine.renderPageBitmap(file, currentPage, 900) }.getOrNull()
        }
        if (rendered != null) {
            pageBitmap?.takeIf { !it.isRecycled }?.recycle()
            pageBitmap = rendered
        }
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

    ToolScaffold("PDF Editor", "Text, annotations, signatures & watermarks", onNavigateBack, snackbar) {
        ErrorBannerCard(message = error, onDismiss = { error = null })

        ToolSectionCard(title = "Select PDF", icon = Icons.Outlined.PictureAsPdf) {
            Button(
                onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Outlined.FolderOpen, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (pdfFile == null) "Choose PDF File" else "Change PDF ($pdfName)")
            }
        }

        if (pdfFile != null) {
            // Interactive Page Preview (tap to position text!)
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Page ${currentPage + 1} of $pageCount (tap page to place text)", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = { if (currentPage > 0) currentPage-- },
                                enabled = currentPage > 0, shape = RoundedCornerShape(10.dp)
                            ) { Text("Prev") }
                            OutlinedButton(
                                onClick = { if (currentPage < pageCount - 1) currentPage++ },
                                enabled = currentPage < pageCount - 1, shape = RoundedCornerShape(10.dp)
                            ) { Text("Next") }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(270.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .pointerInput(Unit) {
                                detectTapGestures { offset ->
                                    textNormX = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0.05f, 0.85f)
                                    textNormY = (offset.y / size.height.coerceAtLeast(1)).coerceIn(0.08f, 0.92f)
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
                        }
                        // Live marker showing where text/highlight will land
                        Canvas(Modifier.fillMaxSize()) {
                            if (addHighlight) {
                                drawRect(
                                    color = Color(0x55FFE040),
                                    topLeft = Offset(0.12f * size.width, highlightY * size.height),
                                    size = androidx.compose.ui.geometry.Size(0.55f * size.width, 0.05f * size.height)
                                )
                            }
                            if (overlayText.isNotBlank()) {
                                drawCircle(
                                    color = Color(0xFF1D4ED8),
                                    radius = 6.dp.toPx(),
                                    center = Offset(textNormX * size.width, textNormY * size.height)
                                )
                            }
                        }
                    }
                }
            }

            // Text & Highlight Section
            ToolSectionCard(title = "Text & Highlight Annotation", icon = Icons.Outlined.TextFields) {
                OutlinedTextField(
                    value = overlayText, onValueChange = { overlayText = it },
                    label = { Text("Text to add on page ${currentPage + 1}") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    colorChoices.forEachIndexed { idx, (lbl, _) ->
                        FilterChip(selected = textColorIdx == idx, onClick = { textColorIdx = idx }, label = { Text(lbl) })
                    }
                }
                Text("Font Size: ${textSize.roundToInt()} pt", style = MaterialTheme.typography.labelSmall)
                Slider(value = textSize, onValueChange = { textSize = it }, valueRange = 10f..44f)

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Add yellow highlight annotation", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = addHighlight, onCheckedChange = { addHighlight = it })
                }
                if (addHighlight) {
                    Text("Highlight vertical position", style = MaterialTheme.typography.labelSmall)
                    Slider(value = highlightY, onValueChange = { highlightY = it }, valueRange = 0.08f..0.90f)
                }
            }

            // Signature Pad Section
            ToolSectionCard(title = "Signature Stamp", icon = Icons.Outlined.Draw) {
                Text("Draw your signature below to stamp onto page ${currentPage + 1}:", style = MaterialTheme.typography.bodySmall)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp)
                        .clip(RoundedCornerShape(14.dp))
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
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Vertical placement", style = MaterialTheme.typography.labelSmall)
                    OutlinedButton(onClick = { signatureStrokes.clear(); currentStroke = emptyList() }) {
                        Text("Clear Signature")
                    }
                }
                Slider(value = sigY, onValueChange = { sigY = it }, valueRange = 0.10f..0.92f)
            }

            // Watermark Section
            ToolSectionCard(title = "Watermark", icon = Icons.Outlined.WaterDrop) {
                OutlinedTextField(
                    value = watermarkText, onValueChange = { watermarkText = it },
                    label = { Text("Watermark text (e.g. CONFIDENTIAL)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Apply watermark to all pages", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = watermarkAllPages, onCheckedChange = { watermarkAllPages = it })
                }
                OutlinedTextField(
                    value = customName, onValueChange = { customName = it },
                    label = { Text("Output filename") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
            }

            Button(
                onClick = {
                    val file = pdfFile ?: return@Button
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
                                            watermarkText = watermarkText,
                                            watermarkAllPages = watermarkAllPages
                                        ),
                                        customName = customName
                                    )
                                } finally {
                                    sigBmp?.takeIf { !it.isRecycled }?.recycle()
                                }
                            }
                            results = listOf(out)
                            // Refresh live preview from edited output
                            val updatedBmp = withContext(Dispatchers.IO) {
                                runCatching { PdfToolkitEngine.renderPageBitmap(out.file, currentPage, 900) }.getOrNull()
                            }
                            if (updatedBmp != null) {
                                pageBitmap?.takeIf { !it.isRecycled }?.recycle()
                                pageBitmap = updatedBmp
                            }
                        } catch (e: Exception) {
                            error = e.message ?: "Failed to apply PDF edits."
                        } finally { processing = false }
                    }
                },
                enabled = !processing, shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(54.dp)
            ) { Text("Apply Edits & Save PDF") }
        }

        if (processing) ProcessingBanner("Applying edits to PDF…")
        UnifiedExportCard(results, snackbar)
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
