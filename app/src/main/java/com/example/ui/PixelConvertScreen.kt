package com.example.ui

import android.Manifest
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.ConversionResult
import com.example.data.ConversionStatus
import com.example.data.PixelConvertUiState
import com.example.data.ThemeMode
import com.example.ui.components.ConversionProgressCard
import com.example.ui.components.ConversionResultCard
import com.example.ui.components.ConvertPrimaryButton
import com.example.ui.components.EmptyStudioCard
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.FormatDirectionBar
import com.example.ui.components.OutputFileNameCard
import com.example.ui.components.OutputFormatSelectorCard
import com.example.ui.components.QualitySliderCard
import com.example.ui.components.StudioPreviewCard
import com.example.viewmodel.PixelConvertViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PixelConvertScreen(
    viewModel: PixelConvertViewModel,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // Zero-permission Android Photo Picker for gallery selection
    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.onImageSelected(uri)
        }
    }

    // Zero-permission Storage Access Framework file picker (supports BMP, WEBP, PNG, JPG, etc.)
    val fileManagerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.onImageSelected(uri)
        }
    }

    // Only used on Android 8.0–9 (API 26–28) for writing to public Pictures/PixelConvert
    val legacyWritePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onPermissionResult(granted)
    }

    val launchGalleryPicker = {
        galleryPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    val launchFileManager = {
        fileManagerLauncher.launch(arrayOf("image/*"))
    }

    val triggerConversion = {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val hasPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            if (hasPermission) {
                viewModel.startConversion()
            } else {
                viewModel.onPermissionRequired()
                legacyWritePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        } else {
            viewModel.startConversion()
        }
    }

    val noViewerErrorText = stringResource(R.string.no_viewer_app_error)
    val openTitle = stringResource(R.string.open_chooser_title)
    val shareTitle = stringResource(R.string.share_chooser_title)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            PixelConvertTopBar(
                themeMode = uiState.themeMode,
                onCycleTheme = viewModel::onCycleThemeMode,
                onOpenSettings = onOpenSettings
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val isExpanded = maxWidth >= 760.dp

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter
            ) {
                val maxContentWidth = if (isExpanded) 1080.dp else 620.dp

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = maxContentWidth)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    ErrorBannerCard(
                        message = (uiState.status as? ConversionStatus.Error)?.message,
                        onDismiss = viewModel::dismissError
                    )

                    if (uiState.status is ConversionStatus.LoadingImage && uiState.selectedImage == null) {
                        LoadingImagePlaceholder()
                    } else if (uiState.selectedImage == null) {
                        EmptyStudioCard(
                            onPickFromGallery = launchGalleryPicker,
                            onBrowseFiles = launchFileManager
                        )
                    } else {
                        WorkbenchContent(
                            uiState = uiState,
                            isExpanded = isExpanded,
                            onPickFromGallery = launchGalleryPicker,
                            onBrowseFiles = launchFileManager,
                            onClearSelection = viewModel::clearSelection,
                            onFormatSelected = viewModel::onOutputFormatSelected,
                            onQualityChange = viewModel::onQualityChanged,
                            onFileNameChange = viewModel::onFileNameChanged,
                            onConvertClick = triggerConversion,
                            onOpenResult = { result ->
                                val opened = openConvertedImage(context, result, openTitle)
                                if (!opened) {
                                    scope.launch {
                                        snackbarHostState.showSnackbar(noViewerErrorText)
                                    }
                                }
                            },
                            onShareResult = { result ->
                                shareConvertedImage(context, result, shareTitle)
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PixelConvertTopBar(
    themeMode: ThemeMode,
    onCycleTheme: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val themeIcon = when (themeMode) {
        ThemeMode.SYSTEM -> Icons.Outlined.BrightnessAuto
        ThemeMode.LIGHT -> Icons.Outlined.LightMode
        ThemeMode.DARK -> Icons.Outlined.DarkMode
    }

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
                    .testTag("theme_toggle_button")
            ) {
                Icon(
                    imageVector = themeIcon,
                    contentDescription = stringResource(R.string.theme_toggle_cd),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("settings_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = stringResource(R.string.settings_cd),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    )
}

@Composable
private fun WorkbenchContent(
    uiState: PixelConvertUiState,
    isExpanded: Boolean,
    onPickFromGallery: () -> Unit,
    onBrowseFiles: () -> Unit,
    onClearSelection: () -> Unit,
    onFormatSelected: (com.example.data.OutputFormat) -> Unit,
    onQualityChange: (Int) -> Unit,
    onFileNameChange: (String) -> Unit,
    onConvertClick: () -> Unit,
    onOpenResult: (ConversionResult) -> Unit,
    onShareResult: (ConversionResult) -> Unit
) {
    val selected = uiState.selectedImage ?: return
    val isConverting = uiState.status is ConversionStatus.Converting

    val previewSection: @Composable (Modifier) -> Unit = { mod ->
        Column(
            modifier = mod,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            StudioPreviewCard(
                imageInfo = selected,
                selectedOutputFormat = uiState.selectedOutputFormat,
                onPickFromGallery = onPickFromGallery,
                onBrowseFiles = onBrowseFiles,
                onClearSelection = onClearSelection
            )
            FormatDirectionBar(
                sourceFormat = selected.detectedFormat,
                outputFormat = uiState.selectedOutputFormat
            )
        }
    }

    val controlsSection: @Composable (Modifier) -> Unit = { mod ->
        Column(
            modifier = mod,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            OutputFormatSelectorCard(
                selectedFormat = uiState.selectedOutputFormat,
                hasTransparency = selected.hasTransparency,
                onFormatSelected = onFormatSelected
            )

            QualitySliderCard(
                visible = uiState.selectedOutputFormat.supportsQuality,
                quality = uiState.quality,
                onQualityChange = onQualityChange
            )

            OutputFileNameCard(
                fileName = uiState.customFileName,
                outputFormat = uiState.selectedOutputFormat,
                dimensionsLabel = selected.dimensionsLabel,
                onFileNameChange = onFileNameChange
            )

            ConvertPrimaryButton(
                outputFormat = uiState.selectedOutputFormat,
                enabled = uiState.status !is ConversionStatus.LoadingImage,
                isConverting = isConverting,
                onClick = onConvertClick
            )

            AnimatedVisibility(
                visible = uiState.status is ConversionStatus.Converting,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                val stage = (uiState.status as? ConversionStatus.Converting)?.stage
                if (stage != null) {
                    ConversionProgressCard(stage = stage)
                }
            }

            AnimatedVisibility(
                visible = uiState.status is ConversionStatus.Success,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                val result = (uiState.status as? ConversionStatus.Success)?.result
                if (result != null) {
                    ConversionResultCard(
                        result = result,
                        onOpenImage = onOpenResult,
                        onShareImage = onShareResult,
                        onConvertAnother = onClearSelection
                    )
                }
            }
        }
    }

    if (isExpanded) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.Top
        ) {
            previewSection(Modifier.weight(1f))
            controlsSection(Modifier.weight(1f))
        }
    } else {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            previewSection(Modifier.fillMaxWidth())
            controlsSection(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun LoadingImagePlaceholder() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            CircularProgressIndicator()
            Text(
                text = "Inspecting image format and pixels…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun openConvertedImage(
    context: Context,
    result: ConversionResult,
    chooserTitle: String
): Boolean {
    return runCatching {
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(result.savedUri, result.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newRawUri(result.outputFileName, result.savedUri)
        }
        val chooser = Intent.createChooser(viewIntent, chooserTitle)
        context.startActivity(chooser)
        true
    }.getOrDefault(false)
}

private fun shareConvertedImage(
    context: Context,
    result: ConversionResult,
    chooserTitle: String
) {
    runCatching {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = result.mimeType
            putExtra(Intent.EXTRA_STREAM, result.savedUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newRawUri(result.outputFileName, result.savedUri)
        }
        context.startActivity(Intent.createChooser(shareIntent, chooserTitle))
    }
}
