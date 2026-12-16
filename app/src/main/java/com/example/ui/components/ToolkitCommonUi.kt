package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.ExportableFile
import com.example.data.ImageStorageRepository
import com.example.data.ToolkitExportHelper
import com.example.ui.glass.GlassTone
import com.example.ui.glass.LiquidGlassButton
import com.example.ui.glass.LiquidGlassCard
import com.example.ui.glass.LiquidGlassIconButton
import com.example.ui.glass.Backdrop
import com.example.ui.glass.LiquidGlassTopBar
import com.example.ui.glass.LocalLiquidBackdrop
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Shared Liquid Glass scaffold used across all ImageConv toolkit screens.
 * Captures scrolling tool content inside a [rememberLayerBackdrop] so the floating
 * Liquid Glass Top App Bar and optional [floatingBottomOverlay] refract live content beneath them.
 */
@Composable
fun ToolScaffold(
    title: String,
    subtitle: String,
    onNavigateBack: () -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    scrollable: Boolean = true,
    topBarActions: (@Composable RowScope.() -> Unit)? = null,
    bottomContentPadding: Dp = 24.dp,
    floatingBottomOverlay: (@Composable BoxScope.(Backdrop?) -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val activeBackdrop = LocalLiquidBackdrop.current

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            val baseMod = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .let { if (scrollable) it.verticalScroll(rememberScrollState()) else it }
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 84.dp, bottom = bottomContentPadding)

            Column(
                modifier = baseMod,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                content()
                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        // Floating Liquid Glass Top App Bar (zero-FBO frosted glass — instant launch & crash-safe across all Android GPUs)
        LiquidGlassTopBar(
            title = title,
            subtitle = subtitle,
            backdrop = null,
            navigationIcon = {
                LiquidGlassIconButton(
                    onClick = onNavigateBack,
                    backdrop = null,
                    modifier = Modifier.testTag("tool_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.navigate_back_cd),
                        modifier = Modifier.size(20.dp)
                    )
                }
            },
            actions = topBarActions,
            modifier = Modifier.align(Alignment.TopCenter)
        )

        floatingBottomOverlay?.invoke(this, activeBackdrop)

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (floatingBottomOverlay != null) 88.dp else 16.dp)
        )
    }
}

@Composable
fun ToolSectionCard(
    title: String? = null,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
    tone: GlassTone = GlassTone.Neutral,
    content: @Composable ColumnScope.() -> Unit
) {
    LiquidGlassCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 24.dp,
        tone = tone,
        blurRadius = 18.dp,
        enableLens = true,
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (title != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (icon != null) {
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                modifier = Modifier
                                    .padding(6.dp)
                                    .size(16.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            content()
        }
    }
}

@Composable
fun ProcessingBanner(
    message: String,
    progress: Float? = null,
    modifier: Modifier = Modifier
) {
    LiquidGlassCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 20.dp,
        tone = GlassTone.Cobalt,
        elevatedShadow = true,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (progress != null) {
                    Text(
                        text = "${(progress.coerceIn(0f, 1f) * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (progress != null) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                )
            } else {
                LinearProgressIndicator(
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                )
            }
        }
    }
}

/**
 * Unified Liquid Glass export card shared across all ImageConv v2.0 tools.
 * Supports Gallery transfer (for images), Save to Folder (SAF CreateDocument),
 * Open, and Share for both single and batch outputs.
 */
