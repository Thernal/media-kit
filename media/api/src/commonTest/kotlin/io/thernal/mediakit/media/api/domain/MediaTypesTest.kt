package io.thernal.mediakit.media.api.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MediaTypesTest {
    @Test
    fun `a family pattern matches its members and nothing else`() {
        assertTrue(MimeType.matches(mimeType = "image/png", allowed = listOf(MimeType.Image.ALL)))
        assertFalse(MimeType.matches(mimeType = "video/mp4", allowed = listOf(MimeType.Image.ALL)))
    }

    @Test
    fun `an empty list or the wildcard allows everything`() {
        assertTrue(MimeType.matches(mimeType = "application/zip", allowed = emptyList()))
        assertTrue(MimeType.matches(mimeType = "application/zip", allowed = listOf(MimeType.ALL)))
    }

    @Test
    fun `an exact type matches regardless of case`() {
        assertTrue(MimeType.matches(mimeType = "Application/PDF", allowed = listOf(MimeType.Application.PDF)))
    }

    @Test
    fun `the extension is the lower-case part after the last dot`() {
        assertEquals("jpeg", file(name = "My.Photo.JPEG").extension)
        assertEquals("", file(name = "README").extension)
    }

    @Test
    fun `a file prints without its origin`() {
        assertEquals(
            "MediaFile(name=a.jpg, size=2, mimeType=image/jpeg, hasUri=true)",
            file(name = "a.jpg").copy(mimeType = MimeType.Image.JPEG, uri = "content://a").toString(),
        )
    }

    @Test
    fun `crop options refuse an impossible quality or size`() {
        assertFailsWith<IllegalArgumentException> { CropOptions(jpegQuality = 101) }
        assertFailsWith<IllegalArgumentException> { CropOptions(maxOutputSize = 0) }
    }

    @Test
    fun `a ratio is labelled by its two numbers`() {
        assertEquals("4:5", AspectRatio.R4_5.label)
        assertEquals(0.8f, AspectRatio.R4_5.value)
    }
}

private fun file(name: String): MediaFile {
    return MediaFile(name = name, path = "/cache/$name", mimeType = "", size = 2)
}
