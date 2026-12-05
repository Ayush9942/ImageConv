package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.outlined.AddToPhotos
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.CallSplit
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MergeType
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ThemeMode
import com.example.update.AppUpdateChecker
import com.example.update.AppUpdateInfo
import com.example.update.UpdateCheckState

const val ROUTE_TOOLS = "tools_hub"
const val ROUTE_SETTINGS = "settings"

// Image Tools (5)
const val ROUTE_TOOL_CONVERTER = "tool_converter"
const val ROUTE_TOOL_COMPRESSOR = "tool_compressor"
const val ROUTE_TOOL_RESIZER = "tool_resizer"
const val ROUTE_TOOL_EDITOR = "tool_editor"
const val ROUTE_TOOL_EXIF = "tool_exif"

// Document Scanner (1)
const val ROUTE_TOOL_SCANNER = "tool_scanner"

// PDF Tools (13)
const val ROUTE_TOOL_IMG_TO_PDF = "tool_img_to_pdf"
const val ROUTE_TOOL_PDF_TO_IMG = "tool_pdf_to_img"
const val ROUTE_TOOL_PDF_COMPRESS = "tool_pdf_compress"
const val ROUTE_TOOL_PDF_MERGE = "tool_pdf_merge"
const val ROUTE_TOOL_PDF_SPLIT = "tool_pdf_split"
const val ROUTE_TOOL_PDF_ADD_PAGES = "tool_pdf_add_pages"
const val ROUTE_TOOL_PDF_REMOVE_PAGES = "tool_pdf_remove_pages"
const val ROUTE_TOOL_PDF_REORDER = "tool_pdf_reorder"
const val ROUTE_TOOL_PDF_ROTATE = "tool_pdf_rotate"
const val ROUTE_TOOL_PDF_EDITOR = "tool_pdf_editor"
const val ROUTE_TOOL_PDF_METADATA = "tool_pdf_metadata"
const val ROUTE_TOOL_PDF_PAGE_NUMBERS = "tool_pdf_page_numbers"
const val ROUTE_TOOL_PDF_PROTECT = "tool_pdf_protect"

// More Utilities (6)
const val ROUTE_TOOL_OCR = "tool_ocr"
const val ROUTE_TOOL_BASE64 = "tool_base64"
const val ROUTE_TOOL_COLOR_PICKER = "tool_color_picker"
const val ROUTE_TOOL_COMPARE = "tool_compare"
const val ROUTE_TOOL_CONTACT_SHEET = "tool_contact_sheet"
const val ROUTE_TOOL_SVG_VIEWER = "tool_svg_viewer"

private enum class ToolCategory(val title: String) {
    IMAGE("Image Tools"),
    SCANNER("Document Scanner"),
    PDF("PDF Tools"),
    MORE("More Utilities")
}

private data class ToolEntry(
    val route: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val category: ToolCategory,
    val keywords: String
)