@Composable
fun UnifiedExportCard(
    items: List<ExportableFile>,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    headline: String = if (items.size > 1) "${items.size} files ready" else "Ready to export"
) {
    if (items.isEmpty()) return

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var savedToGallery by remember(items) { mutableStateOf(false) }
    var savingGallery by remember(items) { mutableStateOf(false) }
    var pendingDownloadItem by remember { mutableStateOf<ExportableFile?>(null) }

    val allImages = items.all { it.isImage }
    val primaryItem = items.first()

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { destUri ->
        val itemToWrite = pendingDownloadItem ?: primaryItem
        pendingDownloadItem = null
        if (destUri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        ToolkitExportHelper.copyFileToDocumentUri(context, itemToWrite.file, destUri)
                    }.isSuccess
                }
                snackbarHostState.showSnackbar(
                    if (ok) "Saved ${itemToWrite.fileName}" else "Failed to save file."
                )
            }
        }
    }

    val performGallerySave: () -> Unit = {
        scope.launch {
            savingGallery = true
            val count = withContext(Dispatchers.IO) {
                var saved = 0
                items.filter { it.isImage }.forEach { item ->
                    if (runCatching { ToolkitExportHelper.saveExportableImageToGallery(context, item) }.isSuccess) {
                        saved++
                    }
                }
                saved
            }
            savingGallery = false
            if (count > 0) {
                savedToGallery = true
                snackbarHostState.showSnackbar(
                    if (count == 1) "Saved to Gallery" else "Saved $count images to Gallery"
                )
            } else {
                snackbarHostState.showSnackbar("Unable to save to Gallery.")
            }
        }
    }

    val legacyWritePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            performGallerySave()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Storage permission is required on Android 8–9 to save to Gallery.")
            }
        }
    }

    val triggerGallerySave = {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) performGallerySave() else legacyWritePermLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            performGallerySave()
        }
    }

    val totalOutBytes = items.sumOf { it.sizeBytes }
    val totalOrigBytes = items.sumOf { it.originalSizeBytes }
    val sizeInfo = buildString {
        if (totalOrigBytes > 0L && totalOutBytes > 0L) {
            val pct = (((totalOutBytes - totalOrigBytes).toDouble() / totalOrigBytes.toDouble()) * 100.0).roundToInt()
            val sign = if (pct > 0) "+" else ""
            append("${ImageStorageRepository.formatFileSize(totalOrigBytes)} → ")
            append("${ImageStorageRepository.formatFileSize(totalOutBytes)} ($sign$pct%)")
        } else {
            append(ImageStorageRepository.formatFileSize(totalOutBytes))
        }
        if (items.size == 1 && primaryItem.width > 0 && primaryItem.height > 0) {
            append("  •  ${primaryItem.width} × ${primaryItem.height} px")
        }
    }

    LiquidGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("unified_export_card"),
        cornerRadius = 26.dp,
        tone = GlassTone.Emerald,
        elevatedShadow = true,
        contentPadding = PaddingValues(18.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(24.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (items.size == 1) primaryItem.fileName else "${items.size} output files",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f)
            ) {
                Text(
                    text = sizeInfo,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp)
                )
            }

            if (allImages) {
                LiquidGlassButton(
                    onClick = triggerGallerySave,
                    enabled = !savedToGallery && !savingGallery,
                    tone = if (savedToGallery) GlassTone.Emerald else GlassTone.Cobalt,
                    cornerRadius = 16.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("export_save_gallery_button")
                ) {
                    if (savingGallery) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Saving to Gallery…")
                    } else if (savedToGallery) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (items.size > 1) "Saved All to Gallery" else "Saved to Gallery")
                    } else {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (items.size > 1) "Save All to Gallery" else "Save to Gallery")
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (items.size == 1) {
                    LiquidGlassButton(
                        onClick = {
                            pendingDownloadItem = primaryItem
                            createDocumentLauncher.launch(primaryItem.fileName)
                        },
                        tone = GlassTone.Elevated,
                        cornerRadius = 16.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("export_save_folder_button")
                    ) {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save File", maxLines = 1)
                    }
                }

                LiquidGlassButton(
                    onClick = {
                        val shared = ToolkitExportHelper.shareMultipleFiles(context, items)
                        if (!shared) {
                            scope.launch { snackbarHostState.showSnackbar("Unable to share files.") }
                        }
                    },
                    tone = GlassTone.Elevated,
                    cornerRadius = 16.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("export_share_button")
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share", maxLines = 1)
                }
            }

            if (items.size == 1) {
                LiquidGlassButton(
                    onClick = {
                        val opened = ToolkitExportHelper.openFile(context, primaryItem)
                        if (!opened) {
                            scope.launch { snackbarHostState.showSnackbar("No app available to open this file.") }
                        }
                    },
                    tone = GlassTone.Neutral,
                    cornerRadius = 16.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("export_open_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Open File")
                }
            }
        }
    }
}

/**
 * Reusable edge-to-edge full-screen zoomable & pannable image/vector viewer dialog.
 * Supports pinch-to-zoom, pan, double-tap reset, and safe-area floating glass controls.
 */
