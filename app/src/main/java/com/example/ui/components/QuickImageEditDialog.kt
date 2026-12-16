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
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.example.ui.glass.LiquidGlassChip
import com.example.ui.glass.LiquidGlassIconButton
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileOutputStream
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

private enum class QuickEditSection(val label: String) {
    CROP_TRANSFORM("Crop"),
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
 * Reusable Full-Screen Edge-to-Edge Liquid Glass Quick Image Editor & Crop studio that can be
 * launched from ANY image-accepting workflow (Format Converter, Image to PDF, Compressor,
 * Resizer, OCR, Base64, Contact Sheet, Add Pages to PDF).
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
            runCatching { ImageToolkitEngine.decodeBoundedBitmap(context, sourceUri, 1280) }.getOrNull()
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
            decorFitsSystemWindows = false,
            dismissOnBackPress = !applying,
            dismissOnClickOutside = false
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF060911))
                .testTag("quick_image_edit_dialog")
        ) {
            // ── Edge-to-Edge Full-Screen Top Bar ──────────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LiquidGlassIconButton(
                    onClick = { if (!applying) onDismiss() },
                    enabled = !applying,
                    backdrop = null,
                    modifier = Modifier.testTag("quick_edit_cancel_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Cancel editing",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                LiquidGlassIconButton(
                    onClick = { params = ImageEditParams() },
                    enabled = !applying,
                    backdrop = null
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Reset all edits",
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }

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
                    backdrop = null,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("quick_edit_apply_button")
                ) {
                    if (applying) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                    } else {
                        Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Apply", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                    }
                }
            }

            if (errorMsg != null) {
                Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                    ErrorBannerCard(message = errorMsg, onDismiss = { errorMsg = null })
                }
            }

            // ── Full-Screen Live Image Canvas + Image-Fitted Crop Overlay ─────────
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                if (loadingPreview) {
                    CircularProgressIndicator()
                } else {
                    val bmp = editedPreview ?: basePreview
                    val imgBmp = remember(bmp) { bmp?.takeIf { !it.isRecycled }?.asImageBitmap() }
                    if (bmp != null && imgBmp != null) {
                        FittedImageCropBox(
                            bitmap = bmp,
                            imageBitmap = imgBmp,
                            showCrop = cropOverlayVisible && activeSection == QuickEditSection.CROP_TRANSFORM,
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

            // ── Compact Bottom Glass Control Dock ─────────────────────────────────
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .background(Color(0xF00D1322))
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Active tool controls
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
                                backdrop = null,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("quick_edit_rotate_btn")
                            ) {
                                Icon(Icons.Outlined.Rotate90DegreesCw, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("90°", style = MaterialTheme.typography.labelMedium)
                            }
                            LiquidGlassButton(
                                onClick = { params = params.copy(flipHorizontal = !params.flipHorizontal) },
                                tone = if (params.flipHorizontal) GlassTone.Cobalt else GlassTone.Neutral,
                                cornerRadius = 14.dp,
                                backdrop = null,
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
                                backdrop = null,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Flip V", style = MaterialTheme.typography.labelMedium)
                            }
                            LiquidGlassButton(
                                onClick = { cropOverlayVisible = !cropOverlayVisible },
                                tone = if (!cropOverlayVisible) GlassTone.Amber else GlassTone.Elevated,
                                cornerRadius = 14.dp,
                                backdrop = null,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    if (cropOverlayVisible) "Preview" else "Crop",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }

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
                                    label = preset.label,
                                    backdrop = null
                                )
                            }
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
                                    label = preset.label,
                                    backdrop = null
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
                            backdrop = null,
                            modifier = Modifier.weight(1f)
                        )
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
            Text(label, style = MaterialTheme.typography.labelLarge, color = Color.White)
            Text(
                display,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.height(34.dp)
        )
    }
}

/**
 * Renders [imageBitmap] with [ContentScale.Fit] and aligns the interactive crop frame
 * directly to the fitted image rectangle so crop handles never float over empty letterbox space.
 */
