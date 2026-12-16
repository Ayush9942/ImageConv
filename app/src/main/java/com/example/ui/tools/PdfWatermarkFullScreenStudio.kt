package com.example.ui.tools

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.tools.pdf.PdfWatermarkLayout
import com.example.tools.pdf.PdfWatermarkPageScope
import com.example.ui.glass.GlassTone
import com.example.ui.glass.LiquidGlassButton
import com.example.ui.glass.LiquidGlassCard
import com.example.ui.glass.LiquidGlassChip
import com.example.ui.glass.LiquidGlassIconButton
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class FullScreenWatermarkTool(
    val label: String,
    val icon: ImageVector
) {
    ADD("Add", Icons.Outlined.AddCircleOutline),
    FONT("Font", Icons.Outlined.TextFields),
    COLOR("Color", Icons.Outlined.Palette),
    TRANSFORM("Transform", Icons.Outlined.Tune),
    PAGES("Pages", Icons.Outlined.Layers)
}

/**
 * Interactive Full-Screen PDF Watermark Studio:
 * - Direct multi-touch hand gestures on the PDF page:
 *   1-finger drag / tap to move, 2-finger pinch to resize text/logo, 2-finger twist to rotate.
 * - Floating Glass bottom tool dock with live contextual drawers to add/edit Text & Logos,
 *   browse 16 Fonts rendered in their real typefaces, pick any Color/Hex/Opacity,
 *   fine-tune Size/Angle/Snap/Tiled Grid, and configure Layer/Page Range — plus direct Save.
 */
