package com.example.ui.tools

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.outlined.AddLink
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.TouchApp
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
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
import com.example.tools.pdf.DetectedPdfFontInfo
import com.example.tools.pdf.PdfLinkOverlaySpec
import com.example.ui.components.ToolSectionCard
import com.example.ui.glass.GlassTone
import com.example.ui.glass.LiquidGlassButton
import com.example.ui.glass.LiquidGlassCard
import com.example.ui.glass.LiquidGlassChip
import com.example.ui.glass.LiquidGlassIconButton
import kotlin.math.min
import kotlin.math.roundToInt

private val LINK_PRESET_COLORS: List<Pair<String, Triple<Int, Int, Int>>> = listOf(
    "Link Blue" to Triple(29, 78, 216),
    "Cobalt" to Triple(37, 99, 235),
    "Black" to Triple(17, 24, 39),
    "Slate" to Triple(71, 85, 105),
    "Emerald" to Triple(5, 150, 105),
    "Red" to Triple(220, 38, 38),
    "Purple" to Triple(124, 58, 237)
)

internal fun resolveLinkTypeface(
    context: Context,
    link: PdfLinkOverlaySpec,
    detectedPdfFonts: List<DetectedPdfFontInfo>
): Typeface {
    if (link.usePdfFont) {
        val matched = detectedPdfFonts.firstOrNull { it.rawName == link.detectedPdfFontRawName }
            ?: detectedPdfFonts.firstOrNull()
        if (matched != null) {
            val base = resolveWatermarkTypeface(context, matched.matchedFont)
            val style = when {
                matched.isBold && matched.isItalic -> Typeface.BOLD_ITALIC
                matched.isBold -> Typeface.BOLD
                matched.isItalic -> Typeface.ITALIC
                else -> Typeface.NORMAL
            }
            return if (style == Typeface.NORMAL) base else Typeface.create(base, style)
        }
    }
    return resolveWatermarkTypeface(context, link.customFont)
}

/**
 * Renders live previews of all links on [currentPageIndex] cleanly aligned inside the fitted PDF page.
 */
