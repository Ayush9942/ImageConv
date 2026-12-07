package com.example.logging

/**
 * Enforces strict local privacy rules for ImageConv developer logs:
 * - Never records personal image contents, Base64 blobs, OCR text, or file contents.
 * - Redacts absolute external storage paths and sensitive content URI segments/queries.
 * - Bounds single-line message length so malformed inputs never bloat storage.
 */
object LogSanitizer {

    private const val MAX_MESSAGE_CHARS = 1200

    private val DATA_URI_REGEX = Regex(
        pattern = "data:[a-zA-Z0-9.+_-]+/[a-zA-Z0-9.+_-]+;base64,[A-Za-z0-9+/=]{16,}",
        option = RegexOption.IGNORE_CASE
    )
    private val LONG_BASE64_REGEX = Regex("[A-Za-z0-9+/]{80,}={0,2}")
    private val EXTERNAL_PATH_REGEX = Regex("(?:/storage/emulated/\\d+|/sdcard|/mnt/[^\\s\"']+)/[^\\s\"'\\])]+")
    private val CONTENT_URI_REGEX = Regex("content://([^/\\s\"']+)/[^\\s\"'\\])]+")
    private val PASSWORD_KV_REGEX = Regex(
        pattern = "(password|passwd|secret|token)\\s*[=:]\\s*[^\\s,;]+",
        option = RegexOption.IGNORE_CASE
    )

    fun sanitize(raw: String, maxLength: Int = MAX_MESSAGE_CHARS): String {
        if (raw.isEmpty()) return ""
        return try {
            var cleaned = raw
                .replace(DATA_URI_REGEX, "[redacted-data-uri]")
                .replace(LONG_BASE64_REGEX, "[redacted-base64]")
                .replace(EXTERNAL_PATH_REGEX, "[redacted-device-path]")
                .replace(CONTENT_URI_REGEX) { match ->
                    val authority = match.groupValues.getOrNull(1).orEmpty().ifBlank { "provider" }
                    "content://$authority/[redacted-uri]"
                }
                .replace(PASSWORD_KV_REGEX) { match ->
                    val key = match.groupValues.getOrNull(1).orEmpty().ifBlank { "secret" }
                    "$key=[redacted]"
                }
            if (cleaned.length > maxLength) {
                cleaned = cleaned.take(maxLength) + "…"
            }
            cleaned
        } catch (_: Throwable) {
            "[log-sanitization-fallback]"
        }
    }

    /**
     * Extracts only non-identifying extension/mime hints from a filename so logs record
     * useful debugging context without exposing personal photo or document names.
     */
    fun safeFileDescriptor(fileName: String?, sizeBytes: Long = -1L): String {
        val ext = fileName
            ?.substringAfterLast('.', "")
            ?.lowercase()
            ?.take(8)
            ?.takeIf { it.isNotBlank() && it.all(Char::isLetterOrDigit) }
            ?: "file"
        return if (sizeBytes >= 0L) {
            "*.$ext ($sizeBytes B)"
        } else {
            "*.$ext"
        }
    }
}
