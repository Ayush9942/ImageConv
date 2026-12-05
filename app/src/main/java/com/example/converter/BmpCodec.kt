package com.example.converter

import android.graphics.Bitmap
import java.io.BufferedOutputStream
import java.io.IOException
import java.io.OutputStream

/**
 * Pure-Kotlin Windows Bitmap (BMP) encoder supporting:
 * - Standard 24-bit BGR BMP (BITMAPINFOHEADER, BI_RGB) for opaque images.
 * - 32-bit BGRA BMP (BITMAPV4HEADER, BI_BITFIELDS with RGBA masks) for images with transparency.
 *
 * Writes scanlines row-by-row to keep peak memory usage low even for large bitmaps.
 */
object BmpCodec {

    private const val FILE_HEADER_SIZE = 14
    private const val INFO_HEADER_V3_SIZE = 40
    private const val INFO_HEADER_V4_SIZE = 108
    private const val BI_RGB = 0
    private const val BI_BITFIELDS = 3
    private const val PIXELS_PER_METER_96_DPI = 3780

    @Throws(IOException::class)
    fun encode(bitmap: Bitmap, preserveAlpha: Boolean, outputStream: OutputStream) {
        val width = bitmap.width
        val height = bitmap.height
        require(width > 0 && height > 0) { "Bitmap dimensions must be positive." }

        val buffered = BufferedOutputStream(outputStream, 32 * 1024)
        if (preserveAlpha) {
            encode32BitBgra(bitmap, width, height, buffered)
        } else {
            encode24BitBgr(bitmap, width, height, buffered)
        }
        buffered.flush()
    }

    private fun encode24BitBgr(
        bitmap: Bitmap,
        width: Int,
        height: Int,
        out: OutputStream
    ) {
        val rowDataBytes = width * 3
        val rowStride = (rowDataBytes + 3) and 3.inv()
        val paddingBytes = rowStride - rowDataBytes
        val imageSize = rowStride.toLong() * height.toLong()
        val pixelDataOffset = FILE_HEADER_SIZE + INFO_HEADER_V3_SIZE
        val fileSize = pixelDataOffset + imageSize

        if (fileSize > Int.MAX_VALUE) {
            throw IOException("Image is too large to encode as standard BMP.")
        }

        // BITMAPFILEHEADER (14 bytes)
        out.write('B'.code)
        out.write('M'.code)
        writeIntLE(out, fileSize.toInt())
        writeShortLE(out, 0) // reserved1
        writeShortLE(out, 0) // reserved2
        writeIntLE(out, pixelDataOffset)

        // BITMAPINFOHEADER (40 bytes)
        writeIntLE(out, INFO_HEADER_V3_SIZE)
        writeIntLE(out, width)
        writeIntLE(out, height) // positive height = bottom-up scanlines
        writeShortLE(out, 1) // color planes
        writeShortLE(out, 24) // bits per pixel
        writeIntLE(out, BI_RGB)
        writeIntLE(out, imageSize.toInt())
        writeIntLE(out, PIXELS_PER_METER_96_DPI)
        writeIntLE(out, PIXELS_PER_METER_96_DPI)
        writeIntLE(out, 0) // colors in palette
        writeIntLE(out, 0) // important colors

        val rowPixels = IntArray(width)
        val rowBuffer = ByteArray(rowStride)

        // Write bottom-to-top scanlines as required by standard BMP specification
        for (y in height - 1 downTo 0) {
            bitmap.getPixels(rowPixels, 0, width, 0, y, width, 1)
            var offset = 0
            for (x in 0 until width) {
                val argb = rowPixels[x]
                rowBuffer[offset++] = (argb and 0xFF).toByte()          // Blue
                rowBuffer[offset++] = ((argb ushr 8) and 0xFF).toByte() // Green
                rowBuffer[offset++] = ((argb ushr 16) and 0xFF).toByte() // Red
            }
            for (p in 0 until paddingBytes) {
                rowBuffer[offset++] = 0
            }
            out.write(rowBuffer, 0, rowStride)
        }
    }

    private fun encode32BitBgra(
        bitmap: Bitmap,
        width: Int,
        height: Int,
        out: OutputStream
    ) {
        val rowStride = width * 4
        val imageSize = rowStride.toLong() * height.toLong()
        val pixelDataOffset = FILE_HEADER_SIZE + INFO_HEADER_V4_SIZE
        val fileSize = pixelDataOffset + imageSize

        if (fileSize > Int.MAX_VALUE) {
            throw IOException("Image is too large to encode as standard BMP.")
        }

        // BITMAPFILEHEADER (14 bytes)
        out.write('B'.code)
        out.write('M'.code)
        writeIntLE(out, fileSize.toInt())
        writeShortLE(out, 0)
        writeShortLE(out, 0)
        writeIntLE(out, pixelDataOffset)

        // BITMAPV4HEADER (108 bytes) with explicit ARGB bitmasks for alpha support
        writeIntLE(out, INFO_HEADER_V4_SIZE)
        writeIntLE(out, width)
        writeIntLE(out, height) // bottom-up
        writeShortLE(out, 1) // planes
        writeShortLE(out, 32) // bits per pixel
        writeIntLE(out, BI_BITFIELDS)
        writeIntLE(out, imageSize.toInt())
        writeIntLE(out, PIXELS_PER_METER_96_DPI)
        writeIntLE(out, PIXELS_PER_METER_96_DPI)
        writeIntLE(out, 0)
        writeIntLE(out, 0)
        // Channel masks (BGRA in little-endian memory layout)
        writeIntLE(out, 0x00FF0000) // Red mask
        writeIntLE(out, 0x0000FF00) // Green mask
        writeIntLE(out, 0x000000FF) // Blue mask
        writeIntLE(out, 0xFF000000.toInt()) // Alpha mask
        // LCS_sRGB ("BGRs" in little-endian = 0x73524742)
        writeIntLE(out, 0x73524742)
        // CIEXYZTRIPLE endpoints (36 bytes) + RGB gamma (12 bytes) = 48 zero bytes
        val zeroTail = ByteArray(48)
        out.write(zeroTail)

        val rowPixels = IntArray(width)
        val rowBuffer = ByteArray(rowStride)

        for (y in height - 1 downTo 0) {
            bitmap.getPixels(rowPixels, 0, width, 0, y, width, 1)
            var offset = 0
            for (x in 0 until width) {
                val argb = rowPixels[x]
                rowBuffer[offset++] = (argb and 0xFF).toByte()           // Blue
                rowBuffer[offset++] = ((argb ushr 8) and 0xFF).toByte()  // Green
                rowBuffer[offset++] = ((argb ushr 16) and 0xFF).toByte() // Red
                rowBuffer[offset++] = ((argb ushr 24) and 0xFF).toByte() // Alpha
            }
            out.write(rowBuffer, 0, rowStride)
        }
    }

    private fun writeShortLE(out: OutputStream, value: Int) {
        out.write(value and 0xFF)
        out.write((value ushr 8) and 0xFF)
    }

    private fun writeIntLE(out: OutputStream, value: Int) {
        out.write(value and 0xFF)
        out.write((value ushr 8) and 0xFF)
        out.write((value ushr 16) and 0xFF)
        out.write((value ushr 24) and 0xFF)
    }
}