@Composable
fun PdfLinkPreviewOverlay(
    links: List<PdfLinkOverlaySpec>,
    selectedLinkId: String?,
    currentPageIndex: Int,
    detectedPdfFonts: List<DetectedPdfFontInfo>,
    pageBitmapWidth: Int,
    pageBitmapHeight: Int,
    highlightInteractiveBoxes: Boolean,
    modifier: Modifier = Modifier
) {
    val pageLinks = remember(links, currentPageIndex) {
        links.filter { it.pageIndex == currentPageIndex }
    }
    if (pageLinks.isEmpty()) return

    val context = LocalContext.current
    val textPaint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            textAlign = AndroidPaint.Align.CENTER
        }
    }
    val linePaint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            style = AndroidPaint.Style.STROKE
        }
    }
    val selectedBorderPaint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            style = AndroidPaint.Style.STROKE
            color = AndroidColor.argb(235, 37, 99, 235)
            pathEffect = android.graphics.DashPathEffect(floatArrayOf(10f, 7f), 0f)
        }
    }
    val unselectedBorderPaint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            style = AndroidPaint.Style.STROKE
            color = AndroidColor.argb(145, 59, 130, 246)
            pathEffect = android.graphics.DashPathEffect(floatArrayOf(8f, 8f), 0f)
        }
    }
    val hotspotFillPaint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            style = AndroidPaint.Style.FILL
            color = AndroidColor.argb(46, 37, 99, 235)
        }
    }
    val badgePaint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            textAlign = AndroidPaint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            color = AndroidColor.rgb(29, 78, 216)
        }
    }

    Canvas(modifier = modifier) {
        val bounds = computeFittedPageBounds(size.width, size.height, pageBitmapWidth, pageBitmapHeight)
        val pageW = bounds.width().coerceAtLeast(1f)
        val pageH = bounds.height().coerceAtLeast(1f)
        val previewScale = min(pageW, pageH) / 595f

        selectedBorderPaint.strokeWidth = 1.8.dp.toPx()
        unselectedBorderPaint.strokeWidth = 1.1.dp.toPx()
        badgePaint.textSize = 9.5.dp.toPx()

        drawIntoCanvas { canvas ->
            val nc = canvas.nativeCanvas
            nc.save()
            nc.clipRect(bounds)

            pageLinks.forEach { link ->
                val isSelected = link.id == selectedLinkId
                val cx = bounds.left + link.normX.coerceIn(0.05f, 0.95f) * pageW
                val cy = bounds.top + link.normY.coerceIn(0.05f, 0.95f) * pageH
                val visibleText = link.displayText.trim()

                if (visibleText.isNotEmpty()) {
                    val pxSize = (link.fontSizePt * previewScale).coerceIn(7f, pageW * 0.25f)
                    val (r, g, b) = link.colorRgb
                    val colorInt = AndroidColor.rgb(r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))
                    textPaint.color = colorInt
                    textPaint.textSize = pxSize
                    textPaint.typeface = resolveLinkTypeface(context, link, detectedPdfFonts)

                    val metrics = textPaint.fontMetrics
                    val baselineOffset = -(metrics.ascent + metrics.descent) * 0.5f
                    val textW = textPaint.measureText(visibleText).coerceAtLeast(16.dp.toPx())
                    val textH = (metrics.descent - metrics.ascent).coerceAtLeast(pxSize)

                    nc.drawText(visibleText, cx, cy + baselineOffset, textPaint)

                    if (link.underline) {
                        val underlineY = cy + baselineOffset + (pxSize * 0.16f).coerceAtLeast(1.5f)
                        linePaint.color = colorInt
                        linePaint.strokeWidth = (pxSize * 0.07f).coerceIn(1f, 3f)
                        nc.drawLine(cx - textW * 0.5f, underlineY, cx + textW * 0.5f, underlineY, linePaint)
                    }

                    if (highlightInteractiveBoxes || isSelected) {
                        val padX = 7.dp.toPx()
                        val padY = 4.dp.toPx()
                        val rect = RectF(
                            cx - textW * 0.5f - padX,
                            cy - textH * 0.5f - padY,
                            cx + textW * 0.5f + padX,
                            cy + textH * 0.5f + padY
                        )
                        nc.drawRoundRect(
                            rect,
                            6.dp.toPx(),
                            6.dp.toPx(),
                            if (isSelected) selectedBorderPaint else unselectedBorderPaint
                        )
                    }
                } else {
                    val boxW = (link.hotspotNormW.coerceIn(0.08f, 0.90f) * pageW).coerceAtLeast(24.dp.toPx())
                    val boxH = (link.hotspotNormH.coerceIn(0.03f, 0.35f) * pageH).coerceAtLeast(18.dp.toPx())
                    val rect = RectF(
                        cx - boxW * 0.5f,
                        cy - boxH * 0.5f,
                        cx + boxW * 0.5f,
                        cy + boxH * 0.5f
                    )
                    nc.drawRoundRect(rect, 6.dp.toPx(), 6.dp.toPx(), hotspotFillPaint)
                    nc.drawRoundRect(
                        rect,
                        6.dp.toPx(),
                        6.dp.toPx(),
                        if (isSelected) selectedBorderPaint else unselectedBorderPaint
                    )
                    val tagText = if (link.url.isNotBlank()) "LINK" else "SET URL"
                    val fm = badgePaint.fontMetrics
                    val baseOffset = -(fm.ascent + fm.descent) * 0.5f
                    nc.drawText(tagText, cx, cy + baseOffset, badgePaint)
                }
            }

            nc.restore()
        }
    }
}

/**
 * Inline PDF Link Studio panel inside PdfEditorScreen:
 * - Detects fonts actually used in the imported PDF so links match seamlessly
 * - Lets users add/edit multiple links across pages, either as styled clickable text or invisible hotspots
 */
