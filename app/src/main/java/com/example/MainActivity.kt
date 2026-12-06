package com.example

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.ThemeMode
import com.example.ui.PdfHubScreen
import com.example.ui.PixelConvertScreen
import com.example.ui.ROUTE_PDF_HUB
import com.example.ui.ROUTE_SETTINGS
import com.example.ui.ROUTE_TOOLS
import com.example.ui.ROUTE_TOOL_BASE64
import com.example.ui.ROUTE_TOOL_COLOR_PICKER
import com.example.ui.ROUTE_TOOL_COMPARE
import com.example.ui.ROUTE_TOOL_COMPRESSOR
import com.example.ui.ROUTE_TOOL_CONTACT_SHEET
import com.example.ui.ROUTE_TOOL_CONVERTER
import com.example.ui.ROUTE_TOOL_EDITOR
import com.example.ui.ROUTE_TOOL_EXIF
import com.example.ui.ROUTE_TOOL_IMG_TO_PDF
import com.example.ui.ROUTE_TOOL_OCR
import com.example.ui.ROUTE_TOOL_PDF_ADD_PAGES
import com.example.ui.ROUTE_TOOL_PDF_COMPRESS
import com.example.ui.ROUTE_TOOL_PDF_EDITOR
import com.example.ui.ROUTE_TOOL_PDF_MERGE
import com.example.ui.ROUTE_TOOL_PDF_METADATA
import com.example.ui.ROUTE_TOOL_PDF_PAGE_NUMBERS
import com.example.ui.ROUTE_TOOL_PDF_PROTECT
import com.example.ui.ROUTE_TOOL_PDF_REMOVE_PAGES
import com.example.ui.ROUTE_TOOL_PDF_REORDER
import com.example.ui.ROUTE_TOOL_PDF_ROTATE
import com.example.ui.ROUTE_TOOL_PDF_SPLIT
import com.example.ui.ROUTE_TOOL_PDF_TO_IMG
import com.example.ui.ROUTE_TOOL_RESIZER
import com.example.ui.ROUTE_TOOL_SCANNER
import com.example.ui.ROUTE_TOOL_SVG_VIEWER
import com.example.ui.SettingsScreen
import com.example.ui.ToolsHubScreen
import com.example.ui.glass.LiquidAmbientBackground
import com.example.ui.glass.LiquidGlassFloatingNavBar
import com.example.ui.glass.LiquidGlassNavigationRail
import com.example.ui.glass.LiquidNavItem
import com.example.ui.glass.LocalLiquidBackdrop
import com.example.ui.theme.PixelConvertTheme
import com.example.ui.tools.AddPagesPdfScreen
import com.example.ui.tools.Base64ConverterScreen
import com.example.ui.tools.ColorPickerScreen
import com.example.ui.tools.ContactSheetScreen
import com.example.ui.tools.DocumentScannerScreen
import com.example.ui.tools.ExifEditorScreen
import com.example.ui.tools.ImageComparisonScreen
import com.example.ui.tools.ImageCompressorScreen
import com.example.ui.tools.ImageEditorScreen
import com.example.ui.tools.ImageResizerScreen
import com.example.ui.tools.ImageToPdfScreen
import com.example.ui.tools.MergePdfScreen
import com.example.ui.tools.OcrExtractorScreen
import com.example.ui.tools.PageNumberingPdfScreen
import com.example.ui.tools.PdfCompressorScreen
import com.example.ui.tools.PdfEditorScreen
import com.example.ui.tools.PdfMetadataScreen
import com.example.ui.tools.PdfToImageScreen
import com.example.ui.tools.ProtectPdfScreen
import com.example.ui.tools.RemovePagesPdfScreen
import com.example.ui.tools.ReorderPagesPdfScreen
import com.example.ui.tools.RotatePdfScreen
import com.example.ui.tools.SplitPdfScreen
import com.example.ui.tools.SvgViewerScreen
import com.example.update.UpdateCheckState
import com.example.viewmodel.PixelConvertViewModel
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

class MainActivity : ComponentActivity() {

