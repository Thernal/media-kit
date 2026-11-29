package io.thernal.mediakit.media.impl.domain

/** A picked file while the kit reads and prepares it, in memory; what is accepted leaves as a file in the cache. */
internal class PickedBytes(
    val name: String,
    val bytes: ByteArray,
    val mimeType: String,
    val uri: String? = null,
) {
    val size: Long
        get() = bytes.size.toLong()

    fun copy(
        name: String = this.name,
        bytes: ByteArray = this.bytes,
        mimeType: String = this.mimeType,
        uri: String? = this.uri,
    ): PickedBytes {
        return PickedBytes(name = name, bytes = bytes, mimeType = mimeType, uri = uri)
    }
}