@Composable
fun PdfLinkEditorPanel(
    links: List<PdfLinkOverlaySpec>,
    selectedLinkId: String?,
    currentPageIndex: Int,
    detectedPdfFonts: List<DetectedPdfFontInfo>,
    onAddLink: () -> Unit,
    onSelectLink: (PdfLinkOverlaySpec) -> Unit,
    onUpdateSelectedLink: (PdfLinkOverlaySpec) -> Unit,
    onDeleteSelectedLink: () -> Unit,
    onOpenFullScreenStudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedLink = links.firstOrNull { it.id == selectedLinkId }
        ?: links.firstOrNull { it.pageIndex == currentPageIndex }
        ?: links.firstOrNull()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        LiquidGlassButton(
            onClick = onOpenFullScreenStudio,
            tone = GlassTone.Cobalt,
            cornerRadius = 18.dp,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("link_open_fullscreen_studio")
        ) {
            Icon(Icons.Outlined.Fullscreen, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Open Full-Screen Link Placer", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Outlined.TouchApp, contentDescription = null, modifier = Modifier.size(18.dp))
        }

        // 1. Detected Fonts & Links Overview
        ToolSectionCard(title = "PDF Links (${links.size})", icon = Icons.Outlined.Link) {
            // Show fonts discovered inside this PDF
            val pdfFontSummary = remember(detectedPdfFonts) {
                if (detectedPdfFonts.isEmpty()) {
                    "No text fonts found in PDF — using clean matching Sans"
                } else {
                    val names = detectedPdfFonts.take(3).joinToString(", ") { it.cleanName }
                    val extra = if (detectedPdfFonts.size > 3) " +${detectedPdfFonts.size - 3} more" else ""
                    "In PDF: $names$extra"
                }
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Outlined.TextFields,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = pdfFontSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LiquidGlassButton(
                    onClick = onAddLink,
                    tone = GlassTone.Cobalt,
                    cornerRadius = 14.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("link_add_button")
                ) {
                    Icon(Icons.Outlined.AddLink, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add Link on P.${currentPageIndex + 1}")
                }

                if (selectedLink != null) {
                    IconButton(
                        onClick = onDeleteSelectedLink,
                        modifier = Modifier.testTag("link_delete_selected")
                    ) {
                        Icon(
                            Icons.Outlined.DeleteOutline,
                            contentDescription = "Remove selected link",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            if (links.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    links.forEachIndexed { idx, item ->
                        val chipTitle = item.displayText.trim().ifBlank {
                            item.url.trim().removePrefix("https://").removePrefix("http://").ifBlank { "Link ${idx + 1}" }
                        }.take(18)
                        LiquidGlassChip(
                            selected = selectedLink?.id == item.id,
                            onClick = { onSelectLink(item) },
                            label = "P.${item.pageIndex + 1}: $chipTitle"
                        )
                    }
                }
            }
        }

        // 2. Selected Link Properties (URL, Visible Text vs Invisible Area, Same-as-PDF Font, Color & Size)
        if (selectedLink != null) {
            LinkInspectorFields(
                link = selectedLink,
                detectedPdfFonts = detectedPdfFonts,
                onUpdate = onUpdateSelectedLink,
                darkSurface = false
            )
        }
    }
}

internal enum class LinkInspectorSection {
    ALL,
    CONTENT,
    FONT,
    STYLE
}

@Composable
internal fun LinkInspectorFields(
    link: PdfLinkOverlaySpec,
    detectedPdfFonts: List<DetectedPdfFontInfo>,
    onUpdate: (PdfLinkOverlaySpec) -> Unit,
    darkSurface: Boolean,
    section: LinkInspectorSection = LinkInspectorSection.ALL
) {
    val primaryTextColor = if (darkSurface) Color.White else MaterialTheme.colorScheme.onSurface
    val secondaryTextColor = if (darkSurface) Color.White.copy(alpha = 0.72f) else MaterialTheme.colorScheme.onSurfaceVariant
    val isVisibleTextLink = link.displayText.isNotEmpty()
    val showContent = section == LinkInspectorSection.ALL || section == LinkInspectorSection.CONTENT
    val showFont = section == LinkInspectorSection.ALL || section == LinkInspectorSection.FONT
    val showStyle = section == LinkInspectorSection.ALL || section == LinkInspectorSection.STYLE

    val cardContent: @Composable () -> Unit = {
        if (showContent) {
        // Destination URL
        OutlinedTextField(
            value = link.url,
            onValueChange = { onUpdate(link.copy(url = it)) },
            label = {
                Text(
                    "Destination URL (https://, mailto:, tel:)",
                    color = secondaryTextColor
                )
            },
            singleLine = true,
            trailingIcon = {
                if (link.url.isNotEmpty()) {
                    IconButton(onClick = { onUpdate(link.copy(url = "")) }) {
                        Icon(Icons.Outlined.Clear, contentDescription = "Clear URL", tint = primaryTextColor)
                    }
                }
            },
            colors = if (darkSurface) {
                OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color(0xFF60A5FA),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.28f),
                    cursorColor = Color(0xFF60A5FA)
                )
            } else {
                OutlinedTextFieldDefaults.colors()
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("link_url_input")
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("https://", "mailto:", "tel:").forEach { prefix ->
                Surface(
                    shape = CircleShape,
                    color = if (darkSurface) Color.White.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(CircleShape)
                        .clickable {
                            if (!link.url.startsWith(prefix, ignoreCase = true)) {
                                onUpdate(link.copy(url = prefix + link.url.trim()))
                            }
                        }
                ) {
                    Box(modifier = Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                        Text(prefix, style = MaterialTheme.typography.labelMedium, color = primaryTextColor)
                    }
                }
            }
        }

        // Visible Text vs Invisible Clickable Area toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(true to "Visible Text", false to "Tap Area Only").forEach { (visibleOpt, label) ->
                val selected = isVisibleTextLink == visibleOpt
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = when {
                        selected && darkSurface -> Color(0xFF2563EB)
                        selected -> MaterialTheme.colorScheme.primaryContainer
                        darkSurface -> Color.White.copy(alpha = 0.08f)
                        else -> MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            val nextText = if (visibleOpt) {
                                link.displayText.ifBlank {
                                    link.url.trim().removePrefix("https://").removePrefix("http://").ifBlank { "Open Link" }
                                }
                            } else {
                                ""
                            }
                            onUpdate(link.copy(displayText = nextText))
                        }
                        .testTag(if (visibleOpt) "link_style_text" else "link_style_hotspot")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = when {
                                selected && darkSurface -> Color.White
                                selected -> MaterialTheme.colorScheme.onPrimaryContainer
                                else -> primaryTextColor
                            }
                        )
                    }
                }
            }
        }

        if (isVisibleTextLink) {
            if (showContent) {
                OutlinedTextField(
                    value = link.displayText,
                    onValueChange = { onUpdate(link.copy(displayText = it)) },
                    label = { Text("Link label shown on PDF", color = secondaryTextColor) },
                    singleLine = true,
                    colors = if (darkSurface) {
                        OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFF60A5FA),
                            unfocusedBorderColor = Color.White.copy(alpha = 0.28f),
                            cursorColor = Color(0xFF60A5FA)
                        )
                    } else {
                        OutlinedTextFieldDefaults.colors()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("link_display_text_input")
                )
            }
        }
        } // end showContent

        if (isVisibleTextLink && showFont) {
            // Match PDF Font vs Custom Font
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Use same font as PDF",
                        style = MaterialTheme.typography.bodyMedium,
                        color = primaryTextColor
                    )
                    val activePdfFont = detectedPdfFonts.firstOrNull { it.rawName == link.detectedPdfFontRawName }
                        ?: detectedPdfFonts.firstOrNull()
                    Text(
                        text = if (link.usePdfFont) {
                            activePdfFont?.let { "Matched: ${it.cleanName}" } ?: "Auto-matching PDF font"
                        } else {
                            "Custom: ${link.customFont.label}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = secondaryTextColor
                    )
                }
                Switch(
                    checked = link.usePdfFont,
                    onCheckedChange = { onUpdate(link.copy(usePdfFont = it)) }
                )
            }

            if (link.usePdfFont && detectedPdfFonts.isNotEmpty()) {
                Text(
                    text = "Fonts detected in imported PDF:",
                    style = MaterialTheme.typography.labelSmall,
                    color = secondaryTextColor
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    detectedPdfFonts.forEach { pdfFont ->
                        val activeRaw = link.detectedPdfFontRawName ?: detectedPdfFonts.first().rawName
                        val sel = activeRaw == pdfFont.rawName
                        val family = remember(pdfFont.matchedFont) { watermarkComposeFontFamily(pdfFont.matchedFont) }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = when {
                                sel && darkSurface -> Color(0xFF2563EB).copy(alpha = 0.36f)
                                sel -> MaterialTheme.colorScheme.primaryContainer
                                darkSurface -> Color.White.copy(alpha = 0.08f)
                                else -> MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                when {
                                    sel && darkSurface -> Color(0xFF60A5FA)
                                    sel -> MaterialTheme.colorScheme.primary
                                    darkSurface -> Color.White.copy(alpha = 0.16f)
                                    else -> MaterialTheme.colorScheme.outlineVariant
                                }
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onUpdate(link.copy(usePdfFont = true, detectedPdfFontRawName = pdfFont.rawName))
                                }
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = pdfFont.cleanName,
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = family),
                                    color = primaryTextColor
                                )
                                Text(
                                    text = if (pdfFont.foundOnCurrentPage) "Current page" else "Document font",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = secondaryTextColor
                                )
                            }
                        }
                    }
                }
            } else if (!link.usePdfFont) {
                WatermarkFontSelectorRow(
                    selectedFont = link.customFont,
                    onSelectFont = { onUpdate(link.copy(customFont = it)) },
                    darkSurface = darkSurface
                )
            }
        }

        if (isVisibleTextLink && showStyle) {
            // Font Size + Underline
            Text(
                text = "Font Size: ${link.fontSizePt.roundToInt()} pt",
                style = MaterialTheme.typography.labelSmall,
                color = secondaryTextColor
            )
            Slider(
                value = link.fontSizePt,
                onValueChange = { onUpdate(link.copy(fontSizePt = it)) },
                valueRange = 8f..48f
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Underline link text", style = MaterialTheme.typography.bodyMedium, color = primaryTextColor)
                Switch(
                    checked = link.underline,
                    onCheckedChange = { onUpdate(link.copy(underline = it)) }
                )
            }

            // Link Color swatches
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                LINK_PRESET_COLORS.forEach { (name, rgb) ->
                    val selected = link.colorRgb == rgb
                    val swatch = Color(rgb.first, rgb.second, rgb.third)
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable { onUpdate(link.copy(colorRgb = rgb)) },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(swatch, CircleShape)
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) Color(0xFF60A5FA) else MaterialTheme.colorScheme.outlineVariant,
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = "$name selected",
                                    tint = Color.White,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            }
        } else if (!isVisibleTextLink && (showStyle || showFont)) {
            // Invisible Clickable Area sizing
            Text(
                text = "Tap Area Width: ${(link.hotspotNormW * 100f).roundToInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = secondaryTextColor
            )
            Slider(
                value = link.hotspotNormW,
                onValueChange = { onUpdate(link.copy(hotspotNormW = it)) },
                valueRange = 0.08f..0.90f
            )

            Text(
                text = "Tap Area Height: ${(link.hotspotNormH * 100f).roundToInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = secondaryTextColor
            )
            Slider(
                value = link.hotspotNormH,
                onValueChange = { onUpdate(link.copy(hotspotNormH = it)) },
                valueRange = 0.03f..0.30f
            )
        }
    }

    if (darkSurface) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            cardContent()
        }
    } else {
        ToolSectionCard(title = "Link Settings (Page ${link.pageIndex + 1})", icon = Icons.Outlined.Palette) {
            cardContent()
        }
    }
}

