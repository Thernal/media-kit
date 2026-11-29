package io.thernal.mediakit.media.impl.domain

import io.thernal.mediakit.media.api.data.delete
import io.thernal.mediakit.media.api.data.readBytes
import io.thernal.mediakit.media.api.domain.MimeType
import io.thernal.mediakit.media.api.domain.PickResult
import io.thernal.mediakit.media.api.domain.Rejection
import io.thernal.mediakit.media.api.presentation.ImagePickerOptions
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFails
import kotlin.test.assertNotEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

private class FakeCodec(
    private val jpeg: ByteArray? = byteArrayOf(9, 9),
    private val side: Int? = 100,
) : ImageCodec {
    var normalized = 0
    var transcoded = 0
    val scaled = mutableListOf<Pair<Int, Int>>()

    override suspend fun transcodeToJpeg(
        bytes: ByteArray,
        quality: Int,
    ): ByteArray? {
        transcoded++
        return jpeg
    }

    override suspend fun longestSide(bytes: ByteArray): Int? {
        return side
    }

    override suspend fun scaleToJpeg(
        bytes: ByteArray,
        maxLongestSidePx: Int,
        quality: Int,
    ): ByteArray? {
        scaled += maxLongestSidePx to quality
        return jpeg
    }

    override suspend fun normalizeOrientation(bytes: ByteArray): ByteArray {
        normalized++
        return bytes
    }
}

private fun file(
    name: String,
    mimeType: String,
    size: Int = 4,
): PickedBytes {
    return PickedBytes(name = name, bytes = ByteArray(size), mimeType = mimeType, uri = "content://$name")
}

class ImagePipelineTest {
    @Test
    fun `a HEIC becomes a JPEG without the original uri`() {
        runTest {
            val item = prepareImage(
                file(name = "photo.heic", mimeType = MimeType.Image.HEIC),
                ImagePickerOptions(),
                FakeCodec(),
            )

            val accepted = assertIs<PickedItem.Accepted>(item)
            assertEquals("photo.jpg", accepted.file.name)
            assertEquals(MimeType.Image.JPEG, accepted.file.mimeType)
            assertEquals(2L, accepted.file.size)
            assertNull(accepted.file.uri)
        }
    }

    @Test
    fun `a HEIC the device cannot decode is refused as unsupported`() {
        runTest {
            val item = prepareImage(
                file(name = "photo.heif", mimeType = MimeType.Image.HEIF),
                ImagePickerOptions(),
                FakeCodec(jpeg = null),
            )

            assertEquals(PickedItem.Refused(Rejection.UnsupportedType("photo.heif", MimeType.Image.HEIF)), item)
        }
    }

    @Test
    fun `only a JPEG is redrawn upright`() {
        runTest {
            val codec = FakeCodec()

            prepareImage(file(name = "a.jpg", mimeType = MimeType.Image.JPEG), ImagePickerOptions(), codec)
            prepareImage(file(name = "b.png", mimeType = MimeType.Image.PNG), ImagePickerOptions(), codec)

            assertEquals(1, codec.normalized)
        }
    }

    @Test
    fun `an image the cropper cannot decode is refused at pick time`() {
        runTest {
            val item = prepareImage(
                file(name = "logo.svg", mimeType = "image/svg+xml"),
                ImagePickerOptions(),
                FakeCodec(),
            )

            assertEquals(PickedItem.Refused(Rejection.UnsupportedType("logo.svg", "image/svg+xml")), item)
        }
    }

    @Test
    fun `the size limit applies to the final bytes`() {
        runTest {
            val item = prepareImage(
                file(name = "big.png", mimeType = MimeType.Image.PNG, size = 10),
                ImagePickerOptions(maxFileSizeBytes = 8),
                FakeCodec(),
            )

            assertEquals(
                PickedItem.Refused(Rejection.TooLarge(name = "big.png", limitBytes = 8, actualBytes = 10)),
                item,
            )
        }
    }
}

private val UPLOAD = ImagePickerOptions(maxLongestSidePx = 2048, jpegQuality = 85)

class ImageScalingTest {
    @Test
    fun `an oversized JPEG is scaled to the limit at the asked quality`() {
        runTest {
            val codec = FakeCodec(side = 4000)

            val item = prepareImage(file(name = "a.jpg", mimeType = MimeType.Image.JPEG), UPLOAD, codec)

            val accepted = assertIs<PickedItem.Accepted>(item)
            assertEquals(listOf(2048 to 85), codec.scaled)
            assertEquals(0, codec.normalized)
            assertEquals(2L, accepted.file.size)
            assertNull(accepted.file.uri)
        }
    }

    @Test
    fun `a small WEBP becomes a JPEG`() {
        runTest {
            val codec = FakeCodec()

            val item = prepareImage(file(name = "a.webp", mimeType = MimeType.Image.WEBP), UPLOAD, codec)

            val accepted = assertIs<PickedItem.Accepted>(item)
            assertEquals("a.jpg", accepted.file.name)
            assertEquals(MimeType.Image.JPEG, accepted.file.mimeType)
            assertEquals(listOf(2048 to 85), codec.scaled)
        }
    }

    @Test
    fun `a small PNG is left untouched`() {
        runTest {
            val codec = FakeCodec(side = 2048)
            val png = file(name = "a.png", mimeType = MimeType.Image.PNG)

            val item = prepareImage(png, UPLOAD, codec)

            assertEquals(PickedItem.Accepted(png), item)
            assertEquals(emptyList(), codec.scaled)
        }
    }

