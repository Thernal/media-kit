package io.thernal.mediakit.media.api.data

import java.io.File

// Android points java.io.tmpdir at the app's cache directory when the process starts (ActivityThread), so no
// Context is needed; on a JVM host it is the system's temporary directory.
internal actual fun mediaCacheDirectory(): String {
    return File(System.getProperty("java.io.tmpdir"), MEDIA_CACHE_DIRECTORY).path
}

internal actual fun createDirectory(path: String) {
    File(path).mkdirs()
}

internal actual fun writeFile(
    path: String,
    bytes: ByteArray,
) {
    File(path).writeBytes(bytes)
}

internal actual fun readFile(path: String): ByteArray {
    val file = File(path)
    check(file.isFile) { "No file at $path" }
    return file.readBytes()
}

internal actual fun deleteFile(path: String) {
    File(path).delete()
}

internal actual fun deleteFilesOlderThan(
    directory: String,
    maxAgeMillis: Long,
) {
    val cutoff = System.currentTimeMillis() - maxAgeMillis
    File(directory).listFiles()
        ?.filter { file -> file.isFile && file.lastModified() < cutoff }
        ?.forEach { file -> file.delete() }
}