private enum class FullScreenLinkTool(
    val label: String,
    val icon: ImageVector
) {
    EDIT("Link & Text", Icons.Outlined.Link),
    FONT("PDF Font", Icons.Outlined.TextFields),
    SIZE("Position & Size", Icons.Outlined.Tune)
}

/**
 * Interactive Full-Screen PDF Link Placer:
 * Drag or tap anywhere on the page to place links directly on top of existing text/buttons
 * or add styled text links matched to the PDF's own font, with pinch-to-resize gestures.
 */
@Composable
fun FullScreenPdfLinkStudio(
    pageBitmap: Bitmap,
    currentPage: Int,
    pageCount: Int,
    onPreviousPage: () -> Unit,
    onNextPage: () -> Unit,
    links: List<PdfLinkOverlaySpec>,
    selectedLinkId: String?,
    detectedPdfFonts: List<DetectedPdfFontInfo>,
    onAddLink: () -> Unit,
    onSelectLink: (PdfLinkOverlaySpec) -> Unit,
    onUpdateSelectedLink: (PdfLinkOverlaySpec) -> Unit,
    onDeleteSelectedLink: () -> Unit,
    processing: Boolean,
    onSavePdf: () -> Unit,
    onDismiss: () -> Unit
) {
    val selectedLink = links.firstOrNull { it.id == selectedLinkId }
        ?: links.firstOrNull { it.pageIndex == currentPage }
        ?: links.firstOrNull()

    var activeTool by remember { mutableStateOf<FullScreenLinkTool?>(FullScreenLinkTool.EDIT) }

    val latestSelectedLink by rememberUpdatedState(selectedLink)
    val latestBitmap by rememberUpdatedState(pageBitmap)
    val latestOnUpdate by rememberUpdatedState(onUpdateSelectedLink)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF060911))
                .testTag("pdf_fullscreen_link_studio")
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LiquidGlassIconButton(onClick = onDismiss, backdrop = null) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Exit full screen link editor",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp)),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = onPreviousPage, enabled = currentPage > 0) {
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
                        color = Color.White
                    )
                    IconButton(onClick = onNextPage, enabled = currentPage < pageCount - 1) {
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
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    if (processing) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                    } else {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("Save", style = MaterialTheme.typography.labelLarge)
                }
            }

            // Full-Screen Interactive Canvas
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
                                val cur = latestSelectedLink ?: return@detectTapGestures
                                val bmp = latestBitmap
                                val bounds = computeFittedPageBounds(
                                    size.width.toFloat(),
                                    size.height.toFloat(),
                                    bmp.width,
                                    bmp.height
                                )
                                val nx = ((offset.x - bounds.left) / bounds.width().coerceAtLeast(1f)).coerceIn(0.05f, 0.95f)
                                val ny = ((offset.y - bounds.top) / bounds.height().coerceAtLeast(1f)).coerceIn(0.05f, 0.95f)
                                latestOnUpdate(cur.copy(normX = nx, normY = ny))
                            }
                        }
                        .pointerInput(Unit) {
                            detectTransformGestures(panZoomLock = false) { _, pan, zoom, _ ->
                                val cur = latestSelectedLink ?: return@detectTransformGestures
                                val bmp = latestBitmap
                                val bounds = computeFittedPageBounds(
                                    size.width.toFloat(),
                                    size.height.toFloat(),
                                    bmp.width,
                                    bmp.height
                                )
                                val pageW = bounds.width().coerceAtLeast(1f)
                                val pageH = bounds.height().coerceAtLeast(1f)

                                val nextX = (cur.normX + pan.x / pageW).coerceIn(0.05f, 0.95f)
                                val nextY = (cur.normY + pan.y / pageH).coerceIn(0.05f, 0.95f)
                                val nextFontPt = if (zoom != 1f && cur.displayText.isNotEmpty()) {
                                    (cur.fontSizePt * zoom).coerceIn(8f, 48f)
                                } else {
                                    cur.fontSizePt
                                }
                                val nextHotspotW = if (zoom != 1f && cur.displayText.isEmpty()) {
                                    (cur.hotspotNormW * zoom).coerceIn(0.08f, 0.90f)
                                } else {
                                    cur.hotspotNormW
                                }
                                val nextHotspotH = if (zoom != 1f && cur.displayText.isEmpty()) {
                                    (cur.hotspotNormH * zoom).coerceIn(0.03f, 0.30f)
                                } else {
                                    cur.hotspotNormH
                                }

                                latestOnUpdate(
                                    cur.copy(
                                        normX = nextX,
                                        normY = nextY,
                                        fontSizePt = nextFontPt,
                                        hotspotNormW = nextHotspotW,
                                        hotspotNormH = nextHotspotH
                                    )
                                )
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (!pageBitmap.isRecycled) {
                        Image(
                            bitmap = pageBitmap.asImageBitmap(),
                            contentDescription = "Full screen PDF link placer",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                        PdfLinkPreviewOverlay(
                            links = links,
                            selectedLinkId = selectedLink?.id,
                            currentPageIndex = currentPage,
                            detectedPdfFonts = detectedPdfFonts,
                            pageBitmapWidth = pageBitmap.width,
                            pageBitmapHeight = pageBitmap.height,
                            highlightInteractiveBoxes = true,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                if (selectedLink == null) {
                    LiquidGlassCard(
                        cornerRadius = 18.dp,
                        tone = GlassTone.Elevated,
                        contentPadding = PaddingValues(14.dp),
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "Place a Clickable Link Anywhere",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                "Add visible link text matched to your PDF font or an invisible tap area.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LiquidGlassButton(
                                onClick = onAddLink,
                                tone = GlassTone.Cobalt,
                                cornerRadius = 14.dp,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Icon(Icons.Outlined.AddLink, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("+ Add Link Here")
                            }
                        }
                    }
                }
            }

            // Expandable Inspector Sheet
            AnimatedVisibility(
                visible = activeTool != null && selectedLink != null,
                enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
                exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom)
            ) {
                val cur = selectedLink ?: return@AnimatedVisibility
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = activeTool?.label ?: "Link",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White
                            )
                            TextButton(
                                onClick = onAddLink,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("+ New", color = Color(0xFF93C5FD))
                            }
                        }
                        Row {
                            IconButton(onClick = onDeleteSelectedLink) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete link", tint = Color(0xFFF87171))
                            }
                            IconButton(onClick = { activeTool = null }) {
                                Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "Collapse", tint = Color.White)
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (links.size > 1) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                links.forEachIndexed { idx, item ->
                                    val sel = item.id == cur.id
                                    Surface(
                                        shape = CircleShape,
                                        color = if (sel) Color(0xFF2563EB) else Color.White.copy(alpha = 0.1f),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .clip(CircleShape)
                                            .clickable { onSelectLink(item) }
                                    ) {
                                        Box(modifier = Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                                            Text("P.${item.pageIndex + 1} #${idx + 1}", style = MaterialTheme.typography.labelMedium, color = Color.White)
                                        }
                                    }
                                }
                            }
                        }
                        val fsSection = when (activeTool) {
                            FullScreenLinkTool.EDIT -> LinkInspectorSection.CONTENT
                            FullScreenLinkTool.FONT -> LinkInspectorSection.FONT
                            FullScreenLinkTool.SIZE -> LinkInspectorSection.STYLE
                            null -> LinkInspectorSection.ALL
                        }
                        LinkInspectorFields(
                            link = cur,
                            detectedPdfFonts = detectedPdfFonts,
                            onUpdate = onUpdateSelectedLink,
                            darkSurface = true,
                            section = fsSection
                        )
                    }
                }
            }

            // Bottom Dock
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xEE0F172A))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp))
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FullScreenLinkTool.entries.forEach { tool ->
                    val selected = activeTool == tool
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) Color(0xFF2563EB) else Color.Transparent,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                if (selectedLink == null) onAddLink()
                                activeTool = if (selected) null else tool
                            }
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 6.dp),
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
