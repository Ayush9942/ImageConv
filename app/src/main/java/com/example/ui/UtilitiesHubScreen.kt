package com.example.ui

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.glass.GlassTone
import com.example.ui.glass.LiquidGlassCard
import com.example.ui.glass.LiquidGlassIconButton
import com.example.ui.glass.LiquidGlassTopBar

private enum class UtilityGroup(val title: String) {
    TEXT_CODE("Text & Developer"),
    VISUAL_VECTOR("Visual & Vector"),
    CAPTURE_INSPECT("Scan & Inspect")
}

private data class UtilityToolItem(
    val route: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val group: UtilityGroup,
    val keywords: String
)

private val UTILITY_TOOLS = listOf(
    UtilityToolItem(
        route = ROUTE_TOOL_OCR,
        title = "OCR Text Extractor",
        subtitle = "Extract text from image & PDF",
        icon = Icons.Outlined.TextFields,
        group = UtilityGroup.TEXT_CODE,
        keywords = "ocr text recognition extract copy scan image pdf"
    ),
    UtilityToolItem(
        route = ROUTE_TOOL_BASE64,
        title = "Base64 Converter",
        subtitle = "Image ↔ Base64 data URI",
        icon = Icons.Outlined.Code,
        group = UtilityGroup.TEXT_CODE,
        keywords = "base64 encode decode data uri html css developer string"
    ),
    UtilityToolItem(
        route = ROUTE_TOOL_COLOR_PICKER,
        title = "Color Picker",
        subtitle = "Sample HEX, RGB, HSL & palette",
        icon = Icons.Outlined.Colorize,
        group = UtilityGroup.VISUAL_VECTOR,
        keywords = "color picker eyedropper hex rgb hsl palette dominant swatch"
    ),
    UtilityToolItem(
        route = ROUTE_TOOL_COMPARE,
        title = "Image Comparison",
        subtitle = "Full-screen before/after split",
        icon = Icons.Outlined.Compare,
        group = UtilityGroup.VISUAL_VECTOR,
        keywords = "compare diff before after slider curtain quality size"
    ),
    UtilityToolItem(
        route = ROUTE_TOOL_CONTACT_SHEET,
        title = "Contact Sheet",
        subtitle = "Printable multi-photo grid",
        icon = Icons.Outlined.GridView,
        group = UtilityGroup.VISUAL_VECTOR,
        keywords = "contact sheet collage grid thumbnail gallery print"
    ),
    UtilityToolItem(
        route = ROUTE_TOOL_SVG_VIEWER,
        title = "SVG Viewer",
        subtitle = "Inspect & rasterize vectors",
        icon = Icons.Outlined.ZoomIn,
        group = UtilityGroup.VISUAL_VECTOR,
        keywords = "svg vector xml view render png jpg scalable"
    ),
    UtilityToolItem(
        route = ROUTE_TOOL_SCANNER,
        title = "Document Scanner",
        subtitle = "Full-screen crop & enhance",
        icon = Icons.Outlined.DocumentScanner,
        group = UtilityGroup.CAPTURE_INSPECT,
        keywords = "scan document camera paper receipt perspective shadow cleanup"
    ),
    UtilityToolItem(
        route = ROUTE_TOOL_EXIF,
        title = "EXIF & Metadata",
        subtitle = "Inspect, edit or strip GPS",
        icon = Icons.Outlined.Info,
        group = UtilityGroup.CAPTURE_INSPECT,
        keywords = "exif metadata camera gps strip privacy tags photo info"
    )
)

/**
 * Dedicated More Utilities hub tab housing OCR, Base64, Color Picker, Image Comparison,
 * Contact Sheet, SVG Viewer, Document Scanner, and EXIF inspection tools.
 */
