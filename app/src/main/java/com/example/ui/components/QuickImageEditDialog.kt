package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.Rotate90DegreesCw
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.converter.ImageConverter
import com.example.data.OutputFormat
import com.example.data.ToolkitExportHelper
import com.example.tools.image.ImageEditParams
import com.example.tools.image.ImageFilterPreset
import com.example.tools.image.ImageToolkitEngine
import com.example.ui.glass.GlassTone
import com.example.ui.glass.LiquidGlassButton
import com.example.ui.glass.LiquidGlassCard
import com.example.ui.glass.LiquidGlassChip
import com.example.ui.glass.LiquidGlassIconButton
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileOutputStream
import kotlin.math.hypot
import kotlin.math.roundToInt

private enum class QuickEditSection(val label: String) {
    CROP_TRANSFORM("Crop & Rotate"),
    FILTERS("Filters"),
    ADJUST("Adjust")
}

private enum class CropAspectPreset(val label: String, val ratio: Float?) {
    FREE("Free", null),
    SQUARE("1:1", 1f),
    FOUR_THREE("4:3", 4f / 3f),
    SIXTEEN_NINE("16:9", 16f / 9f),
    A4("A4", 210f / 297f)
}

/**
 * Renders an edited full-resolution PNG copy of [sourceUri] into a dedicated cache folder
 * without touching the original file, returning a content:// FileProvider Uri usable by
 * every tool in ImageConv (Format Converter, PDF Maker, Compressor, Resizer, OCR, etc.).
 */
suspend fun renderInlineEditedImageUri(
    context: Context,
    sourceUri: Uri,
    params: ImageEditParams
): Uri = withContext(Dispatchers.IO) {
    val (source, _) = ImageToolkitEngine.decodeFullBitmap(context, sourceUri)
    val edited = ImageToolkitEngine.applyEdits(source, params)
    try {
        val hasAlpha = ImageConverter.detectActualTransparency(edited)
        val outFile = ToolkitExportHelper.createTempExportFile(
            context = context,
            baseName = "inline_edit_${System.currentTimeMillis()}",
            extension = OutputFormat.PNG.extension,
            cleanSubfolder = "inline_edits"
        )
        FileOutputStream(outFile).use { out ->
            ImageConverter.encodeBitmap(edited, OutputFormat.PNG, 100, hasAlpha, out)
        }
        ToolkitExportHelper.getShareUri(context, outFile)
    } finally {
        if (edited !== source && !edited.isRecycled) edited.recycle()
        if (!source.isRecycled) source.recycle()
    }
}

/**
 * 1-tap instant 90-degree clockwise rotation returning a new edited image Uri.
 */
suspend fun quickRotateImageUri(
    context: Context,
    sourceUri: Uri
): Uri? = runCatching {
    renderInlineEditedImageUri(
        context = context,
        sourceUri = sourceUri,
        params = ImageEditParams(rotationDegrees = 90)
    )
}.getOrNull()

/**
 * Reusable Liquid Glass Quick Image Editor & Crop dialog that can be launched from ANY
 * image-accepting workflow (Format Converter, Image to PDF, Compressor, Resizer, OCR,
 * Base64, Contact Sheet, Add Pages to PDF).
 */