    private val viewModel: PixelConvertViewModel by viewModels()
    private var openConverterFromShare by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (savedInstanceState == null) {
            handleIncomingShareIntent(intent)
        }

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            PixelConvertTheme(themeMode = uiState.themeMode) {
                ImageConvApp(
                    viewModel = viewModel,
                    openConverterTrigger = openConverterFromShare,
                    onConverterTriggerHandled = { openConverterFromShare = false }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingShareIntent(intent)
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val type = intent.type ?: return
        if (!type.startsWith("image/")) return

        val sharedUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        if (sharedUri != null) {
            viewModel.onImageSelected(sharedUri)
            openConverterFromShare = true
        }
    }
}

@Composable
private fun ImageConvApp(
    viewModel: PixelConvertViewModel,
    openConverterTrigger: Boolean,
    onConverterTriggerHandled: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val updateBannerDismissed by viewModel.updateBannerDismissed.collectAsStateWithLifecycle()
    val hasAvailableUpdate = updateState is UpdateCheckState.UpdateAvailable
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_TOOLS

    val isTopLevelTab = currentRoute == ROUTE_TOOLS ||
        currentRoute == ROUTE_PDF_HUB ||
        currentRoute == ROUTE_SETTINGS
    val isPdfSectionSelected = currentRoute == ROUTE_PDF_HUB ||
        currentRoute == ROUTE_TOOL_IMG_TO_PDF ||
        currentRoute.startsWith("tool_pdf_")
    val isImagesSectionSelected = currentRoute != ROUTE_SETTINGS && !isPdfSectionSelected

    LaunchedEffect(openConverterTrigger) {
        if (openConverterTrigger) {
            navController.navigate(ROUTE_TOOL_CONVERTER) {
                launchSingleTop = true
            }
            onConverterTriggerHandled()
        }
    }

    val navigateToTopTab: (String) -> Unit = { route ->
        if (route != currentRoute) {
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    // Single static root backdrop captured ONCE and cached in GPU memory (0ms cost on tab switch or tool open)
    val ambientBackdrop = rememberLayerBackdrop()

    val imagesLabel = stringResource(R.string.nav_images)
    val pdfLabel = stringResource(R.string.nav_pdf)
    val settingsLabel = stringResource(R.string.nav_settings)

    Box(modifier = Modifier.fillMaxSize()) {
        // Painted ONCE at root — never re-allocated or re-recorded during navigation
        LiquidAmbientBackground(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(ambientBackdrop)
        )

        CompositionLocalProvider(LocalLiquidBackdrop provides ambientBackdrop) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavigationRail = maxWidth >= 760.dp

                if (useNavigationRail) {
                    val railItems = listOf(
                        LiquidNavItem(
                            label = imagesLabel,
                            selectedIcon = Icons.Rounded.Image,
                            unselectedIcon = Icons.Outlined.Image,
                            selected = isImagesSectionSelected,
                            showBadge = false,
                            testTag = "nav_rail_tools",
                            onClick = { navigateToTopTab(ROUTE_TOOLS) }
                        ),
                        LiquidNavItem(
                            label = pdfLabel,
                            selectedIcon = Icons.Rounded.PictureAsPdf,
                            unselectedIcon = Icons.Outlined.PictureAsPdf,
                            selected = isPdfSectionSelected,
                            showBadge = false,
                            testTag = "nav_rail_pdf",
                            onClick = { navigateToTopTab(ROUTE_PDF_HUB) }
                        ),
                        LiquidNavItem(
                            label = settingsLabel,
                            selectedIcon = Icons.Rounded.Settings,
                            unselectedIcon = Icons.Outlined.Settings,
                            selected = currentRoute == ROUTE_SETTINGS,
                            showBadge = hasAvailableUpdate,
                            testTag = "nav_rail_settings",
                            onClick = { navigateToTopTab(ROUTE_SETTINGS) }
                        )
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                    ) {
                        LiquidGlassNavigationRail(
                            items = railItems,
                            backdrop = ambientBackdrop
                        )

                        ImageConvNavHost(
                            navController = navController,
                            viewModel = viewModel,
                            themeMode = uiState.themeMode,
                            updateState = updateState,
                            updateBannerDismissed = updateBannerDismissed,
                            onOpenSettings = { navigateToTopTab(ROUTE_SETTINGS) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    val barItems = listOf(
                        LiquidNavItem(
                            label = imagesLabel,
                            selectedIcon = Icons.Rounded.Image,
                            unselectedIcon = Icons.Outlined.Image,
                            selected = isImagesSectionSelected,
                            showBadge = false,
                            testTag = "nav_bar_tools",
                            onClick = { navigateToTopTab(ROUTE_TOOLS) }
                        ),
                        LiquidNavItem(
                            label = pdfLabel,
                            selectedIcon = Icons.Rounded.PictureAsPdf,
                            unselectedIcon = Icons.Outlined.PictureAsPdf,
                            selected = isPdfSectionSelected,
                            showBadge = false,
                            testTag = "nav_bar_pdf",
                            onClick = { navigateToTopTab(ROUTE_PDF_HUB) }
                        ),
                        LiquidNavItem(
                            label = settingsLabel,
                            selectedIcon = Icons.Rounded.Settings,
                            unselectedIcon = Icons.Outlined.Settings,
                            selected = currentRoute == ROUTE_SETTINGS,
                            showBadge = hasAvailableUpdate,
                            testTag = "nav_bar_settings",
                            onClick = { navigateToTopTab(ROUTE_SETTINGS) }
                        )
                    )

                    Box(modifier = Modifier.fillMaxSize()) {
                        ImageConvNavHost(
                            navController = navController,
                            viewModel = viewModel,
                            themeMode = uiState.themeMode,
                            updateState = updateState,
                            updateBannerDismissed = updateBannerDismissed,
                            onOpenSettings = { navigateToTopTab(ROUTE_SETTINGS) },
                            modifier = Modifier.fillMaxSize()
                        )

                        // Floating Liquid Glass Bottom Navigation Capsule (Images • PDF • Settings)
                        AnimatedVisibility(
                            visible = isTopLevelTab,
                            enter = fadeIn(tween(90)),
                            exit = fadeOut(tween(80)),
                            modifier = Modifier.align(Alignment.BottomCenter)
                        ) {
                            LiquidGlassFloatingNavBar(
                                items = barItems,
                                backdrop = ambientBackdrop
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun isTopLevelRoute(route: String?): Boolean {
    return route == ROUTE_TOOLS || route == ROUTE_PDF_HUB || route == ROUTE_SETTINGS
}

@Composable
private fun ImageConvNavHost(
    navController: NavHostController,
    viewModel: PixelConvertViewModel,
    themeMode: ThemeMode,
    updateState: UpdateCheckState,
    updateBannerDismissed: Boolean,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val goBack: () -> Unit = { navController.navigateUp() }

    NavHost(
        navController = navController,
        startDestination = ROUTE_TOOLS,
        modifier = modifier,
        enterTransition = {
            if (isTopLevelRoute(initialState.destination.route) && isTopLevelRoute(targetState.destination.route)) {
                EnterTransition.None
            } else {
                fadeIn(tween(110))
            }
        },
        exitTransition = {
            if (isTopLevelRoute(initialState.destination.route) && isTopLevelRoute(targetState.destination.route)) {
                ExitTransition.None
            } else {
                fadeOut(tween(90))
            }
        },
        popEnterTransition = {
            if (isTopLevelRoute(initialState.destination.route) && isTopLevelRoute(targetState.destination.route)) {
                EnterTransition.None
            } else {
                fadeIn(tween(100))
            }
        },
        popExitTransition = {
            if (isTopLevelRoute(initialState.destination.route) && isTopLevelRoute(targetState.destination.route)) {
                ExitTransition.None
            } else {
                fadeOut(tween(85))
            }
        }
    ) {
        // Main Navigation Tabs (Images • PDF • Settings)
        composable(route = ROUTE_TOOLS) {
            ToolsHubScreen(
                themeMode = themeMode,
                onCycleTheme = viewModel::onCycleThemeMode,
                onOpenTool = { route ->
                    navController.navigate(route) {
                        launchSingleTop = true
                    }
                },
                updateState = updateState,
                updateBannerDismissed = updateBannerDismissed,
                onDismissUpdateBanner = viewModel::dismissUpdateBanner
            )
        }
        composable(route = ROUTE_PDF_HUB) {
            PdfHubScreen(
                themeMode = themeMode,
                onCycleTheme = viewModel::onCycleThemeMode,
                onOpenTool = { route ->
                    navController.navigate(route) {
                        launchSingleTop = true
                    }
                }
            )
        }
        composable(route = ROUTE_SETTINGS) {
            SettingsScreen(
                themeMode = themeMode,
                onThemeModeSelected = viewModel::onThemeModeSelected,
                onNavigateBack = goBack,
                updateState = updateState,
                onCheckForUpdates = { viewModel.checkForUpdates(manual = true) },
                showBackButton = false
            )
        }

        // Image Tools (5)
        composable(route = ROUTE_TOOL_CONVERTER) {
            PixelConvertScreen(
                viewModel = viewModel,
                onOpenSettings = onOpenSettings,
                onNavigateBack = goBack
            )
        }
        composable(route = ROUTE_TOOL_COMPRESSOR) { ImageCompressorScreen(onNavigateBack = goBack) }
        composable(route = ROUTE_TOOL_RESIZER) { ImageResizerScreen(onNavigateBack = goBack) }
        composable(route = ROUTE_TOOL_EDITOR) { ImageEditorScreen(onNavigateBack = goBack) }
        composable(route = ROUTE_TOOL_EXIF) { ExifEditorScreen(onNavigateBack = goBack) }

        // Document Scanner (1)
        composable(route = ROUTE_TOOL_SCANNER) { DocumentScannerScreen(onNavigateBack = goBack) }

        // PDF Tools (13)
        composable(route = ROUTE_TOOL_IMG_TO_PDF) { ImageToPdfScreen(onNavigateBack = goBack) }
        composable(route = ROUTE_TOOL_PDF_TO_IMG) { PdfToImageScreen(onNavigateBack = goBack) }
        composable(route = ROUTE_TOOL_PDF_COMPRESS) { PdfCompressorScreen(onNavigateBack = goBack) }
        composable(route = ROUTE_TOOL_PDF_MERGE) { MergePdfScreen(onNavigateBack = goBack) }
        composable(route = ROUTE_TOOL_PDF_SPLIT) { SplitPdfScreen(onNavigateBack = goBack) }
        composable(route = ROUTE_TOOL_PDF_ADD_PAGES) { AddPagesPdfScreen(onNavigateBack = goBack) }
        composable(route = ROUTE_TOOL_PDF_REMOVE_PAGES) { RemovePagesPdfScreen(onNavigateBack = goBack) }
        composable(route = ROUTE_TOOL_PDF_REORDER) { ReorderPagesPdfScreen(onNavigateBack = goBack) }
        composable(route = ROUTE_TOOL_PDF_ROTATE) { RotatePdfScreen(onNavigateBack = goBack) }
        composable(route = ROUTE_TOOL_PDF_EDITOR) { PdfEditorScreen(onNavigateBack = goBack) }
        composable(route = ROUTE_TOOL_PDF_METADATA) { PdfMetadataScreen(onNavigateBack = goBack) }
        composable(route = ROUTE_TOOL_PDF_PAGE_NUMBERS) { PageNumberingPdfScreen(onNavigateBack = goBack) }
        composable(route = ROUTE_TOOL_PDF_PROTECT) { ProtectPdfScreen(onNavigateBack = goBack) }

        // More Utilities (6)
        composable(route = ROUTE_TOOL_OCR) { OcrExtractorScreen(onNavigateBack = goBack) }
        composable(route = ROUTE_TOOL_BASE64) { Base64ConverterScreen(onNavigateBack = goBack) }
        composable(route = ROUTE_TOOL_COLOR_PICKER) { ColorPickerScreen(onNavigateBack = goBack) }
        composable(route = ROUTE_TOOL_COMPARE) { ImageComparisonScreen(onNavigateBack = goBack) }
        composable(route = ROUTE_TOOL_CONTACT_SHEET) { ContactSheetScreen(onNavigateBack = goBack) }
        composable(route = ROUTE_TOOL_SVG_VIEWER) { SvgViewerScreen(onNavigateBack = goBack) }
    }
}