private val ALL_TOOLS = listOf(
    // Image Tools (5)
    ToolEntry(
        route = ROUTE_TOOL_CONVERTER,
        title = "Format Converter",
        subtitle = "JPG, PNG, WEBP, BMP",
        icon = Icons.Outlined.AutoFixHigh,
        category = ToolCategory.IMAGE,
        keywords = "convert jpg jpeg png webp bmp format transparency"
    ),
    ToolEntry(
        route = ROUTE_TOOL_COMPRESSOR,
        title = "Image Compressor",
        subtitle = "Quality & target KB",
        icon = Icons.Outlined.Compress,
        category = ToolCategory.IMAGE,
        keywords = "compress shrink reduce size kb quality batch"
    ),
    ToolEntry(
        route = ROUTE_TOOL_RESIZER,
        title = "Image Resizer",
        subtitle = "Custom px & ratio",
        icon = Icons.Outlined.AspectRatio,
        category = ToolCategory.IMAGE,
        keywords = "resize dimensions width height scale aspect ratio"
    ),
    ToolEntry(
        route = ROUTE_TOOL_EDITOR,
        title = "Image Editor",
        subtitle = "Crop, rotate & filters",
        icon = Icons.Outlined.Tune,
        category = ToolCategory.IMAGE,
        keywords = "edit crop rotate flip brightness contrast saturation filter"
    ),
    ToolEntry(
        route = ROUTE_TOOL_EXIF,
        title = "EXIF & Metadata",
        subtitle = "View, edit or strip",
        icon = Icons.Outlined.Info,
        category = ToolCategory.IMAGE,
        keywords = "exif metadata camera gps strip privacy tags"
    ),

    // Document Scanner (1)
    ToolEntry(
        route = ROUTE_TOOL_SCANNER,
        title = "Document Scanner",
        subtitle = "Edge detect & multi-page",
        icon = Icons.Outlined.DocumentScanner,
        category = ToolCategory.SCANNER,
        keywords = "scan camera paper receipt perspective shadow cleanup pdf"
    ),

    // PDF Tools (13)
    ToolEntry(
        route = ROUTE_TOOL_IMG_TO_PDF,
        title = "Image to PDF",
        subtitle = "Combine photos to PDF",
        icon = Icons.Outlined.PictureAsPdf,
        category = ToolCategory.PDF,
        keywords = "image photo jpg png to pdf document a4 letter"
    ),
    ToolEntry(
        route = ROUTE_TOOL_PDF_TO_IMG,
        title = "PDF to Image",
        subtitle = "Render pages as JPG/PNG",
        icon = Icons.Outlined.PhotoLibrary,
        category = ToolCategory.PDF,
        keywords = "pdf to image export pages jpg png"
    ),
    ToolEntry(
        route = ROUTE_TOOL_PDF_COMPRESS,
        title = "PDF Compressor",
        subtitle = "Reduce PDF file size",
        icon = Icons.Outlined.Compress,
        category = ToolCategory.PDF,
        keywords = "compress shrink optimize pdf size"
    ),
    ToolEntry(
        route = ROUTE_TOOL_PDF_MERGE,
        title = "Merge PDF",
        subtitle = "Combine multiple PDFs",
        icon = Icons.Outlined.MergeType,
        category = ToolCategory.PDF,
        keywords = "merge join combine pdf files"
    ),
    ToolEntry(
        route = ROUTE_TOOL_PDF_SPLIT,
        title = "Split PDF",
        subtitle = "Extract page ranges",
        icon = Icons.Outlined.CallSplit,
        category = ToolCategory.PDF,
        keywords = "split extract pages range pdf"
    ),
    ToolEntry(
        route = ROUTE_TOOL_PDF_ADD_PAGES,
        title = "Add Pages",
        subtitle = "Insert PDF or images",
        icon = Icons.Outlined.AddToPhotos,
        category = ToolCategory.PDF,
        keywords = "add append insert pages images into pdf"
    ),
    ToolEntry(
        route = ROUTE_TOOL_PDF_REMOVE_PAGES,
        title = "Remove Pages",
        subtitle = "Delete unwanted pages",
        icon = Icons.Outlined.DeleteOutline,
        category = ToolCategory.PDF,
        keywords = "remove delete drop pages pdf"
    ),
    ToolEntry(
        route = ROUTE_TOOL_PDF_REORDER,
        title = "Reorder Pages",
        subtitle = "Arrange page sequence",
        icon = Icons.Outlined.SwapVert,
        category = ToolCategory.PDF,
        keywords = "reorder rearrange sort organize pages pdf"
    ),
    ToolEntry(
        route = ROUTE_TOOL_PDF_ROTATE,
        title = "Rotate PDF",
        subtitle = "Turn pages 90°/180°/270°",
        icon = Icons.Outlined.RotateRight,
        category = ToolCategory.PDF,
        keywords = "rotate turn orientation landscape portrait pdf"
    ),
    ToolEntry(
        route = ROUTE_TOOL_PDF_EDITOR,
        title = "PDF Editor",
        subtitle = "Text, sign & watermark",
        icon = Icons.Outlined.Draw,
        category = ToolCategory.PDF,
        keywords = "edit pdf annotate text highlight signature watermark"
    ),
    ToolEntry(
        route = ROUTE_TOOL_PDF_METADATA,
        title = "PDF Metadata",
        subtitle = "Inspect document info",
        icon = Icons.Outlined.Info,
        category = ToolCategory.PDF,
        keywords = "metadata author title producer version pdf properties"
    ),
    ToolEntry(
        route = ROUTE_TOOL_PDF_PAGE_NUMBERS,
        title = "Page Numbering",
        subtitle = "Stamp page numbers",
        icon = Icons.Outlined.FormatListNumbered,
        category = ToolCategory.PDF,
        keywords = "page numbers numbering header footer pdf"
    ),
    ToolEntry(
        route = ROUTE_TOOL_PDF_PROTECT,
        title = "Protect PDF",
        subtitle = "Encrypt with password",
        icon = Icons.Outlined.Lock,
        category = ToolCategory.PDF,
        keywords = "password encrypt lock security protect pdf"
    ),

    // More Utilities (6)
    ToolEntry(
        route = ROUTE_TOOL_OCR,
        title = "OCR Text Extractor",
        subtitle = "Image & PDF to text",
        icon = Icons.Outlined.TextFields,
        category = ToolCategory.MORE,
        keywords = "ocr text recognition extract copy image pdf"
    ),
    ToolEntry(
        route = ROUTE_TOOL_BASE64,
        title = "Base64 Converter",
        subtitle = "Image ↔ Base64 string",
        icon = Icons.Outlined.Code,
        category = ToolCategory.MORE,
        keywords = "base64 encode decode data uri image string"
    ),
    ToolEntry(
        route = ROUTE_TOOL_COLOR_PICKER,
        title = "Color Picker",
        subtitle = "Sample HEX, RGB & HSL",
        icon = Icons.Outlined.Colorize,
        category = ToolCategory.MORE,
        keywords = "color picker eyedropper hex rgb hsl palette"
    ),
    ToolEntry(
        route = ROUTE_TOOL_COMPARE,
        title = "Image Comparison",
        subtitle = "Before/after split view",
        icon = Icons.Outlined.Compare,
        category = ToolCategory.MORE,
        keywords = "compare diff before after slider quality"
    ),
    ToolEntry(
        route = ROUTE_TOOL_CONTACT_SHEET,
        title = "Contact Sheet",
        subtitle = "Multi-photo grid sheet",
        icon = Icons.Outlined.GridView,
        category = ToolCategory.MORE,
        keywords = "contact sheet collage grid thumbnail gallery print"
    ),
    ToolEntry(
        route = ROUTE_TOOL_SVG_VIEWER,
        title = "SVG Viewer",
        subtitle = "Inspect & export vector",
        icon = Icons.Outlined.ZoomIn,
        category = ToolCategory.MORE,
        keywords = "svg vector xml view render png jpg"
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsHubScreen(
    themeMode: ThemeMode,
    onCycleTheme: () -> Unit,
    onOpenTool: (String) -> Unit,
    updateState: UpdateCheckState = UpdateCheckState.Idle,
    updateBannerDismissed: Boolean = false,
    onDismissUpdateBanner: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    val themeIcon = when (themeMode) {
        ThemeMode.SYSTEM -> Icons.Outlined.BrightnessAuto
        ThemeMode.LIGHT -> Icons.Outlined.LightMode
        ThemeMode.DARK -> Icons.Outlined.DarkMode
    }

    val filteredTools = remember(searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) ALL_TOOLS
        else ALL_TOOLS.filter {
            it.title.lowercase().contains(q) ||
                it.subtitle.lowercase().contains(q) ||
                it.keywords.contains(q) ||
                it.category.title.lowercase().contains(q)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            CenterAlignedTopAppBar(
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .padding(start = 12.dp)
                            .size(36.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_imageconv_logo),
                            contentDescription = stringResource(R.string.app_logo_cd),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                },
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.app_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onCycleTheme,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("hub_theme_toggle_button")
                    ) {
                        Icon(
                            imageVector = themeIcon,
                            contentDescription = stringResource(R.string.theme_toggle_cd),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val columns = when {
                maxWidth >= 900.dp -> 4
                maxWidth >= 600.dp -> 3
                else -> 2
            }

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 1040.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    // Show Update Available Banner when a newer GitHub release is detected
                    val availableUpdate = (updateState as? UpdateCheckState.UpdateAvailable)?.info
                    if (availableUpdate != null && !updateBannerDismissed) {
                        UpdateAvailableBanner(
                            info = availableUpdate,
                            onUpdateClick = {
                                AppUpdateChecker.openGitHubDownloadPage(context, availableUpdate.releasePageUrl)
                            },
                            onDismiss = onDismissUpdateBanner
                        )
                    }

                    // Search bar
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search 25 image, PDF & scan tools…") },
                        leadingIcon = {
                            Icon(Icons.Outlined.Search, contentDescription = null)
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Outlined.Clear, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tools_search_field")
                    )

                    // Featured Hero Quick-Launch cards when not actively searching
                    if (searchQuery.isBlank()) {
                        FeaturedActionBanner(
                            onOpenConverter = { onOpenTool(ROUTE_TOOL_CONVERTER) },
                            onOpenScanner = { onOpenTool(ROUTE_TOOL_SCANNER) }
                        )
                    }

                    if (filteredTools.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "No matching tools",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Try searching for JPG, PDF, OCR, Scan, Compress, or SVG.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        val categories = listOf(
                            ToolCategory.IMAGE,
                            ToolCategory.SCANNER,
                            ToolCategory.PDF,
                            ToolCategory.MORE
                        )
                        categories.forEach { category ->
                            val items = filteredTools.filter { it.category == category }
                            if (items.isNotEmpty()) {
                                ToolCategorySection(
                                    category = category,
                                    tools = items,
                                    columns = columns,
                                    onOpenTool = onOpenTool
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun UpdateAvailableBanner(
    info: AppUpdateInfo,
    onUpdateClick: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hub_update_banner"),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SystemUpdate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .padding(9.dp)
                            .size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.update_available_banner_title, info.latestVersion),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = info.releaseNotes.lineSequence().firstOrNull { it.isNotBlank() }?.take(110)
                            ?: stringResource(R.string.update_available_banner_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("hub_update_later_button")
                ) {
                    Text(stringResource(R.string.update_dismiss_later))
                }
                Spacer(modifier = Modifier.width(6.dp))
                Button(
                    onClick = onUpdateClick,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("hub_update_now_button")
                ) {
                    Text(stringResource(R.string.update_now_button))
                }
            }
        }
    }
}

@Composable
private fun FeaturedActionBanner(
    onOpenConverter: () -> Unit,
    onOpenScanner: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        HeroQuickCard(
            title = "Format Converter",
            caption = "JPG ↔ PNG • WEBP • BMP",
            icon = Icons.AutoMirrored.Rounded.CompareArrows,
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            onClick = onOpenConverter,
            modifier = Modifier
                .weight(1f)
                .testTag("hero_converter_card")
        )
        HeroQuickCard(
            title = "Document Scanner",
            caption = "Auto-crop & enhance PDF",
            icon = Icons.Outlined.DocumentScanner,
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            onClick = onOpenScanner,
            modifier = Modifier
                .weight(1f)
                .testTag("hero_scanner_card")
        )
    }
}

@Composable
private fun HeroQuickCard(
    title: String,
    caption: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .heightIn(min = 112.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable(role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        color = containerColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = contentColor.copy(alpha = 0.14f)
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
                    tint = contentColor.copy(alpha = 0.75f),
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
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
                color = contentColor.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ToolCategorySection(
    category: ToolCategory,
    tools: List<ToolEntry>,
    columns: Int,
    onOpenTool: (String) -> Unit
) {
    val accentBg = when (category) {
        ToolCategory.IMAGE -> MaterialTheme.colorScheme.primaryContainer
        ToolCategory.SCANNER -> MaterialTheme.colorScheme.tertiaryContainer
        ToolCategory.PDF -> MaterialTheme.colorScheme.secondaryContainer
        ToolCategory.MORE -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val accentTint = when (category) {
        ToolCategory.IMAGE -> MaterialTheme.colorScheme.onPrimaryContainer
        ToolCategory.SCANNER -> MaterialTheme.colorScheme.onTertiaryContainer
        ToolCategory.PDF -> MaterialTheme.colorScheme.onSecondaryContainer
        ToolCategory.MORE -> MaterialTheme.colorScheme.primary
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = category.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "${tools.size} ${if (tools.size == 1) "tool" else "tools"}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        val rows = tools.chunked(columns)
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowItems.forEach { tool ->
                    ToolTileCard(
                        tool = tool,
                        badgeBg = accentBg,
                        badgeTint = accentTint,
                        onClick = { onOpenTool(tool.route) },
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat(columns - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ToolTileCard(
    tool: ToolEntry,
    badgeBg: Color,
    badgeTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .heightIn(min = 104.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("tool_card_${tool.route}"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = badgeBg
            ) {
                Icon(
                    imageVector = tool.icon,
                    contentDescription = null,
                    tint = badgeTint,
                    modifier = Modifier
                        .padding(8.dp)
                        .size(20.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = tool.title,
                    style = MaterialTheme.typography.titleSmall,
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
}
