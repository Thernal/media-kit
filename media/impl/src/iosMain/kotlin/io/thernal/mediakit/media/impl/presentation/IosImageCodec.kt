package io.thernal.mediakit.media.impl.presentation

import io.thernal.mediakit.media.api.presentation.ImagePickerOptions
import io.thernal.mediakit.media.impl.domain.ImageCodec
import io.thernal.mediakit.media.impl.domain.PixelSize
import io.thernal.mediakit.media.impl.domain.fitWithin
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.UIKit.UIColor
import platform.UIKit.UIGraphicsImageRenderer
import platform.UIKit.UIGraphicsImageRendererFormat
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIImageOrientation
import kotlin.math.roundToInt

internal object IosImageCodec : ImageCodec {
    override suspend fun transcodeToJpeg(
        bytes: ByteArray,
        quality: Int,
    ): ByteArray? {
        return withContext(Dispatchers.Default) {
            UIImage.imageWithData(bytes.toNSData())?.uprightJpeg(quality = quality / PERCENT)
        }
    }

    override suspend fun normalizeOrientation(bytes: ByteArray): ByteArray {
        return withContext(Dispatchers.Default) {
            val image = UIImage.imageWithData(bytes.toNSData()) ?: return@withContext bytes
            if (image.imageOrientation == UIImageOrientation.UIImageOrientationUp) {
                return@withContext bytes
            }
            image.uprightJpeg() ?: bytes
        }
    }

    override suspend fun longestSide(bytes: ByteArray): Int? {
        return withContext(Dispatchers.Default) {
            UIImage.imageWithData(bytes.toNSData())?.pixelSize()?.let { maxOf(a = it.width, b = it.height) }
        }
    }

    override suspend fun scaleToJpeg(
        bytes: ByteArray,
        maxLongestSidePx: Int,
        quality: Int,
    ): ByteArray? {
        return withContext(Dispatchers.Default) {
            UIImage.imageWithData(bytes.toNSData())
                ?.uprightJpeg(quality = quality / PERCENT, maxLongestSidePx = maxLongestSidePx)
        }
    }
}

/**
 * The image redrawn with its orientation applied, on white (JPEG has no alpha), as JPEG at scale 1 —
 * pixels, not points — and no longer than [maxLongestSidePx].
 */
@OptIn(ExperimentalForeignApi::class)
internal fun UIImage.uprightJpeg(
    quality: Double = ImagePickerOptions.DEFAULT_JPEG_QUALITY / PERCENT,
    maxLongestSidePx: Int = Int.MAX_VALUE,
): ByteArray? {
    val format = UIGraphicsImageRendererFormat.defaultFormat().apply { scale = 1.0 }
    val source = pixelSize()
    val target = fitWithin(width = source.width, height = source.height, maxLongestSidePx = maxLongestSidePx)
    val width = target.width.toDouble()
    val height = target.height.toDouble()
    val renderer = UIGraphicsImageRenderer(size = CGSizeMake(width = width, height = height), format = format)
    val upright = renderer.imageWithActions { context ->
        val bounds = CGRectMake(x = 0.0, y = 0.0, width = width, height = height)
        UIColor.whiteColor.setFill()
        context?.fillRect(bounds)
        drawInRect(bounds)
    }
    return UIImageJPEGRepresentation(upright, quality)?.toByteArray()
}

@OptIn(ExperimentalForeignApi::class)
private fun UIImage.pixelSize(): PixelSize {
    return size.useContents {
        PixelSize(width = (width * scale).roundToInt(), height = (height * scale).roundToInt())
    }
}

private const val PERCENT = 100.0
