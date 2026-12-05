package com.example.data

import android.graphics.Bitmap
import android.net.Uri

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

data class SelectedImageInfo(
    val uri: Uri,
    val cachedSourcePath: String?,
    val displayName: String,
    val baseName: String,
    val detectedFormat: DetectedImageFormat,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val hasTransparency: Boolean,
    val previewBitmap: Bitmap?
) {
    val dimensionsLabel: String
        get() = "$width × $height px"
}

data class ConversionRequest(
    val sourceUri: Uri,
    val cachedSourcePath: String?,
    val outputFormat: OutputFormat,
    val quality: Int,
    val customFileName: String,
    val sourceSizeBytes: Long
)

data class ConversionResult(
    val tempFilePath: String,
    val shareUri: Uri,
    val galleryUri: Uri? = null,
    val outputFileName: String,
    val outputFormat: OutputFormat,
    val width: Int,
    val height: Int,
    val outputSizeBytes: Long,
    val sourceSizeBytes: Long,
    val mimeType: String,
    val savedToGallery: Boolean = false,
    val isSavingToGallery: Boolean = false
) {
    val dimensionsLabel: String
        get() = "$width × $height px"

    val activeUri: Uri
        get() = galleryUri ?: shareUri
}

enum class ConversionStage(val progress: Float, val message: String) {
    READING(0.18f, "Reading source image…"),
    DECODING(0.42f, "Decoding full resolution pixels…"),
    PROCESSING(0.66f, "Preparing color channels & background…"),
    ENCODING(0.86f, "Encoding output format…"),
    FINALIZING(0.96f, "Finalizing converted image…")
}

sealed interface ConversionStatus {
    data object Idle : ConversionStatus
    data object LoadingImage : ConversionStatus
    data class Converting(val stage: ConversionStage) : ConversionStatus
    data class Success(val result: ConversionResult) : ConversionStatus
    data class Error(val message: String) : ConversionStatus
}

data class PixelConvertUiState(
    val selectedImage: SelectedImageInfo? = null,
    val selectedOutputFormat: OutputFormat = OutputFormat.PNG,
    val quality: Int = 90,
    val customFileName: String = "",
    val status: ConversionStatus = ConversionStatus.Idle,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val pendingGalleryPermissionRetry: Boolean = false
)
