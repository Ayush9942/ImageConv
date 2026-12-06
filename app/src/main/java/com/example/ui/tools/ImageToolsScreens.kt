package com.example.ui.tools

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Rotate90DegreesCw
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.ExportableFile
import com.example.data.ImageStorageRepository
import com.example.data.OutputFormat
import com.example.data.ToolkitExportHelper
import com.example.tools.image.ExifMetadata
import com.example.tools.image.ImageEditParams
import com.example.tools.image.ImageFilterPreset
import com.example.tools.image.ImageToolkitEngine
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.ProcessingBanner
import com.example.ui.components.QuickImageEditDialog
import com.example.ui.components.ToolScaffold
import com.example.ui.components.ToolSectionCard
import com.example.ui.components.UnifiedExportCard
import com.example.ui.components.quickRotateImageUri
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.hypot
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------
// 1. IMAGE COMPRESSOR (Custom Quality + Target File Size in KB + Batch)
// ---------------------------------------------------------------------------
@Composable
fun ImageCompressorScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var useTargetSize by remember { mutableStateOf(false) }
    var quality by remember { mutableIntStateOf(75) }
    var targetKbText by remember { mutableStateOf("250") }
    var outputFormat by remember { mutableStateOf(OutputFormat.JPG) }
    var customName by remember { mutableStateOf("") }
    var processing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<ExportableFile>>(emptyList()) }
    var editingIndex by remember { mutableStateOf<Int?>(null) }

    val loadPreview: (List<Uri>) -> Unit = { uris ->
        selectedUris = uris
        results = emptyList()
        errorMsg = null
        if (uris.size == 1) {
            customName = "${ImageStorageRepository.stripExtension(ToolkitExportHelper.queryDisplayName(context, uris.first(), "image"))}_compressed"
        } else {
            customName = ""
        }
        scope.launch {
            val bmp = withContext(Dispatchers.IO) {
                uris.firstOrNull()?.let { ImageToolkitEngine.decodeBoundedBitmap(context, it, 900) }
            }
            previewBitmap = bmp
        }
    }

    val multiGalleryPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(20)
    ) { uris -> if (uris.isNotEmpty()) loadPreview(uris) }

    val multiFilePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> if (uris.isNotEmpty()) loadPreview(uris) }

    ToolScaffold(
        title = "Image Compressor",
        subtitle = "Custom quality or target file size",
        onNavigateBack = onNavigateBack,
        snackbarHostState = snackbarHostState
    ) {
        ErrorBannerCard(message = errorMsg, onDismiss = { errorMsg = null })

        ToolSectionCard(title = "Select Images (Batch Supported)", icon = Icons.Outlined.PhotoLibrary) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { multiGalleryPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("compressor_pick_gallery")
                ) {
                    Icon(Icons.Outlined.PhotoLibrary, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Gallery")
                }
                FilledTonalButton(
                    onClick = { multiFilePicker.launch(arrayOf("image/*")) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("compressor_pick_files")
                ) {
                    Icon(Icons.Outlined.FolderOpen, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Files")
                }
            }

            if (selectedUris.isNotEmpty()) {
                val totalKb = remember(selectedUris) {
                    selectedUris.sumOf { ToolkitExportHelper.querySizeBytes(context, it) }
                }
                Text(
                    text = "${selectedUris.size} image(s) selected • ${ImageStorageRepository.formatFileSize(totalKb)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                previewBitmap?.let { bmp ->
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Selected image preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { editingIndex = 0 },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(46.dp).testTag("compressor_edit_crop_button")
                    ) {
                        Icon(Icons.Outlined.Crop, null, Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (selectedUris.size > 1) "Edit First Image" else "Edit & Crop")
                    }
                    OutlinedButton(
                        onClick = {
                            val first = selectedUris.firstOrNull() ?: return@OutlinedButton
                            scope.launch {
                                val rotated = quickRotateImageUri(context, first)
                                if (rotated != null) {
                                    loadPreview(selectedUris.mapIndexed { i, u -> if (i == 0) rotated else u })
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(46.dp)
                    ) {
                        Icon(Icons.Outlined.Rotate90DegreesCw, null, Modifier.size(17.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("90°")
                    }
                }
            }
        }

        val compEditIdx = editingIndex
        if (compEditIdx != null && compEditIdx in selectedUris.indices) {
            QuickImageEditDialog(
                sourceUri = selectedUris[compEditIdx],
                title = "Edit & Crop Before Compressing",
                onDismiss = { editingIndex = null },
                onApplied = { editedUri ->
                    editingIndex = null
                    loadPreview(selectedUris.mapIndexed { i, u -> if (i == compEditIdx) editedUri else u })
                }
            )
        }

        if (selectedUris.isNotEmpty()) {
            ToolSectionCard(title = "Compression Settings", icon = Icons.Outlined.Compress) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(OutputFormat.JPG, OutputFormat.WEBP).forEach { fmt ->
                        FilterChip(
                            selected = outputFormat == fmt,
                            onClick = { outputFormat = fmt },
                            label = { Text(fmt.displayName) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Compress to target file size (KB)", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = useTargetSize, onCheckedChange = { useTargetSize = it })
                }

                if (useTargetSize) {
                    OutlinedTextField(
                        value = targetKbText,
                        onValueChange = { targetKbText = it.filter { ch -> ch.isDigit() }.take(5) },
                        label = { Text("Target max size (KB)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("100", "250", "500", "1000").forEach { preset ->
                            FilterChip(
                                selected = targetKbText == preset,
                                onClick = { targetKbText = preset },
                                label = { Text("$preset KB") }
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Compression Quality", style = MaterialTheme.typography.bodyMedium)
                        Text("$quality%", style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily))
                    }
                    Slider(
                        value = quality.toFloat(),
                        onValueChange = { quality = it.roundToInt() },
                        valueRange = 5f..100f
                    )
                }

                if (selectedUris.size == 1) {
                    OutlinedTextField(
                        value = customName,
                        onValueChange = { customName = it },
                        label = { Text("Custom output filename") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Button(
                onClick = {
                    scope.launch {
                        processing = true
                        errorMsg = null
                        results = emptyList()
                        progress = 0.05f
                        try {
                            val targetKb = if (useTargetSize) targetKbText.toIntOrNull()?.coerceAtLeast(10) else null
                            val outputs = withContext(Dispatchers.IO) {
                                ToolkitExportHelper.clearExportsSubfolder(context, "compressor")
                                selectedUris.mapIndexed { index, uri ->
                                    val item = ImageToolkitEngine.compressImage(
                                        context = context,
                                        uri = uri,
                                        outputFormat = outputFormat,
                                        quality = quality,
                                        targetSizeKb = targetKb,
                                        customName = if (selectedUris.size == 1) customName else null
                                    )
                                    progress = (index + 1f) / selectedUris.size.toFloat()
                                    item
                                }
                            }
                            results = outputs
                        } catch (e: Exception) {
                            errorMsg = e.message ?: "Compression failed."
                        } finally {
                            processing = false
                        }
                    }
                },
                enabled = !processing,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(54.dp).testTag("compress_run_button")
            ) {
                Icon(Icons.Outlined.Compress, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (selectedUris.size > 1) "Compress ${selectedUris.size} Images" else "Compress Image")
            }
        }

        if (processing) {
            ProcessingBanner(message = "Compressing images…", progress = progress)
        }

        UnifiedExportCard(items = results, snackbarHostState = snackbarHostState)
    }
}

// ---------------------------------------------------------------------------
// 2. IMAGE RESIZER (Custom Dimensions, Aspect Ratio Lock, Presets, Batch)
// ---------------------------------------------------------------------------
@Composable
fun ImageResizerScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var origWidth by remember { mutableIntStateOf(0) }
    var origHeight by remember { mutableIntStateOf(0) }
    var widthText by remember { mutableStateOf("1080") }
    var heightText by remember { mutableStateOf("1080") }
    var lockAspect by remember { mutableStateOf(true) }
    var outputFormat by remember { mutableStateOf(OutputFormat.PNG) }
    var customName by remember { mutableStateOf("") }
    var processing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<ExportableFile>>(emptyList()) }
    var editingIndex by remember { mutableStateOf<Int?>(null) }

    val loadSelection: (List<Uri>) -> Unit = { uris ->
        selectedUris = uris
        results = emptyList()
        errorMsg = null
        scope.launch {
            val info = withContext(Dispatchers.IO) {
                val first = uris.firstOrNull() ?: return@withContext null
                val (full, _) = runCatching { ImageToolkitEngine.decodeFullBitmap(context, first) }.getOrNull() ?: return@withContext null
                val w = full.width
                val h = full.height
                full.recycle()
                val prev = ImageToolkitEngine.decodeBoundedBitmap(context, first, 900)
                Triple(w, h, prev)
            }
            if (info != null) {
                origWidth = info.first
                origHeight = info.second
                widthText = origWidth.toString()
                heightText = origHeight.toString()
                previewBitmap = info.third
                customName = if (uris.size == 1) {
                    "${ImageStorageRepository.stripExtension(ToolkitExportHelper.queryDisplayName(context, uris.first(), "image"))}_resized"
                } else ""
            }
        }
    }

    val multiGallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) {
        if (it.isNotEmpty()) loadSelection(it)
    }
    val multiFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        if (it.isNotEmpty()) loadSelection(it)
    }

    ToolScaffold(
        title = "Image Resizer",
        subtitle = "Custom dimensions & aspect ratio",
        onNavigateBack = onNavigateBack,
        snackbarHostState = snackbarHostState
    ) {
        ErrorBannerCard(message = errorMsg, onDismiss = { errorMsg = null })

        ToolSectionCard(title = "Select Images (Batch Supported)", icon = Icons.Outlined.PhotoLibrary) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { multiGallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) { Text("Gallery") }
                FilledTonalButton(
                    onClick = { multiFiles.launch(arrayOf("image/*")) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) { Text("Files") }
            }
            if (selectedUris.isNotEmpty()) {
                Text(
                    text = "${selectedUris.size} image(s) • Original: $origWidth × $origHeight px",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                previewBitmap?.let { bmp ->
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { editingIndex = 0 },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(46.dp).testTag("resizer_edit_crop_button")
                    ) {
                        Icon(Icons.Outlined.Crop, null, Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (selectedUris.size > 1) "Edit First Image" else "Edit & Crop")
                    }
                    OutlinedButton(
                        onClick = {
                            val first = selectedUris.firstOrNull() ?: return@OutlinedButton
                            scope.launch {
                                val rotated = quickRotateImageUri(context, first)
                                if (rotated != null) {
                                    loadSelection(selectedUris.mapIndexed { i, u -> if (i == 0) rotated else u })
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(46.dp)
                    ) {
                        Icon(Icons.Outlined.Rotate90DegreesCw, null, Modifier.size(17.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("90°")
                    }
                }
            }
        }

        val resEditIdx = editingIndex
        if (resEditIdx != null && resEditIdx in selectedUris.indices) {
            QuickImageEditDialog(
                sourceUri = selectedUris[resEditIdx],
                title = "Edit & Crop Before Resizing",
                onDismiss = { editingIndex = null },
                onApplied = { editedUri ->
                    editingIndex = null
                    loadSelection(selectedUris.mapIndexed { i, u -> if (i == resEditIdx) editedUri else u })
                }
            )
        }

        if (selectedUris.isNotEmpty()) {
            ToolSectionCard(title = "Target Dimensions", icon = Icons.Outlined.AspectRatio) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = widthText,
                        onValueChange = { input ->
                            val clean = input.filter { it.isDigit() }.take(5)
                            widthText = clean
                            val wVal = clean.toIntOrNull()
                            if (lockAspect && wVal != null && origWidth > 0 && origHeight > 0) {
                                heightText = ((wVal.toDouble() * origHeight) / origWidth).roundToInt().coerceAtLeast(1).toString()
                            }
                        },
                        label = { Text("Width (px)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = heightText,
                        onValueChange = { input ->
                            val clean = input.filter { it.isDigit() }.take(5)
                            heightText = clean
                            val hVal = clean.toIntOrNull()
                            if (lockAspect && hVal != null && origWidth > 0 && origHeight > 0) {
                                widthText = ((hVal.toDouble() * origWidth) / origHeight).roundToInt().coerceAtLeast(1).toString()
                            }
                        },
                        label = { Text("Height (px)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(if (lockAspect) Icons.Outlined.Lock else Icons.Outlined.LockOpen, null, Modifier.size(18.dp))
                        Text("Lock aspect ratio", style = MaterialTheme.typography.bodyMedium)
                    }
                    Switch(checked = lockAspect, onCheckedChange = { lockAspect = it })
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(25, 50, 75, 150).forEach { pct ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                if (origWidth > 0 && origHeight > 0) {
                                    widthText = (origWidth * pct / 100f).roundToInt().coerceAtLeast(1).toString()
                                    heightText = (origHeight * pct / 100f).roundToInt().coerceAtLeast(1).toString()
                                }
                            },
                            label = { Text("$pct%") }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(OutputFormat.PNG, OutputFormat.JPG, OutputFormat.WEBP).forEach { fmt ->
                        FilterChip(
                            selected = outputFormat == fmt,
                            onClick = { outputFormat = fmt },
                            label = { Text(fmt.displayName) }
                        )
                    }
                }

                if (selectedUris.size == 1) {
                    OutlinedTextField(
                        value = customName,
                        onValueChange = { customName = it },
                        label = { Text("Custom output filename") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Button(
                onClick = {
                    val w = widthText.toIntOrNull()
                    val h = heightText.toIntOrNull()
                    if (w == null || h == null || w <= 0 || h <= 0) {
                        errorMsg = "Please enter valid positive width and height."
                        return@Button
                    }
                    scope.launch {
                        processing = true
                        errorMsg = null
                        results = emptyList()
                        progress = 0.05f
                        try {
                            val outputs = withContext(Dispatchers.IO) {
                                ToolkitExportHelper.clearExportsSubfolder(context, "resizer")
                                selectedUris.mapIndexed { idx, uri ->
                                    val item = ImageToolkitEngine.resizeImage(
                                        context = context,
                                        uri = uri,
                                        targetWidth = w,
                                        targetHeight = h,
                                        outputFormat = outputFormat,
                                        quality = 92,
                                        customName = if (selectedUris.size == 1) customName else null
                                    )
                                    progress = (idx + 1f) / selectedUris.size.toFloat()
                                    item
                                }
                            }
                            results = outputs
                        } catch (e: Exception) {
                            errorMsg = e.message ?: "Resize failed."
                        } finally {
                            processing = false
                        }
                    }
                },
                enabled = !processing,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(54.dp)
            ) {
                Icon(Icons.Outlined.AspectRatio, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (selectedUris.size > 1) "Resize ${selectedUris.size} Images" else "Resize Image")
            }
        }

        if (processing) ProcessingBanner("Resizing images…", progress)
        UnifiedExportCard(items = results, snackbarHostState = snackbarHostState)
    }
}

// ---------------------------------------------------------------------------
// 3. IMAGE EDITOR (Liquid Glass Floating Toolbar, Interactive Crop, Transform, Filters, Adjust)
// ---------------------------------------------------------------------------
private enum class ImageEditorTab(val label: String) {
    TRANSFORM("Transform"),
    FILTERS("Filters"),
    ADJUST("Adjust"),
    EXPORT("Export")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImageEditorScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var basePreview by remember { mutableStateOf<Bitmap?>(null) }
    var editedPreview by remember { mutableStateOf<Bitmap?>(null) }
    var params by remember { mutableStateOf(ImageEditParams()) }
    var cropMode by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf(ImageEditorTab.TRANSFORM) }
    var outputFormat by remember { mutableStateOf(OutputFormat.PNG) }
    var customName by remember { mutableStateOf("") }
    var processing by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var exportResult by remember { mutableStateOf<List<ExportableFile>>(emptyList()) }

    // Recompute live preview with short debounce so dragging sliders stays silky 60fps
    LaunchedEffect(basePreview, params, cropMode) {
        val base = basePreview ?: return@LaunchedEffect
        delay(35)
        val previewParams = if (cropMode) {
            params.copy(cropLeft = 0f, cropTop = 0f, cropRight = 1f, cropBottom = 1f)
        } else {
            params
        }
        val rendered = withContext(Dispatchers.Default) {
            runCatching { ImageToolkitEngine.applyEdits(base, previewParams) }.getOrNull()
        }
        if (rendered != null) {
            editedPreview = rendered
        }
    }

    val loadImage: (Uri) -> Unit = { uri ->
        selectedUri = uri
        params = ImageEditParams()
        cropMode = false
        activeTab = ImageEditorTab.TRANSFORM
        exportResult = emptyList()
        errorMsg = null
        customName = "${ImageStorageRepository.stripExtension(ToolkitExportHelper.queryDisplayName(context, uri, "edited"))}_edited"
        scope.launch {
            val bmp = withContext(Dispatchers.IO) {
                ImageToolkitEngine.decodeBoundedBitmap(context, uri, 1080)
            }
            if (bmp == null) {
                errorMsg = "Could not load selected image."
            } else {
                basePreview = bmp
            }
        }
    }

    val galleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) loadImage(uri)
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) loadImage(uri)
    }

    val triggerRenderExport: () -> Unit = {
        val uri = selectedUri
        if (uri != null && !processing) {
            cropMode = false
            scope.launch {
                processing = true
                errorMsg = null
                try {
                    val item = withContext(Dispatchers.IO) {
                        ToolkitExportHelper.clearExportsSubfolder(context, "editor")
                        ImageToolkitEngine.exportEditedImage(context, uri, params, outputFormat, 94, customName)
                    }
                    exportResult = listOf(item)
                } catch (e: Exception) {
                    errorMsg = e.message ?: "Failed to render edited image."
                } finally {
                    processing = false
                }
            }
        }
    }

    ToolScaffold(
        title = "Image Editor",
        subtitle = "Crop, transform, adjust & filter",
        onNavigateBack = onNavigateBack,
        snackbarHostState = snackbarHostState,
        bottomContentPadding = if (selectedUri != null) 108.dp else 28.dp,
        floatingBottomOverlay = if (selectedUri != null) {
            { backdrop ->
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    com.example.ui.glass.LiquidGlassFloatingBar(
                        backdrop = backdrop,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("editor_floating_toolbar")
                    ) {
                        ImageEditorTab.entries.forEach { tab ->
                            com.example.ui.glass.LiquidGlassChip(
                                selected = activeTab == tab,
                                onClick = {
                                    activeTab = tab
                                    if (tab != ImageEditorTab.TRANSFORM) cropMode = false
                                },
                                label = tab.label,
                                selectedTone = if (tab == ImageEditorTab.EXPORT) {
                                    com.example.ui.glass.GlassTone.Amber
                                } else {
                                    com.example.ui.glass.GlassTone.Cobalt
                                },
                                backdrop = backdrop
                            )
                        }
                    }
                }
            }
        } else {
            null
        }
    ) {
        ErrorBannerCard(message = errorMsg, onDismiss = { errorMsg = null })

        if (selectedUri == null) {
            ToolSectionCard(title = "Choose an Image to Edit", icon = Icons.Outlined.PhotoLibrary) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    com.example.ui.glass.LiquidGlassButton(
                        onClick = { galleryPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        tone = com.example.ui.glass.GlassTone.Cobalt,
                        cornerRadius = 16.dp,
                        modifier = Modifier.weight(1f).height(50.dp)
                    ) { Text("Gallery") }
                    com.example.ui.glass.LiquidGlassButton(
                        onClick = { filePicker.launch(arrayOf("image/*")) },
                        tone = com.example.ui.glass.GlassTone.Elevated,
                        cornerRadius = 16.dp,
                        modifier = Modifier.weight(1f).height(50.dp)
                    ) { Text("Files") }
                }
            }
        } else {
            // Live Refractive Glass Preview Frame + Interactive Crop Overlay
            com.example.ui.glass.LiquidGlassCard(
                cornerRadius = 26.dp,
                tone = com.example.ui.glass.GlassTone.Neutral,
                elevatedShadow = true,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(276.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.Black.copy(alpha = 0.28f)),
                        contentAlignment = Alignment.Center
                    ) {
                        val bmp = editedPreview ?: basePreview
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Edited image preview",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        if (cropMode) {
                            InteractiveCropOverlay(
                                left = params.cropLeft,
                                top = params.cropTop,
                                right = params.cropRight,
                                bottom = params.cropBottom,
                                onCropChange = { l, t, r, b ->
                                    params = params.copy(cropLeft = l, cropTop = t, cropRight = r, cropBottom = b)
                                }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        com.example.ui.glass.LiquidGlassChip(
                            selected = cropMode,
                            onClick = {
                                cropMode = !cropMode
                                if (cropMode) activeTab = ImageEditorTab.TRANSFORM
                            },
                            label = if (cropMode) "Done Crop" else "Crop Frame",
                            selectedTone = com.example.ui.glass.GlassTone.Amber
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            com.example.ui.glass.LiquidGlassButton(
                                onClick = { params = ImageEditParams(); cropMode = false; exportResult = emptyList() },
                                tone = com.example.ui.glass.GlassTone.Neutral,
                                cornerRadius = 14.dp,
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Rounded.Refresh, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Reset", style = MaterialTheme.typography.labelMedium)
                            }
                            com.example.ui.glass.LiquidGlassButton(
                                onClick = { galleryPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                tone = com.example.ui.glass.GlassTone.Neutral,
                                cornerRadius = 14.dp,
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text("Change", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }

            // Smooth Animated Glass Editing Mode Panels
            androidx.compose.animation.AnimatedContent(
                targetState = activeTab,
                label = "imageEditorModePanel"
            ) { tab ->
                when (tab) {
                    ImageEditorTab.TRANSFORM -> {
                        ToolSectionCard(title = "Crop & Transform", icon = Icons.Outlined.Rotate90DegreesCw) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                com.example.ui.glass.LiquidGlassButton(
                                    onClick = { params = params.copy(rotationDegrees = (params.rotationDegrees + 90) % 360) },
                                    tone = com.example.ui.glass.GlassTone.Elevated,
                                    cornerRadius = 14.dp,
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Outlined.Rotate90DegreesCw, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Rotate 90°", style = MaterialTheme.typography.labelMedium)
                                }
                                com.example.ui.glass.LiquidGlassButton(
                                    onClick = { params = params.copy(flipHorizontal = !params.flipHorizontal) },
                                    tone = if (params.flipHorizontal) com.example.ui.glass.GlassTone.Cobalt else com.example.ui.glass.GlassTone.Elevated,
                                    cornerRadius = 14.dp,
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Outlined.Flip, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Flip H", style = MaterialTheme.typography.labelMedium)
                                }
                                com.example.ui.glass.LiquidGlassButton(
                                    onClick = { params = params.copy(flipVertical = !params.flipVertical) },
                                    tone = if (params.flipVertical) com.example.ui.glass.GlassTone.Cobalt else com.example.ui.glass.GlassTone.Elevated,
                                    cornerRadius = 14.dp,
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Flip V", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            Text(
                                text = "Rotation: ${params.rotationDegrees}°  •  Toggle Crop Frame above to drag custom corners.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    ImageEditorTab.FILTERS -> {
                        ToolSectionCard(title = "Studio Filters", icon = Icons.Rounded.AutoFixHigh) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ImageFilterPreset.entries.forEach { preset ->
                                    com.example.ui.glass.LiquidGlassChip(
                                        selected = params.filter == preset,
                                        onClick = { params = params.copy(filter = preset) },
                                        label = preset.label
                                    )
                                }
                            }
                        }
                    }

                    ImageEditorTab.ADJUST -> {
                        ToolSectionCard(title = "Light & Color Adjustments", icon = Icons.Outlined.Tune) {
                            LabeledSlider("Brightness", params.brightness, -100f..100f, "${params.brightness.roundToInt()}") {
                                params = params.copy(brightness = it)
                            }
                            LabeledSlider("Contrast", params.contrast, 0.5f..2.0f, String.format("%.2fx", params.contrast)) {
                                params = params.copy(contrast = it)
                            }
                            LabeledSlider("Saturation", params.saturation, 0f..2.0f, String.format("%.2fx", params.saturation)) {
                                params = params.copy(saturation = it)
                            }
                        }
                    }

                    ImageEditorTab.EXPORT -> {
                        ToolSectionCard(title = "Export Settings", icon = Icons.Rounded.Save) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(OutputFormat.PNG, OutputFormat.JPG, OutputFormat.WEBP).forEach { fmt ->
                                    com.example.ui.glass.LiquidGlassChip(
                                        selected = outputFormat == fmt,
                                        onClick = { outputFormat = fmt },
                                        label = fmt.displayName
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = customName,
                                onValueChange = { customName = it },
                                label = { Text("Output filename") },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            com.example.ui.glass.LiquidGlassButton(
                                onClick = triggerRenderExport,
                                enabled = !processing,
                                tone = com.example.ui.glass.GlassTone.Cobalt,
                                cornerRadius = 18.dp,
                                modifier = Modifier.fillMaxWidth().height(54.dp)
                            ) {
                                Icon(Icons.Rounded.Save, null, Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Apply & Render Full Resolution")
                            }
                        }
                    }
                }
            }

            if (activeTab != ImageEditorTab.EXPORT) {
                com.example.ui.glass.LiquidGlassButton(
                    onClick = triggerRenderExport,
                    enabled = !processing,
                    tone = com.example.ui.glass.GlassTone.Cobalt,
                    cornerRadius = 18.dp,
                    modifier = Modifier.fillMaxWidth().height(54.dp)
                ) {
                    Icon(Icons.Rounded.Save, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Apply & Render Full Resolution")
                }
            }

            if (processing) ProcessingBanner("Applying edits at full resolution…")
            UnifiedExportCard(items = exportResult, snackbarHostState = snackbarHostState)
        }
    }
}

@Composable
private fun InteractiveCropOverlay(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    onCropChange: (Float, Float, Float, Float) -> Unit
) {
    var activeHandle by remember { mutableIntStateOf(-1) } // 0=TL, 1=TR, 2=BL, 3=BR
    val accent = MaterialTheme.colorScheme.primary

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(left, top, right, bottom) {
                detectDragGestures(
                    onDragStart = { pos ->
                        val corners = listOf(
                            Offset(left * size.width, top * size.height),
                            Offset(right * size.width, top * size.height),
                            Offset(left * size.width, bottom * size.height),
                            Offset(right * size.width, bottom * size.height)
                        )
                        activeHandle = corners.indices.minByOrNull { hypot(corners[it].x - pos.x, corners[it].y - pos.y) } ?: -1
                    },
                    onDragEnd = { activeHandle = -1 },
                    onDragCancel = { activeHandle = -1 },
                    onDrag = { change, drag ->
                        change.consume()
                        val dx = drag.x / size.width.coerceAtLeast(1)
                        val dy = drag.y / size.height.coerceAtLeast(1)
                        var l = left; var t = top; var r = right; var b = bottom
                        when (activeHandle) {
                            0 -> { l = (l + dx).coerceIn(0f, r - 0.12f); t = (t + dy).coerceIn(0f, b - 0.12f) }
                            1 -> { r = (r + dx).coerceIn(l + 0.12f, 1f); t = (t + dy).coerceIn(0f, b - 0.12f) }
                            2 -> { l = (l + dx).coerceIn(0f, r - 0.12f); b = (b + dy).coerceIn(t + 0.12f, 1f) }
                            3 -> { r = (r + dx).coerceIn(l + 0.12f, 1f); b = (b + dy).coerceIn(t + 0.12f, 1f) }
                        }
                        onCropChange(l, t, r, b)
                    }
                )
            }
    ) {
        val x1 = left * size.width
        val y1 = top * size.height
        val x2 = right * size.width
        val y2 = bottom * size.height

        // Dim outside crop rect
        val scrim = Color.Black.copy(alpha = 0.45f)
        drawRect(scrim, Offset.Zero, Size(size.width, y1))
        drawRect(scrim, Offset(0f, y2), Size(size.width, size.height - y2))
        drawRect(scrim, Offset(0f, y1), Size(x1, y2 - y1))
        drawRect(scrim, Offset(x2, y1), Size(size.width - x2, y2 - y1))

        // Crop border
        drawRect(
            color = Color.White,
            topLeft = Offset(x1, y1),
            size = Size(x2 - x1, y2 - y1),
            style = Stroke(width = 2.5.dp.toPx())
        )
        // Corner handles
        listOf(Offset(x1, y1), Offset(x2, y1), Offset(x1, y2), Offset(x2, y2)).forEach { pt ->
            drawCircle(color = accent, radius = 11.dp.toPx(), center = pt)
            drawCircle(color = Color.White, radius = 6.dp.toPx(), center = pt)
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    display: String,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(display, style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily))
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = range)
    }
}

// ---------------------------------------------------------------------------
// 4. EXIF VIEWER & METADATA EDITOR
// ---------------------------------------------------------------------------
@Composable
fun ExifEditorScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var metadata by remember { mutableStateOf<ExifMetadata?>(null) }
    var customName by remember { mutableStateOf("") }
    var processing by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<ExportableFile>>(emptyList()) }

    val loadImage: (Uri) -> Unit = { uri ->
        selectedUri = uri
        results = emptyList()
        errorMsg = null
        customName = "${ImageStorageRepository.stripExtension(ToolkitExportHelper.queryDisplayName(context, uri, "photo"))}_exif"
        scope.launch {
            processing = true
            try {
                val (exif, bmp) = withContext(Dispatchers.IO) {
                    val m = ImageToolkitEngine.readExifMetadata(context, uri)
                    val b = ImageToolkitEngine.decodeBoundedBitmap(context, uri, 800)
                    m to b
                }
                metadata = exif
                previewBitmap = bmp
            } catch (e: Exception) {
                errorMsg = e.message ?: "Unable to read image metadata."
            } finally {
                processing = false
            }
        }
    }

    val galleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { if (it != null) loadImage(it) }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) loadImage(it) }

    ToolScaffold(
        title = "EXIF & Metadata Editor",
        subtitle = "View, edit, or strip image metadata",
        onNavigateBack = onNavigateBack,
        snackbarHostState = snackbarHostState
    ) {
        ErrorBannerCard(message = errorMsg, onDismiss = { errorMsg = null })

        ToolSectionCard(title = "Select Image", icon = Icons.Outlined.PhotoLibrary) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { galleryPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) { Text("Gallery") }
                FilledTonalButton(
                    onClick = { filePicker.launch(arrayOf("image/*")) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) { Text("Files") }
            }
            previewBitmap?.let { bmp ->
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Selected photo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                )
            }
        }

        val current = metadata
        if (current != null && selectedUri != null) {
            ToolSectionCard(title = "Camera & Technical Info", icon = Icons.Outlined.Info) {
                val specs = listOfNotNull(
                    "Dimensions" to current.dimensions,
                    "Orientation" to current.orientation,
                    current.iso.takeIf { it.isNotBlank() }?.let { "ISO" to it },
                    current.aperture.takeIf { it.isNotBlank() }?.let { "Aperture" to it },
                    current.exposureTime.takeIf { it.isNotBlank() }?.let { "Exposure" to it },
                    current.focalLength.takeIf { it.isNotBlank() }?.let { "Focal Length" to it }
                )
                specs.forEach { (k, v) ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(k, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(v, style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily))
                    }
                }
            }

            ToolSectionCard(title = "Editable Metadata Tags", icon = Icons.Outlined.Tune) {
                OutlinedTextField(value = current.make, onValueChange = { metadata = current.copy(make = it) }, label = { Text("Camera Make") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = current.model, onValueChange = { metadata = current.copy(model = it) }, label = { Text("Camera Model") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = current.dateTime, onValueChange = { metadata = current.copy(dateTime = it) }, label = { Text("Date & Time (YYYY:MM:DD HH:MM:SS)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = current.artist, onValueChange = { metadata = current.copy(artist = it) }, label = { Text("Artist / Photographer") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = current.copyright, onValueChange = { metadata = current.copy(copyright = it) }, label = { Text("Copyright") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = current.description, onValueChange = { metadata = current.copy(description = it) }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = current.userComment, onValueChange = { metadata = current.copy(userComment = it) }, label = { Text("User Comment") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = current.software, onValueChange = { metadata = current.copy(software = it) }, label = { Text("Software") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = current.gpsLatitude,
                        onValueChange = { metadata = current.copy(gpsLatitude = it) },
                        label = { Text("GPS Lat") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = current.gpsLongitude,
                        onValueChange = { metadata = current.copy(gpsLongitude = it) },
                        label = { Text("GPS Lng") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = customName,
                    onValueChange = { customName = it },
                    label = { Text("Output filename (original stays untouched)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = {
                        val uri = selectedUri ?: return@Button
                        scope.launch {
                            processing = true
                            errorMsg = null
                            try {
                                val out = withContext(Dispatchers.IO) {
                                    ToolkitExportHelper.clearExportsSubfolder(context, "exif")
                                    ImageToolkitEngine.saveExifCopy(context, uri, current, stripAll = false, customName = customName)
                                }
                                results = listOf(out)
                            } catch (e: Exception) {
                                errorMsg = e.message ?: "Failed to save EXIF metadata."
                            } finally {
                                processing = false
                            }
                        }
                    },
                    enabled = !processing,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(52.dp)
                ) {
                    Icon(Icons.Rounded.Save, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save Metadata")
                }

                OutlinedButton(
                    onClick = {
                        val uri = selectedUri ?: return@OutlinedButton
                        scope.launch {
                            processing = true
                            errorMsg = null
                            try {
                                val out = withContext(Dispatchers.IO) {
                                    ToolkitExportHelper.clearExportsSubfolder(context, "exif")
                                    ImageToolkitEngine.saveExifCopy(context, uri, current, stripAll = true, customName = "${customName}_clean")
                                }
                                results = listOf(out)
                                metadata = current.copy(
                                    make = "", model = "", dateTime = "", software = "",
                                    artist = "", copyright = "", description = "", userComment = "",
                                    gpsLatitude = "", gpsLongitude = ""
                                )
                            } catch (e: Exception) {
                                errorMsg = e.message ?: "Failed to strip metadata."
                            } finally {
                                processing = false
                            }
                        }
                    },
                    enabled = !processing,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(52.dp)
                ) {
                    Icon(Icons.Outlined.DeleteSweep, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Strip All EXIF")
                }
            }
        }

        if (processing) ProcessingBanner("Processing EXIF metadata…")
        UnifiedExportCard(items = results, snackbarHostState = snackbarHostState)
    }
}
