package com.example.ui.tools

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Rotate90DegreesCw
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.caverock.androidsvg.SVG
import com.example.data.ExportableFile
import com.example.data.ImageStorageRepository
import com.example.data.OutputFormat
import com.example.data.ToolkitExportHelper
import com.example.tools.image.ImageToolkitEngine
import com.example.tools.utilities.MoreUtilitiesEngine
import com.example.tools.utilities.SvgMetadata
import com.example.ui.components.FullScreenImageViewerDialog
import com.example.ui.components.ProcessingBanner
import com.example.ui.components.QuickImageEditDialog
import com.example.ui.components.ToolScaffold
import com.example.ui.components.ToolSectionCard
import com.example.ui.components.UnifiedExportCard
import com.example.ui.components.quickRotateImageUri
import com.example.ui.glass.GlassTone
import com.example.ui.glass.LiquidGlassChip
import com.example.ui.glass.LiquidGlassFloatingBar
import com.example.ui.glass.LiquidGlassIconButton
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private data class CompareImageItem(
    val name: String,
    val bitmap: Bitmap,
    val sizeBytes: Long
)

private class HorizontalFractionClipShape(private val fraction: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        return Outline.Rectangle(
            Rect(0f, 0f, size.width * fraction.coerceIn(0f, 1f), size.height)
        )
    }
}

