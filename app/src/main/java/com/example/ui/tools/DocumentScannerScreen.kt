package com.example.ui.tools

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.ExportableFile
import com.example.data.OutputFormat
import com.example.data.ToolkitExportHelper
import com.example.tools.image.ImageToolkitEngine
import com.example.tools.pdf.PdfToolkitEngine
import com.example.tools.scanner.DocumentScannerEngine
import com.example.tools.scanner.NormalizedPoint
import com.example.tools.scanner.ScanFilter
import com.example.ui.components.ProcessingBanner
import com.example.ui.components.ToolScaffold
import com.example.ui.components.ToolSectionCard
import com.example.ui.components.UnifiedExportCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.hypot
import kotlin.math.min

private enum class ScannerStage {
    CAPTURE_OR_PAGES,
    ADJUST_CORNERS,
    ENHANCE_PREVIEW
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DocumentScannerScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var stage by remember { mutableStateOf(ScannerStage.CAPTURE_OR_PAGES) }
    var rawPhotoBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var corners by remember { mutableStateOf(DocumentScannerEngine.defaultCorners()) }
    var warpedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var enhancedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var selectedFilter by remember { mutableStateOf(ScanFilter.MAGIC_COLOR) }
    var removeShadows by remember { mutableStateOf(true) }

    val scannedPages = remember { mutableStateListOf<Bitmap>() }
    var documentName by remember { mutableStateOf("ImageConv_Scan") }
    var busy by remember { mutableStateOf(false) }
    var busyMessage by remember { mutableStateOf("Processing scan…") }
    var exportedFiles by remember { mutableStateOf<List<ExportableFile>>(emptyList()) }

    var pendingCameraFile by remember { mutableStateOf<File?>(null) }

