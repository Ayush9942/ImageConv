package com.example.ui.tools

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import com.caverock.androidsvg.SVG
import com.example.data.ToolkitExportHelper
import com.example.tools.image.ImageToolkitEngine
import com.example.tools.pdf.PdfWatermarkFont
import com.example.tools.pdf.PdfWatermarkLayout
import com.example.tools.pdf.PdfWatermarkPageScope
import com.example.ui.components.ToolSectionCard
import com.example.ui.glass.GlassTone
import com.example.ui.glass.LiquidGlassButton
import com.example.ui.glass.LiquidGlassCard
import com.example.ui.glass.LiquidGlassChip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class PdfWatermarkMode(val label: String) {
    TEXT("Text"),
    LOGO("Logo"),
    BOTH("Text + Logo")
}

data class PdfWatermarkEditorState(
    val mode: PdfWatermarkMode = PdfWatermarkMode.TEXT,
    val text: String = "",
    val logoBitmap: Bitmap? = null,
    val logoName: String = "",
    val normX: Float = 0.5f,
    val normY: Float = 0.5f,
    val opacity: Float = 0.28f,
    val rotationDeg: Float = 42f,
    val fontSizePt: Float = 42f,
    val logoWidthFraction: Float = 0.28f,
    val colorRgb: Triple<Int, Int, Int> = Triple(37, 99, 235),
    val font: PdfWatermarkFont = PdfWatermarkFont.SANS_BOLD,
    val layout: PdfWatermarkLayout = PdfWatermarkLayout.SINGLE,
    val tileDensity: Int = 3,
    val behindContent: Boolean = false,
    val pageScope: PdfWatermarkPageScope = PdfWatermarkPageScope.ALL_PAGES,
    val pageRangeText: String = ""
) {
    val effectiveText: String
        get() = if (mode == PdfWatermarkMode.LOGO) "" else text

    val effectiveLogo: Bitmap?
        get() = if (mode == PdfWatermarkMode.TEXT) null else logoBitmap?.takeIf { !it.isRecycled }

    val hasActiveWatermark: Boolean
        get() = effectiveText.isNotBlank() || effectiveLogo != null
}

internal val WATERMARK_PRESET_TEXTS = listOf(
    "CONFIDENTIAL",
    "DRAFT",
    "APPROVED",
    "DO NOT COPY",
    "SAMPLE",
    "PRIVATE",
    "ORIGINAL",
    "COPYRIGHT"
)

internal val WATERMARK_PRESET_COLORS: List<Pair<String, Triple<Int, Int, Int>>> = listOf(
    "Slate" to Triple(71, 85, 105),
    "Black" to Triple(17, 24, 39),
    "Blue" to Triple(37, 99, 235),
    "Red" to Triple(220, 38, 38),
    "Emerald" to Triple(5, 150, 105),
    "Purple" to Triple(124, 58, 237),
    "Amber" to Triple(217, 119, 6),
    "White" to Triple(255, 255, 255)
)

internal val POSITION_PRESETS: List<Triple<String, Float, Float>> = listOf(
    Triple("TL", 0.18f, 0.14f),
    Triple("TC", 0.50f, 0.14f),
    Triple("TR", 0.82f, 0.14f),
    Triple("ML", 0.18f, 0.50f),
    Triple("C", 0.50f, 0.50f),
    Triple("MR", 0.82f, 0.50f),
    Triple("BL", 0.18f, 0.86f),
    Triple("BC", 0.50f, 0.86f),
    Triple("BR", 0.82f, 0.86f)
)

