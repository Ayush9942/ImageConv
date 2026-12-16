package com.example.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Palette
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
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.example.ui.components.FeatureGroupCard
import com.example.ui.components.FeatureGroupDetailBanner
import com.example.ui.components.FeatureItemCard
import com.example.ui.components.HubSectionHeader
import com.example.ui.glass.GlassTone
import com.example.ui.glass.LiquidGlassCard
import com.example.ui.glass.LiquidGlassIconButton
import com.example.ui.glass.LiquidGlassTopBar

private enum class UtilityGroup(
    val title: String,
    val description: String,
    val icon: ImageVector
) {
    TEXT_CODE(
        title = "Text & Developer",
        description = "OCR Text Extractor, Base64 Converter",
        icon = Icons.Outlined.Code
    ),
    VISUAL_VECTOR(
        title = "Color, Compare & Layout",
        description = "Color Picker, Image Comparison, Contact Sheet, SVG Viewer",
        icon = Icons.Outlined.Palette
    ),
    CAPTURE_INSPECT(
        title = "Scan & Inspect",
        description = "Document Scanner, EXIF & Metadata",
        icon = Icons.Outlined.DocumentScanner
    )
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
 * Dedicated More Utilities hub tab grouping utilities into clickable Feature Groups
 * so users can tap a group and jump directly to its specific features.
 */
@Composable
fun UtilitiesHubScreen(
    onOpenTool: (String) -> Unit,
    onOpenSettings: () -> Unit,
    hasAvailableUpdate: Boolean = false,
    isActivePage: Boolean = true,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedGroupName by rememberSaveable { mutableStateOf<String?>(null) }

    val selectedGroup = remember(selectedGroupName) {
        UtilityGroup.entries.firstOrNull { it.name == selectedGroupName }
    }

    BackHandler(enabled = isActivePage && selectedGroup != null) {
        selectedGroupName = null
    }

    val searchResults = remember(searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) emptyList()
        else UTILITY_TOOLS.filter {
            it.title.lowercase().contains(q) ||
                it.subtitle.lowercase().contains(q) ||
                it.keywords.contains(q) ||
                it.group.title.lowercase().contains(q)
        }
    }

    val groupItems = remember(selectedGroup) {
        if (selectedGroup == null) emptyList()
        else UTILITY_TOOLS.filter { it.group == selectedGroup }
    }

    Box(modifier = modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWide = maxWidth >= 600.dp
            val groupRows = remember(isWide) {
                UtilityGroup.entries.chunked(if (isWide) 2 else 1)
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
                            cornerRadius = 18.dp,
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
                                    .testTag("utilities_search_field")
                            )
                        }
                    }

                    if (searchQuery.isNotBlank()) {
                        if (searchResults.isEmpty()) {
                            item(key = "util_empty_state", contentType = "empty") {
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
                            item(key = "util_search_header", contentType = "section_header") {
                                HubSectionHeader(
                                    title = "Matching Utilities",
                                    badgeText = "${searchResults.size} ${if (searchResults.size == 1) "tool" else "tools"}"
                                )
                            }
                            items(
                                items = searchResults,
                                key = { "util_search_${it.route}" },
                                contentType = { "feature_item" }
                            ) { tool ->
                                FeatureItemCard(
                                    title = tool.title,
                                    subtitle = "${tool.group.title} • ${tool.subtitle}",
                                    icon = tool.icon,
                                    testTag = "util_tool_card_${tool.route}",
                                    onClick = { onOpenTool(tool.route) }
                                )
                            }
                        }
                    } else if (selectedGroup != null) {
                        // Opened Utility Feature Group view
                        item(key = "util_group_banner", contentType = "group_banner") {
                            FeatureGroupDetailBanner(
                                title = selectedGroup.title,
                                description = selectedGroup.description,
                                featureCount = groupItems.size,
                                icon = selectedGroup.icon,
                                backLabel = "All Utility groups",
                                onBackToGroups = { selectedGroupName = null }
                            )
                        }
                        items(
                            items = groupItems,
                            key = { "util_group_item_${it.route}" },
                            contentType = { "feature_item" }
                        ) { tool ->
                            FeatureItemCard(
                                title = tool.title,
                                subtitle = tool.subtitle,
                                icon = tool.icon,
                                testTag = "util_tool_card_${tool.route}",
                                onClick = { onOpenTool(tool.route) }
                            )
                        }
                    } else {
                        // Utilities Overview: Quick-Launch Hero Cards + Clickable Feature Groups
                        item(key = "util_hero_banner", contentType = "hero") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                UtilityHeroCard(
                                    title = "OCR Extractor",
                                    caption = "Image & PDF to text",
                                    icon = Icons.Outlined.TextFields,
                                    tone = GlassTone.Cobalt,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    onClick = { onOpenTool(ROUTE_TOOL_OCR) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("hero_ocr_card")
                                )
                                UtilityHeroCard(
                                    title = "Image Compare",
                                    caption = "Before/after split view",
                                    icon = Icons.Outlined.Compare,
                                    tone = GlassTone.Neutral,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    onClick = { onOpenTool(ROUTE_TOOL_COMPARE) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("hero_compare_card")
                                )
                            }
                        }

                        item(key = "util_groups_header", contentType = "section_header") {
                            HubSectionHeader(
                                title = "Utility Feature Groups",
                                badgeText = "${UtilityGroup.entries.size} groups"
                            )
                        }

                        itemsIndexed(
                            items = groupRows,
                            key = { idx, row -> "util_group_row_${row.first().name}_$idx" },
                            contentType = { _, _ -> "group_row" }
                        ) { _, rowGroups ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowGroups.forEach { group ->
                                    val count = UTILITY_TOOLS.count { it.group == group }
                                    FeatureGroupCard(
                                        title = group.title,
                                        description = group.description,
                                        featureCount = count,
                                        icon = group.icon,
                                        testTag = "util_group_card_${group.name.lowercase()}",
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

        // Top Bar
        LiquidGlassTopBar(
            title = selectedGroup?.title ?: "More Utilities",
            subtitle = if (selectedGroup != null) "Utilities • Tap a feature to open" else "OCR, Base64, color, compare & vector tools",
            backdrop = null,
            navigationIcon = {
                if (selectedGroup != null) {
                    LiquidGlassIconButton(
                        onClick = { selectedGroupName = null },
                        backdrop = null,
                        modifier = Modifier.testTag("util_group_top_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to Utility groups",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Widgets,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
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
