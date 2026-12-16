package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.CallSplit
import androidx.compose.material.icons.automirrored.outlined.MergeType
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.AddToPhotos
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PictureAsPdf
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.FeatureGroupCard
import com.example.ui.components.FeatureGroupDetailBanner
import com.example.ui.components.FeatureItemCard
import com.example.ui.components.HubSectionHeader
import com.example.ui.glass.GlassTone
import com.example.ui.glass.LiquidGlassCard
import com.example.ui.glass.LiquidGlassIconButton
import com.example.ui.glass.LiquidGlassTopBar

const val ROUTE_PDF_HUB = "pdf_hub"

private enum class PdfToolGroup(
    val title: String,
    val description: String,
    val icon: ImageVector
) {
    CREATE_CONVERT(
        title = "Create & Convert",
        description = "Image to PDF, PDF to Image, Scan to PDF, PDF Text OCR",
        icon = Icons.Outlined.PictureAsPdf
    ),
    ORGANIZE(
        title = "Organize Pages",
        description = "Merge, Split, Add, Remove, Reorder, Rotate PDF",
        icon = Icons.AutoMirrored.Outlined.MergeType
    ),
    EDIT_OPTIMIZE(
        title = "Edit & Optimize",
        description = "PDF Editor, PDF Compressor, Page Numbering",
        icon = Icons.Outlined.Draw
    ),
    SECURITY_INFO(
        title = "Security & Info",
        description = "Protect PDF with password, Inspect PDF Metadata",
        icon = Icons.Outlined.Lock
    )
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
        icon = Icons.AutoMirrored.Outlined.MergeType,
        group = PdfToolGroup.ORGANIZE,
        keywords = "merge join combine pdf files"
    ),
    PdfToolItem(
        route = ROUTE_TOOL_PDF_SPLIT,
        title = "Split PDF",
        subtitle = "Extract page ranges",
        icon = Icons.AutoMirrored.Outlined.CallSplit,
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
        icon = Icons.AutoMirrored.Outlined.RotateRight,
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
 * Dedicated PDF Studio tab grouping PDF workflows into clickable Feature Groups
 * so users can tap a group and jump straight to its specific PDF features.
 */
@Composable
fun PdfHubScreen(
    onOpenTool: (String) -> Unit,
    onOpenSettings: () -> Unit,
    hasAvailableUpdate: Boolean = false,
    isActivePage: Boolean = true,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedGroupName by rememberSaveable { mutableStateOf<String?>(null) }

    val selectedGroup = remember(selectedGroupName) {
        PdfToolGroup.entries.firstOrNull { it.name == selectedGroupName }
    }

    BackHandler(enabled = isActivePage && selectedGroup != null) {
        selectedGroupName = null
    }

    val searchResults = remember(searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) emptyList()
        else PDF_TOOLS.filter {
            it.title.lowercase().contains(q) ||
                it.subtitle.lowercase().contains(q) ||
                it.keywords.contains(q) ||
                it.group.title.lowercase().contains(q)
        }
    }

    val groupItems = remember(selectedGroup) {
        if (selectedGroup == null) emptyList()
        else PDF_TOOLS.filter { it.group == selectedGroup }
    }

    Box(modifier = modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWide = maxWidth >= 600.dp
            val groupRows = remember(isWide) {
                PdfToolGroup.entries.chunked(if (isWide) 2 else 1)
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
                            cornerRadius = 18.dp,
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
                                        tint = MaterialTheme.colorScheme.primary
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
                                shape = RoundedCornerShape(18.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    unfocusedContainerColor = Color.Transparent,
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedBorderColor = Color.Transparent,
                                    focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("pdf_search_field")
                            )
                        }
                    }

                    if (searchQuery.isNotBlank()) {
                        if (searchResults.isEmpty()) {
                            item(key = "pdf_empty_state", contentType = "empty") {
                                LiquidGlassCard(
                                    cornerRadius = 18.dp,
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
                            item(key = "pdf_search_header", contentType = "section_header") {
                                HubSectionHeader(
                                    title = "Matching PDF Features",
                                    badgeText = "${searchResults.size} ${if (searchResults.size == 1) "tool" else "tools"}"
                                )
                            }
                            items(
                                items = searchResults,
                                key = { "pdf_search_${it.route}" },
                                contentType = { "feature_item" }
                            ) { tool ->
                                FeatureItemCard(
                                    title = tool.title,
                                    subtitle = "${tool.group.title} • ${tool.subtitle}",
                                    icon = tool.icon,
                                    testTag = "pdf_tool_card_${tool.route}",
                                    onClick = { onOpenTool(tool.route) }
                                )
                            }
                        }
                    } else if (selectedGroup != null) {
                        // Opened PDF Feature Group view
                        item(key = "pdf_group_banner", contentType = "group_banner") {
                            FeatureGroupDetailBanner(
                                title = selectedGroup.title,
                                description = selectedGroup.description,
                                featureCount = groupItems.size,
                                icon = selectedGroup.icon,
                                backLabel = "All PDF groups",
                                onBackToGroups = { selectedGroupName = null }
                            )
                        }
                        items(
                            items = groupItems,
                            key = { "pdf_group_item_${it.route}" },
                            contentType = { "feature_item" }
                        ) { tool ->
                            FeatureItemCard(
                                title = tool.title,
                                subtitle = tool.subtitle,
                                icon = tool.icon,
                                testTag = "pdf_tool_card_${tool.route}",
                                onClick = { onOpenTool(tool.route) }
                            )
                        }
                    } else {
                        // PDF Studio Overview: Quick-Launch Hero Cards + Clickable Feature Groups
                        item(key = "pdf_hero_banner", contentType = "hero") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                PdfHeroCard(
                                    title = "Image to PDF",
                                    caption = "Crop, reorder & export",
                                    icon = Icons.Outlined.PictureAsPdf,
                                    tone = GlassTone.Cobalt,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    onClick = { onOpenTool(ROUTE_TOOL_IMG_TO_PDF) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("hero_pdf_maker_card")
                                )
                                PdfHeroCard(
                                    title = "PDF Editor",
                                    caption = "Text, sign & watermark",
                                    icon = Icons.Outlined.Draw,
                                    tone = GlassTone.Neutral,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    onClick = { onOpenTool(ROUTE_TOOL_PDF_EDITOR) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("hero_pdf_editor_card")
                                )
                            }
                        }

                        item(key = "pdf_groups_header", contentType = "section_header") {
                            HubSectionHeader(
                                title = "PDF Feature Groups",
                                badgeText = "${PdfToolGroup.entries.size} groups"
                            )
                        }

                        itemsIndexed(
                            items = groupRows,
                            key = { idx, row -> "pdf_group_row_${row.first().name}_$idx" },
                            contentType = { _, _ -> "group_row" }
                        ) { _, rowGroups ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowGroups.forEach { group ->
                                    val count = PDF_TOOLS.count { it.group == group }
                                    FeatureGroupCard(
                                        title = group.title,
                                        description = group.description,
                                        featureCount = count,
                                        icon = group.icon,
                                        testTag = "pdf_group_card_${group.name.lowercase()}",
                                        onClick = { selectedGroupName = group.name },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (isWide && rowGroups.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Top Bar: Shows custom PDF Studio logo by default, or Back button inside a group
        LiquidGlassTopBar(
            title = selectedGroup?.title ?: "PDF Studio",
            subtitle = if (selectedGroup != null) "PDF Studio • Tap a feature to open" else "Create, organize, edit & protect PDFs",
            backdrop = null,
            navigationIcon = {
                if (selectedGroup != null) {
                    LiquidGlassIconButton(
                        onClick = { selectedGroupName = null },
                        backdrop = null,
                        modifier = Modifier.testTag("pdf_group_top_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to PDF groups",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_pdf_studio_logo),
                            contentDescription = "PDF Studio logo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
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
    val isNeutral = tone == GlassTone.Neutral
    val iconContainerColor = if (isNeutral) {
        MaterialTheme.colorScheme.surfaceContainerLow
    } else {
        contentColor.copy(alpha = 0.12f)
    }
    val iconTint = if (isNeutral) MaterialTheme.colorScheme.primary else contentColor

    LiquidGlassCard(
        modifier = modifier.heightIn(min = 114.dp),
        cornerRadius = 18.dp,
        tone = tone,
        contentPadding = PaddingValues(15.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(11.dp),
                color = iconContainerColor
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier
                        .padding(8.dp)
                        .size(20.dp)
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = contentColor.copy(alpha = 0.65f),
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
            color = if (isNeutral) MaterialTheme.colorScheme.onSurfaceVariant else contentColor.copy(alpha = 0.80f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