    val loadCapturedUri: (Uri) -> Unit = { uri ->
        scope.launch {
            busy = true
            busyMessage = "Detecting document edges…"
            exportedFiles = emptyList()
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    val (bmp, _) = ImageToolkitEngine.decodeFullBitmap(context, uri, maxDimension = 2200)
                    val detected = DocumentScannerEngine.detectDocumentCorners(bmp)
                    bmp to detected
                }
            }
            busy = false
            loaded.onSuccess { (bmp, detected) ->
                rawPhotoBitmap = bmp
                corners = detected
                warpedBitmap = null
                enhancedBitmap = null
                stage = ScannerStage.ADJUST_CORNERS
            }.onFailure {
                snackbar.showSnackbar(it.message ?: "Could not load photo.")
            }
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val file = pendingCameraFile
        if (success && file != null && file.exists()) {
            loadCapturedUri(ToolkitExportHelper.getShareUri(context, file))
        }
    }

    val launchCameraCapture = {
        val photoFile = File(
            ToolkitExportHelper.scannerDir(context),
            "scan_capture_${System.currentTimeMillis()}.jpg"
        )
        pendingCameraFile = photoFile
        val uri = ToolkitExportHelper.getShareUri(context, photoFile)
        takePictureLauncher.launch(uri)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCameraCapture()
        } else {
            scope.launch {
                snackbar.showSnackbar("Camera permission is needed to capture documents. You can also import a photo.")
            }
        }
    }

    val triggerCamera = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) launchCameraCapture() else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }

    val galleryPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) loadCapturedUri(uri) }

    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) loadCapturedUri(uri) }

    // Re-enhance whenever filter or shadow removal changes in ENHANCE_PREVIEW stage
    LaunchedEffect(warpedBitmap, selectedFilter, removeShadows) {
        val warped = warpedBitmap ?: return@LaunchedEffect
        busy = true
        busyMessage = "Enhancing document…"
        val result = withContext(Dispatchers.Default) {
            DocumentScannerEngine.enhanceScan(warped, selectedFilter, removeShadows)
        }
        enhancedBitmap = result
        busy = false
    }

    ToolScaffold(
        title = "Document Scanner",
        subtitle = "Edge detection, perspective fix & multi-page scan",
        onNavigateBack = onNavigateBack,
        snackbarHostState = snackbar
    ) {
        if (busy) {
            ProcessingBanner(message = busyMessage)
        }

        // Capture / Add page actions
        ToolSectionCard(title = "Capture Document", icon = Icons.Outlined.DocumentScanner) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = triggerCamera,
                    enabled = !busy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("scanner_camera_button")
                ) {
                    Icon(Icons.Outlined.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Camera Scan")
                }
                FilledTonalButton(
                    onClick = {
                        galleryPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    enabled = !busy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("scanner_import_button")
                ) {
                    Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("From Gallery")
                }
            }
            OutlinedButton(
                onClick = { filePicker.launch(arrayOf("image/*")) },
                enabled = !busy,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
            ) {
                Text("Import Document Photo from Files")
            }
        }

        // STAGE 1: Corner Adjustment & Perspective Crop
        if (stage == ScannerStage.ADJUST_CORNERS && rawPhotoBitmap != null) {
            val photo = rawPhotoBitmap!!
            ToolSectionCard(title = "Adjust Document Corners", icon = Icons.Outlined.Crop) {
                Text(
                    text = "Drag the 4 corner handles to align precisely with the document edges.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                CornerAdjustmentCanvas(
                    bitmap = photo,
                    corners = corners,
                    onCornersChange = { corners = it }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                corners = withContext(Dispatchers.Default) {
                                    DocumentScannerEngine.detectDocumentCorners(photo)
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Auto Detect")
                    }
                    OutlinedButton(
                        onClick = { corners = DocumentScannerEngine.fullFrameCorners() },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Full Frame")
                    }
                }

                Button(
                    onClick = {
                        scope.launch {
                            busy = true
                            busyMessage = "Correcting perspective…"
                            val warped = withContext(Dispatchers.Default) {
                                DocumentScannerEngine.perspectiveCorrect(photo, corners)
                            }
                            warpedBitmap = warped
                            stage = ScannerStage.ENHANCE_PREVIEW
                            busy = false
                        }
                    },
                    enabled = !busy,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("scanner_apply_crop_button")
                ) {
                    Icon(Icons.Outlined.AutoFixHigh, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Correct Perspective & Enhance")
                }
            }
        }

        // STAGE 2: Enhancement & Filter Preview
        if (stage == ScannerStage.ENHANCE_PREVIEW && enhancedBitmap != null) {
            val preview = enhancedBitmap!!
            ToolSectionCard(title = "Enhance & Clean Background", icon = Icons.Outlined.AutoFixHigh) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp)
                ) {
                    Image(
                        bitmap = preview.asImageBitmap(),
                        contentDescription = "Enhanced document scan preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp)
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ScanFilter.entries.forEach { f ->
                        FilterChip(
                            selected = selectedFilter == f,
                            onClick = { selectedFilter = f },
                            label = { Text(f.label) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Shadow Removal & Paper Cleanup", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Evens out lighting shadows and brightens paper background",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = removeShadows,
                        onCheckedChange = { removeShadows = it }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { stage = ScannerStage.ADJUST_CORNERS },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("Adjust Corners")
                    }
                    Button(
                        onClick = {
                            scannedPages.add(preview)
                            rawPhotoBitmap = null
                            warpedBitmap = null
                            enhancedBitmap = null
                            stage = ScannerStage.CAPTURE_OR_PAGES
                            exportedFiles = emptyList()
                            scope.launch {
                                snackbar.showSnackbar("Added page ${scannedPages.size} to scan")
                            }
                        },
                        enabled = !busy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("scanner_add_page_button")
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Page")
                    }
                }
            }
        }

        // Multi-page tray & Export options
        if (scannedPages.isNotEmpty()) {
            ToolSectionCard(
                title = "Scanned Pages (${scannedPages.size})",
                icon = Icons.Outlined.AddAPhoto
            ) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    itemsIndexed(scannedPages) { index, pageBmp ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.width(128.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Image(
                                    bitmap = pageBmp.asImageBitmap(),
                                    contentDescription = "Scanned page ${index + 1}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(132.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color.White)
                                )
                                Text(
                                    text = "Page ${index + 1}",
                                    style = MaterialTheme.typography.labelMedium
                                )
                                Row(
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    IconButton(
                                        onClick = {
                                            if (index > 0) {
                                                val item = scannedPages.removeAt(index)
                                                scannedPages.add(index - 1, item)
                                            }
                                        },
                                        enabled = index > 0,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Rounded.ArrowBack,
                                            contentDescription = "Move page left",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            if (index < scannedPages.lastIndex) {
                                                val item = scannedPages.removeAt(index)
                                                scannedPages.add(index + 1, item)
                                            }
                                        },
                                        enabled = index < scannedPages.lastIndex,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Rounded.ArrowForward,
                                            contentDescription = "Move page right",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            scannedPages.removeAt(index)
                                            exportedFiles = emptyList()
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.Delete,
                                            contentDescription = "Delete page",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = triggerCamera,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Scan Another Page")
                }

                OutlinedTextField(
                    value = documentName,
                    onValueChange = { documentName = it },
                    label = { Text("Export Filename") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        scope.launch {
                            busy = true
                            busyMessage = "Creating scanned PDF…"
                            val res = withContext(Dispatchers.IO) {
                                runCatching {
                                    PdfToolkitEngine.bitmapsToPdf(
                                        context = context,
                                        bitmaps = scannedPages.toList(),
                                        customName = documentName
                                    )
                                }
                            }
                            busy = false
                            res.onSuccess { exportedFiles = listOf(it) }
                                .onFailure { snackbar.showSnackbar(it.message ?: "PDF export failed.") }
                        }
                    },
                    enabled = !busy,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("scanner_export_pdf_button")
                ) {
                    Icon(Icons.Outlined.PictureAsPdf, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Export ${scannedPages.size} Page(s) as PDF")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            scope.launch {
                                busy = true
                                busyMessage = "Exporting JPG images…"
                                val res = withContext(Dispatchers.IO) {
                                    runCatching {
                                        DocumentScannerEngine.exportPagesAsImages(
                                            context = context,
                                            pages = scannedPages.toList(),
                                            outputFormat = OutputFormat.JPG,
                                            baseName = documentName
                                        )
                                    }
                                }
                                busy = false
                                res.onSuccess { exportedFiles = it }
                                    .onFailure { snackbar.showSnackbar(it.message ?: "Image export failed.") }
                            }
                        },
                        enabled = !busy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("Export JPG")
                    }
                    FilledTonalButton(
                        onClick = {
                            scope.launch {
                                busy = true
                                busyMessage = "Exporting PNG images…"
                                val res = withContext(Dispatchers.IO) {
                                    runCatching {
                                        DocumentScannerEngine.exportPagesAsImages(
                                            context = context,
                                            pages = scannedPages.toList(),
                                            outputFormat = OutputFormat.PNG,
                                            baseName = documentName
                                        )
                                    }
                                }
                                busy = false
                                res.onSuccess { exportedFiles = it }
                                    .onFailure { snackbar.showSnackbar(it.message ?: "Image export failed.") }
                            }
                        },
                        enabled = !busy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("Export PNG")
                    }
                }
            }
        }

        if (exportedFiles.isNotEmpty()) {
            UnifiedExportCard(
                items = exportedFiles,
                snackbarHostState = snackbar,
                headline = if (exportedFiles.first().isImage) "Scanned images ready" else "Scanned PDF ready"
            )
        }
    }
}

