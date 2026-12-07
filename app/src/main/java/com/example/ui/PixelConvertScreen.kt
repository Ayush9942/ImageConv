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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.example.ui.components.ConversionProgressCard
import com.example.ui.components.ConversionResultCard
import com.example.ui.components.ConvertPrimaryButton
import com.example.ui.components.EmptyStudioCard
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.FormatDirectionBar
import com.example.ui.components.FullScreenImageViewerDialog
import com.example.ui.components.OutputFileNameCard
import com.example.ui.components.OutputFormatSelectorCard
import com.example.ui.components.QualitySliderCard
import com.example.ui.components.QuickImageEditDialog
import com.example.ui.components.StudioPreviewCard
import com.example.ui.components.ToolScaffold
import com.example.ui.components.quickRotateImageUri
import com.example.ui.glass.GlassTone
import com.example.ui.glass.LiquidGlassCard
import com.example.ui.glass.LiquidGlassIconButton
import com.example.viewmodel.PixelConvertViewModel
import kotlinx.coroutines.launch

@Composable
fun PixelConvertScreen(
    viewModel: PixelConvertViewModel,
    onOpenSettings: () -> Unit,
    onNavigateBack: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showQuickEditor by remember { mutableStateOf(false) }
    var showFullScreenPreview by remember { mutableStateOf(false) }

    val selected = uiState.selectedImage

    BackHandler(enabled = selected != null) {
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

    val launchGalleryPicker: () -> Unit = {
        galleryPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    val launchFileManager: () -> Unit = {
        fileManagerLauncher.launch(arrayOf("image/*"))
    }

    val triggerTransferToGallery: () -> Unit = {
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

    ToolScaffold(
        title = "Format Converter",
        subtitle = stringResource(R.string.app_subtitle),
        onNavigateBack = {
            if (selected != null) {
                viewModel.clearSelection()
            } else {
                onNavigateBack()
            }
        },
        snackbarHostState = snackbarHostState,
        topBarActions = {
            LiquidGlassIconButton(
                onClick = onOpenSettings,
                backdrop = null,
                modifier = Modifier.testTag("settings_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = stringResource(R.string.settings_cd),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    ) {
        ErrorBannerCard(
            message = (uiState.status as? ConversionStatus.Error)?.message,
            onDismiss = { viewModel.dismissError() }
        )

        if (uiState.status is ConversionStatus.LoadingImage && selected == null) {
            LoadingImagePlaceholder()
        } else if (selected == null) {
            EmptyStudioCard(
                onPickFromGallery = launchGalleryPicker,
                onBrowseFiles = launchFileManager
            )
        } else {
            val isConverting = uiState.status is ConversionStatus.Converting

            StudioPreviewCard(
                imageInfo = selected,
                selectedOutputFormat = uiState.selectedOutputFormat,
                onPickFromGallery = launchGalleryPicker,
                onBrowseFiles = launchFileManager,
                onClearSelection = { viewModel.clearSelection() },
                onEditImage = { showQuickEditor = true },
                onQuickRotate = {
                    val srcUri = selected.uri
                    scope.launch {
                        val rotated = quickRotateImageUri(context, srcUri)
                        if (rotated != null) {
                            viewModel.onEditedImageApplied(rotated)
                        } else {
                            snackbarHostState.showSnackbar("Unable to rotate image.")
                        }
                    }
                },
                onFullScreenPreview = { showFullScreenPreview = true }
            )

            FormatDirectionBar(
                sourceFormat = selected.detectedFormat,
                outputFormat = uiState.selectedOutputFormat
            )

            OutputFormatSelectorCard(
                selectedFormat = uiState.selectedOutputFormat,
                hasTransparency = selected.hasTransparency,
                onFormatSelected = { format -> viewModel.onOutputFormatSelected(format) }
            )

            QualitySliderCard(
                visible = uiState.selectedOutputFormat.supportsQuality,
                quality = uiState.quality,
                onQualityChange = { quality -> viewModel.onQualityChanged(quality) }
            )

            OutputFileNameCard(
                fileName = uiState.customFileName,
                outputFormat = uiState.selectedOutputFormat,
                dimensionsLabel = selected.dimensionsLabel,
                onFileNameChange = { name -> viewModel.onFileNameChanged(name) }
            )

            ConvertPrimaryButton(
                outputFormat = uiState.selectedOutputFormat,
                enabled = uiState.status !is ConversionStatus.LoadingImage,
                isConverting = isConverting,
                onClick = { viewModel.startConversion() }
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
                        onTransferToGallery = triggerTransferToGallery,
                        onOpenImage = { item ->
                            val opened = openConvertedImage(context, item, openTitle)
                            if (!opened) {
                                scope.launch {
                                    snackbarHostState.showSnackbar(noViewerErrorText)
                                }
                            }
                        },
                        onShareImage = { item ->
                            shareConvertedImage(context, item, shareTitle)
                        },
                        onConvertAnother = { viewModel.clearSelection() }
                    )
                }
            }
        }
    }

    val activeEditUri = selected?.uri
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

    val previewBmp = selected?.previewBitmap
    if (showFullScreenPreview && previewBmp != null && !previewBmp.isRecycled) {
        FullScreenImageViewerDialog(
            bitmap = previewBmp,
            title = selected.displayName,
            subtitle = "${selected.dimensionsLabel} • Pinch to zoom",
            onDismiss = { showFullScreenPreview = false }
        )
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
