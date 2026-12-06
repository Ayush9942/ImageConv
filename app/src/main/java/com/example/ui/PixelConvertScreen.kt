package com.example.ui

import android.Manifest
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.ConversionResult
import com.example.data.ConversionStatus
import com.example.data.OutputFormat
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
import com.example.ui.components.QuickImageEditDialog
import com.example.ui.components.StudioPreviewCard
import com.example.ui.components.quickRotateImageUri
import com.example.ui.glass.GlassTone
import com.example.ui.glass.LiquidAmbientBackground
import com.example.ui.glass.LiquidGlassCard
import com.example.ui.glass.LiquidGlassIconButton
import com.example.ui.glass.LiquidGlassTopBar
import com.example.viewmodel.PixelConvertViewModel
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.launch

@Composable
fun PixelConvertScreen(
    viewModel: PixelConvertViewModel,
    onOpenSettings: () -> Unit,
    onNavigateBack: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showQuickEditor by remember { mutableStateOf(false) }

    BackHandler(enabled = uiState.selectedImage != null) {
        viewModel.clearSelection()
    }

    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.onImageSelected(uri)
        }
    }

    val fileManagerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.onImageSelected(uri)
        }
    }

    val legacyWritePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onGalleryPermissionResult(granted)
    }

    val launchGalleryPicker = {
        galleryPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    val launchFileManager = {
        fileManagerLauncher.launch(arrayOf("image/*"))
    }

    val triggerTransferToGallery = {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val hasPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            if (hasPermission) {
                viewModel.transferToGallery()
            } else {
                viewModel.onGalleryPermissionRequired()
                legacyWritePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        } else {
            viewModel.transferToGallery()
        }
    }

    val noViewerErrorText = stringResource(R.string.no_viewer_app_error)
    val openTitle = stringResource(R.string.open_chooser_title)
    val shareTitle = stringResource(R.string.share_chooser_title)

    val themeIcon = when (uiState.themeMode) {
        ThemeMode.SYSTEM -> Icons.Outlined.BrightnessAuto
        ThemeMode.LIGHT -> Icons.Outlined.LightMode
        ThemeMode.DARK -> Icons.Outlined.DarkMode
    }

    val scrollBackdrop = rememberLayerBackdrop()

    Box(modifier = modifier.fillMaxSize()) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(scrollBackdrop)
        ) {
            LiquidAmbientBackground(modifier = Modifier.fillMaxSize())
            val isExpanded = maxWidth >= 720.dp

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
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(start = 16.dp, end = 16.dp, top = 84.dp, bottom = 28.dp),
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
                            onEditImage = { showQuickEditor = true },
                            onQuickRotate = {
                                val srcUri = uiState.selectedImage?.uri ?: return@WorkbenchContent
                                scope.launch {
                                    val rotated = quickRotateImageUri(context, srcUri)
                                    if (rotated != null) {
                                        viewModel.onEditedImageApplied(rotated)
                                    } else {
                                        snackbarHostState.showSnackbar("Unable to rotate image.")
                                    }
                                }
                            },
                            onFormatSelected = viewModel::onOutputFormatSelected,
                            onQualityChange = viewModel::onQualityChanged,
                            onFileNameChange = viewModel::onFileNameChanged,
                            onConvertClick = viewModel::startConversion,
                            onTransferToGallery = triggerTransferToGallery,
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

                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }

        val activeEditUri = uiState.selectedImage?.uri
        if (showQuickEditor && activeEditUri != null) {
            QuickImageEditDialog(
                sourceUri = activeEditUri,
                title = "Edit & Crop Before Converting",
                onDismiss = { showQuickEditor = false },
                onApplied = { editedUri ->
                    showQuickEditor = false
                    viewModel.onEditedImageApplied(editedUri)
                }
            )
        }

        LiquidGlassTopBar(
            title = if (uiState.selectedImage != null) stringResource(R.string.app_subtitle) else stringResource(R.string.app_name),
            subtitle = stringResource(R.string.app_subtitle),
            backdrop = scrollBackdrop,
            navigationIcon = {
                LiquidGlassIconButton(
                    onClick = {
                        if (uiState.selectedImage != null) {
                            viewModel.clearSelection()
                        } else {
                            onNavigateBack()
                        }
                    },
                    backdrop = scrollBackdrop,
                    modifier = Modifier.testTag("converter_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.navigate_back_cd),
                        modifier = Modifier.size(20.dp)
                    )
                }
            },
            actions = {
                LiquidGlassIconButton(
                    onClick = viewModel::onCycleThemeMode,
                    backdrop = scrollBackdrop,
                    modifier = Modifier.testTag("theme_toggle_button")
                ) {
                    Icon(
                        imageVector = themeIcon,
                        contentDescription = stringResource(R.string.theme_toggle_cd),
                        modifier = Modifier.size(20.dp)
                    )
                }
                LiquidGlassIconButton(
                    onClick = onOpenSettings,
                    backdrop = scrollBackdrop,
                    modifier = Modifier.testTag("settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = stringResource(R.string.settings_cd),
                        modifier = Modifier.size(20.dp)
                    )
                }
            },
            modifier = Modifier.align(Alignment.TopCenter)
        )

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        )
    }
}

@Composable
private fun WorkbenchContent(
    uiState: PixelConvertUiState,
    isExpanded: Boolean,
    onPickFromGallery: () -> Unit,
    onBrowseFiles: () -> Unit,
    onClearSelection: () -> Unit,
    onEditImage: () -> Unit,
    onQuickRotate: () -> Unit,
    onFormatSelected: (OutputFormat) -> Unit,
    onQualityChange: (Int) -> Unit,
    onFileNameChange: (String) -> Unit,
    onConvertClick: () -> Unit,
    onTransferToGallery: () -> Unit,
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
                onClearSelection = onClearSelection,
                onEditImage = onEditImage,
                onQuickRotate = onQuickRotate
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
                        onTransferToGallery = onTransferToGallery,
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
    LiquidGlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 26.dp,
        tone = GlassTone.Neutral,
        contentPadding = PaddingValues(vertical = 48.dp, horizontal = 20.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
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
        val uri = result.activeUri
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, result.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newRawUri(result.outputFileName, uri)
        }
        context.startActivity(Intent.createChooser(viewIntent, chooserTitle))
        true
    }.getOrDefault(false)
}

private fun shareConvertedImage(
    context: Context,
    result: ConversionResult,
    chooserTitle: String
) {
    runCatching {
        val uri = result.activeUri
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = result.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newRawUri(result.outputFileName, uri)
        }
        context.startActivity(Intent.createChooser(shareIntent, chooserTitle))
    }
}