internal fun resolveWatermarkTypeface(context: Context, font: PdfWatermarkFont): Typeface {
    val resId = font.fontResId
    if (resId != null) {
        runCatching { ResourcesCompat.getFont(context, resId) }.getOrNull()?.let { return it }
    }
    return when (font) {
        PdfWatermarkFont.SANS_BOLD -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        PdfWatermarkFont.SANS_REGULAR -> Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        PdfWatermarkFont.SERIF_BOLD -> Typeface.create(Typeface.SERIF, Typeface.BOLD)
        PdfWatermarkFont.MONO_BOLD -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        else -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
}

internal fun watermarkComposeFontFamily(font: PdfWatermarkFont): FontFamily {
    val resId = font.fontResId
    if (resId != null) {
        return FontFamily(Font(resId))
    }
    return when (font) {
        PdfWatermarkFont.SANS_BOLD, PdfWatermarkFont.SANS_REGULAR -> FontFamily.SansSerif
        PdfWatermarkFont.SERIF_BOLD -> FontFamily.Serif
        PdfWatermarkFont.MONO_BOLD -> FontFamily.Monospace
        else -> FontFamily.SansSerif
    }
}

/**
 * Computes the fitted PDF page rectangle inside a `ContentScale.Fit` preview Box so
 * watermark previews and drag/tap gestures align accurately with actual PDF page bounds.
 */
internal fun computeFittedPageBounds(
    containerWidth: Float,
    containerHeight: Float,
    bitmapWidth: Int,
    bitmapHeight: Int
): RectF {
    if (containerWidth <= 0f || containerHeight <= 0f || bitmapWidth <= 0 || bitmapHeight <= 0) {
        return RectF(0f, 0f, containerWidth.coerceAtLeast(1f), containerHeight.coerceAtLeast(1f))
    }
    val scale = min(containerWidth / bitmapWidth.toFloat(), containerHeight / bitmapHeight.toFloat())
    val drawnW = bitmapWidth * scale
    val drawnH = bitmapHeight * scale
    val left = (containerWidth - drawnW) * 0.5f
    val top = (containerHeight - drawnH) * 0.5f
    return RectF(left, top, left + drawnW, top + drawnH)
}

/**
 * Decodes either a raster logo (PNG/JPG/WEBP/BMP, preserving alpha transparency)
 * or a vector SVG logo into a crisp transparent ARGB_8888 Bitmap.
 */
suspend fun decodeWatermarkLogoBitmap(
    context: Context,
    uri: Uri
): Pair<Bitmap, String>? = withContext(Dispatchers.IO) {
    runCatching {
        val displayName = ToolkitExportHelper.queryDisplayName(context, uri, "logo.png")
        val mime = context.contentResolver.getType(uri).orEmpty().lowercase(Locale.ROOT)
        val isSvg = mime.contains("svg") || displayName.lowercase(Locale.ROOT).endsWith(".svg")

        val bitmap = if (isSvg) {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val svg = SVG.getFromInputStream(stream)
                val docW = svg.documentWidth
                val docH = svg.documentHeight
                val vb = svg.documentViewBox
                val aspect = when {
                    docW > 0f && docH > 0f -> docW / docH
                    vb != null && vb.height() > 0f -> vb.width() / vb.height()
                    else -> 1f
                }.coerceIn(0.2f, 5f)
                val targetW = if (aspect >= 1f) 768 else (768f * aspect).roundToInt().coerceAtLeast(64)
                val targetH = if (aspect >= 1f) (768f / aspect).roundToInt().coerceAtLeast(64) else 768
                svg.setDocumentWidth("100%")
                svg.setDocumentHeight("100%")
                Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888).also { bmp ->
                    bmp.eraseColor(AndroidColor.TRANSPARENT)
                    val canvas = AndroidCanvas(bmp)
                    svg.renderToCanvas(canvas)
                }
            }
        } else {
            ImageToolkitEngine.decodeBoundedBitmap(context, uri, maxEdge = 1024)
        }

        bitmap?.let { it to displayName }
    }.getOrNull()
}

/**
 * Live real-time watermark preview overlaid directly on top of the PDF page preview (and full-screen preview).
 */
