package com.example.ui.tools

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.example.ui.components.FullScreenImageViewerDialog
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
    var fullScreenPageIndex by remember { mutableStateOf<Int?>(null) }
    var showFullScreenEnhancedZoom by remember { mutableStateOf(false) }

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

    val triggerPerspectiveFix: () -> Unit = {
        val photo = rawPhotoBitmap
        if (photo != null && !busy) {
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
        }
    }

    val triggerAddEnhancedPage: () -> Unit = {
        val preview = enhancedBitmap
        if (preview != null && !busy) {
            scannedPages.add(preview)
            rawPhotoBitmap = null
            warpedBitmap = null
            enhancedBitmap = null
            stage = ScannerStage.CAPTURE_OR_PAGES
            exportedFiles = emptyList()
            scope.launch {
                snackbar.showSnackbar("Added page ${scannedPages.size} to scan")
            }
        }
    }

    // ── FULL-SCREEN CORNER ADJUSTMENT / CROP WORKSPACE ──────────────────────────────
    if (stage == ScannerStage.ADJUST_CORNERS && rawPhotoBitmap != null) {
        val photo = rawPhotoBitmap!!
        BackHandler {
            rawPhotoBitmap = null
            stage = ScannerStage.CAPTURE_OR_PAGES
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF060911))
                .testTag("scanner_fullscreen_crop_workspace")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Compact Edge-to-Edge Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LiquidGlassIconButton(
                        onClick = {
                            rawPhotoBitmap = null
                            stage = ScannerStage.CAPTURE_OR_PAGES
                        },
                        backdrop = null,
                        modifier = Modifier.testTag("scanner_crop_back_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Cancel corner adjustment",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Adjust Document Corners",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Drag the 4 corners onto the page edges",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    LiquidGlassButton(
                        onClick = { corners = DocumentScannerEngine.fullFrameCorners() },
                        tone = GlassTone.Neutral,
                        cornerRadius = 14.dp,
                        backdrop = null,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("scanner_full_frame_button")
                    ) {
                        Text("Full", style = MaterialTheme.typography.labelMedium, color = Color.White)
                    }
                }

                // Full-screen interactive document cropper
                CornerAdjustmentCanvas(
                    bitmap = photo,
                    corners = corners,
                    onCornersChange = { corners = it },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                )

                // Compact Bottom Glass Controls
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LiquidGlassButton(
                        onClick = triggerCamera,
                        enabled = !busy,
                        tone = GlassTone.Neutral,
                        cornerRadius = 16.dp,
                        backdrop = null,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                        modifier = Modifier.height(50.dp)
                    ) {
                        Icon(Icons.Outlined.CameraAlt, contentDescription = "Retake photo", modifier = Modifier.size(18.dp))
                    }
                    LiquidGlassButton(
                        onClick = {
                            scope.launch {
                                corners = withContext(Dispatchers.Default) {
                                    DocumentScannerEngine.detectDocumentCorners(photo)
                                }
                            }
                        },
                        enabled = !busy,
                        tone = GlassTone.Elevated,
                        cornerRadius = 16.dp,
                        backdrop = null,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        modifier = Modifier.height(50.dp)
                    ) {
                        Text("Auto", style = MaterialTheme.typography.labelLarge)
                    }
                    LiquidGlassButton(
                        onClick = triggerPerspectiveFix,
                        enabled = !busy,
                        tone = GlassTone.Amber,
                        cornerRadius = 18.dp,
                        backdrop = null,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("scanner_apply_crop_button")
                    ) {
                        Icon(Icons.Outlined.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Crop & Enhance", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
            }

            if (busy) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    LiquidGlassCard(
                        cornerRadius = 22.dp,
                        tone = GlassTone.Cobalt,
                        backdrop = null,
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 18.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                            Text(busyMessage, style = MaterialTheme.typography.titleSmall, color = Color.White)
                        }
                    }
                }
            }

            SnackbarHost(
                hostState = snackbar,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 84.dp)
            )
        }
        return
    }

    // ── FULL-SCREEN ENHANCE & FILTER PREVIEW WORKSPACE ──────────────────────────────
    if (stage == ScannerStage.ENHANCE_PREVIEW && (enhancedBitmap != null || warpedBitmap != null)) {
        val displayBmp = enhancedBitmap ?: warpedBitmap!!
        BackHandler { stage = ScannerStage.ADJUST_CORNERS }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF060911))
                .testTag("scanner_fullscreen_enhance_workspace")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LiquidGlassIconButton(
                        onClick = { stage = ScannerStage.ADJUST_CORNERS },
                        backdrop = null,
                        modifier = Modifier.testTag("scanner_enhance_back_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to corner crop",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Enhance Document",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${selectedFilter.label} • ${if (removeShadows) "Shadow cleanup ON" else "Shadow cleanup OFF"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    LiquidGlassChip(
                        selected = removeShadows,
                        onClick = { removeShadows = !removeShadows },
                        label = "Clean BG",
                        selectedTone = GlassTone.Cobalt,
                        backdrop = null
                    )
                    LiquidGlassIconButton(
                        onClick = { showFullScreenEnhancedZoom = true },
                        backdrop = null
                    ) {
                        Icon(
                            Icons.Outlined.Fullscreen,
                            contentDescription = "Zoom enhanced scan",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Full-screen Enhanced Page Preview
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .clickable { showFullScreenEnhancedZoom = true },
                    contentAlignment = Alignment.Center
                ) {
                    val imgBmp = remember(displayBmp) { displayBmp.takeIf { !it.isRecycled }?.asImageBitmap() }
                    if (imgBmp != null) {
                        Image(
                            bitmap = imgBmp,
                            contentDescription = "Enhanced document scan preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(14.dp))
                        )
                    }
                    if (busy) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.Black.copy(alpha = 0.65f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Text(busyMessage, style = MaterialTheme.typography.labelMedium, color = Color.White)
                            }
                        }
                    }
                }

                // Bottom Filter Ribbon + Actions
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xE60B101C))
                        .navigationBarsPadding()
                        .padding(top = 10.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(ScanFilter.entries) { f ->
                            LiquidGlassChip(
                                selected = selectedFilter == f,
                                onClick = { selectedFilter = f },
                                label = f.label,
                                selectedTone = GlassTone.Cobalt,
                                backdrop = null
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LiquidGlassButton(
                            onClick = { stage = ScannerStage.ADJUST_CORNERS },
                            tone = GlassTone.Neutral,
                            cornerRadius = 16.dp,
                            backdrop = null,
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                        ) {
                            Icon(Icons.Outlined.Crop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Re-Crop", style = MaterialTheme.typography.labelLarge)
                        }
                        LiquidGlassButton(
                            onClick = triggerAddEnhancedPage,
                            enabled = !busy && enhancedBitmap != null,
                            tone = GlassTone.Emerald,
                            cornerRadius = 16.dp,
                            backdrop = null,
                            modifier = Modifier
                                .weight(1.4f)
                                .height(50.dp)
                                .testTag("scanner_add_page_button")
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add Page", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            if (showFullScreenEnhancedZoom) {
                FullScreenImageViewerDialog(
                    bitmap = displayBmp,
                    title = "Enhanced Scan Preview",
                    subtitle = selectedFilter.label,
                    onDismiss = { showFullScreenEnhancedZoom = false }
                )
            }
        }
        return
    }

    // ── MAIN CAPTURE & SCANNED PAGES HUB ────────────────────────────────────────────
    ToolScaffold(
        title = "Document Scanner",
        subtitle = "Edge detection, perspective fix & multi-page scan",
        onNavigateBack = onNavigateBack,
        snackbarHostState = snackbar,
        bottomContentPadding = 108.dp,
        floatingBottomOverlay = { backdrop ->
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                LiquidGlassFloatingBar(
                    backdrop = backdrop,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("scanner_floating_dock")
                ) {
                    LiquidGlassButton(
                        onClick = triggerCamera,
                        enabled = !busy,
                        tone = GlassTone.Cobalt,
                        cornerRadius = 18.dp,
                        backdrop = backdrop,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Icon(Icons.Outlined.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Scan Page", style = MaterialTheme.typography.labelLarge)
                    }
                    LiquidGlassButton(
                        onClick = {
                            galleryPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !busy,
                        tone = GlassTone.Neutral,
                        cornerRadius = 18.dp,
                        backdrop = backdrop,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Gallery", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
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
                LiquidGlassButton(
                    onClick = triggerCamera,
                    enabled = !busy,
                    tone = GlassTone.Cobalt,
                    cornerRadius = 16.dp,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("scanner_camera_button")
                ) {
                    Icon(Icons.Outlined.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Camera Scan")
                }
                LiquidGlassButton(
                    onClick = {
                        galleryPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    enabled = !busy,
                    tone = GlassTone.Elevated,
                    cornerRadius = 16.dp,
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
            LiquidGlassButton(
                onClick = { filePicker.launch(arrayOf("image/*")) },
                enabled = !busy,
                tone = GlassTone.Neutral,
                cornerRadius = 16.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Import Document Photo from Files")
            }
        }

        // Multi-page Liquid Glass tray & Export options
        if (scannedPages.isNotEmpty()) {
            ToolSectionCard(
                title = "Scanned Pages (${scannedPages.size})",
                icon = Icons.Outlined.AddAPhoto
            ) {
                Text(
                    text = "Tap any scanned page to inspect full screen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    itemsIndexed(scannedPages) { index, pageBmp ->
                        LiquidGlassCard(
                            cornerRadius = 18.dp,
                            tone = GlassTone.Elevated,
                            blurRadius = 14.dp,
                            enableLens = false,
                            contentPadding = PaddingValues(8.dp),
                            modifier = Modifier.width(136.dp)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(142.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.White)
                                        .clickable { fullScreenPageIndex = index }
                                ) {
                                    val bmp = remember(pageBmp) { pageBmp.takeIf { !it.isRecycled }?.asImageBitmap() }
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp,
                                            contentDescription = "Scanned page ${index + 1}",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color.Black.copy(alpha = 0.55f),
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Fullscreen,
                                            contentDescription = "Inspect page full screen",
                                            tint = Color.White,
                                            modifier = Modifier
                                                .padding(4.dp)
                                                .size(14.dp)
                                        )
                                    }
                                }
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

                LiquidGlassButton(
                    onClick = triggerCamera,
                    tone = GlassTone.Neutral,
                    cornerRadius = 16.dp,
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
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                LiquidGlassButton(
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
                    tone = GlassTone.Cobalt,
                    cornerRadius = 18.dp,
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
                    LiquidGlassButton(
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
                        tone = GlassTone.Elevated,
                        cornerRadius = 16.dp,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("Export JPG")
                    }
                    LiquidGlassButton(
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
                        tone = GlassTone.Elevated,
                        cornerRadius = 16.dp,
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

    val inspectIdx = fullScreenPageIndex
    if (inspectIdx != null && inspectIdx in scannedPages.indices) {
        FullScreenImageViewerDialog(
            bitmap = scannedPages[inspectIdx],
            title = "Scanned Page ${inspectIdx + 1}",
            subtitle = "Page ${inspectIdx + 1} of ${scannedPages.size} • Pinch to zoom",
            onDismiss = { fullScreenPageIndex = null }
        )
    }
}

@Composable
private fun CornerAdjustmentCanvas(
    bitmap: Bitmap,
    corners: List<NormalizedPoint>,
    onCornersChange: (List<NormalizedPoint>) -> Unit,
    modifier: Modifier = Modifier
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    var activeHandle by remember { mutableIntStateOf(-1) }
    val density = LocalDensity.current
    val insetPx = with(density) { 18.dp.toPx() }

    BoxWithConstraints(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF0A0E18))
    ) {
        val fullW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val fullH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val availW = (fullW - insetPx * 2f).coerceAtLeast(1f)
        val availH = (fullH - insetPx * 2f).coerceAtLeast(1f)
        val bmpW = bitmap.width.coerceAtLeast(1).toFloat()
        val bmpH = bitmap.height.coerceAtLeast(1).toFloat()

        val fitScale = min(availW / bmpW, availH / bmpH)
        val drawW = bmpW * fitScale
        val drawH = bmpH * fitScale
        val offsetX = (fullW - drawW) / 2f
        val offsetY = (fullH - drawH) / 2f

        val imgBmp = remember(bitmap) { bitmap.takeIf { !it.isRecycled }?.asImageBitmap() }
        if (imgBmp != null) {
            Image(
                bitmap = imgBmp,
                contentDescription = "Document photo for corner adjustment",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp)
            )
        }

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
                                if (d < bestDist && d <= 128f) {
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

                // Dim outside the document polygon using EvenOdd fill
                val scrimPath = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(Rect(0f, 0f, size.width, size.height))
                    moveTo(pts[0].x, pts[0].y)
                    lineTo(pts[1].x, pts[1].y)
                    lineTo(pts[2].x, pts[2].y)
                    lineTo(pts[3].x, pts[3].y)
                    close()
                }
                drawPath(path = scrimPath, color = Color.Black.copy(alpha = 0.56f))

                // Document quad outline
                val quadPath = Path().apply {
                    moveTo(pts[0].x, pts[0].y)
                    lineTo(pts[1].x, pts[1].y)
                    lineTo(pts[2].x, pts[2].y)
                    lineTo(pts[3].x, pts[3].y)
                    close()
                }
                drawPath(
                    path = quadPath,
                    color = primaryColor,
                    style = Stroke(width = 6f, cap = StrokeCap.Round)
                )

                // Subtle edge midpoints / perspective guide lines
                val topMid = Offset((pts[0].x + pts[1].x) / 2f, (pts[0].y + pts[1].y) / 2f)
                val botMid = Offset((pts[3].x + pts[2].x) / 2f, (pts[3].y + pts[2].y) / 2f)
                val leftMid = Offset((pts[0].x + pts[3].x) / 2f, (pts[0].y + pts[3].y) / 2f)
                val rightMid = Offset((pts[1].x + pts[2].x) / 2f, (pts[1].y + pts[2].y) / 2f)
                drawLine(Color.White.copy(alpha = 0.25f), topMid, botMid, strokeWidth = 2f)
                drawLine(Color.White.copy(alpha = 0.25f), leftMid, rightMid, strokeWidth = 2f)

                // Crisp corner handles with active halo
                pts.forEachIndexed { idx, center ->
                    val isActive = idx == activeHandle
                    if (isActive) {
                        drawCircle(
                            color = primaryColor.copy(alpha = 0.28f),
                            radius = 48f,
                            center = center
                        )
                    }
                    val radius = if (isActive) 24f else 18f
                    drawCircle(color = Color.White, radius = radius + 5f, center = center)
                    drawCircle(color = primaryColor, radius = radius, center = center)
                    drawCircle(color = Color.White, radius = 5f, center = center)
                }
            }
        }
    }
}
