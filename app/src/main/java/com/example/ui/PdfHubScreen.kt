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
import androidx.compose.material.icons.outlined.AddToPhotos
import androidx.compose.material.icons.outlined.CallSplit
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MergeType
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.TextFields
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

const val ROUTE_PDF_HUB = "pdf_hub"

private enum class PdfToolGroup(val title: String) {
    CREATE_CONVERT("Create & Convert"),
    ORGANIZE("Organize Pages"),
    EDIT_OPTIMIZE("Edit & Optimize"),
    SECURITY_INFO("Security & Info")
}

private data class PdfToolItem(
    val route: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val group: PdfToolGroup,
    val keywords: String
)

private val PDF_TOOLS = listOf(
    // Create & Convert
    PdfToolItem(
        route = ROUTE_TOOL_IMG_TO_PDF,
        title = "Image to PDF",
        subtitle = "Crop, edit & make PDF",
        icon = Icons.Outlined.PictureAsPdf,
        group = PdfToolGroup.CREATE_CONVERT,
        keywords = "image photo jpg png to pdf maker create document a4 letter crop edit"
    ),
    PdfToolItem(
        route = ROUTE_TOOL_PDF_TO_IMG,
        title = "PDF to Image",
        subtitle = "Export pages as JPG/PNG",
        icon = Icons.Outlined.PhotoLibrary,
        group = PdfToolGroup.CREATE_CONVERT,
        keywords = "pdf to image export pages jpg png webp"
    ),
    PdfToolItem(
        route = ROUTE_TOOL_SCANNER,
        title = "Scan to PDF",
        subtitle = "Auto-crop & enhance docs",
        icon = Icons.Outlined.DocumentScanner,
        group = PdfToolGroup.CREATE_CONVERT,
        keywords = "scan document camera paper receipt perspective pdf"
    ),
    PdfToolItem(
        route = ROUTE_TOOL_OCR,
        title = "PDF Text OCR",
        subtitle = "Extract text from PDF",
        icon = Icons.Outlined.TextFields,
        group = PdfToolGroup.CREATE_CONVERT,
        keywords = "ocr extract copy text from pdf scan"
    ),

    // Organize Pages
    PdfToolItem(
        route = ROUTE_TOOL_PDF_MERGE,
        title = "Merge PDF",
        subtitle = "Combine multiple PDFs",
        icon = Icons.Outlined.MergeType,
        group = PdfToolGroup.ORGANIZE,
        keywords = "merge join combine pdf files"
    ),
    PdfToolItem(
        route = ROUTE_TOOL_PDF_SPLIT,
        title = "Split PDF",
        subtitle = "Extract page ranges",
        icon = Icons.Outlined.CallSplit,
        group = PdfToolGroup.ORGANIZE,
        keywords = "split extract pages range separate pdf"
    ),
    PdfToolItem(
        route = ROUTE_TOOL_PDF_ADD_PAGES,
        title = "Add Pages",
        subtitle = "Insert PDFs or edited photos",
        icon = Icons.Outlined.AddToPhotos,
        group = PdfToolGroup.ORGANIZE,
        keywords = "add append insert pages images into pdf crop"
    ),
    PdfToolItem(
        route = ROUTE_TOOL_PDF_REMOVE_PAGES,
        title = "Remove Pages",
        subtitle = "Delete unwanted pages",
        icon = Icons.Outlined.DeleteOutline,
        group = PdfToolGroup.ORGANIZE,
        keywords = "remove delete drop pages pdf"
    ),
    PdfToolItem(
        route = ROUTE_TOOL_PDF_REORDER,
        title = "Reorder Pages",
        subtitle = "Arrange page sequence",
        icon = Icons.Outlined.SwapVert,
        group = PdfToolGroup.ORGANIZE,
        keywords = "reorder rearrange sort organize pages pdf"
    ),
    PdfToolItem(
        route = ROUTE_TOOL_PDF_ROTATE,
        title = "Rotate PDF",
        subtitle = "Turn pages 90°/180°/270°",
        icon = Icons.Outlined.RotateRight,
        group = PdfToolGroup.ORGANIZE,
        keywords = "rotate turn orientation landscape portrait pdf"
    ),

    // Edit & Optimize
    PdfToolItem(
        route = ROUTE_TOOL_PDF_EDITOR,
        title = "PDF Editor",
        subtitle = "Text, sign & watermark",
        icon = Icons.Outlined.Draw,
        group = PdfToolGroup.EDIT_OPTIMIZE,
        keywords = "edit pdf annotate text highlight signature watermark"
    ),
    PdfToolItem(
        route = ROUTE_TOOL_PDF_COMPRESS,
        title = "PDF Compressor",
        subtitle = "Reduce PDF file size",
        icon = Icons.Outlined.Compress,
        group = PdfToolGroup.EDIT_OPTIMIZE,
        keywords = "compress shrink optimize pdf size"
    ),
    PdfToolItem(
        route = ROUTE_TOOL_PDF_PAGE_NUMBERS,
        title = "Page Numbering",
        subtitle = "Stamp page numbers",
        icon = Icons.Outlined.FormatListNumbered,
        group = PdfToolGroup.EDIT_OPTIMIZE,
        keywords = "page numbers numbering header footer pdf"
    ),

    // Security & Info
    PdfToolItem(
        route = ROUTE_TOOL_PDF_PROTECT,
        title = "Protect PDF",
        subtitle = "Encrypt with password",
        icon = Icons.Outlined.Lock,
        group = PdfToolGroup.SECURITY_INFO,
        keywords = "password encrypt lock security protect pdf"
    ),
    PdfToolItem(
        route = ROUTE_TOOL_PDF_METADATA,
        title = "PDF Metadata",
        subtitle = "Inspect document info",
        icon = Icons.Outlined.Info,
        group = PdfToolGroup.SECURITY_INFO,
        keywords = "metadata author title producer version pdf properties"
    )
)