@Composable
fun PdfWatermarkPreviewOverlay(
    state: PdfWatermarkEditorState,
    pageBitmapWidth: Int,
    pageBitmapHeight: Int,
    showTargetHandle: Boolean,
    modifier: Modifier = Modifier,
    showSelectionBox: Boolean = false
) {
    if (!state.hasActiveWatermark) return

    val context = LocalContext.current
    val activeText = state.effectiveText.trim()
    val activeLogo = state.effectiveLogo
    val alphaByte = (state.opacity.coerceIn(0.05f, 1.0f) * 255f).roundToInt().coerceIn(12, 255)
    val (r, g, b) = state.colorRgb
    val typeface = remember(state.font) { resolveWatermarkTypeface(context, state.font) }

    val textPaint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            textAlign = AndroidPaint.Align.CENTER
        }
    }
    val imgPaint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG)
    }
    val framePaint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            style = AndroidPaint.Style.STROKE
            color = AndroidColor.argb(230, 59, 130, 246)
            pathEffect = android.graphics.DashPathEffect(floatArrayOf(12f, 8f), 0f)
        }
    }
    val handleFillPaint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            style = AndroidPaint.Style.FILL
            color = AndroidColor.WHITE
        }
    }
    val handleStrokePaint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            style = AndroidPaint.Style.STROKE
            color = AndroidColor.rgb(37, 99, 235)
        }
    }

    Canvas(modifier = modifier) {
        val bounds = computeFittedPageBounds(size.width, size.height, pageBitmapWidth, pageBitmapHeight)
        val pageW = bounds.width().coerceAtLeast(1f)
        val pageH = bounds.height().coerceAtLeast(1f)

        val previewScale = min(pageW, pageH) / 595f
        val baseTextPx = (state.fontSizePt * previewScale).coerceIn(6f, pageW * 0.55f)
        val effectiveTextPx = if (state.layout == PdfWatermarkLayout.TILED) {
            baseTextPx * 0.62f
        } else {
            baseTextPx
        }

        textPaint.color = AndroidColor.argb(alphaByte, r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))
        textPaint.typeface = typeface
        textPaint.textSize = effectiveTextPx
        imgPaint.alpha = alphaByte
        framePaint.strokeWidth = 1.6.dp.toPx()
        handleStrokePaint.strokeWidth = 2.dp.toPx()

        val logoW: Float
        val logoH: Float
        if (activeLogo != null) {
            val baseFrac = state.logoWidthFraction.coerceIn(0.06f, 0.85f)
            val scaledFrac = if (state.layout == PdfWatermarkLayout.TILED) {
                (baseFrac * 0.58f).coerceAtLeast(0.08f)
            } else {
                baseFrac
            }
            logoW = pageW * scaledFrac
            val aspect = activeLogo.height.toFloat() / activeLogo.width.coerceAtLeast(1).toFloat()
            logoH = (logoW * aspect).coerceAtMost(pageH * 0.78f)
        } else {
            logoW = 0f
            logoH = 0f
        }

        val centers: List<Offset> = if (state.layout == PdfWatermarkLayout.TILED) {
            val count = state.tileDensity.coerceIn(2, 5)
            buildList {
                for (row in 0 until count) {
                    val ny = (row + 0.5f) / count.toFloat()
                    for (col in 0 until count) {
                        val nx = (col + 0.5f) / count.toFloat()
                        add(Offset(bounds.left + nx * pageW, bounds.top + ny * pageH))
                    }
                }
            }
        } else {
            listOf(
                Offset(
                    bounds.left + state.normX.coerceIn(0.04f, 0.96f) * pageW,
                    bounds.top + state.normY.coerceIn(0.04f, 0.96f) * pageH
                )
            )
        }

        val gap = if (activeLogo != null && activeText.isNotEmpty()) {
            (effectiveTextPx * 0.45f).coerceIn(4f, 16f)
        } else {
            0f
        }
        val textMetrics = textPaint.fontMetrics
        val textCenterOffsetY = -(textMetrics.ascent + textMetrics.descent) * 0.5f
        val textVisualH = if (activeText.isNotEmpty()) (textMetrics.descent - textMetrics.ascent) * 0.78f else 0f
        val textVisualW = if (activeText.isNotEmpty()) textPaint.measureText(activeText) else 0f

        drawIntoCanvas { canvas ->
            val nc = canvas.nativeCanvas
            nc.save()
            nc.clipRect(bounds)

            centers.forEach { center ->
                nc.save()
                nc.translate(center.x, center.y)
                // Negate angle so Compose Y-down screen matches PDF Y-up counter-clockwise Matrix
                nc.rotate(-state.rotationDeg)

                val logoCenterY = if (activeText.isNotEmpty()) -(gap + textVisualH) * 0.5f else 0f
                val textCenterY = if (activeLogo != null) (gap + logoH) * 0.5f else 0f

                if (activeLogo != null && logoW > 0f && logoH > 0f) {
                    val dst = RectF(
                        -logoW * 0.5f,
                        logoCenterY - logoH * 0.5f,
                        logoW * 0.5f,
                        logoCenterY + logoH * 0.5f
                    )
                    nc.drawBitmap(activeLogo, null, dst, imgPaint)
                }

                if (activeText.isNotEmpty()) {
                    nc.drawText(activeText, 0f, textCenterY + textCenterOffsetY, textPaint)
                }

                if (showSelectionBox && state.layout == PdfWatermarkLayout.SINGLE) {
                    val boxW = max(logoW, textVisualW).coerceAtLeast(24.dp.toPx()) + 16.dp.toPx()
                    val topY = if (activeLogo != null) logoCenterY - logoH * 0.5f else textCenterY - textVisualH * 0.5f
                    val botY = if (activeText.isNotEmpty()) textCenterY + textVisualH * 0.5f else logoCenterY + logoH * 0.5f
                    val pad = 8.dp.toPx()
                    val selRect = RectF(-boxW * 0.5f, topY - pad, boxW * 0.5f, botY + pad)
                    nc.drawRoundRect(selRect, 8.dp.toPx(), 8.dp.toPx(), framePaint)

                    val handleR = 4.5.dp.toPx()
                    val corners = listOf(
                        selRect.left to selRect.top,
                        selRect.right to selRect.top,
                        selRect.left to selRect.bottom,
                        selRect.right to selRect.bottom
                    )
                    corners.forEach { (hx, hy) ->
                        nc.drawCircle(hx, hy, handleR, handleFillPaint)
                        nc.drawCircle(hx, hy, handleR, handleStrokePaint)
                    }
                }

                nc.restore()
            }
            nc.restore()
        }

        // Subtle alignment guide lines when snapped near center (50%) in Single mode
        if ((showTargetHandle || showSelectionBox) && state.layout == PdfWatermarkLayout.SINGLE) {
            val cx = bounds.left + state.normX.coerceIn(0.04f, 0.96f) * pageW
            val cy = bounds.top + state.normY.coerceIn(0.04f, 0.96f) * pageH
            if (showSelectionBox) {
                if (abs(state.normX - 0.5f) < 0.018f) {
                    drawLine(
                        color = Color(0xFF38BDF8).copy(alpha = 0.72f),
                        start = Offset(bounds.left + pageW * 0.5f, bounds.top),
                        end = Offset(bounds.left + pageW * 0.5f, bounds.bottom),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    )
                }
                if (abs(state.normY - 0.5f) < 0.018f) {
                    drawLine(
                        color = Color(0xFF38BDF8).copy(alpha = 0.72f),
                        start = Offset(bounds.left, bounds.top + pageH * 0.5f),
                        end = Offset(bounds.right, bounds.top + pageH * 0.5f),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    )
                }
            }
            if (showTargetHandle) {
                drawCircle(
                    color = Color(0xFF2563EB).copy(alpha = 0.85f),
                    radius = 12.dp.toPx(),
                    center = Offset(cx, cy),
                    style = Stroke(
                        width = 1.6.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                    )
                )
                drawCircle(
                    color = Color(0xFF2563EB),
                    radius = 3.5.dp.toPx(),
                    center = Offset(cx, cy)
                )
            }
        }
    }
}