    @Test
    fun `a HEIC is encoded once`() {
        runTest {
            val codec = FakeCodec()

            prepareImage(file(name = "a.heic", mimeType = MimeType.Image.HEIC), UPLOAD, codec)

            assertEquals(1, codec.scaled.size)
            assertEquals(0, codec.transcoded)
        }
    }

    @Test
    fun `without a limit a WEBP passes as it is`() {
        runTest {
            val codec = FakeCodec(side = 9000)
            val webp = file(name = "a.webp", mimeType = MimeType.Image.WEBP)

            assertEquals(PickedItem.Accepted(webp), prepareImage(webp, ImagePickerOptions(), codec))
            assertEquals(emptyList(), codec.scaled)
        }
    }

    @Test
    fun `an unsupported type is refused rather than re-encoded`() {
        runTest {
            val codec = FakeCodec()

            val item = prepareImage(file(name = "logo.svg", mimeType = "image/svg+xml"), UPLOAD, codec)

            assertEquals(PickedItem.Refused(Rejection.UnsupportedType("logo.svg", "image/svg+xml")), item)
            assertEquals(emptyList(), codec.scaled)
        }
    }

    @Test
    fun `an oversized JPEG that cannot be decoded is refused as unreadable`() {
        runTest {
            val codec = FakeCodec(jpeg = null, side = 4000)

            val item = prepareImage(file(name = "a.jpg", mimeType = MimeType.Image.JPEG), UPLOAD, codec)

            assertEquals(PickedItem.Refused(Rejection.Unreadable("a.jpg")), item)
        }
    }

    @Test
    fun `fitting keeps the ratio and never scales up`() {
        assertEquals(PixelSize(width = 2048, height = 1536), fitWithin(4000, 3000, 2048))
        assertEquals(PixelSize(width = 1536, height = 2048), fitWithin(3000, 4000, 2048))
        assertEquals(PixelSize(width = 800, height = 600), fitWithin(800, 600, 2048))
        assertEquals(PixelSize(width = 2048, height = 1), fitWithin(10000, 1, 2048))
    }
}

class PickChecksTest {
    @Test
    fun `type is checked before size`() {
        val rejection = checkFile(
            name = "a.pdf",
            mimeType = MimeType.Application.PDF,
            size = 100,
            allowedMimeTypes = listOf(MimeType.Image.ALL),
            maxFileSizeBytes = 1,
        )

        assertEquals(Rejection.UnsupportedType(name = "a.pdf", mimeType = MimeType.Application.PDF), rejection)
    }

    @Test
    fun `an unknown size passes until the bytes are read`() {
        assertNull(
            checkFile(
                name = "a",
                mimeType = MimeType.Image.PNG,
                size = null,
                allowedMimeTypes = emptyList(),
                maxFileSizeBytes = 1,
            ),
        )
    }

    @Test
    fun `extensions map to MIME types and unknown ones to octet-stream`() {
        assertEquals(MimeType.Image.JPEG, mimeTypeForExtension("JPEG"))
        assertEquals(MimeType.Video.QUICKTIME, mimeTypeForExtension("mov"))
        assertEquals(MimeType.Application.OCTET_STREAM, mimeTypeForExtension("xyz"))
    }

    @Test
    fun `accepted files arrive in the cache with the rejected ones beside them`() {
        runTest {
            val good = PickedBytes(name = "a.jpg", bytes = byteArrayOf(1, 2, 3), mimeType = MimeType.Image.JPEG)
            val bad = Rejection.Unreadable("b.jpg")

            val result = listOf(PickedItem.Accepted(good), PickedItem.Refused(bad)).toPickResult()

            val picked = assertIs<PickResult.Picked>(result)
            val file = picked.files.single()
            assertEquals("a.jpg", file.name)
            assertEquals(MimeType.Image.JPEG, file.mimeType)
            assertEquals(3L, file.size)
            assertContentEquals(byteArrayOf(1, 2, 3), file.readBytes())
            assertEquals(listOf(bad), picked.rejected)
        }
    }

    @Test
    fun `two picks of one name get files of their own`() {
        runTest {
            val first = PickedBytes(name = "a.jpg", bytes = byteArrayOf(1), mimeType = MimeType.Image.JPEG)
            val second = PickedBytes(name = "a.jpg", bytes = byteArrayOf(2), mimeType = MimeType.Image.JPEG)

            val picked = assertIs<PickResult.Picked>(
                listOf(PickedItem.Accepted(first), PickedItem.Accepted(second)).toPickResult(),
            )

            assertNotEquals(picked.files[0].path, picked.files[1].path)
            assertContentEquals(byteArrayOf(2), picked.files[1].readBytes())
        }
    }

    @Test
    fun `a deleted file can no longer be read`() {
        runTest {
            val bytes = PickedBytes(name = "a.jpg", bytes = byteArrayOf(1), mimeType = MimeType.Image.JPEG)
            val file = assertIs<PickResult.Picked>(listOf(PickedItem.Accepted(bytes)).toPickResult()).files.single()

            file.delete()
            file.delete()

            assertFails { file.readBytes() }
        }
    }

    @Test
    fun `nothing accepted is rejected and nothing at all is a cancel`() {
        runTest {
            val bad = Rejection.Unreadable("b.jpg")

            assertEquals(PickResult.Rejected(listOf(bad)), listOf(PickedItem.Refused(bad)).toPickResult())
            assertEquals(PickResult.Cancelled, emptyList<PickedItem>().toPickResult())
        }
    }
}
