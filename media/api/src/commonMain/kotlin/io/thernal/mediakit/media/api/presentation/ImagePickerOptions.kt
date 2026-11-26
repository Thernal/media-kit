package io.thernal.mediakit.media.api.presentation

data class ImagePickerOptions(
    /** How many images the gallery lets the user choose; the camera and documents always give one. */
    val maxItems: Int = 1,
    /** Files larger than this — after HEIC transcoding and orientation — are rejected. */
    val maxFileSizeBytes: Long? = null,
    /**
     * When set, an image with a longer side, or one that is neither JPEG nor PNG, is re-encoded to a JPEG
     * no longer than this, without its original URI.
     */
    val maxLongestSidePx: Int? = null,
    /** JPEG quality, 1–100, of HEIC transcoding and of the re-encoding above. */
    val jpegQuality: Int = DEFAULT_JPEG_QUALITY,
) {
    init {
        require(maxItems >= 1) { "maxItems must be at least 1, was $maxItems" }
        if (maxLongestSidePx != null) {
            require(maxLongestSidePx >= 1) { "maxLongestSidePx must be at least 1, was $maxLongestSidePx" }
        }
        require(jpegQuality in 1..MAX_JPEG_QUALITY) {
            "jpegQuality must be in 1..$MAX_JPEG_QUALITY, was $jpegQuality"
        }
    }

    companion object {
        const val DEFAULT_JPEG_QUALITY = 90
    }
}

private const val MAX_JPEG_QUALITY = 100