/**
 * Full-featured Watermark Studio Panel supporting Text, Logo/Image, Text+Logo,
 * 3x3 + Drag Placement, Tiled Grids, 16 Fonts, All RGB/HSV/Hex Colors, Opacity, Angle, Layering, & Page Ranges.
 */
@Composable
fun PdfWatermarkEditorPanel(
    state: PdfWatermarkEditorState,
    onStateChange: (PdfWatermarkEditorState) -> Unit,
    currentPageNumber: Int,
    pageCount: Int,
    customFileName: String,
    onCustomFileNameChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    onOpenFullScreenStudio: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showCustomColorStudio by remember { mutableStateOf(false) }

    val logoGalleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val decoded = decodeWatermarkLogoBitmap(context, uri)
                if (decoded != null) {
                    val nextMode = if (state.mode == PdfWatermarkMode.TEXT) {
                        if (state.text.isNotBlank()) PdfWatermarkMode.BOTH else PdfWatermarkMode.LOGO
                    } else {
                        state.mode
                    }
                    onStateChange(
                        state.copy(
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
                    val nextMode = if (state.mode == PdfWatermarkMode.TEXT) {
                        if (state.text.isNotBlank()) PdfWatermarkMode.BOTH else PdfWatermarkMode.LOGO
                    } else {
                        state.mode
                    }
                    onStateChange(
                        state.copy(
                            mode = nextMode,
                            logoBitmap = decoded.first,
                            logoName = decoded.second
                        )
                    )
                }
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (onOpenFullScreenStudio != null) {
            LiquidGlassButton(
                onClick = onOpenFullScreenStudio,
                tone = GlassTone.Cobalt,
                cornerRadius = 18.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("watermark_open_fullscreen_studio")
            ) {
                Icon(Icons.Outlined.Fullscreen, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Open Full-Screen Gesture Studio", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Outlined.TouchApp, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }

        // 1. Watermark Type & Content (Text / Logo / Both)
        ToolSectionCard(title = "Watermark Content", icon = Icons.Outlined.WaterDrop) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PdfWatermarkMode.entries.forEach { mode ->
                    LiquidGlassChip(
                        selected = state.mode == mode,
                        onClick = { onStateChange(state.copy(mode = mode)) },
                        label = mode.label,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("watermark_mode_${mode.name.lowercase()}")
                    )
                }
            }

            if (state.mode != PdfWatermarkMode.LOGO) {
                OutlinedTextField(
                    value = state.text,
                    onValueChange = { onStateChange(state.copy(text = it)) },
                    label = { Text("Watermark text (e.g. CONFIDENTIAL)") },
                    singleLine = true,
                    trailingIcon = {
                        if (state.text.isNotEmpty()) {
                            IconButton(onClick = { onStateChange(state.copy(text = "")) }) {
                                Icon(Icons.Outlined.Clear, contentDescription = "Clear watermark text")
                            }
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("watermark_text_input")
                )

                // Quick stamp text presets
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WATERMARK_PRESET_TEXTS.forEach { preset ->
                        LiquidGlassChip(
                            selected = state.text.equals(preset, ignoreCase = true),
                            onClick = { onStateChange(state.copy(text = preset)) },
                            label = preset
                        )
                    }
                }

                // Font style selector (16 fonts rendered in their real font faces)
                Text(
                    text = "Font Style (${state.font.label})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                WatermarkFontSelectorRow(
                    selectedFont = state.font,
                    onSelectFont = { onStateChange(state.copy(font = it)) }
                )

                Text(
                    text = "Text Size: ${state.fontSizePt.roundToInt()} pt",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = state.fontSizePt,
                    onValueChange = { onStateChange(state.copy(fontSizePt = it)) },
                    valueRange = 12f..120f
                )
            }

            if (state.mode != PdfWatermarkMode.TEXT) {
                Text(
                    text = "Logo / Stamp Image (PNG, SVG, JPG, WEBP)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("watermark_pick_logo_gallery")
                    ) {
                        Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Gallery", style = MaterialTheme.typography.labelLarge)
                    }

                    LiquidGlassButton(
                        onClick = { logoFilePicker.launch(arrayOf("image/*", "image/svg+xml")) },
                        tone = GlassTone.Neutral,
                        cornerRadius = 14.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("watermark_pick_logo_files")
                    ) {
                        Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Files / SVG", style = MaterialTheme.typography.labelLarge)
                    }
                }

                val activeLogo = state.logoBitmap?.takeIf { !it.isRecycled }
                if (activeLogo != null) {
                    LiquidGlassCard(
                        cornerRadius = 14.dp,
                        tone = GlassTone.Elevated,
                        contentPadding = PaddingValues(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                                    .padding(4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    bitmap = activeLogo.asImageBitmap(),
                                    contentDescription = "Selected watermark logo",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = state.logoName.ifBlank { "Selected Logo" },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                                Text(
                                    text = "${activeLogo.width} × ${activeLogo.height} px",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = {
                                    onStateChange(state.copy(logoBitmap = null, logoName = ""))
                                },
                                modifier = Modifier.testTag("watermark_remove_logo")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Remove logo",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }

                    Text(
                        text = "Logo Width: ${(state.logoWidthFraction * 100).roundToInt()}% of page",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = state.logoWidthFraction,
                        onValueChange = { onStateChange(state.copy(logoWidthFraction = it)) },
                        valueRange = 0.06f..0.85f
                    )
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Image,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Pick a transparent PNG, SVG, or photo to stamp as your logo watermark.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 2. Placement & Layout (Single Interactive Drag / 3x3 Grid OR Tiled Repeat)
        ToolSectionCard(title = "Position & Layout", icon = Icons.Outlined.GridOn) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PdfWatermarkLayout.entries.forEach { layoutOpt ->
                    LiquidGlassChip(
                        selected = state.layout == layoutOpt,
                        onClick = { onStateChange(state.copy(layout = layoutOpt)) },
                        label = layoutOpt.label,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("watermark_layout_${layoutOpt.name.lowercase()}")
                    )
                }
            }

            if (state.layout == PdfWatermarkLayout.SINGLE) {
                Text(
                    text = "Tap a preset spot or drag directly on the PDF preview above (${(state.normX * 100).roundToInt()}%, ${(state.normY * 100).roundToInt()}%)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    POSITION_PRESETS.chunked(3).forEach { rowPresets ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowPresets.forEach { (label, px, py) ->
                                val isNear = kotlin.math.abs(state.normX - px) < 0.06f &&
                                    kotlin.math.abs(state.normY - py) < 0.06f
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isNear) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerLow
                                    },
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp,
                                        if (isNear) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        }
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            onStateChange(state.copy(normX = px, normY = py))
                                        }
                                        .testTag("watermark_pos_${label.lowercase()}")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = if (isNear) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = if (isNear) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Text(
                    text = "Tile Grid Density: ${state.tileDensity} × ${state.tileDensity} (${state.tileDensity * state.tileDensity} stamps/page)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = state.tileDensity.toFloat(),
                    onValueChange = { onStateChange(state.copy(tileDensity = it.roundToInt().coerceIn(2, 5))) },
                    valueRange = 2f..5f,
                    steps = 2
                )
            }
        }

        // 3. Color, Opacity & Rotation ("all colours" + full HSV/Hex custom picker)
        ToolSectionCard(title = "Color, Opacity & Angle", icon = Icons.Outlined.Palette) {
            if (state.mode != PdfWatermarkMode.LOGO) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Watermark Color",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(
                        onClick = { showCustomColorStudio = !showCustomColorStudio },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("watermark_toggle_custom_color")
                    ) {
                        Text(if (showCustomColorStudio) "Hide Color Studio" else "All Colors / Hex")
                    }
                }

                // Preset Color Swatch Row (48dp touch targets)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WATERMARK_PRESET_COLORS.forEach { (name, rgb) ->
                        val selected = state.colorRgb == rgb
                        val swatchColor = Color(rgb.first, rgb.second, rgb.third)
                        val isLight = rgb.first * 0.299f + rgb.second * 0.587f + rgb.third * 0.114f > 180f
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable { onStateChange(state.copy(colorRgb = rgb)) }
                                .testTag("watermark_color_${name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor, CircleShape)
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        },
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "$name selected",
                                        tint = if (isLight) Color.Black else Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = showCustomColorStudio) {
                    WatermarkCustomColorPicker(
                        colorRgb = state.colorRgb,
                        onColorChanged = { onStateChange(state.copy(colorRgb = it)) }
                    )
                }
            }

            // Opacity Slider (5%..100%)
            Text(
                text = "Opacity: ${(state.opacity * 100f).roundToInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Slider(
                value = state.opacity,
                onValueChange = { onStateChange(state.copy(opacity = it)) },
                valueRange = 0.05f..1.0f
            )

            // Rotation Angle Slider + Quick Presets
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.RotateRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Rotation: ${state.rotationDeg.roundToInt()}°",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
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
                    LiquidGlassChip(
                        selected = kotlin.math.abs(state.rotationDeg - deg) < 2f,
                        onClick = { onStateChange(state.copy(rotationDeg = deg)) },
                        label = lbl,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 4. Layering, Page Scope & Output Filename
        ToolSectionCard(title = "Pages, Layer & Output", icon = Icons.Outlined.Layers) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Place watermark behind text", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = if (state.behindContent) "Draws underneath vector PDF text" else "Draws in front with chosen opacity",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = state.behindContent,
                    onCheckedChange = { onStateChange(state.copy(behindContent = it)) }
                )
            }

            Text(
                text = "Apply Watermark To",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PdfWatermarkPageScope.entries.forEach { scopeOpt ->
                    val label = if (scopeOpt == PdfWatermarkPageScope.CURRENT_PAGE) {
                        "Page $currentPageNumber"
                    } else {
                        scopeOpt.label
                    }
                    LiquidGlassChip(
                        selected = state.pageScope == scopeOpt,
                        onClick = { onStateChange(state.copy(pageScope = scopeOpt)) },
                        label = label,
                        modifier = Modifier.weight(1f)
                    )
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
                        label = { Text("Pages (e.g. 1-3, 5 of $pageCount)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    if (pageCount > 1) {
                        LiquidGlassButton(
                            onClick = {
                                onStateChange(state.copy(pageRangeText = "2-$pageCount"))
                            },
                            tone = GlassTone.Neutral,
                            cornerRadius = 14.dp,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text("Skip P.1", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            OutlinedTextField(
                value = customFileName,
                onValueChange = onCustomFileNameChange,
                label = { Text("Output filename") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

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
                    Text("Clear Watermark", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
internal fun WatermarkFontSelectorRow(
    selectedFont: PdfWatermarkFont,
    onSelectFont: (PdfWatermarkFont) -> Unit,
    darkSurface: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PdfWatermarkFont.entries.forEach { fontOpt ->
            val selected = selectedFont == fontOpt
            val family = remember(fontOpt) { watermarkComposeFontFamily(fontOpt) }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = when {
                    selected && darkSurface -> Color(0xFF2563EB).copy(alpha = 0.34f)
                    selected -> MaterialTheme.colorScheme.primaryContainer
                    darkSurface -> Color.White.copy(alpha = 0.08f)
                    else -> MaterialTheme.colorScheme.surfaceContainerLow
                },
                border = androidx.compose.foundation.BorderStroke(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = when {
                        selected && darkSurface -> Color(0xFF60A5FA)
                        selected -> MaterialTheme.colorScheme.primary
                        darkSurface -> Color.White.copy(alpha = 0.16f)
                        else -> MaterialTheme.colorScheme.outlineVariant
                    }
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onSelectFont(fontOpt) }
                    .testTag("watermark_font_${fontOpt.name.lowercase()}")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.Start
                ) {
                    Text(
                        text = fontOpt.label,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = family,
                            fontWeight = FontWeight.Medium
                        ),
                        color = when {
                            selected && darkSurface -> Color.White
                            selected -> MaterialTheme.colorScheme.onPrimaryContainer
                            darkSurface -> Color.White.copy(alpha = 0.92f)
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                    )
                    Text(
                        text = fontOpt.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            selected && darkSurface -> Color.White.copy(alpha = 0.78f)
                            selected -> MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                            darkSurface -> Color.White.copy(alpha = 0.56f)
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
    }
}

@Composable
internal fun WatermarkCustomColorPicker(
    colorRgb: Triple<Int, Int, Int>,
    onColorChanged: (Triple<Int, Int, Int>) -> Unit
) {
    val initialHsv = remember(colorRgb) {
        FloatArray(3).also { hsv ->
            AndroidColor.RGBToHSV(colorRgb.first, colorRgb.second, colorRgb.third, hsv)
        }
    }
    var hue by remember(colorRgb) { mutableFloatStateOf(initialHsv[0]) }
    var sat by remember(colorRgb) { mutableFloatStateOf(initialHsv[1]) }
    var value by remember(colorRgb) { mutableFloatStateOf(initialHsv[2]) }
    var hexInput by remember(colorRgb) {
        mutableStateOf(
            String.format(
                Locale.US,
                "#%02X%02X%02X",
                colorRgb.first.coerceIn(0, 255),
                colorRgb.second.coerceIn(0, 255),
                colorRgb.third.coerceIn(0, 255)
            )
        )
    }

    val emitFromHsv: (Float, Float, Float) -> Unit = { h, s, v ->
        val argb = AndroidColor.HSVToColor(floatArrayOf(h, s, v))
        onColorChanged(
            Triple(
                AndroidColor.red(argb),
                AndroidColor.green(argb),
                AndroidColor.blue(argb)
            )
        )
    }

    val currentColor = Color(
        colorRgb.first.coerceIn(0, 255),
        colorRgb.second.coerceIn(0, 255),
        colorRgb.third.coerceIn(0, 255)
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(currentColor)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
            )
            OutlinedTextField(
                value = hexInput,
                onValueChange = { raw ->
                    val cleaned = raw.uppercase(Locale.US).take(7)
                    hexInput = cleaned
                    val bare = cleaned.removePrefix("#")
                    if (bare.length == 6 && bare.all { it in '0'..'9' || it in 'A'..'F' }) {
                        val parsed = bare.toIntOrNull(16)
                        if (parsed != null) {
                            onColorChanged(
                                Triple(
                                    (parsed shr 16) and 0xFF,
                                    (parsed shr 8) and 0xFF,
                                    parsed and 0xFF
                                )
                            )
                        }
                    }
                },
                label = { Text("Hex (#RRGGBB)") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            )
        }

        // Rainbow Hue Bar + Slider
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(CircleShape)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color.Red,
                            Color.Yellow,
                            Color.Green,
                            Color.Cyan,
                            Color.Blue,
                            Color.Magenta,
                            Color.Red
                        )
                    )
                )
        )
        Text("Hue: ${hue.roundToInt()}°", style = MaterialTheme.typography.labelSmall)
        Slider(
            value = hue,
            onValueChange = {
                hue = it
                emitFromHsv(hue, sat.coerceAtLeast(0.15f), value.coerceAtLeast(0.2f))
            },
            valueRange = 0f..360f,
            colors = SliderDefaults.colors(thumbColor = currentColor)
        )

        Text("Saturation: ${(sat * 100f).roundToInt()}%", style = MaterialTheme.typography.labelSmall)
        Slider(
            value = sat,
            onValueChange = {
                sat = it
                emitFromHsv(hue, sat, value)
            },
            valueRange = 0f..1f
        )

        Text("Brightness: ${(value * 100f).roundToInt()}%", style = MaterialTheme.typography.labelSmall)
        Slider(
            value = value,
            onValueChange = {
                value = it
                emitFromHsv(hue, sat, value)
            },
            valueRange = 0f..1f
        )
    }
}