@Composable
fun QuickImageEditDialog(
    sourceUri: Uri,
    title: String = "Edit & Crop Image",
    onDismiss: () -> Unit,
    onApplied: (Uri) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var basePreview by remember(sourceUri) { mutableStateOf<Bitmap?>(null) }
    var editedPreview by remember(sourceUri) { mutableStateOf<Bitmap?>(null) }
    var params by remember(sourceUri) { mutableStateOf(ImageEditParams()) }
    var activeSection by remember(sourceUri) { mutableStateOf(QuickEditSection.CROP_TRANSFORM) }
    var cropOverlayVisible by remember(sourceUri) { mutableStateOf(true) }
    var loadingPreview by remember(sourceUri) { mutableStateOf(true) }
    var applying by remember(sourceUri) { mutableStateOf(false) }
    var errorMsg by remember(sourceUri) { mutableStateOf<String?>(null) }

    // Decode bounded preview once on IO
    LaunchedEffect(sourceUri) {
        loadingPreview = true
        errorMsg = null
        val bmp = withContext(Dispatchers.IO) {
            runCatching { ImageToolkitEngine.decodeBoundedBitmap(context, sourceUri, 960) }.getOrNull()
        }
        basePreview = bmp
        loadingPreview = false
        if (bmp == null) {
            errorMsg = "Could not load image for editing."
        }
    }

    // Recompute live preview with short debounce for butter-smooth slider dragging
    LaunchedEffect(basePreview, params, cropOverlayVisible) {
        val base = basePreview ?: return@LaunchedEffect
        delay(35)
        val previewParams = if (cropOverlayVisible) {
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

    val applyAspectPreset: (CropAspectPreset) -> Unit = { preset ->
        cropOverlayVisible = true
        val bmp = editedPreview ?: basePreview
        val ratio = preset.ratio
        if (ratio == null || bmp == null || bmp.width <= 0 || bmp.height <= 0) {
            params = params.copy(cropLeft = 0f, cropTop = 0f, cropRight = 1f, cropBottom = 1f)
        } else {
            val imgRatio = bmp.width.toFloat() / bmp.height.toFloat()
            val normW: Float
            val normH: Float
            if (imgRatio > ratio) {
                normH = 0.88f
                normW = (normH * ratio / imgRatio).coerceIn(0.15f, 0.96f)
            } else {
                normW = 0.88f
                normH = (normW * imgRatio / ratio).coerceIn(0.15f, 0.96f)
            }
            val left = ((1f - normW) / 2f).coerceIn(0f, 0.85f)
            val top = ((1f - normH) / 2f).coerceIn(0f, 0.85f)
            params = params.copy(
                cropLeft = left,
                cropTop = top,
                cropRight = (left + normW).coerceAtMost(1f),
                cropBottom = (top + normH).coerceAtMost(1f)
            )
        }
    }

    Dialog(
        onDismissRequest = { if (!applying) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !applying,
            dismissOnClickOutside = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.72f))
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            LiquidGlassCard(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .testTag("quick_image_edit_dialog"),
                cornerRadius = 28.dp,
                tone = GlassTone.Elevated,
                elevatedShadow = true,
                contentPadding = PaddingValues(16.dp)
            ) {
                // Header bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    LiquidGlassIconButton(
                        onClick = { if (!applying) onDismiss() },
                        enabled = !applying,
                        modifier = Modifier.testTag("quick_edit_cancel_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Cancel editing",
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    LiquidGlassButton(
                        onClick = {
                            if (applying) return@LiquidGlassButton
                            scope.launch {
                                applying = true
                                errorMsg = null
                                try {
                                    val editedUri = renderInlineEditedImageUri(context, sourceUri, params)
                                    onApplied(editedUri)
                                } catch (e: Exception) {
                                    errorMsg = e.message ?: "Failed to apply image edits."
                                    applying = false
                                }
                            }
                        },
                        enabled = !applying && basePreview != null,
                        tone = GlassTone.Cobalt,
                        cornerRadius = 16.dp,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("quick_edit_apply_button")
                    ) {
                        if (applying) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Apply", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                ErrorBannerCard(message = errorMsg, onDismiss = { errorMsg = null })

                // Preview Canvas + Draggable Crop Overlay
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(250.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                    contentAlignment = Alignment.Center
                ) {
                    if (loadingPreview) {
                        CircularProgressIndicator()
                    } else {
                        val bmp = editedPreview ?: basePreview
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Editable image preview",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        if (cropOverlayVisible && activeSection == QuickEditSection.CROP_TRANSFORM && bmp != null) {
                            QuickCropOverlay(
                                left = params.cropLeft,
                                top = params.cropTop,
                                right = params.cropRight,
                                bottom = params.cropBottom,
                                onCropChange = { l, t, r, b ->
                                    params = params.copy(
                                        cropLeft = l,
                                        cropTop = t,
                                        cropRight = r,
                                        cropBottom = b
                                    )
                                }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Mode Switcher Pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickEditSection.entries.forEach { section ->
                        val icon = when (section) {
                            QuickEditSection.CROP_TRANSFORM -> Icons.Outlined.Crop
                            QuickEditSection.FILTERS -> Icons.Rounded.AutoFixHigh
                            QuickEditSection.ADJUST -> Icons.Outlined.Tune
                        }
                        LiquidGlassChip(
                            selected = activeSection == section,
                            onClick = {
                                activeSection = section
                                cropOverlayVisible = section == QuickEditSection.CROP_TRANSFORM
                            },
                            label = section.label,
                            icon = icon,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Scrollable controls body
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when (activeSection) {
                        QuickEditSection.CROP_TRANSFORM -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                LiquidGlassButton(
                                    onClick = {
                                        params = params.copy(rotationDegrees = (params.rotationDegrees + 90) % 360)
                                    },
                                    tone = GlassTone.Neutral,
                                    cornerRadius = 14.dp,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                    modifier = Modifier.weight(1f).testTag("quick_edit_rotate_btn")
                                ) {
                                    Icon(Icons.Outlined.Rotate90DegreesCw, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("90°", style = MaterialTheme.typography.labelMedium)
                                }
                                LiquidGlassButton(
                                    onClick = { params = params.copy(flipHorizontal = !params.flipHorizontal) },
                                    tone = if (params.flipHorizontal) GlassTone.Cobalt else GlassTone.Neutral,
                                    cornerRadius = 14.dp,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Outlined.Flip, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Flip H", style = MaterialTheme.typography.labelMedium)
                                }
                                LiquidGlassButton(
                                    onClick = { params = params.copy(flipVertical = !params.flipVertical) },
                                    tone = if (params.flipVertical) GlassTone.Cobalt else GlassTone.Neutral,
                                    cornerRadius = 14.dp,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Flip V", style = MaterialTheme.typography.labelMedium)
                                }
                                LiquidGlassButton(
                                    onClick = { params = ImageEditParams() },
                                    tone = GlassTone.Amber,
                                    cornerRadius = 14.dp,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("Reset", style = MaterialTheme.typography.labelMedium)
                                }
                            }

                            Text(
                                text = "Crop Aspect Ratio (drag blue corners above)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CropAspectPreset.entries.forEach { preset ->
                                    LiquidGlassChip(
                                        selected = false,
                                        onClick = { applyAspectPreset(preset) },
                                        label = preset.label
                                    )
                                }
                                LiquidGlassChip(
                                    selected = !cropOverlayVisible,
                                    onClick = { cropOverlayVisible = !cropOverlayVisible },
                                    label = if (cropOverlayVisible) "Preview Crop" else "Adjust Crop",
                                    selectedTone = GlassTone.Amber
                                )
                            }
                        }

                        QuickEditSection.FILTERS -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ImageFilterPreset.entries.forEach { preset ->
                                    LiquidGlassChip(
                                        selected = params.filter == preset,
                                        onClick = { params = params.copy(filter = preset) },
                                        label = preset.label
                                    )
                                }
                            }
                        }

                        QuickEditSection.ADJUST -> {
                            QuickSliderRow(
                                label = "Brightness",
                                value = params.brightness,
                                range = -100f..100f,
                                display = "${params.brightness.roundToInt()}"
                            ) { params = params.copy(brightness = it) }

                            QuickSliderRow(
                                label = "Contrast",
                                value = params.contrast,
                                range = 0.5f..2f,
                                display = "${(params.contrast * 100).roundToInt()}%"
                            ) { params = params.copy(contrast = it) }

                            QuickSliderRow(
                                label = "Saturation",
                                value = params.saturation,
                                range = 0f..2f,
                                display = "${(params.saturation * 100).roundToInt()}%"
                            ) { params = params.copy(saturation = it) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    display: String,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(
                display,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = range)
    }
}

@Composable
private fun QuickCropOverlay(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    onCropChange: (Float, Float, Float, Float) -> Unit
) {
    var activeHandle by remember { mutableStateOf(-1) }
    var curL by remember(left) { mutableStateOf(left) }
    var curT by remember(top) { mutableStateOf(top) }
    var curR by remember(right) { mutableStateOf(right) }
    var curB by remember(bottom) { mutableStateOf(bottom) }
    val primaryColor = MaterialTheme.colorScheme.primary

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { pos ->
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val corners = listOf(
                            Offset(curL * w, curT * h),
                            Offset(curR * w, curT * h),
                            Offset(curR * w, curB * h),
                            Offset(curL * w, curB * h)
                        )
                        val nearest = corners.mapIndexed { idx, c ->
                            idx to hypot(pos.x - c.x, pos.y - c.y)
                        }.minByOrNull { it.second }
                        activeHandle = if (nearest != null && nearest.second < 110f) nearest.first else -1
                    },
                    onDragEnd = { activeHandle = -1 },
                    onDragCancel = { activeHandle = -1 },
                    onDrag = { change, dragAmount ->
                        if (activeHandle < 0) return@detectDragGestures
                        change.consume()
                        val dx = dragAmount.x / size.width.toFloat().coerceAtLeast(1f)
                        val dy = dragAmount.y / size.height.toFloat().coerceAtLeast(1f)
                        val minSpan = 0.12f
                        when (activeHandle) {
                            0 -> {
                                curL = (curL + dx).coerceIn(0f, curR - minSpan)
                                curT = (curT + dy).coerceIn(0f, curB - minSpan)
                            }
                            1 -> {
                                curR = (curR + dx).coerceIn(curL + minSpan, 1f)
                                curT = (curT + dy).coerceIn(0f, curB - minSpan)
                            }
                            2 -> {
                                curR = (curR + dx).coerceIn(curL + minSpan, 1f)
                                curB = (curB + dy).coerceIn(curT + minSpan, 1f)
                            }
                            3 -> {
                                curL = (curL + dx).coerceIn(0f, curR - minSpan)
                                curB = (curB + dy).coerceIn(curT + minSpan, 1f)
                            }
                        }
                        onCropChange(curL, curT, curR, curB)
                    }
                )
            }
    ) {
        val l = curL * size.width
        val t = curT * size.height
        val r = curR * size.width
        val b = curB * size.height
        val scrim = Color.Black.copy(alpha = 0.48f)

        // Dim outside regions
        drawRect(scrim, Offset(0f, 0f), Size(size.width, t))
        drawRect(scrim, Offset(0f, b), Size(size.width, (size.height - b).coerceAtLeast(0f)))
        drawRect(scrim, Offset(0f, t), Size(l, (b - t).coerceAtLeast(0f)))
        drawRect(scrim, Offset(r, t), Size((size.width - r).coerceAtLeast(0f), (b - t).coerceAtLeast(0f)))

        // Crop border
        val rectW = (r - l).coerceAtLeast(1f)
        val rectH = (b - t).coerceAtLeast(1f)
        drawRect(
            color = Color.White,
            topLeft = Offset(l, t),
            size = Size(rectW, rectH),
            style = Stroke(width = 2.5.dp.toPx())
        )

        // Subtle rule-of-thirds guides
        val guideColor = Color.White.copy(alpha = 0.35f)
        val guideStroke = 1.dp.toPx()
        drawLine(guideColor, Offset(l + rectW / 3f, t), Offset(l + rectW / 3f, b), guideStroke)
        drawLine(guideColor, Offset(l + 2f * rectW / 3f, t), Offset(l + 2f * rectW / 3f, b), guideStroke)
        drawLine(guideColor, Offset(l, t + rectH / 3f), Offset(r, t + rectH / 3f), guideStroke)
        drawLine(guideColor, Offset(l, t + 2f * rectH / 3f), Offset(r, t + 2f * rectH / 3f), guideStroke)

        // 4 glowing corner handles
        listOf(Offset(l, t), Offset(r, t), Offset(r, b), Offset(l, b)).forEach { pt ->
            drawCircle(color = Color.White, radius = 12.dp.toPx(), center = pt)
            drawCircle(color = primaryColor, radius = 8.dp.toPx(), center = pt)
        }
    }
}
