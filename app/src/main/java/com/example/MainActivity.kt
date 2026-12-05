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
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.ui.PixelConvertScreen
import com.example.ui.SettingsScreen
import com.example.ui.theme.PixelConvertTheme
import com.example.viewmodel.PixelConvertViewModel

const val ROUTE_CONVERTER = "converter"
const val ROUTE_SETTINGS = "settings"

class MainActivity : ComponentActivity() {

    private val viewModel: PixelConvertViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (savedInstanceState == null) {
            handleIncomingShareIntent(intent)
        }

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            PixelConvertTheme(themeMode = uiState.themeMode) {
                ImageConvApp(viewModel = viewModel)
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
        }
    }
}

@Composable
private fun ImageConvApp(viewModel: PixelConvertViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_CONVERTER

    val navigateToDestination: (String) -> Unit = { route ->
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
                        selected = currentRoute == ROUTE_CONVERTER,
                        onClick = { navigateToDestination(ROUTE_CONVERTER) },
                        icon = {
                            Icon(
                                imageVector = if (currentRoute == ROUTE_CONVERTER) {
                                    Icons.Rounded.AutoFixHigh
                                } else {
                                    Icons.Outlined.AutoFixHigh
                                },
                                contentDescription = stringResource(R.string.nav_converter)
                            )
                        },
                        label = { Text(stringResource(R.string.nav_converter)) },
                        modifier = Modifier.testTag("nav_rail_converter")
                    )
                    NavigationRailItem(
                        selected = currentRoute == ROUTE_SETTINGS,
                        onClick = { navigateToDestination(ROUTE_SETTINGS) },
                        icon = {
                            Icon(
                                imageVector = if (currentRoute == ROUTE_SETTINGS) {
                                    Icons.Rounded.Settings
                                } else {
                                    Icons.Outlined.Settings
                                },
                                contentDescription = stringResource(R.string.nav_settings)
                            )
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
                    onOpenSettings = { navigateToDestination(ROUTE_SETTINGS) },
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        NavigationBarItem(
                            selected = currentRoute == ROUTE_CONVERTER,
                            onClick = { navigateToDestination(ROUTE_CONVERTER) },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == ROUTE_CONVERTER) {
                                        Icons.Rounded.AutoFixHigh
                                    } else {
                                        Icons.Outlined.AutoFixHigh
                                    },
                                    contentDescription = stringResource(R.string.nav_converter)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_converter)) },
                            modifier = Modifier.testTag("nav_bar_converter")
                        )
                        NavigationBarItem(
                            selected = currentRoute == ROUTE_SETTINGS,
                            onClick = { navigateToDestination(ROUTE_SETTINGS) },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == ROUTE_SETTINGS) {
                                        Icons.Rounded.Settings
                                    } else {
                                        Icons.Outlined.Settings
                                    },
                                    contentDescription = stringResource(R.string.nav_settings)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_settings)) },
                            modifier = Modifier.testTag("nav_bar_settings")
                        )
                    }
                }
            ) { innerPadding ->
                ImageConvNavHost(
                    navController = navController,
                    viewModel = viewModel,
                    themeMode = uiState.themeMode,
                    onOpenSettings = { navigateToDestination(ROUTE_SETTINGS) },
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
    themeMode: com.example.data.ThemeMode,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    NavHost(
        navController = navController,
        startDestination = ROUTE_CONVERTER,
        modifier = modifier,
        enterTransition = {
            slideIntoContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.Start,
                animationSpec = tween(240)
            ) + fadeIn(tween(200))
        },
        exitTransition = {
            slideOutOfContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.Start,
                animationSpec = tween(240)
            ) + fadeOut(tween(180))
        },
        popEnterTransition = {
            slideIntoContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.End,
                animationSpec = tween(240)
            ) + fadeIn(tween(200))
        },
        popExitTransition = {
            slideOutOfContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.End,
                animationSpec = tween(240)
            ) + fadeOut(tween(180))
        }
    ) {
        composable(route = ROUTE_CONVERTER) {
            PixelConvertScreen(
                viewModel = viewModel,
                onOpenSettings = onOpenSettings
            )
        }
        composable(route = ROUTE_SETTINGS) {
            SettingsScreen(
                themeMode = themeMode,
                onThemeModeSelected = viewModel::onThemeModeSelected,
                onNavigateBack = { navController.navigateUp() }
            )
        }
    }
}
