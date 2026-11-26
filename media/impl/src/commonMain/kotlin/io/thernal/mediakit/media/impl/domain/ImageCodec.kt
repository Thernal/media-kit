@file:MustUseReturnValues

package io.thernal.mediakit.media.impl.domain

import io.thernal.mediakit.media.api.domain.MediaFile
import io.thernal.mediakit.media.api.domain.MimeType
import io.thernal.mediakit.media.api.domain.Rejection
import io.thernal.mediakit.media.api.presentation.ImagePickerOptions

/** The platform half of preparing a picked image. Every call runs off the main thread. */
internal interface ImageCodec {
    /** HEIC/HEIF → JPEG, orientation applied; `null` when this device cannot decode it. */
    suspend fun transcodeToJpeg(
        bytes: ByteArray,
        quality: Int,
    ): ByteArray?

    /** A JPEG whose EXIF orientation is not "up", redrawn upright; anything else returned as is. */
    suspend fun normalizeOrientation(bytes: ByteArray): ByteArray

    /** The longer side in pixels; `null` when the bytes cannot be read as an image. */
    suspend fun longestSide(bytes: ByteArray): Int?

    /**
     * An upright JPEG on a white background, scaled down so that neither side exceeds [maxLongestSidePx];
     * `null` when this device cannot decode the bytes.
     */
    suspend fun scaleToJpeg(
        bytes: ByteArray,
        maxLongestSidePx: Int,
        quality: Int,
    ): ByteArray?
}

/**
 * Every picked image passes through here, whatever its source: HEIC becomes JPEG, a rotated JPEG is
 * redrawn upright, anything the crop engine and Coil cannot decode on both platforms (SVG, RAW) is
 * refused now rather than failing on the crop screen. With [ImagePickerOptions.maxLongestSidePx], an
 * image too large or neither JPEG nor PNG is re-encoded in one pass. The size limit applies to the
 * final bytes.
 */
internal suspend fun prepareImage(
    file: MediaFile,
    options: ImagePickerOptions,
    codec: ImageCodec,
): PickedItem {
    val mimeType = file.mimeType.lowercase()
    val limit = options.maxLongestSidePx
    val prepared = when {
        limit != null && codec.needsScaling(bytes = file.bytes, mimeType = mimeType, limit = limit) -> {
            val jpeg = codec.scaleToJpeg(bytes = file.bytes, maxLongestSidePx = limit, quality = options.jpegQuality)
                ?: return PickedItem.Refused(
                    if (mimeType in UPLOADABLE_TYPES) {
                        Rejection.Unreadable(file.name)
                    } else {
                        Rejection.UnsupportedType(name = file.name, mimeType = file.mimeType)
                    },
                )
            file.asJpeg(jpeg)
        }

        mimeType in HEIC_TYPES -> {
            val jpeg = codec.transcodeToJpeg(bytes = file.bytes, quality = options.jpegQuality)
                ?: return PickedItem.Refused(Rejection.UnsupportedType(name = file.name, mimeType = file.mimeType))
            file.asJpeg(jpeg)
        }

        mimeType == MimeType.Image.JPEG -> file.copy(bytes = codec.normalizeOrientation(file.bytes))

        else -> file
    }
    val rejection = checkFile(
        name = prepared.name,
        mimeType = prepared.mimeType,
        size = prepared.size,
        allowedMimeTypes = MimeType.Image.SUPPORTED,
        maxFileSizeBytes = options.maxFileSizeBytes,
    )
    return rejection?.let(PickedItem::Refused) ?: PickedItem.Accepted(prepared)
}

/** Types the kit refuses (SVG, RAW) are never re-encoded, so that [checkFile] still refuses them. */
private suspend fun ImageCodec.needsScaling(
    bytes: ByteArray,
    mimeType: String,
    limit: Int,
): Boolean {
    return when (mimeType) {
        in UPLOADABLE_TYPES -> {
            val longest = longestSide(bytes) ?: 0
            longest > limit
        }

        in HEIC_TYPES, in MimeType.Image.SUPPORTED -> true

        else -> false
    }
}

/** The original URI still points at the old content; the new bytes are the file now. */
private fun MediaFile.asJpeg(jpeg: ByteArray): MediaFile {
    return copy(
        name = name.substringBeforeLast('.') + ".jpg",
        bytes = jpeg,
        mimeType = MimeType.Image.JPEG,
        uri = null,
    )
}

private val HEIC_TYPES = setOf(MimeType.Image.HEIC, MimeType.Image.HEIF)

private val UPLOADABLE_TYPES = setOf(MimeType.Image.JPEG, MimeType.Image.PNG)