/**
 * Dedicated PDF Studio tab grouping all PDF creation, organization, editing,
 * compression, security, and document scanning workflows in one clean workspace.
 */
@Composable
fun PdfHubScreen(
    onOpenTool: (String) -> Unit,
    onOpenSettings: () -> Unit,
    hasAvailableUpdate: Boolean = false,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }

    val filteredTools = remember(searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) PDF_TOOLS
        else PDF_TOOLS.filter {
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
                PdfToolGroup.entries.mapNotNull { group ->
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
                    item(key = "pdf_search_bar", contentType = "search") {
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
                                        text = "Search PDF tools (Merge, Split, Edit, Sign…)",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Search,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary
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
                                    focusedBorderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("pdf_search_field")
                            )
                        }
                    }

                    // Featured Hero Quick-Launch Cards
                    if (searchQuery.isBlank()) {
                        item(key = "pdf_hero_banner", contentType = "hero") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                PdfHeroCard(
                                    title = "Image to PDF",
                                    caption = "Crop, reorder & export",
                                    icon = Icons.Outlined.PictureAsPdf,
                                    tone = GlassTone.Amber,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    onClick = { onOpenTool(ROUTE_TOOL_IMG_TO_PDF) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("hero_pdf_maker_card")
                                )
                                PdfHeroCard(
                                    title = "PDF Editor",
                                    caption = "Text, sign & watermark",
                                    icon = Icons.Outlined.Draw,
                                    tone = GlassTone.Cobalt,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    onClick = { onOpenTool(ROUTE_TOOL_PDF_EDITOR) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("hero_pdf_editor_card")
                                )
                            }
                        }
                    }

                    if (groupedRows.isEmpty()) {
                        item(key = "pdf_empty_state", contentType = "empty") {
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
                                        text = "No matching PDF tools",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Try searching for Merge, Split, Compress, Sign, or Protect.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        groupedRows.forEach { (group, count, rows) ->
                            item(key = "pdf_header_${group.name}", contentType = "section_header") {
                                PdfToolGroupHeader(
                                    group = group,
                                    count = count
                                )
                            }
                            itemsIndexed(
                                items = rows,
                                key = { idx, row -> "pdf_row_${group.name}_${row.first().route}_$idx" },
                                contentType = { _, _ -> "pdf_tool_row" }
                            ) { _, rowItems ->
                                PdfToolGroupRow(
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

        // Top Bar (lightweight frosted glass — zero nested layerBackdrop)
        LiquidGlassTopBar(
            title = "PDF Studio",
            subtitle = "Create, organize, edit & protect PDFs",
            backdrop = null,
            navigationIcon = {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.20f),
                    modifier = Modifier
                        .padding(start = 6.dp)
                        .size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.PictureAsPdf,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            },
            actions = {
                LiquidGlassIconButton(
                    onClick = onOpenSettings,
                    backdrop = null,
                    modifier = Modifier.testTag("pdf_hub_settings_button")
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
private fun PdfHeroCard(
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
private fun PdfToolGroupHeader(
    group: PdfToolGroup,
    count: Int
) {
    val accentBg = when (group) {
        PdfToolGroup.CREATE_CONVERT -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f)
        PdfToolGroup.ORGANIZE -> MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
        PdfToolGroup.EDIT_OPTIMIZE -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.18f)
        PdfToolGroup.SECURITY_INFO -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
    }
    val accentTint = when (group) {
        PdfToolGroup.CREATE_CONVERT -> MaterialTheme.colorScheme.secondary
        PdfToolGroup.ORGANIZE -> MaterialTheme.colorScheme.primary
        PdfToolGroup.EDIT_OPTIMIZE -> MaterialTheme.colorScheme.tertiary
        PdfToolGroup.SECURITY_INFO -> MaterialTheme.colorScheme.secondary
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
private fun PdfToolGroupRow(
    group: PdfToolGroup,
    rowItems: List<PdfToolItem>,
    columns: Int,
    onOpenTool: (String) -> Unit
) {
    val accentBg = when (group) {
        PdfToolGroup.CREATE_CONVERT -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f)
        PdfToolGroup.ORGANIZE -> MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
        PdfToolGroup.EDIT_OPTIMIZE -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.18f)
        PdfToolGroup.SECURITY_INFO -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
    }
    val accentTint = when (group) {
        PdfToolGroup.CREATE_CONVERT -> MaterialTheme.colorScheme.secondary
        PdfToolGroup.ORGANIZE -> MaterialTheme.colorScheme.primary
        PdfToolGroup.EDIT_OPTIMIZE -> MaterialTheme.colorScheme.tertiary
        PdfToolGroup.SECURITY_INFO -> MaterialTheme.colorScheme.secondary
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
                    .testTag("pdf_tool_card_${tool.route}"),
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
