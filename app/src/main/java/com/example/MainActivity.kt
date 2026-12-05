package com.example

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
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
import com.example.tools.pdf.PdfToolkitEngine
import com.example.ui.PixelConvertScreen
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

class MainActivity : ComponentActivity() {

    private val viewModel: PixelConvertViewModel by viewModels()
    private var openConverterFromShare by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        PdfToolkitEngine.ensureInit(this)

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

    val isTopLevelTab = currentRoute == ROUTE_TOOLS || currentRoute == ROUTE_SETTINGS
    val isToolsSectionSelected = currentRoute != ROUTE_SETTINGS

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

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 760.dp

        if (useNavigationRail) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                NavigationRail(
                    modifier = Modifier.fillMaxHeight(),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Spacer(modifier = Modifier.weight(1f))
                    NavigationRailItem(
                        selected = isToolsSectionSelected,
                        onClick = { navigateToTopTab(ROUTE_TOOLS) },
                        icon = {
                            Icon(
                                imageVector = if (isToolsSectionSelected) Icons.Rounded.GridView else Icons.Outlined.GridView,
                                contentDescription = stringResource(R.string.nav_tools)
                            )
                        },
                        label = { Text(stringResource(R.string.nav_tools)) },
                        modifier = Modifier.testTag("nav_rail_tools")
                    )
                    NavigationRailItem(
                        selected = currentRoute == ROUTE_SETTINGS,
                        onClick = { navigateToTopTab(ROUTE_SETTINGS) },
                        icon = {
                            BadgedBox(
                                badge = { if (hasAvailableUpdate) Badge() }
                            ) {
                                Icon(
                                    imageVector = if (currentRoute == ROUTE_SETTINGS) Icons.Rounded.Settings else Icons.Outlined.Settings,
                                    contentDescription = stringResource(R.string.nav_settings)
                                )
                            }
                        },
                        label = { Text(stringResource(R.string.nav_settings)) },
                        modifier = Modifier.testTag("nav_rail_settings")
                    )
                    Spacer(modifier = Modifier.weight(1f))
                }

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
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    if (isTopLevelTab) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            NavigationBarItem(
                                selected = isToolsSectionSelected,
                                onClick = { navigateToTopTab(ROUTE_TOOLS) },
                                icon = {
                                    Icon(
                                        imageVector = if (isToolsSectionSelected) Icons.Rounded.GridView else Icons.Outlined.GridView,
                                        contentDescription = stringResource(R.string.nav_tools)
                                    )
                                },
                                label = { Text(stringResource(R.string.nav_tools)) },
                                modifier = Modifier.testTag("nav_bar_tools")
                            )
                            NavigationBarItem(
                                selected = currentRoute == ROUTE_SETTINGS,
                                onClick = { navigateToTopTab(ROUTE_SETTINGS) },
                                icon = {
                                    BadgedBox(
                                        badge = { if (hasAvailableUpdate) Badge() }
                                    ) {
                                        Icon(
                                            imageVector = if (currentRoute == ROUTE_SETTINGS) Icons.Rounded.Settings else Icons.Outlined.Settings,
                                            contentDescription = stringResource(R.string.nav_settings)
                                        )
                                    }
                                },
                                label = { Text(stringResource(R.string.nav_settings)) },
                                modifier = Modifier.testTag("nav_bar_settings")
                            )
                        }
                    }
                }
            ) { innerPadding ->
                ImageConvNavHost(
                    navController = navController,
                    viewModel = viewModel,
                    themeMode = uiState.themeMode,
                    updateState = updateState,
                    updateBannerDismissed = updateBannerDismissed,
                    onOpenSettings = { navigateToTopTab(ROUTE_SETTINGS) },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                )
            }
        }
    }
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
            slideIntoContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.Start,
                animationSpec = tween(220)
            ) + fadeIn(tween(180))
        },
        exitTransition = {
            slideOutOfContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.Start,
                animationSpec = tween(220)
            ) + fadeOut(tween(160))
        },
        popEnterTransition = {
            slideIntoContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.End,
                animationSpec = tween(220)
            ) + fadeIn(tween(180))
        },
        popExitTransition = {
            slideOutOfContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.End,
                animationSpec = tween(220)
            ) + fadeOut(tween(160))
        }
    ) {
        // Main Navigation Tabs (Strictly 2: Tools + Settings)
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
