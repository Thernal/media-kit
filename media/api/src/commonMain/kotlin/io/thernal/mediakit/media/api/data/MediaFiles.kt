package io.thernal.mediakit.media.api.data

import io.thernal.mediakit.media.api.domain.MediaFile
import kotlin.random.Random
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

/** The file's bytes. Throws when the file is gone: deleted, or cleared from the cache by the system. */
suspend fun MediaFile.readBytes(): ByteArray {
    return onDisk { readFile(path) }
}

/** Removes the file from the cache once nothing will show or upload it again. A file already gone is no error. */
suspend fun MediaFile.delete() {
    onDisk { deleteFile(path) }
}

/**
 * [bytes] written to a new file in the kit's cache directory. The first write of a process removes the files there
 * that are older than a day, so a file can be kept, as a path in a saved draft, that long.
 */
@Suppress("LongParameterList")
suspend fun MediaFile.Companion.fromBytes(
    name: String,
    bytes: ByteArray,
    mimeType: String,
    uri: String? = null,
    width: Int? = null,
    height: Int? = null,
): MediaFile {
    return onDisk {
        val path = "${MediaCache.directory()}/${fileName(name)}"
        writeFile(path = path, bytes = bytes)
        MediaFile(
            name = name,
            path = path,
            mimeType = mimeType,
            size = bytes.size.toLong(),
            uri = uri,
            width = width,
            height = height,
        )
    }
}

private suspend fun <T> onDisk(
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
    block: suspend () -> T,
): T {
    return withContext(dispatcher) { block() }
}

/** A name of its own, so two picks of one `photo.jpg` never share a file; the extension stays for decoders. */
private fun fileName(name: String): String {
    val extension = name.substringAfterLast('.', "").lowercase()
    val id = Random.nextLong().toULong().toString(radix = HEX)
    return if (extension.isEmpty()) {
        id
    } else {
        "$id.$extension"
    }
}

private const val HEX = 16