@Composable
fun FullScreenImageViewerDialog(
    bitmap: Bitmap,
    title: String,
    subtitle: String? = null,
    backgroundColor: Color = Color(0xFF060911),
    onDismiss: () -> Unit,
    bottomControls: (@Composable BoxScope.() -> Unit)? = null
) {
    if (bitmap.isRecycled) {
        onDismiss()
        return
    }
    var scale by remember(bitmap) { mutableFloatStateOf(1f) }
    var offset by remember(bitmap) { mutableStateOf(Offset.Zero) }
    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        val nextScale = (scale * zoomChange).coerceIn(1f, 5f)
        scale = nextScale
        offset = if (nextScale <= 1.01f) {
            Offset.Zero
        } else {
            offset + panChange
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundColor)
                .pointerInput(bitmap) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (scale > 1.05f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                scale = 2.5f
                            }
                        }
                    )
                }
                .transformable(state = transformState)
                .testTag("fullscreen_image_viewer_dialog")
        ) {
            val imgBmp = remember(bitmap) { bitmap.takeIf { !it.isRecycled }?.asImageBitmap() }
            if (imgBmp != null) {
                Image(
                    bitmap = imgBmp,
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offset.x,
                            translationY = offset.y
                        )
                )
            }

            // Floating Full-Screen Top Bar
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.72f),
                                Color.Transparent
                            )
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LiquidGlassIconButton(
                    onClick = onDismiss,
                    backdrop = null,
                    modifier = Modifier.testTag("fullscreen_viewer_close_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Exit full screen",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (scale > 1.05f) {
                    LiquidGlassButton(
                        onClick = {
                            scale = 1f
                            offset = Offset.Zero
                        },
                        tone = GlassTone.Neutral,
                        cornerRadius = 14.dp,
                        backdrop = null,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "${String.format(java.util.Locale.US, "%.1fx", scale)} Reset",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                    }
                }
            }

            bottomControls?.invoke(this)
        }
    }
}

/**
 * Binary-stable wrapping row layout built on core Compose [Layout].
 * Avoids Compose Foundation's ExperimentalLayoutApi FlowRow whose JVM method signature
 * changed between Foundation 1.7 and 1.8+.
 */
@Composable
fun WrapRow(
    modifier: Modifier = Modifier,
    horizontalSpacing: Dp = 8.dp,
    verticalSpacing: Dp = 8.dp,
    content: @Composable () -> Unit
) {
    Layout(
        content = content,
        modifier = modifier
    ) { measurables, constraints ->
        val hGap = horizontalSpacing.roundToPx()
        val vGap = verticalSpacing.roundToPx()
        val maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else Int.MAX_VALUE
        val childConstraints = constraints.copy(minWidth = 0, minHeight = 0)

        val rows = mutableListOf<MutableList<Placeable>>()
        val rowHeights = mutableListOf<Int>()
        var currentRow = mutableListOf<Placeable>()
        var currentRowWidth = 0
        var currentRowHeight = 0

        measurables.forEach { measurable ->
            val placeable = measurable.measure(childConstraints)
            val neededWidth = if (currentRow.isEmpty()) placeable.width else currentRowWidth + hGap + placeable.width
            if (currentRow.isNotEmpty() && neededWidth > maxWidth) {
                rows.add(currentRow)
                rowHeights.add(currentRowHeight)
                currentRow = mutableListOf(placeable)
                currentRowWidth = placeable.width
                currentRowHeight = placeable.height
            } else {
                currentRow.add(placeable)
                currentRowWidth = neededWidth
                currentRowHeight = maxOf(currentRowHeight, placeable.height)
            }
        }
        if (currentRow.isNotEmpty()) {
            rows.add(currentRow)
            rowHeights.add(currentRowHeight)
        }

        val totalHeight = if (rowHeights.isEmpty()) {
            constraints.minHeight
        } else {
            (rowHeights.sum() + vGap * (rowHeights.size - 1)).coerceIn(constraints.minHeight, constraints.maxHeight)
        }
        val layoutWidth = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            rows.maxOfOrNull { row ->
                row.sumOf { it.width } + hGap * (row.size - 1).coerceAtLeast(0)
            }?.coerceIn(constraints.minWidth, constraints.maxWidth) ?: constraints.minWidth
        }

        layout(layoutWidth, totalHeight) {
            var y = 0
            rows.forEachIndexed { index, row ->
                var x = 0
                val rowH = rowHeights[index]
                row.forEach { placeable ->
                    val yOffset = (rowH - placeable.height) / 2
                    placeable.placeRelative(x, y + yOffset)
                    x += placeable.width + hGap
                }
                y += rowH + vGap
            }
        }
    }
}

