package com.example.data

/**
 * Supported output image formats for PixelConvert.
 */
enum class OutputFormat(
    val displayName: String,
    val extension: String,
    val mimeType: String,
    val supportsQuality: Boolean,
    val supportsTransparency: Boolean,
    val shortDescription: String
) {
    JPG(
        displayName = "JPG",
        extension = "jpg",
        mimeType = "image/jpeg",
        supportsQuality = true,
        supportsTransparency = false,
        shortDescription = "Compact lossy"
    ),
    JPEG(
        displayName = "JPEG",
        extension = "jpeg",
        mimeType = "image/jpeg",
        supportsQuality = true,
        supportsTransparency = false,
        shortDescription = "Standard lossy"
    ),
    PNG(
        displayName = "PNG",
        extension = "png",
        mimeType = "image/png",
        supportsQuality = false,
        supportsTransparency = true,
        shortDescription = "Lossless alpha"
    ),
    WEBP(
        displayName = "WEBP",
        extension = "webp",
        mimeType = "image/webp",
        supportsQuality = true,
        supportsTransparency = true,
        shortDescription = "Modern web"
    ),
    BMP(
        displayName = "BMP",
        extension = "bmp",
        mimeType = "image/bmp",
        supportsQuality = false,
        supportsTransparency = true,
        shortDescription = "Uncompressed"
    )
}

/**
 * Auto-detected source image format derived from binary header magic bytes and MIME metadata.
 */
enum class DetectedImageFormat(val label: String) {
    JPG("JPG"),
    JPEG("JPEG"),
    PNG("PNG"),
    WEBP("WEBP"),
    BMP("BMP"),
    GIF("GIF"),
    HEIF("HEIF"),
    AVIF("AVIF"),
    UNKNOWN("IMAGE");

    /**
     * Picks the most helpful default target format for a newly selected source image.
     */
    fun suggestedTargetFormat(): OutputFormat = when (this) {
        JPG, JPEG -> OutputFormat.PNG
        PNG -> OutputFormat.JPG
        WEBP -> OutputFormat.PNG
        BMP -> OutputFormat.PNG
        GIF, HEIF, AVIF, UNKNOWN -> OutputFormat.PNG
    }
}