@Composable
fun FullScreenPdfWatermarkStudio(
    pageBitmap: android.graphics.Bitmap,
    currentPage: Int,
    pageCount: Int,
    onPreviousPage: () -> Unit,
    onNextPage: () -> Unit,
    state: PdfWatermarkEditorState,
    onStateChange: (PdfWatermarkEditorState) -> Unit,
    processing: Boolean,
    onSavePdf: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeTool by remember {
        mutableStateOf<FullScreenWatermarkTool?>(
            if (!state.hasActiveWatermark) FullScreenWatermarkTool.ADD else null
        )
    }
    var showCustomColorStudio by remember { mutableStateOf(false) }

    val latestState by rememberUpdatedState(state)
    val latestPageBitmap by rememberUpdatedState(pageBitmap)
    val latestOnStateChange by rememberUpdatedState(onStateChange)

    val logoGalleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val decoded = decodeWatermarkLogoBitmap(context, uri)
                if (decoded != null) {
                    val cur = latestState
                    val nextMode = if (cur.mode == PdfWatermarkMode.TEXT) {
                        if (cur.text.isNotBlank()) PdfWatermarkMode.BOTH else PdfWatermarkMode.LOGO
                    } else {
                        cur.mode
                    }
                    latestOnStateChange(
                        cur.copy(
                            mode = nextMode,
                            logoBitmap = decoded.first,
                            logoName = decoded.second
                        )
                    )
                }
            }
        }
    }

    val logoFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val decoded = decodeWatermarkLogoBitmap(context, uri)
                if (decoded != null) {
                    val cur = latestState
                    val nextMode = if (cur.mode == PdfWatermarkMode.TEXT) {
                        if (cur.text.isNotBlank()) PdfWatermarkMode.BOTH else PdfWatermarkMode.LOGO
                    } else {
                        cur.mode
                    }
                    latestOnStateChange(
                        cur.copy(
                            mode = nextMode,
                            logoBitmap = decoded.first,
                            logoName = decoded.second
                        )
                    )
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF060911))
                .testTag("pdf_fullscreen_watermark_studio")
        ) {
            // ── TOP STUDIO HEADER ───────────────────────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LiquidGlassIconButton(
                    onClick = onDismiss,
                    backdrop = null,
                    modifier = Modifier.testTag("fs_watermark_close")
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Exit full screen watermark studio",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Compact Page Switcher right inside Full Screen
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp)),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = onPreviousPage,
                        enabled = currentPage > 0
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Previous page",
                            tint = if (currentPage > 0) Color.White else Color.White.copy(alpha = 0.3f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = "Page ${currentPage + 1} / $pageCount",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        maxLines = 1
                    )
                    IconButton(
                        onClick = onNextPage,
                        enabled = currentPage < pageCount - 1
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = "Next page",
                            tint = if (currentPage < pageCount - 1) Color.White else Color.White.copy(alpha = 0.3f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                LiquidGlassButton(
                    onClick = onSavePdf,
                    enabled = !processing,
                    tone = GlassTone.Cobalt,
                    cornerRadius = 16.dp,
                    backdrop = null,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("fs_watermark_save_pdf")
                ) {
                    if (processing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                    } else {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("Save", style = MaterialTheme.typography.labelLarge)
                }
            }

            // ── INTERACTIVE MULTI-TOUCH PDF CANVAS ────────────────────────────────
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                val cur = latestState
                                if (!cur.hasActiveWatermark) {
                                    activeTool = FullScreenWatermarkTool.ADD
                                    return@detectTapGestures
                                }
                                if (cur.layout == PdfWatermarkLayout.SINGLE) {
                                    val bmp = latestPageBitmap
                                    val bounds = computeFittedPageBounds(
                                        size.width.toFloat(),
                                        size.height.toFloat(),
                                        bmp.width,
                                        bmp.height
                                    )
                                    val rawNx = ((offset.x - bounds.left) / bounds.width().coerceAtLeast(1f)).coerceIn(0.05f, 0.95f)
                                    val rawNy = ((offset.y - bounds.top) / bounds.height().coerceAtLeast(1f)).coerceIn(0.05f, 0.95f)
                                    val snappedX = if (abs(rawNx - 0.5f) < 0.015f) 0.5f else rawNx
                                    val snappedY = if (abs(rawNy - 0.5f) < 0.015f) 0.5f else rawNy
                                    latestOnStateChange(cur.copy(normX = snappedX, normY = snappedY))
                                }
                            }
                        }
                        .pointerInput(Unit) {
                            detectTransformGestures(panZoomLock = false) { _, pan, zoom, rotation ->
                                val cur = latestState
                                if (!cur.hasActiveWatermark) return@detectTransformGestures

                                val bmp = latestPageBitmap
                                val bounds = computeFittedPageBounds(
                                    size.width.toFloat(),
                                    size.height.toFloat(),
                                    bmp.width,
                                    bmp.height
                                )
                                val pageW = bounds.width().coerceAtLeast(1f)
                                val pageH = bounds.height().coerceAtLeast(1f)

                                var nextX = cur.normX
                                var nextY = cur.normY
                                if (cur.layout == PdfWatermarkLayout.SINGLE && (pan.x != 0f || pan.y != 0f)) {
                                    val rawX = (cur.normX + pan.x / pageW).coerceIn(0.04f, 0.96f)
                                    val rawY = (cur.normY + pan.y / pageH).coerceIn(0.04f, 0.96f)
                                    nextX = if (abs(rawX - 0.5f) < 0.012f && abs(pan.x) < 12f) 0.5f else rawX
                                    nextY = if (abs(rawY - 0.5f) < 0.012f && abs(pan.y) < 12f) 0.5f else rawY
                                }

                                val nextFontSize = if (zoom != 1f && cur.mode != PdfWatermarkMode.LOGO) {
                                    (cur.fontSizePt * zoom).coerceIn(12f, 120f)
                                } else {
                                    cur.fontSizePt
                                }

                                val nextLogoFrac = if (zoom != 1f && cur.mode != PdfWatermarkMode.TEXT && cur.effectiveLogo != null) {
                                    (cur.logoWidthFraction * zoom).coerceIn(0.06f, 0.85f)
                                } else {
                                    cur.logoWidthFraction
                                }

                                val nextAngle = if (rotation != 0f) {
                                    // Match Compose clockwise screen twist to Y-up PDF rotation
                                    var a = (cur.rotationDeg - rotation) % 360f
                                    if (a > 180f) a -= 360f
                                    if (a < -180f) a += 360f
                                    a
                                } else {
                                    cur.rotationDeg
                                }

                                latestOnStateChange(
                                    cur.copy(
                                        normX = nextX,
                                        normY = nextY,
                                        fontSizePt = nextFontSize,
                                        logoWidthFraction = nextLogoFrac,
                                        rotationDeg = nextAngle
                                    )
                                )
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (!pageBitmap.isRecycled) {
                        Image(
                            bitmap = pageBitmap.asImageBitmap(),
                            contentDescription = "Full screen PDF watermark canvas",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                        PdfWatermarkPreviewOverlay(
                            state = state,
                            pageBitmapWidth = pageBitmap.width,
                            pageBitmapHeight = pageBitmap.height,
                            showTargetHandle = false,
                            showSelectionBox = state.hasActiveWatermark,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                // Live Gesture Telemetry Pill OR Empty Prompt Pill at top of canvas
                if (state.hasActiveWatermark) {
                    val summaryParts = buildList {
                        if (state.effectiveText.isNotBlank()) add("${state.fontSizePt.roundToInt()}pt")
                        if (state.effectiveLogo != null) add("Logo ${(state.logoWidthFraction * 100f).roundToInt()}%")
                        add("${state.rotationDeg.roundToInt()}°")
                        add("${(state.opacity * 100f).roundToInt()}% α")
                    }.joinToString(" · ")

                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 6.dp)
                            .clip(CircleShape)
                            .background(Color(0xCC111827))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = summaryParts,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            maxLines = 1
                        )
                        if (state.layout == PdfWatermarkLayout.SINGLE &&
                            (abs(state.normX - 0.5f) > 0.02f || abs(state.normY - 0.5f) > 0.02f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0xFF2563EB).copy(alpha = 0.85f))
                                    .clickable {
                                        onStateChange(state.copy(normX = 0.5f, normY = 0.5f))
                                    }
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "Center",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                            }
                        }
                    }
                } else {
                    LiquidGlassCard(
                        cornerRadius = 20.dp,
                        tone = GlassTone.Elevated,
                        contentPadding = PaddingValues(14.dp),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 24.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Add a Text or Logo Watermark",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Drag with 1 finger to place, pinch with 2 fingers to resize, and twist to rotate.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                LiquidGlassButton(
                                    onClick = {
                                        onStateChange(
                                            state.copy(
                                                mode = if (state.logoBitmap != null) PdfWatermarkMode.BOTH else PdfWatermarkMode.TEXT,
                                                text = state.text.ifBlank { "CONFIDENTIAL" }
                                            )
                                        )
                                        activeTool = FullScreenWatermarkTool.ADD
                                    },
                                    tone = GlassTone.Cobalt,
                                    cornerRadius = 14.dp,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    modifier = Modifier.testTag("fs_quick_add_text")
                                ) {
                                    Icon(Icons.Outlined.TextFields, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("+ Add Text")
                                }
                                LiquidGlassButton(
                                    onClick = {
                                        logoGalleryPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    tone = GlassTone.Neutral,
                                    cornerRadius = 14.dp,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    modifier = Modifier.testTag("fs_quick_add_logo")
                                ) {
                                    Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("+ Add Logo")
                                }
                            }
                        }
                    }
                }
            }

            // ── EXPANDABLE CONTEXTUAL INSPECTOR SHEET ─────────────────────────────
            AnimatedVisibility(
                visible = activeTool != null,
                enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
                exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom)
            ) {
                val tool = activeTool ?: FullScreenWatermarkTool.ADD
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color(0xEE101727))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .heightIn(max = 270.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = when (tool) {
                                FullScreenWatermarkTool.ADD -> "Add Text or Logo"
                                FullScreenWatermarkTool.FONT -> "Fonts (${state.font.label})"
                                FullScreenWatermarkTool.COLOR -> "Colors & Opacity"
                                FullScreenWatermarkTool.TRANSFORM -> "Size, Rotation & Layout"
                                FullScreenWatermarkTool.PAGES -> "Layer & Page Scope"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White
                        )
                        IconButton(
                            onClick = { activeTool = null },
                            modifier = Modifier.testTag("fs_collapse_drawer")
                        ) {
                            Icon(
                                Icons.Outlined.KeyboardArrowDown,
                                contentDescription = "Collapse controls",
                                tint = Color.White.copy(alpha = 0.8f)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        when (tool) {
                            FullScreenWatermarkTool.ADD -> {
                                // Mode Selector: Text / Logo / Text + Logo
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    PdfWatermarkMode.entries.forEach { modeOpt ->
                                        val selected = state.mode == modeOpt
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (selected) Color(0xFF2563EB) else Color.White.copy(alpha = 0.08f),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable { onStateChange(state.copy(mode = modeOpt)) }
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = modeOpt.label,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = Color.White
                                                )
                                            }
                                        }
                                    }
                                }

                                if (state.mode != PdfWatermarkMode.LOGO) {
                                    OutlinedTextField(
                                        value = state.text,
                                        onValueChange = { onStateChange(state.copy(text = it)) },
                                        label = { Text("Watermark text", color = Color.White.copy(alpha = 0.72f)) },
                                        singleLine = true,
                                        trailingIcon = {
                                            if (state.text.isNotEmpty()) {
                                                IconButton(onClick = { onStateChange(state.copy(text = "")) }) {
                                                    Icon(Icons.Outlined.Clear, contentDescription = "Clear text", tint = Color.White)
                                                }
                                            }
                                        },
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedTextColor = Color.White,
                                            unfocusedTextColor = Color.White,
                                            focusedBorderColor = Color(0xFF60A5FA),
                                            unfocusedBorderColor = Color.White.copy(alpha = 0.28f),
                                            cursorColor = Color(0xFF60A5FA)
                                        ),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("fs_watermark_text_input")
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        WATERMARK_PRESET_TEXTS.forEach { preset ->
                                            val sel = state.text.equals(preset, ignoreCase = true)
                                            Surface(
                                                shape = CircleShape,
                                                color = if (sel) Color(0xFF2563EB) else Color.White.copy(alpha = 0.1f),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .clip(CircleShape)
                                                    .clickable { onStateChange(state.copy(text = preset)) }
                                            ) {
                                                Box(
                                                    modifier = Modifier.padding(horizontal = 14.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(preset, style = MaterialTheme.typography.labelMedium, color = Color.White)
                                                }
                                            }
                                        }
                                    }
                                }

                                if (state.mode != PdfWatermarkMode.TEXT) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        LiquidGlassButton(
                                            onClick = {
                                                logoGalleryPicker.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            },
                                            tone = GlassTone.Cobalt,
                                            cornerRadius = 14.dp,
                                            backdrop = null,
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("fs_pick_logo_gallery")
                                        ) {
                                            Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Gallery Logo")
                                        }
                                        LiquidGlassButton(
                                            onClick = { logoFilePicker.launch(arrayOf("image/*", "image/svg+xml")) },
                                            tone = GlassTone.Neutral,
                                            cornerRadius = 14.dp,
                                            backdrop = null,
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("fs_pick_logo_files")
                                        ) {
                                            Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("SVG / Files")
                                        }
                                    }
                                    state.logoBitmap?.takeIf { !it.isRecycled }?.let { bmp ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(Color.White.copy(alpha = 0.08f))
                                                .padding(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = "Watermark logo",
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Color.White.copy(alpha = 0.14f))
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = state.logoName.ifBlank { "Selected Logo" },
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = Color.White,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${bmp.width} × ${bmp.height} px",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color.White.copy(alpha = 0.65f)
                                                )
                                            }
                                            IconButton(
                                                onClick = { onStateChange(state.copy(logoBitmap = null, logoName = "")) }
                                            ) {
                                                Icon(
                                                    Icons.Outlined.DeleteOutline,
                                                    contentDescription = "Remove logo",
                                                    tint = Color(0xFFF87171)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            FullScreenWatermarkTool.FONT -> {
                                WatermarkFontSelectorRow(
                                    selectedFont = state.font,
                                    onSelectFont = { onStateChange(state.copy(font = it)) },
                                    darkSurface = true
                                )
                                Text(
                                    text = "Text Size: ${state.fontSizePt.roundToInt()} pt (or pinch with 2 fingers)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.78f)
                                )
                                Slider(
                                    value = state.fontSizePt,
                                    onValueChange = { onStateChange(state.copy(fontSizePt = it)) },
                                    valueRange = 12f..120f
                                )
                            }

                            FullScreenWatermarkTool.COLOR -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Text Color",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White.copy(alpha = 0.8f)
                                    )
                                    TextButton(
                                        onClick = { showCustomColorStudio = !showCustomColorStudio },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text(
                                            text = if (showCustomColorStudio) "Hide Hex Studio" else "All Colors / Hex",
                                            color = Color(0xFF93C5FD)
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    WATERMARK_PRESET_COLORS.forEach { (name, rgb) ->
                                        val selected = state.colorRgb == rgb
                                        val swatch = Color(rgb.first, rgb.second, rgb.third)
                                        val isLight = rgb.first * 0.299f + rgb.second * 0.587f + rgb.third * 0.114f > 180f
                                        Box(
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .size(48.dp)
                                                .clip(CircleShape)
                                                .clickable { onStateChange(state.copy(colorRgb = rgb)) },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .clip(CircleShape)
                                                    .background(swatch, CircleShape)
                                                    .border(
                                                        width = if (selected) 2.5.dp else 1.dp,
                                                        color = if (selected) Color(0xFF60A5FA) else Color.White.copy(alpha = 0.35f),
                                                        shape = CircleShape
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (selected) {
                                                    Icon(
                                                        Icons.Rounded.Check,
                                                        contentDescription = "$name selected",
                                                        tint = if (isLight) Color.Black else Color.White,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                if (showCustomColorStudio) {
                                    WatermarkCustomColorPicker(
                                        colorRgb = state.colorRgb,
                                        onColorChanged = { onStateChange(state.copy(colorRgb = it)) }
                                    )
                                }
                                Text(
                                    text = "Opacity: ${(state.opacity * 100f).roundToInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.78f)
                                )
                                Slider(
                                    value = state.opacity,
                                    onValueChange = { onStateChange(state.copy(opacity = it)) },
                                    valueRange = 0.05f..1.0f
                                )
                            }

                            FullScreenWatermarkTool.TRANSFORM -> {
                                Text(
                                    text = "Tip: Drag with 1 finger to move, pinch with 2 fingers to resize, and twist to rotate directly on the page.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF93C5FD)
                                )

                                if (state.mode != PdfWatermarkMode.LOGO) {
                                    Text(
                                        text = "Text Size: ${state.fontSizePt.roundToInt()} pt",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.8f)
                                    )
                                    Slider(
                                        value = state.fontSizePt,
                                        onValueChange = { onStateChange(state.copy(fontSizePt = it)) },
                                        valueRange = 12f..120f
                                    )
                                }
                                if (state.mode != PdfWatermarkMode.TEXT && state.effectiveLogo != null) {
                                    Text(
                                        text = "Logo Width: ${(state.logoWidthFraction * 100f).roundToInt()}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.8f)
                                    )
                                    Slider(
                                        value = state.logoWidthFraction,
                                        onValueChange = { onStateChange(state.copy(logoWidthFraction = it)) },
                                        valueRange = 0.06f..0.85f
                                    )
                                }

                                Text(
                                    text = "Rotation: ${state.rotationDeg.roundToInt()}°",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.8f)
                                )
                                Slider(
                                    value = state.rotationDeg,
                                    onValueChange = { onStateChange(state.copy(rotationDeg = it)) },
                                    valueRange = -180f..180f
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(0f to "0°", 45f to "45°", -45f to "-45°", 90f to "90°").forEach { (deg, lbl) ->
                                        val sel = abs(state.rotationDeg - deg) < 2f
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (sel) Color(0xFF2563EB) else Color.White.copy(alpha = 0.1f),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { onStateChange(state.copy(rotationDeg = deg)) }
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(lbl, style = MaterialTheme.typography.labelMedium, color = Color.White)
                                            }
                                        }
                                    }
                                }

                                // Single vs Tiled Grid
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    PdfWatermarkLayout.entries.forEach { layoutOpt ->
                                        val sel = state.layout == layoutOpt
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (sel) Color(0xFF2563EB) else Color.White.copy(alpha = 0.1f),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable { onStateChange(state.copy(layout = layoutOpt)) }
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(layoutOpt.label, style = MaterialTheme.typography.labelLarge, color = Color.White)
                                            }
                                        }
                                    }
                                }

                                if (state.layout == PdfWatermarkLayout.SINGLE) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        POSITION_PRESETS.chunked(3).forEach { row ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                row.forEach { (lbl, px, py) ->
                                                    val near = abs(state.normX - px) < 0.06f && abs(state.normY - py) < 0.06f
                                                    Surface(
                                                        shape = RoundedCornerShape(10.dp),
                                                        color = if (near) Color(0xFF2563EB) else Color.White.copy(alpha = 0.08f),
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .heightIn(min = 48.dp)
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .clickable { onStateChange(state.copy(normX = px, normY = py)) }
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Text(lbl, style = MaterialTheme.typography.labelMedium, color = Color.White)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    Text(
                                        text = "Tile Density: ${state.tileDensity} × ${state.tileDensity}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.8f)
                                    )
                                    Slider(
                                        value = state.tileDensity.toFloat(),
                                        onValueChange = { onStateChange(state.copy(tileDensity = it.roundToInt().coerceIn(2, 5))) },
                                        valueRange = 2f..5f,
                                        steps = 2
                                    )
                                }
                            }

                            FullScreenWatermarkTool.PAGES -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Behind PDF Text", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                                        Text(
                                            text = if (state.behindContent) "Underneath vector PDF text" else "Drawn in front of content",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.65f)
                                        )
                                    }
                                    Switch(
                                        checked = state.behindContent,
                                        onCheckedChange = { onStateChange(state.copy(behindContent = it)) }
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    PdfWatermarkPageScope.entries.forEach { scopeOpt ->
                                        val lbl = if (scopeOpt == PdfWatermarkPageScope.CURRENT_PAGE) {
                                            "Page ${currentPage + 1}"
                                        } else {
                                            scopeOpt.label
                                        }
                                        val sel = state.pageScope == scopeOpt
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (sel) Color(0xFF2563EB) else Color.White.copy(alpha = 0.1f),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable { onStateChange(state.copy(pageScope = scopeOpt)) }
                                        ) {
                                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                                Text(
                                                    lbl,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = Color.White,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                                if (state.pageScope == PdfWatermarkPageScope.CUSTOM_RANGE) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedTextField(
                                            value = state.pageRangeText,
                                            onValueChange = { onStateChange(state.copy(pageRangeText = it)) },
                                            label = { Text("Pages (e.g. 1-3, 5)", color = Color.White.copy(alpha = 0.7f)) },
                                            singleLine = true,
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedTextColor = Color.White,
                                                unfocusedTextColor = Color.White,
                                                focusedBorderColor = Color(0xFF60A5FA),
                                                unfocusedBorderColor = Color.White.copy(alpha = 0.28f)
                                            ),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (pageCount > 1) {
                                            LiquidGlassButton(
                                                onClick = { onStateChange(state.copy(pageRangeText = "2-$pageCount")) },
                                                tone = GlassTone.Neutral,
                                                cornerRadius = 12.dp,
                                                backdrop = null,
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                                            ) {
                                                Text("Skip P.1", style = MaterialTheme.typography.labelMedium)
                                            }
                                        }
                                    }
                                }
                                if (state.hasActiveWatermark) {
                                    TextButton(
                                        onClick = {
                                            onStateChange(
                                                state.copy(
                                                    text = "",
                                                    logoBitmap = null,
                                                    logoName = ""
                                                )
                                            )
                                        },
                                        modifier = Modifier
                                            .align(Alignment.End)
                                            .heightIn(min = 48.dp)
                                    ) {
                                        Text("Clear Watermark", color = Color(0xFFF87171))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ── FLOATING BOTTOM TOOL DOCK ─────────────────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xEE0F172A))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp))
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FullScreenWatermarkTool.entries.forEach { tool ->
                    val selected = activeTool == tool
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) Color(0xFF2563EB) else Color.Transparent,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                activeTool = if (selected) null else tool
                            }
                            .testTag("fs_dock_${tool.name.lowercase()}")
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 6.dp, horizontal = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = tool.icon,
                                contentDescription = tool.label,
                                tint = if (selected) Color.White else Color.White.copy(alpha = 0.78f),
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = tool.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (selected) Color.White else Color.White.copy(alpha = 0.78f),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
