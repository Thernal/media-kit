package io.thernal.mediakit.media.api.data

internal expect fun mediaCacheDirectory(): String

internal expect fun createDirectory(path: String)

internal expect fun writeFile(
    path: String,
    bytes: ByteArray,
)

internal expect fun readFile(path: String): ByteArray

internal expect fun deleteFile(path: String)

internal expect fun deleteFilesOlderThan(
    directory: String,
    maxAgeMillis: Long,
)

internal const val MEDIA_CACHE_DIRECTORY = "media-files"