@Composable
fun UtilitiesHubScreen(
    onOpenTool: (String) -> Unit,
    onOpenSettings: () -> Unit,
    hasAvailableUpdate: Boolean = false,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }

    val filteredTools = remember(searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) UTILITY_TOOLS
        else UTILITY_TOOLS.filter {
            it.title.lowercase().contains(q) ||
                it.subtitle.lowercase().contains(q) ||
                it.keywords.contains(q) ||
                it.group.title.lowercase().contains(q)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val columns = when {
                maxWidth >= 900.dp -> 4
                maxWidth >= 600.dp -> 3
                else -> 2
            }

            val groupedRows = remember(filteredTools, columns) {
                UtilityGroup.entries.mapNotNull { group ->
                    val items = filteredTools.filter { it.group == group }
                    if (items.isEmpty()) null else Triple(group, items.size, items.chunked(columns))
                }
            }

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 1040.dp)
                        .statusBarsPadding()
                        .navigationBarsPadding(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 84.dp, bottom = 104.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Search Bar
                    item(key = "util_search_bar", contentType = "search") {
                        LiquidGlassCard(
                            cornerRadius = 22.dp,
                            tone = GlassTone.Neutral,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = {
                                    Text(
                                        text = "Search OCR, Base64, Color Picker, SVG…",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Search,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.tertiary
                                    )
                                },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { searchQuery = "" }) {
                                            Icon(
                                                imageVector = Icons.Outlined.Clear,
                                                contentDescription = "Clear search"
                                            )
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(22.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    unfocusedContainerColor = Color.Transparent,
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedBorderColor = Color.Transparent,
                                    focusedBorderColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("utilities_search_field")
                            )
                        }
                    }

                    // Featured Hero Quick-Launch Cards
                    if (searchQuery.isBlank()) {
                        item(key = "util_hero_banner", contentType = "hero") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                UtilityHeroCard(
                                    title = "OCR Extractor",
                                    caption = "Image & PDF to text",
                                    icon = Icons.Outlined.TextFields,
                                    tone = GlassTone.Emerald,
                                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                    onClick = { onOpenTool(ROUTE_TOOL_OCR) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("hero_ocr_card")
                                )
                                UtilityHeroCard(
                                    title = "Image Compare",
                                    caption = "Before/after split view",
                                    icon = Icons.Outlined.Compare,
                                    tone = GlassTone.Cobalt,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    onClick = { onOpenTool(ROUTE_TOOL_COMPARE) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("hero_compare_card")
                                )
                            }
                        }
                    }

                    if (groupedRows.isEmpty()) {
                        item(key = "util_empty_state", contentType = "empty") {
                            LiquidGlassCard(
                                cornerRadius = 24.dp,
                                tone = GlassTone.Neutral,
                                contentPadding = PaddingValues(28.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "No matching utilities",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Try searching for OCR, Base64, Color, Compare, Contact Sheet, or SVG.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        groupedRows.forEach { (group, count, rows) ->
                            item(key = "util_header_${group.name}", contentType = "section_header") {
                                UtilityGroupHeader(group = group, count = count)
                            }
                            itemsIndexed(
                                items = rows,
                                key = { idx, row -> "util_row_${group.name}_${row.first().route}_$idx" },
                                contentType = { _, _ -> "util_tool_row" }
                            ) { _, rowItems ->
                                UtilityGroupRow(
                                    group = group,
                                    rowItems = rowItems,
                                    columns = columns,
                                    onOpenTool = onOpenTool
                                )
                            }
                        }
                    }
                }
            }
        }

        // Top Bar with Settings button on the right
        LiquidGlassTopBar(
            title = "More Utilities",
            subtitle = "OCR, Base64, color, compare & vector tools",
            backdrop = null,
            navigationIcon = {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.20f),
                    modifier = Modifier
                        .padding(start = 6.dp)
                        .size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Widgets,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            },
            actions = {
                LiquidGlassIconButton(
                    onClick = onOpenSettings,
                    backdrop = null,
                    modifier = Modifier.testTag("utilities_hub_settings_button")
                ) {
                    BadgedBox(
                        badge = {
                            if (hasAvailableUpdate) {
                                Badge(containerColor = MaterialTheme.colorScheme.secondary)
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = stringResource(R.string.settings_cd),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            },
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }
}

@Composable
private fun UtilityHeroCard(
    title: String,
    caption: String,
    icon: ImageVector,
    tone: GlassTone,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    LiquidGlassCard(
        modifier = modifier.heightIn(min = 116.dp),
        cornerRadius = 24.dp,
        tone = tone,
        elevatedShadow = true,
        contentPadding = PaddingValues(15.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(13.dp),
                color = contentColor.copy(alpha = 0.16f)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier
                        .padding(8.dp)
                        .size(20.dp)
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = contentColor.copy(alpha = 0.8f),
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = caption,
            style = MaterialTheme.typography.bodySmall,
            color = contentColor.copy(alpha = 0.82f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun UtilityGroupHeader(
    group: UtilityGroup,
    count: Int
) {
    val accentBg = when (group) {
        UtilityGroup.TEXT_CODE -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.18f)
        UtilityGroup.VISUAL_VECTOR -> MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
        UtilityGroup.CAPTURE_INSPECT -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f)
    }
    val accentTint = when (group) {
        UtilityGroup.TEXT_CODE -> MaterialTheme.colorScheme.tertiary
        UtilityGroup.VISUAL_VECTOR -> MaterialTheme.colorScheme.primary
        UtilityGroup.CAPTURE_INSPECT -> MaterialTheme.colorScheme.secondary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = group.title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = accentBg
        ) {
            Text(
                text = "$count ${if (count == 1) "tool" else "tools"}",
                style = MaterialTheme.typography.labelSmall,
                color = accentTint,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
    }
}

@Composable
private fun UtilityGroupRow(
    group: UtilityGroup,
    rowItems: List<UtilityToolItem>,
    columns: Int,
    onOpenTool: (String) -> Unit
) {
    val accentBg = when (group) {
        UtilityGroup.TEXT_CODE -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.18f)
        UtilityGroup.VISUAL_VECTOR -> MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
        UtilityGroup.CAPTURE_INSPECT -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f)
    }
    val accentTint = when (group) {
        UtilityGroup.TEXT_CODE -> MaterialTheme.colorScheme.tertiary
        UtilityGroup.VISUAL_VECTOR -> MaterialTheme.colorScheme.primary
        UtilityGroup.CAPTURE_INSPECT -> MaterialTheme.colorScheme.secondary
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        rowItems.forEach { tool ->
            LiquidGlassCard(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 108.dp)
                    .testTag("util_tool_card_${tool.route}"),
                cornerRadius = 22.dp,
                tone = GlassTone.Neutral,
                contentPadding = PaddingValues(14.dp),
                onClick = { onOpenTool(tool.route) }
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accentBg
                ) {
                    Icon(
                        imageVector = tool.icon,
                        contentDescription = null,
                        tint = accentTint,
                        modifier = Modifier
                            .padding(8.dp)
                            .size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = tool.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = tool.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        repeat(columns - rowItems.size) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}
