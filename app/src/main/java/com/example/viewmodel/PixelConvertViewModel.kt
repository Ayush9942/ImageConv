package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.converter.ImageConversionException
import com.example.converter.ImageConverter
import com.example.data.ConversionRequest
import com.example.data.ConversionStage
import com.example.data.ConversionStatus
import com.example.data.OutputFormat
import com.example.data.PixelConvertUiState
import com.example.data.ThemeMode
import com.example.logging.AppLogger
import com.example.update.AppUpdateChecker
import com.example.update.UpdateCheckState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class PixelConvertViewModel(application: Application) : AndroidViewModel(application) {

    private val converter = ImageConverter(application.applicationContext)

    private val _uiState = MutableStateFlow(PixelConvertUiState())
    val uiState: StateFlow<PixelConvertUiState> = _uiState.asStateFlow()

    private val _updateState = MutableStateFlow<UpdateCheckState>(UpdateCheckState.Idle)
    val updateState: StateFlow<UpdateCheckState> = _updateState.asStateFlow()

    private val _updateBannerDismissed = MutableStateFlow(false)
    val updateBannerDismissed: StateFlow<Boolean> = _updateBannerDismissed.asStateFlow()

    private var activeJob: Job? = null
    private var updateCheckJob: Job? = null

    init {
        checkForUpdates(manual = false)
    }

    fun checkForUpdates(manual: Boolean) {
        updateCheckJob?.cancel()
        updateCheckJob = viewModelScope.launch(Dispatchers.IO) {
            if (manual) {
                _updateState.value = UpdateCheckState.Checking
            }
            val currentVersion = AppUpdateChecker.resolveInstalledVersionName(getApplication())
            val result = AppUpdateChecker.checkForUpdate(currentVersion)
            if (!manual && result is UpdateCheckState.Error) {
                // Fail silently on automatic startup check when device is offline
                _updateState.value = UpdateCheckState.Idle
            } else {
                _updateState.value = result
                if (result is UpdateCheckState.UpdateAvailable) {
                    _updateBannerDismissed.value = false
                }
            }
        }
    }

    fun dismissUpdateBanner() {
        _updateBannerDismissed.value = true
    }

    fun onImageSelected(uri: Uri) {
        activeJob?.cancel()
        activeJob = viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(
                    status = ConversionStatus.LoadingImage,
                    pendingGalleryPermissionRetry = false
                )
            }
            try {
                val info = converter.inspectImage(uri)
                val suggestedFormat = info.detectedFormat.suggestedTargetFormat()

                _uiState.update { current ->
                    current.copy(
                        selectedImage = info,
                        selectedOutputFormat = suggestedFormat,
                        customFileName = info.baseName,
                        status = ConversionStatus.Idle
                    )
                }
            } catch (e: ImageConversionException) {
                _uiState.update {
                    it.copy(
                        status = ConversionStatus.Error(
                            e.message ?: "Unable to load the selected image."
                        )
                    )
                }
            } catch (e: Exception) {
                AppLogger.e("FormatConverter", "Unexpected error while loading selected image", e)
                _uiState.update {
                    it.copy(
                        status = ConversionStatus.Error(
                            "Could not read the selected file. Please select a valid image."
                        )
                    )
                }
            }
        }
    }

    /**
     * Replaces the active image with an inline edited/cropped copy while preserving
     * the user's chosen output format, quality, and custom output filename.
     */
    fun onEditedImageApplied(editedUri: Uri) {
        activeJob?.cancel()
        val preservedFormat = _uiState.value.selectedOutputFormat
        val preservedQuality = _uiState.value.quality
        val preservedName = _uiState.value.customFileName
        val preservedDisplayName = _uiState.value.selectedImage?.displayName

        activeJob = viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(
                    status = ConversionStatus.LoadingImage,
                    pendingGalleryPermissionRetry = false
                )
            }
            try {
                val info = converter.inspectImage(editedUri)
                val updatedInfo = if (!preservedDisplayName.isNullOrBlank()) {
                    info.copy(displayName = preservedDisplayName)
                } else {
                    info
                }
                _uiState.update { current ->
                    current.copy(
                        selectedImage = updatedInfo,
                        selectedOutputFormat = preservedFormat,
                        quality = preservedQuality,
                        customFileName = preservedName.ifBlank { info.baseName },
                        status = ConversionStatus.Idle
                    )
                }
            } catch (e: Exception) {
                AppLogger.e("FormatConverter", "Failed to apply inline edited image", e)
                _uiState.update {
                    it.copy(
                        status = ConversionStatus.Error(
                            e.message ?: "Unable to apply edited image."
                        )
                    )
                }
            }
        }
    }

    fun onOutputFormatSelected(format: OutputFormat) {
        _uiState.update { current ->
            val nextStatus = if (current.status is ConversionStatus.Success || current.status is ConversionStatus.Error) {
                ConversionStatus.Idle
            } else {
                current.status
            }
            current.copy(
                selectedOutputFormat = format,
                status = nextStatus
            )
        }
    }

    fun onQualityChanged(quality: Int) {
        _uiState.update { current ->
            val nextStatus = if (current.status is ConversionStatus.Success) {
                ConversionStatus.Idle
            } else {
                current.status
            }
            current.copy(
                quality = quality.coerceIn(0, 100),
                status = nextStatus
            )
        }
    }

    fun onFileNameChanged(name: String) {
        _uiState.update { current ->
            val nextStatus = if (current.status is ConversionStatus.Success) {
                ConversionStatus.Idle
            } else {
                current.status
            }
            current.copy(
                customFileName = name,
                status = nextStatus
            )
        }
    }

    fun onCycleThemeMode() {
        _uiState.update { current ->
            val next = when (current.themeMode) {
                ThemeMode.SYSTEM -> ThemeMode.LIGHT
                ThemeMode.LIGHT -> ThemeMode.DARK
                ThemeMode.DARK -> ThemeMode.SYSTEM
            }
            current.copy(themeMode = next)
        }
    }

    fun onThemeModeSelected(mode: ThemeMode) {
        _uiState.update { it.copy(themeMode = mode) }
    }

    fun onGalleryPermissionRequired() {
        _uiState.update { it.copy(pendingGalleryPermissionRetry = true) }
    }

    fun onGalleryPermissionResult(granted: Boolean) {
        val shouldRetry = _uiState.value.pendingGalleryPermissionRetry
        _uiState.update { it.copy(pendingGalleryPermissionRetry = false) }
        if (granted && shouldRetry) {
            transferToGallery()
        } else if (!granted) {
            AppLogger.w("FormatConverter", "Legacy storage permission denied when transferring to Gallery")
            _uiState.update {
                it.copy(
                    status = ConversionStatus.Error(
                        "Storage permission is required on Android 8–9 to transfer photos to Gallery."
                    )
                )
            }
        }
    }

    fun startConversion() {
        val snapshot = _uiState.value
        val selected = snapshot.selectedImage ?: return
        if (snapshot.status is ConversionStatus.Converting) return

        activeJob?.cancel()
        activeJob = viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(status = ConversionStatus.Converting(ConversionStage.READING))
            }
            try {
                val request = ConversionRequest(
                    sourceUri = selected.uri,
                    cachedSourcePath = selected.cachedSourcePath,
                    outputFormat = snapshot.selectedOutputFormat,
                    quality = snapshot.quality,
                    customFileName = snapshot.customFileName.ifBlank { selected.baseName },
                    sourceSizeBytes = selected.sizeBytes
                )
                val result = converter.convertToTempOutput(request) { stage ->
                    _uiState.update { current ->
                        current.copy(status = ConversionStatus.Converting(stage))
                    }
                }
                _uiState.update {
                    it.copy(status = ConversionStatus.Success(result))
                }
            } catch (e: ImageConversionException) {
                _uiState.update {
                    it.copy(
                        status = ConversionStatus.Error(
                            e.message ?: "Image conversion failed."
                        )
                    )
                }
            } catch (e: Exception) {
                AppLogger.e("FormatConverter", "Unexpected error during image conversion", e)
                _uiState.update {
                    it.copy(
                        status = ConversionStatus.Error(
                            "Unexpected conversion error. Please try again."
                        )
                    )
                }
            }
        }
    }

    fun transferToGallery() {
        val currentSuccess = _uiState.value.status as? ConversionStatus.Success ?: return
        val result = currentSuccess.result
        if (result.savedToGallery || result.isSavingToGallery) return

        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(status = ConversionStatus.Success(result.copy(isSavingToGallery = true)))
            }
            try {
                val galleryUri = converter.transferResultToGallery(result)
                _uiState.update {
                    it.copy(
                        status = ConversionStatus.Success(
                            result.copy(
                                galleryUri = galleryUri,
                                savedToGallery = true,
                                isSavingToGallery = false
                            )
                        )
                    )
                }
            } catch (e: ImageConversionException) {
                _uiState.update {
                    it.copy(
                        status = ConversionStatus.Error(
                            e.message ?: "Unable to transfer image to Gallery."
                        )
                    )
                }
            } catch (e: Exception) {
                AppLogger.e("FormatConverter", "Unexpected error while transferring image to Gallery", e)
                _uiState.update {
                    it.copy(
                        status = ConversionStatus.Error(
                            "Unable to transfer image to Gallery."
                        )
                    )
                }
            }
        }
    }

    fun clearSelection() {
        activeJob?.cancel()
        _uiState.update { current ->
            PixelConvertUiState(themeMode = current.themeMode)
        }
        viewModelScope.launch(Dispatchers.IO) {
            converter.clearTemporaryCache()
        }
    }

    fun dismissError() {
        _uiState.update { current ->
            if (current.status is ConversionStatus.Error) {
                current.copy(status = ConversionStatus.Idle)
            } else {
                current
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        converter.clearTemporaryCache()
    }
}