@Composable
fun FittedImageCropBox(
    bitmap: Bitmap,
    imageBitmap: androidx.compose.ui.graphics.ImageBitmap,
    showCrop: Boolean,
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    onCropChange: (Float, Float, Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val insetPx = with(density) { 16.dp.toPx() }
    val primaryColor = MaterialTheme.colorScheme.primary

    var activeHandle by remember { mutableIntStateOf(-1) } // 0..3 corners, 4 = move box
    var curL by remember(left) { mutableFloatStateOf(left) }
    var curT by remember(top) { mutableFloatStateOf(top) }
    var curR by remember(right) { mutableFloatStateOf(right) }
    var curB by remember(bottom) { mutableFloatStateOf(bottom) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val fullW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val fullH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val availW = (fullW - insetPx * 2f).coerceAtLeast(1f)
        val availH = (fullH - insetPx * 2f).coerceAtLeast(1f)
        val bmpW = bitmap.width.coerceAtLeast(1).toFloat()
        val bmpH = bitmap.height.coerceAtLeast(1).toFloat()

        val fitScale = min(availW / bmpW, availH / bmpH)
        val drawW = bmpW * fitScale
        val drawH = bmpH * fitScale
        val offX = (fullW - drawW) / 2f
        val offY = (fullH - drawH) / 2f

        Image(
            bitmap = imageBitmap,
            contentDescription = "Editable image preview",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        )

        if (showCrop) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(drawW, drawH, offX, offY) {
                        detectDragGestures(
                            onDragStart = { pos ->
                                val corners = listOf(
                                    Offset(offX + curL * drawW, offY + curT * drawH),
                                    Offset(offX + curR * drawW, offY + curT * drawH),
                                    Offset(offX + curR * drawW, offY + curB * drawH),
                                    Offset(offX + curL * drawW, offY + curB * drawH)
                                )
                                val nearest = corners.mapIndexed { idx, c ->
                                    idx to hypot(pos.x - c.x, pos.y - c.y)
                                }.minByOrNull { it.second }
                                activeHandle = when {
                                    nearest != null && nearest.second < 115f -> nearest.first
                                    pos.x in (offX + curL * drawW)..(offX + curR * drawW) &&
                                        pos.y in (offY + curT * drawH)..(offY + curB * drawH) -> 4
                                    else -> -1
                                }
                            },
                            onDragEnd = { activeHandle = -1 },
                            onDragCancel = { activeHandle = -1 },
                            onDrag = { change, dragAmount ->
                                if (activeHandle < 0) return@detectDragGestures
                                change.consume()
                                val dx = dragAmount.x / drawW.coerceAtLeast(1f)
                                val dy = dragAmount.y / drawH.coerceAtLeast(1f)
                                val minSpan = 0.10f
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
                                    4 -> {
                                        val w = curR - curL
                                        val h = curB - curT
                                        val nextL = (curL + dx).coerceIn(0f, 1f - w)
                                        val nextT = (curT + dy).coerceIn(0f, 1f - h)
                                        curL = nextL
                                        curT = nextT
                                        curR = nextL + w
                                        curB = nextT + h
                                    }
                                }
                                onCropChange(curL, curT, curR, curB)
                            }
                        )
                    }
            ) {
                val l = offX + curL * drawW
                val t = offY + curT * drawH
                val r = offX + curR * drawW
                val b = offY + curB * drawH
                val imgRight = offX + drawW
                val imgBottom = offY + drawH
                val scrim = Color.Black.copy(alpha = 0.56f)

                // Dim outside crop rectangle within image bounds
                drawRect(scrim, Offset(offX, offY), Size(drawW, (t - offY).coerceAtLeast(0f)))
                drawRect(scrim, Offset(offX, b), Size(drawW, (imgBottom - b).coerceAtLeast(0f)))
                drawRect(scrim, Offset(offX, t), Size((l - offX).coerceAtLeast(0f), (b - t).coerceAtLeast(0f)))
                drawRect(scrim, Offset(r, t), Size((imgRight - r).coerceAtLeast(0f), (b - t).coerceAtLeast(0f)))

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
                listOf(Offset(l, t), Offset(r, t), Offset(r, b), Offset(l, b)).forEachIndexed { idx, pt ->
                    if (idx == activeHandle) {
                        drawCircle(color = primaryColor.copy(alpha = 0.30f), radius = 22.dp.toPx(), center = pt)
                    }
                    drawCircle(color = Color.White, radius = 12.dp.toPx(), center = pt)
                    drawCircle(color = primaryColor, radius = 8.dp.toPx(), center = pt)
                }
            }
        }
    }
}
