package com.example.converter

import com.example.data.DetectedImageFormat
import java.io.InputStream
import java.util.Locale

/**
 * Detects an image's true format by inspecting binary file header signatures (magic bytes),
 * falling back to MIME type and filename hints only when needed.
 */
object ImageFormatDetector {

    private const val HEADER_READ_BYTES = 16

    fun detect(
        headerBytes: ByteArray,
        bytesRead: Int,
        mimeType: String? = null,
        fileName: String? = null
    ): DetectedImageFormat {
        // 1. JPEG: FF D8 FF
        if (bytesRead >= 3 &&
            headerBytes[0] == 0xFF.toByte() &&
            headerBytes[1] == 0xD8.toByte() &&
            headerBytes[2] == 0xFF.toByte()
        ) {
            return if (fileName?.lowercase(Locale.ROOT)?.endsWith(".jpeg") == true) {
                DetectedImageFormat.JPEG
            } else {
                DetectedImageFormat.JPG
            }
        }

        // 2. PNG: 89 50 4E 47 0D 0A 1A 0A
        if (bytesRead >= 8 &&
            headerBytes[0] == 0x89.toByte() &&
            headerBytes[1] == 0x50.toByte() &&
            headerBytes[2] == 0x4E.toByte() &&
            headerBytes[3] == 0x47.toByte() &&
            headerBytes[4] == 0x0D.toByte() &&
            headerBytes[5] == 0x0A.toByte() &&
            headerBytes[6] == 0x1A.toByte() &&
            headerBytes[7] == 0x0A.toByte()
        ) {
            return DetectedImageFormat.PNG
        }

        // 3. WEBP: "RIFF" .... "WEBP"
        if (bytesRead >= 12 &&
            headerBytes[0] == 'R'.code.toByte() &&
            headerBytes[1] == 'I'.code.toByte() &&
            headerBytes[2] == 'F'.code.toByte() &&
            headerBytes[3] == 'F'.code.toByte() &&
            headerBytes[8] == 'W'.code.toByte() &&
            headerBytes[9] == 'E'.code.toByte() &&
            headerBytes[10] == 'B'.code.toByte() &&
            headerBytes[11] == 'P'.code.toByte()
        ) {
            return DetectedImageFormat.WEBP
        }

        // 4. BMP: "BM"
        if (bytesRead >= 2 &&
            headerBytes[0] == 'B'.code.toByte() &&
            headerBytes[1] == 'M'.code.toByte()
        ) {
            return DetectedImageFormat.BMP
        }

        // 5. GIF: "GIF8"
        if (bytesRead >= 4 &&
            headerBytes[0] == 'G'.code.toByte() &&
            headerBytes[1] == 'I'.code.toByte() &&
            headerBytes[2] == 'F'.code.toByte() &&
            headerBytes[3] == '8'.code.toByte()
        ) {
            return DetectedImageFormat.GIF
        }

        // 6. ISO Base Media (HEIF / AVIF): .... "ftyp" <brand>
        if (bytesRead >= 12 &&
            headerBytes[4] == 'f'.code.toByte() &&
            headerBytes[5] == 't'.code.toByte() &&
            headerBytes[6] == 'y'.code.toByte() &&
            headerBytes[7] == 'p'.code.toByte()
        ) {
            val brand = String(headerBytes, 8, 4, Charsets.US_ASCII).lowercase(Locale.ROOT)
            when {
                brand.startsWith("avi") -> return DetectedImageFormat.AVIF
                brand.startsWith("hei") || brand.startsWith("hev") || brand == "mif1" || brand == "msf1" -> {
                    return DetectedImageFormat.HEIF
                }
            }
        }

        // Fallback to MIME type if magic bytes were inconclusive
        return fromMimeType(mimeType, fileName)
    }

    fun detectFromStream(
        inputStream: InputStream,
        mimeType: String? = null,
        fileName: String? = null
    ): DetectedImageFormat {
        val header = ByteArray(HEADER_READ_BYTES)
        var totalRead = 0
        while (totalRead < HEADER_READ_BYTES) {
            val count = inputStream.read(header, totalRead, HEADER_READ_BYTES - totalRead)
            if (count <= 0) break
            totalRead += count
        }
        return detect(header, totalRead, mimeType, fileName)
    }

    fun fromMimeType(mimeType: String?, fileName: String? = null): DetectedImageFormat {
        val normalized = mimeType?.lowercase(Locale.ROOT).orEmpty()
        return when {
            normalized.contains("jpeg") || normalized.contains("jpg") -> {
                if (fileName?.lowercase(Locale.ROOT)?.endsWith(".jpeg") == true) {
                    DetectedImageFormat.JPEG
                } else {
                    DetectedImageFormat.JPG
                }
            }
            normalized.contains("png") -> DetectedImageFormat.PNG
            normalized.contains("webp") -> DetectedImageFormat.WEBP
            normalized.contains("bmp") || normalized.contains("x-ms-bmp") -> DetectedImageFormat.BMP
            normalized.contains("gif") -> DetectedImageFormat.GIF
            normalized.contains("heif") || normalized.contains("heic") -> DetectedImageFormat.HEIF
            normalized.contains("avif") -> DetectedImageFormat.AVIF
            else -> DetectedImageFormat.UNKNOWN
        }
    }
}
