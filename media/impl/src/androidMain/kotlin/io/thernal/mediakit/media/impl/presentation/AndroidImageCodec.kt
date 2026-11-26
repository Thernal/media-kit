package io.thernal.mediakit.media.impl.presentation

import android.annotation.TargetApi
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import io.thernal.mediakit.media.api.presentation.ImagePickerOptions
import io.thernal.mediakit.media.impl.domain.ImageCodec
import io.thernal.mediakit.media.impl.domain.fitWithin
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

internal class AndroidImageCodec(
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ImageCodec {
    override suspend fun transcodeToJpeg(
        bytes: ByteArray,
        quality: Int,
    ): ByteArray? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return null
        }
        return withContext(dispatcher) {
            // A single-file decode with no shared state: any failure — a codec the device lacks, an
            // OutOfMemoryError on a huge source — becomes "cannot decode", never a crash.
            @Suppress("TooGenericExceptionCaught")
            try {
                // ImageDecoder applies the container's rotation itself; a software bitmap can be compressed.
                val bitmap = ImageDecoder.decodeBitmap(
                    ImageDecoder.createSource(ByteBuffer.wrap(bytes)),
                ) { decoder, _, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
                bitmap.toJpeg(quality)
            } catch (_: Throwable) {
                null
            }
        }
    }

    override suspend fun normalizeOrientation(bytes: ByteArray): ByteArray {
        return withContext(dispatcher) {
            val orientation = ByteArrayInputStream(bytes).use { stream ->
                ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
            val matrix = orientationMatrix(orientation) ?: return@withContext bytes
            // As above: an image that cannot be redrawn keeps its original orientation.
            @Suppress("TooGenericExceptionCaught")
            try {
                val source = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true).toJpeg()
            } catch (_: Throwable) {
                bytes
            }
        }
    }

    override suspend fun longestSide(bytes: ByteArray): Int? {
        return withContext(dispatcher) {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            maxOf(a = options.outWidth, b = options.outHeight).takeIf { it > 0 }
        }
    }

    override suspend fun scaleToJpeg(
        bytes: ByteArray,
        maxLongestSidePx: Int,
        quality: Int,
    ): ByteArray? {
        return withContext(dispatcher) {
            // As in transcodeToJpeg: any failure becomes "cannot decode".
            @Suppress("TooGenericExceptionCaught")
            try {
                val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    decodeScaled(bytes = bytes, maxLongestSidePx = maxLongestSidePx)
                } else {
                    decodeScaledLegacy(bytes = bytes, maxLongestSidePx = maxLongestSidePx)
                }
                bitmap?.onWhite()?.toJpeg(quality)
            } catch (_: Throwable) {
                null
            }
        }
    }

    /** Decodes straight into the target size, so a huge source is never held in full. */
    @TargetApi(Build.VERSION_CODES.P)
    private fun decodeScaled(
        bytes: ByteArray,
        maxLongestSidePx: Int,
    ): Bitmap {
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val size = fitWithin(
                width = info.size.width,
                height = info.size.height,
                maxLongestSidePx = maxLongestSidePx,
            )
            decoder.setTargetSize(size.width, size.height)
        }
    }

    private fun decodeScaledLegacy(
        bytes: ByteArray,
        maxLongestSidePx: Int,
    ): Bitmap? {
        val source = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val size = fitWithin(width = source.width, height = source.height, maxLongestSidePx = maxLongestSidePx)
        val scaled = Bitmap.createScaledBitmap(source, size.width, size.height, true)
        // BitmapFactory ignores EXIF, so the rotation is applied here.
        val orientation = ByteArrayInputStream(bytes).use { stream ->
            ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }
        val matrix = orientationMatrix(orientation) ?: return scaled
        return Bitmap.createBitmap(scaled, 0, 0, scaled.width, scaled.height, matrix, true)
    }

    /** JPEG has no alpha: transparent pixels would otherwise come out black. */
    private fun Bitmap.onWhite(): Bitmap {
        if (!hasAlpha()) {
            return this
        }
        val opaque = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(opaque).apply {
            drawColor(Color.WHITE)
            drawBitmap(this@onWhite, 0f, 0f, null)
        }
        return opaque
    }

    private fun Bitmap.toJpeg(quality: Int = ImagePickerOptions.DEFAULT_JPEG_QUALITY): ByteArray {
        val output = ByteArrayOutputStream()
        compress(Bitmap.CompressFormat.JPEG, quality, output)
        return output.toByteArray()
    }
}

private const val QUARTER_TURN = 90f
private const val HALF_TURN = 180f
private const val THREE_QUARTER_TURN = 270f

/** The transform that makes an image with this EXIF orientation upright; `null` when it already is. */
internal fun orientationMatrix(orientation: Int): Matrix? {
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(QUARTER_TURN)

        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(HALF_TURN)

        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(THREE_QUARTER_TURN)

        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)

        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)

        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.postRotate(QUARTER_TURN)
            matrix.postScale(-1f, 1f)
        }

        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.postRotate(THREE_QUARTER_TURN)
            matrix.postScale(-1f, 1f)
        }

        else -> return null
    }
    return matrix
}