@Composable
private fun CornerAdjustmentCanvas(
    bitmap: Bitmap,
    corners: List<NormalizedPoint>,
    onCornersChange: (List<NormalizedPoint>) -> Unit
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    var activeHandle by remember { mutableIntStateOf(-1) }
    val density = LocalDensity.current

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF10131C),
        modifier = Modifier
            .fillMaxWidth()
            .height(340.dp)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val boxW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
            val boxH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
            val bmpW = bitmap.width.coerceAtLeast(1).toFloat()
            val bmpH = bitmap.height.coerceAtLeast(1).toFloat()

            // Compute exact ContentScale.Fit rectangle inside box
            val fitScale = min(boxW / bmpW, boxH / bmpH)
            val drawW = bmpW * fitScale
            val drawH = bmpH * fitScale
            val offsetX = (boxW - drawW) / 2f
            val offsetY = (boxH - drawH) / 2f

            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Document photo for corner adjustment",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(corners, drawW, drawH, offsetX, offsetY) {
                        detectDragGestures(
                            onDragStart = { start ->
                                var bestIdx = -1
                                var bestDist = Float.MAX_VALUE
                                corners.forEachIndexed { idx, pt ->
                                    val px = offsetX + pt.x * drawW
                                    val py = offsetY + pt.y * drawH
                                    val d = hypot(start.x - px, start.y - py)
                                    if (d < bestDist && d <= 96f) {
                                        bestDist = d
                                        bestIdx = idx
                                    }
                                }
                                activeHandle = bestIdx
                            },
                            onDragEnd = { activeHandle = -1 },
                            onDragCancel = { activeHandle = -1 },
                            onDrag = { change, dragAmount ->
                                if (activeHandle in 0..3) {
                                    change.consume()
                                    val updated = corners.toMutableList()
                                    val curr = updated[activeHandle]
                                    val nx = ((curr.x * drawW + dragAmount.x) / drawW).coerceIn(0f, 1f)
                                    val ny = ((curr.y * drawH + dragAmount.y) / drawH).coerceIn(0f, 1f)
                                    updated[activeHandle] = NormalizedPoint(nx, ny)
                                    onCornersChange(updated)
                                }
                            }
                        )
                    }
            ) {
                if (corners.size == 4) {
                    val pts = corners.map { pt ->
                        Offset(offsetX + pt.x * drawW, offsetY + pt.y * drawH)
                    }
                    val path = Path().apply {
                        moveTo(pts[0].x, pts[0].y)
                        lineTo(pts[1].x, pts[1].y)
                        lineTo(pts[2].x, pts[2].y)
                        lineTo(pts[3].x, pts[3].y)
                        close()
                    }
                    drawPath(path = path, color = primaryColor.copy(alpha = 0.16f))
                    drawPath(path = path, color = primaryColor, style = Stroke(width = 5f))

                    pts.forEachIndexed { idx, center ->
                        val radius = if (idx == activeHandle) 24f else 18f
                        drawCircle(color = Color.White, radius = radius + 4f, center = center)
                        drawCircle(color = primaryColor, radius = radius, center = center)
                    }
                }
            }
        }
    }
}
