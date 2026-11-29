package io.thernal.mediakit.media.api.domain

import androidx.compose.runtime.Immutable

/**
 * A picked or produced file, written to the app's cache: [path] is where its bytes are, for an image loader to show
 * and an upload to read (`readBytes()` in `api.data`); state holds the file, never its bytes. [uri] points at where
 * it came from (a content URI, a file URL) when the platform gave one; [width] and [height] are known for images
 * the kit produced.
 */
@Immutable
data class MediaFile(
    val name: String,
    val path: String,
    val mimeType: String,
    val size: Long,
    val uri: String? = null,
    val width: Int? = null,
    val height: Int? = null,
) {
    /** The part of [name] after the last dot, lower-case; empty when there is none. */
    val extension: String
        get() = name.substringAfterLast('.', "").lowercase()

    override fun toString(): String {
        return "MediaFile(name=$name, size=$size, mimeType=$mimeType, hasUri=${uri != null})"
    }

    companion object
}
