package com.example

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.ThemeMode
import com.example.logging.AppLogger
import com.example.ui.DeveloperLogsScreen
import com.example.ui.PdfHubScreen
import com.example.ui.PixelConvertScreen
import com.example.ui.ROUTE_DEVELOPER_LOGS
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
import com.example.ui.UtilitiesHubScreen
import com.example.ui.glass.LiquidAmbientBackground
import com.example.ui.glass.LiquidGlassFloatingNavBar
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
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: PixelConvertViewModel by viewModels()
    private var openConverterFromShare by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppLogger.init(applicationContext)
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
            AppLogger.i("Navigation", "Received external ACTION_SEND image intent (mime=$type)")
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
    val isMainHub = currentRoute == ROUTE_TOOLS

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 3 })
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(openConverterTrigger) {
        if (openConverterTrigger) {
            navController.navigate(ROUTE_TOOL_CONVERTER) {
                launchSingleTop = true
            }
            onConverterTriggerHandled()
        }
    }

    val openSettings: () -> Unit = {
        navController.navigate(ROUTE_SETTINGS) {
            launchSingleTop = true
        }
    }

    val selectHubPage: (Int) -> Unit = { targetPage ->
        coroutineScope.launch {
            pagerState.animateScrollToPage(targetPage)
        }
    }

    // Single static root backdrop captured ONCE and cached in GPU memory (0ms cost on tab swipe or tool open)
    val ambientBackdrop = rememberLayerBackdrop()

    val imagesLabel = stringResource(R.string.nav_images)
    val pdfLabel = stringResource(R.string.nav_pdf)
    val utilitiesLabel = stringResource(R.string.nav_utilities)

    val pageProgress = (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceIn(0f, 2f)

    val barItems = listOf(
        LiquidNavItem(
            label = imagesLabel,
            selectedIcon = Icons.Rounded.Image,
            unselectedIcon = Icons.Outlined.Image,
            selected = pagerState.currentPage == 0,
            showBadge = false,
            testTag = "nav_bar_tools",
            onClick = { selectHubPage(0) }
        ),
        LiquidNavItem(
            label = pdfLabel,
            selectedIcon = Icons.Rounded.PictureAsPdf,
            unselectedIcon = Icons.Outlined.PictureAsPdf,
            selected = pagerState.currentPage == 1,
            showBadge = false,
            testTag = "nav_bar_pdf",
            onClick = { selectHubPage(1) }
        ),
        LiquidNavItem(
            label = utilitiesLabel,
            selectedIcon = Icons.Rounded.Widgets,
            unselectedIcon = Icons.Outlined.Widgets,
            selected = pagerState.currentPage == 2,
            showBadge = false,
            testTag = "nav_bar_utilities",
            onClick = { selectHubPage(2) }
        )
    )

    Box(modifier = Modifier.fillMaxSize()) {
        // Painted ONCE at root — never re-allocated or re-recorded during navigation or swiping
        LiquidAmbientBackground(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(ambientBackdrop)
        )

        CompositionLocalProvider(LocalLiquidBackdrop provides ambientBackdrop) {
            Box(modifier = Modifier.fillMaxSize()) {
                ImageConvNavHost(
                    navController = navController,
                    pagerState = pagerState,
                    viewModel = viewModel,
                    themeMode = uiState.themeMode,
                    updateState = updateState,
                    updateBannerDismissed = updateBannerDismissed,
                    hasAvailableUpdate = hasAvailableUpdate,
                    onOpenSettings = openSettings,
                    modifier = Modifier.fillMaxSize()
                )

                // Always centered at bottom on both phones AND tablets (Images • PDF • Utilities)
                AnimatedVisibility(
                    visible = isMainHub,
                    enter = fadeIn(tween(90)),
                    exit = fadeOut(tween(80)),
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    LiquidGlassFloatingNavBar(
                        items = barItems,
                        backdrop = ambientBackdrop,
                        pageProgress = pageProgress
                    )
                }
            }
        }
    }
}

@Composable
private fun ImageConvNavHost(
    navController: NavHostController,
    pagerState: PagerState,
    viewModel: PixelConvertViewModel,
    themeMode: ThemeMode,
    updateState: UpdateCheckState,
    updateBannerDismissed: Boolean,
    hasAvailableUpdate: Boolean,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val goBack: () -> Unit = { navController.navigateUp() }
    val pagerScope = rememberCoroutineScope()
    val openTool: (String) -> Unit = { route ->
        AppLogger.d("Navigation", "Opened tool route: $route")
        navController.navigate(route) {
            launchSingleTop = true
        }
    }

    NavHost(
        navController = navController,
        startDestination = ROUTE_TOOLS,
        modifier = modifier,
        enterTransition = { fadeIn(tween(110)) },
        exitTransition = { fadeOut(tween(90)) },
        popEnterTransition = { fadeIn(tween(100)) },
        popExitTransition = { fadeOut(tween(85)) }
    ) {
        // Swipeable 3-Section Main Hub (Images ↔ PDF ↔ Utilities)
        composable(route = ROUTE_TOOLS) {
            BackHandler(enabled = pagerState.currentPage != 0) {
                pagerScope.launch {
                    pagerState.animateScrollToPage(0)
                }
            }

            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 2,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                when (page) {
                    0 -> ToolsHubScreen(
                        onOpenTool = openTool,
                        onOpenSettings = onOpenSettings,
                        hasAvailableUpdate = hasAvailableUpdate,
                        updateState = updateState,
                        updateBannerDismissed = updateBannerDismissed,
                        onDismissUpdateBanner = viewModel::dismissUpdateBanner
                    )

                    1 -> PdfHubScreen(
                        onOpenTool = openTool,
                        onOpenSettings = onOpenSettings,
                        hasAvailableUpdate = hasAvailableUpdate
                    )

                    else -> UtilitiesHubScreen(
                        onOpenTool = openTool,
                        onOpenSettings = onOpenSettings,
                        hasAvailableUpdate = hasAvailableUpdate
                    )
                }
            }
        }

        // Settings Screen (opened from top-right gear button on any hub or tool)
        composable(route = ROUTE_SETTINGS) {
            SettingsScreen(
                themeMode = themeMode,
                onThemeModeSelected = viewModel::onThemeModeSelected,
                onNavigateBack = goBack,
                onOpenDeveloperLogs = {
                    navController.navigate(ROUTE_DEVELOPER_LOGS) {
                        launchSingleTop = true
                    }
                },
                updateState = updateState,
                onCheckForUpdates = { viewModel.checkForUpdates(manual = true) },
                showBackButton = true
            )
        }

        // Built-in Developer Logs & Crash Reports (exclusively accessible from Settings)
        composable(route = ROUTE_DEVELOPER_LOGS) {
            DeveloperLogsScreen(onNavigateBack = goBack)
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