// =========================================================================
// 4. IMAGE COMPARISON (Split-Screen Interactive Curtain + Metadata Delta)
// =========================================================================
@Composable
fun ImageComparisonScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val density = LocalDensity.current

    var imageA by remember { mutableStateOf<CompareImageItem?>(null) }
    var imageB by remember { mutableStateOf<CompareImageItem?>(null) }
    var splitFraction by remember { mutableFloatStateOf(0.5f) }
    var fullScreenCompare by remember { mutableStateOf(false) }

    val loadIntoSlot: (Uri, Boolean) -> Unit = { uri, isFirst ->
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    val (bmp, size) = ImageToolkitEngine.decodeFullBitmap(context, uri, maxDimension = 1600)
                    val name = ToolkitExportHelper.queryDisplayName(context, uri, if (isFirst) "Image A" else "Image B")
                    CompareImageItem(name, bmp, size)
                }
            }
            loaded.onSuccess { item ->
                if (isFirst) imageA = item else imageB = item
            }.onFailure {
                snackbar.showSnackbar(it.message ?: "Failed to load image.")
            }
        }
    }

    val pickA = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) loadIntoSlot(uri, true)
    }
    val pickB = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) loadIntoSlot(uri, false)
    }

    ToolScaffold(
        title = "Image Comparison",
        subtitle = "Interactive side-by-side split curtain & size diff",
        onNavigateBack = onNavigateBack,
        snackbarHostState = snackbar
    ) {
        ToolSectionCard(title = "Select Two Images", icon = Icons.Outlined.Compare) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { pickA.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("compare_pick_a_button")
                ) {
                    Text(if (imageA == null) "Pick Before (A)" else "Change A", maxLines = 1)
                }
                FilledTonalButton(
                    onClick = { pickB.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("compare_pick_b_button")
                ) {
                    Text(if (imageB == null) "Pick After (B)" else "Change B", maxLines = 1)
                }
            }
        }

        if (imageA != null && imageB != null) {
            val a = imageA!!
            val b = imageB!!

            ToolSectionCard(title = "Drag Curtain to Compare", icon = Icons.Outlined.SwapHoriz) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF0E1118),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(310.dp)
                ) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectHorizontalDragGestures { change, dragAmount ->
                                    change.consume()
                                    val w = size.width.coerceAtLeast(1)
                                    splitFraction = (splitFraction + dragAmount / w).coerceIn(0.02f, 0.98f)
                                }
                            }
                    ) {
                        val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                        val handleX = (widthPx * splitFraction).roundToInt()

                        // Right / After image underneath
                        Image(
                            bitmap = b.bitmap.asImageBitmap(),
                            contentDescription = "After image comparison layer",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )

                        // Left / Before image clipped to splitFraction
                        Image(
                            bitmap = a.bitmap.asImageBitmap(),
                            contentDescription = "Before image comparison layer",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(HorizontalFractionClipShape(splitFraction))
                        )

                        // Vertical divider line
                        Box(
                            modifier = Modifier
                                .offset { IntOffset(handleX - 2, 0) }
                                .width(3.dp)
                                .fillMaxHeight()
                                .background(Color.White)
                        )

                        // Circular drag handle
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            border = BorderStroke(2.dp, Color.White),
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .offset { IntOffset(handleX - with(density) { 18.dp.roundToPx() }, 0) }
                                .size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Outlined.SwapHoriz,
                                    contentDescription = "Comparison divider handle",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        // Labels
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color.Black.copy(alpha = 0.65f),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(10.dp)
                        ) {
                            Text(
                                "BEFORE (A)",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color.Black.copy(alpha = 0.65f),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                        ) {
                            Text(
                                "AFTER (B)",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = { fullScreenCompare = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .testTag("compare_fullscreen_button")
                ) {
                    Icon(Icons.Outlined.Fullscreen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Compare Full Screen")
                }

                Slider(
                    value = splitFraction,
                    onValueChange = { splitFraction = it },
                    valueRange = 0.02f..0.98f
                )

                val diffText = if (a.sizeBytes > 0L && b.sizeBytes > 0L) {
                    val pct = (((b.sizeBytes - a.sizeBytes).toDouble() / a.sizeBytes.toDouble()) * 100.0).roundToInt()
                    val sign = if (pct > 0) "+" else ""
                    "$sign$pct%"
                } else {
                    "—"
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CompareStatBox(
                        title = "Before (A)",
                        name = a.name,
                        dims = "${a.bitmap.width} × ${a.bitmap.height}",
                        size = ImageStorageRepository.formatFileSize(a.sizeBytes),
                        modifier = Modifier.weight(1f)
                    )
                    CompareStatBox(
                        title = "After (B) • $diffText",
                        name = b.name,
                        dims = "${b.bitmap.width} × ${b.bitmap.height}",
                        size = ImageStorageRepository.formatFileSize(b.sizeBytes),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    if (fullScreenCompare && imageA != null && imageB != null) {
        val a = imageA!!
        val b = imageB!!
        Dialog(
            onDismissRequest = { fullScreenCompare = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF060911))
                    .testTag("compare_fullscreen_dialog")
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures { change, dragAmount ->
                                change.consume()
                                val w = size.width.coerceAtLeast(1)
                                splitFraction = (splitFraction + dragAmount / w).coerceIn(0.02f, 0.98f)
                            }
                        }
                ) {
                    val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                    val handleX = (widthPx * splitFraction).roundToInt()

                    Image(
                        bitmap = b.bitmap.asImageBitmap(),
                        contentDescription = "After full screen comparison layer",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                    Image(
                        bitmap = a.bitmap.asImageBitmap(),
                        contentDescription = "Before full screen comparison layer",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(HorizontalFractionClipShape(splitFraction))
                    )
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(handleX - 2, 0) }
                            .width(3.dp)
                            .fillMaxHeight()
                            .background(Color.White)
                    )
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        border = BorderStroke(2.dp, Color.White),
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .offset { IntOffset(handleX - with(density) { 20.dp.roundToPx() }, 0) }
                            .size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Outlined.SwapHoriz,
                                contentDescription = "Full screen comparison divider",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                // Floating Top Bar
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    LiquidGlassIconButton(
                        onClick = { fullScreenCompare = false },
                        backdrop = null
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Exit full screen compare", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(shape = RoundedCornerShape(10.dp), color = Color.Black.copy(alpha = 0.65f)) {
                            Text("BEFORE (A)", style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                        }
                        Surface(shape = RoundedCornerShape(10.dp), color = Color.Black.copy(alpha = 0.65f)) {
                            Text("AFTER (B)", style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompareStatBox(
    title: String,
    name: String,
    dims: String,
    size: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Text(name, style = MaterialTheme.typography.bodySmall, maxLines = 1)
            Text(
                "$dims px • $size",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// =========================================================================
// 5. IMAGE CONTACT SHEET (Multi-Image Grid Generator)
// =========================================================================
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ContactSheetScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var selectedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var columns by remember { mutableIntStateOf(3) }
    var spacingPx by remember { mutableIntStateOf(20) }
    var darkBackground by remember { mutableStateOf(false) }
    var showCaptions by remember { mutableStateOf(true) }
    var format by remember { mutableStateOf(OutputFormat.JPG) }
    var fileName by remember { mutableStateOf("ImageConv_ContactSheet") }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    var exportItem by remember { mutableStateOf<ExportableFile?>(null) }
    var editingIndex by remember { mutableStateOf<Int?>(null) }

    val multiPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(30)
    ) { uris ->
        if (uris.isNotEmpty()) {
            selectedUris = uris
            previewBitmap = null
            exportItem = null
        }
    }

    ToolScaffold(
        title = "Image Contact Sheet",
        subtitle = "Crop, arrange & export multiple photos as a printable grid",
        onNavigateBack = onNavigateBack,
        snackbarHostState = snackbar
    ) {
        if (busy) ProcessingBanner(message = "Rendering contact sheet…")

        ToolSectionCard(title = "Select Images", icon = Icons.Outlined.GridView) {
            Button(
                onClick = {
                    multiPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("contact_sheet_pick_button")
            ) {
                Icon(Icons.Outlined.Image, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    if (selectedUris.isEmpty()) "Select Images (Up to 30)"
                    else "${selectedUris.size} Images Selected — Change"
                )
            }

            if (selectedUris.isNotEmpty()) {
                selectedUris.forEachIndexed { idx, uri ->
                    val displayName = remember(uri) {
                        ToolkitExportHelper.queryDisplayName(context, uri, "Photo ${idx + 1}")
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${idx + 1}. $displayName",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { editingIndex = idx }) {
                                Icon(Icons.Outlined.Crop, contentDescription = "Edit and crop photo ${idx + 1}", modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        val rotated = quickRotateImageUri(context, uri)
                                        if (rotated != null) {
                                            selectedUris = selectedUris.toMutableList().apply { set(idx, rotated) }
                                            previewBitmap = null
                                            exportItem = null
                                        }
                                    }
                                }
                            ) {
                                Icon(Icons.Outlined.Rotate90DegreesCw, contentDescription = "Rotate photo ${idx + 1}", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        val sheetEditIdx = editingIndex
        if (sheetEditIdx != null && sheetEditIdx in selectedUris.indices) {
            QuickImageEditDialog(
                sourceUri = selectedUris[sheetEditIdx],
                title = "Edit & Crop Photo ${sheetEditIdx + 1}",
                onDismiss = { editingIndex = null },
                onApplied = { editedUri ->
                    editingIndex = null
                    selectedUris = selectedUris.toMutableList().apply { set(sheetEditIdx, editedUri) }
                    previewBitmap = null
                    exportItem = null
                }
            )
        }

        if (selectedUris.isNotEmpty()) {
            ToolSectionCard(title = "Grid Layout Options", icon = Icons.Outlined.Tune) {
                Text("Columns", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(2, 3, 4, 5).forEach { col ->
                        FilterChip(
                            selected = columns == col,
                            onClick = { columns = col },
                            label = { Text("$col cols") }
                        )
                    }
                }

                Text("Spacing: ${spacingPx}px", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = spacingPx.toFloat(),
                    onValueChange = { spacingPx = it.roundToInt() },
                    valueRange = 8f..44f
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Dark Canvas Background", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = darkBackground, onCheckedChange = { darkBackground = it })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Show Filename Captions", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = showCaptions, onCheckedChange = { showCaptions = it })
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(OutputFormat.JPG, OutputFormat.PNG).forEach { fmt ->
                        FilterChip(
                            selected = format == fmt,
                            onClick = { format = fmt },
                            label = { Text(fmt.displayName) }
                        )
                    }
                }

                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it },
                    label = { Text("Output Filename") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        scope.launch {
                            busy = true
                            exportItem = null
                            val res = withContext(Dispatchers.IO) {
                                runCatching {
                                    val bmp = MoreUtilitiesEngine.createContactSheet(
                                        context = context,
                                        uris = selectedUris,
                                        columns = columns,
                                        spacingPx = spacingPx,
                                        darkBackground = darkBackground,
                                        showCaptions = showCaptions
                                    )
                                    val exp = MoreUtilitiesEngine.saveBitmapAsExportable(
                                        context = context,
                                        bitmap = bmp,
                                        format = format,
                                        baseName = fileName,
                                        subfolder = "contact_sheet"
                                    )
                                    bmp to exp
                                }
                            }
                            busy = false
                            res.onSuccess { (bmp, exp) ->
                                previewBitmap = bmp
                                exportItem = exp
                            }.onFailure {
                                snackbar.showSnackbar(it.message ?: "Failed to generate contact sheet.")
                            }
                        }
                    },
                    enabled = !busy,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("contact_sheet_generate_button")
                ) {
                    Text("Generate Contact Sheet")
                }
            }
        }

        var fullScreenSheet by remember { mutableStateOf(false) }

        previewBitmap?.let { bmp ->
            ToolSectionCard(title = "Contact Sheet Preview") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { fullScreenSheet = true }
                ) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Generated contact sheet preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                    LiquidGlassIconButton(
                        onClick = { fullScreenSheet = true },
                        backdrop = null,
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
                    ) {
                        Icon(Icons.Outlined.Fullscreen, contentDescription = "View contact sheet full screen", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
            }
            if (fullScreenSheet) {
                FullScreenImageViewerDialog(
                    bitmap = bmp,
                    title = fileName.ifBlank { "Contact Sheet" },
                    subtitle = "${bmp.width} × ${bmp.height} px • Pinch to zoom",
                    onDismiss = { fullScreenSheet = false }
                )
            }
        }

        exportItem?.let {
            UnifiedExportCard(
                items = listOf(it),
                snackbarHostState = snackbar,
                headline = "Contact sheet ready"
            )
        }
    }
}

// =========================================================================
// 6. SVG VIEWER & RASTER EXPORTER
// =========================================================================
private enum class SvgBackdrop(val label: String) {
    CHECKERBOARD("Checkerboard"),
    WHITE("White"),
    DARK("Dark")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SvgViewerScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var svgObject by remember { mutableStateOf<SVG?>(null) }
    var svgMeta by remember { mutableStateOf<SvgMetadata?>(null) }
    var svgName by remember { mutableStateOf("ImageConv_Vector") }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var backdrop by remember { mutableStateOf(SvgBackdrop.CHECKERBOARD) }
    var exportScale by remember { mutableIntStateOf(2) }
    var exportFormat by remember { mutableStateOf(OutputFormat.PNG) }
    var pasteMode by remember { mutableStateOf(false) }
    var rawSvgInput by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var exportItem by remember { mutableStateOf<ExportableFile?>(null) }
    var fullScreenSvg by remember { mutableStateOf(false) }

    val renderLoadedSvg: (SVG, String) -> Unit = { parsed, name ->
        scope.launch {
            busy = true
            exportItem = null
            val res = withContext(Dispatchers.Default) {
                runCatching {
                    val meta = MoreUtilitiesEngine.inspectSvg(parsed)
                    val bmp = MoreUtilitiesEngine.renderSvgToBitmap(parsed, scaleMultiplier = 1f, backgroundColor = null)
                    meta to bmp
                }
            }
            busy = false
            res.onSuccess { (meta, bmp) ->
                svgObject = parsed
                svgMeta = meta
                svgName = name.substringBeforeLast('.')
                previewBitmap = bmp
                zoom = 1f
            }.onFailure {
                snackbar.showSnackbar(it.message ?: "Failed to render SVG.")
            }
        }
    }

    val svgFilePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                busy = true
                val parsed = withContext(Dispatchers.IO) {
                    runCatching {
                        val name = ToolkitExportHelper.queryDisplayName(context, uri, "vector.svg")
                        val svg = MoreUtilitiesEngine.parseSvgFromUri(context, uri)
                        svg to name
                    }
                }
                busy = false
                parsed.onSuccess { (svg, name) -> renderLoadedSvg(svg, name) }
                    .onFailure { snackbar.showSnackbar(it.message ?: "Could not parse SVG file.") }
            }
        }
    }

    ToolScaffold(
        title = "SVG Viewer",
        subtitle = "Inspect scalable vectors & export crisp PNG/JPG",
        onNavigateBack = onNavigateBack,
        snackbarHostState = snackbar
    ) {
        if (busy) ProcessingBanner(message = "Rendering SVG vector…")

        ToolSectionCard(title = "Load SVG Vector", icon = Icons.Outlined.FolderOpen) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { svgFilePicker.launch(arrayOf("image/svg+xml", "text/xml", "*/*")) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("svg_open_file_button")
                ) {
                    Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Open .SVG")
                }
                FilledTonalButton(
                    onClick = { pasteMode = !pasteMode },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (pasteMode) "Hide XML" else "Paste SVG")
                }
            }

            if (pasteMode) {
                OutlinedTextField(
                    value = rawSvgInput,
                    onValueChange = { rawSvgInput = it },
                    label = { Text("Paste <svg ...> markup") },
                    minLines = 4,
                    maxLines = 8,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        runCatching { MoreUtilitiesEngine.parseSvgFromString(rawSvgInput) }
                            .onSuccess { renderLoadedSvg(it, "Pasted_Vector") }
                            .onFailure {
                                scope.launch { snackbar.showSnackbar(it.message ?: "Invalid SVG XML.") }
                            }
                    },
                    enabled = rawSvgInput.isNotBlank(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Render SVG Markup")
                }
            }
        }

        if (previewBitmap != null && svgObject != null && svgMeta != null) {
            val bmp = previewBitmap!!
            val meta = svgMeta!!

            ToolSectionCard(title = "Vector Preview", icon = Icons.Outlined.ZoomIn) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(290.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clipToBounds(),
                    contentAlignment = Alignment.Center
                ) {
                    when (backdrop) {
                        SvgBackdrop.CHECKERBOARD -> {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val cell = 18.dp.toPx()
                                val cols = (size.width / cell).toInt() + 1
                                val rows = (size.height / cell).toInt() + 1
                                for (r in 0..rows) {
                                    for (c in 0..cols) {
                                        drawRect(
                                            color = if ((r + c) % 2 == 0) Color(0xFFE6E8F0) else Color(0xFFFFFFFF),
                                            topLeft = Offset(c * cell, r * cell),
                                            size = Size(cell, cell)
                                        )
                                    }
                                }
                            }
                        }
                        SvgBackdrop.WHITE -> Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.White)
                        )
                        SvgBackdrop.DARK -> Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFF141824))
                        )
                    }

                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Rendered SVG preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable { fullScreenSvg = true }
                            .padding(16.dp)
                            .graphicsLayer(scaleX = zoom, scaleY = zoom)
                    )

                    LiquidGlassIconButton(
                        onClick = { fullScreenSvg = true },
                        backdrop = null,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .testTag("svg_fullscreen_button")
                    ) {
                        Icon(
                            Icons.Outlined.Fullscreen,
                            contentDescription = "Inspect SVG full screen",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Text(
                    text = "Intrinsic: ${meta.widthPx.roundToInt()} × ${meta.heightPx.roundToInt()}  •  ViewBox: ${meta.viewBoxLabel}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text("Zoom: ${String.format(java.util.Locale.US, "%.1fx", zoom)}", style = MaterialTheme.typography.labelLarge)
                Slider(value = zoom, onValueChange = { zoom = it }, valueRange = 0.5f..3.0f)

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SvgBackdrop.entries.forEach { bg ->
                        FilterChip(
                            selected = backdrop == bg,
                            onClick = { backdrop = bg },
                            label = { Text(bg.label) }
                        )
                    }
                }
            }

            ToolSectionCard(title = "Export Raster Image", icon = Icons.Outlined.Image) {
                Text("Resolution Scale", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 2, 3, 4).forEach { mult ->
                        FilterChip(
                            selected = exportScale == mult,
                            onClick = { exportScale = mult },
                            label = { Text("${mult}x") }
                        )
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(OutputFormat.PNG, OutputFormat.JPG).forEach { fmt ->
                        FilterChip(
                            selected = exportFormat == fmt,
                            onClick = { exportFormat = fmt },
                            label = { Text(fmt.displayName) }
                        )
                    }
                }

                OutlinedTextField(
                    value = svgName,
                    onValueChange = { svgName = it },
                    label = { Text("Output Filename") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        scope.launch {
                            busy = true
                            val res = withContext(Dispatchers.IO) {
                                runCatching {
                                    val rendered = MoreUtilitiesEngine.renderSvgToBitmap(
                                        svg = svgObject!!,
                                        scaleMultiplier = exportScale.toFloat(),
                                        backgroundColor = if (exportFormat == OutputFormat.JPG) AndroidColor.WHITE else null
                                    )
                                    try {
                                        MoreUtilitiesEngine.saveBitmapAsExportable(
                                            context = context,
                                            bitmap = rendered,
                                            format = exportFormat,
                                            baseName = svgName,
                                            subfolder = "svg_export"
                                        )
                                    } finally {
                                        if (!rendered.isRecycled) rendered.recycle()
                                    }
                                }
                            }
                            busy = false
                            res.onSuccess { exportItem = it }
                                .onFailure { snackbar.showSnackbar(it.message ?: "Export failed.") }
                        }
                    },
                    enabled = !busy,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Text("Export ${exportFormat.displayName} (${exportScale}x)")
                }
            }

            exportItem?.let {
                UnifiedExportCard(
                    items = listOf(it),
                    snackbarHostState = snackbar,
                    headline = "Rendered SVG image ready"
                )
            }

            if (fullScreenSvg) {
                FullScreenImageViewerDialog(
                    bitmap = bmp,
                    title = svgName.ifBlank { "SVG Vector" },
                    subtitle = "${meta.widthPx.roundToInt()} × ${meta.heightPx.roundToInt()} • Pinch to zoom",
                    backgroundColor = when (backdrop) {
                        SvgBackdrop.WHITE -> Color.White
                        SvgBackdrop.DARK -> Color(0xFF0C101A)
                        SvgBackdrop.CHECKERBOARD -> Color(0xFF1D2330)
                    },
                    onDismiss = { fullScreenSvg = false },
                    bottomControls = {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(bottom = 18.dp)
                        ) {
                            LiquidGlassFloatingBar(
                                backdrop = null,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                SvgBackdrop.entries.forEach { bg ->
                                    LiquidGlassChip(
                                        selected = backdrop == bg,
                                        onClick = { backdrop = bg },
                                        label = bg.label,
                                        selectedTone = GlassTone.Cobalt,
                                        backdrop = null
                                    )
                                }
                            }
                        }
                    }
                )
            }
        }
    }
}
