package io.thernal.mediakit.media.api.data

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileModificationDate
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.writeToFile
import platform.posix.memcpy

internal actual fun mediaCacheDirectory(): String {
    val caches = NSSearchPathForDirectoriesInDomains(NSCachesDirectory, NSUserDomainMask, true).first() as String
    return "$caches/$MEDIA_CACHE_DIRECTORY"
}

@OptIn(ExperimentalForeignApi::class)
internal actual fun createDirectory(path: String) {
    NSFileManager.defaultManager.createDirectoryAtPath(
        path = path,
        withIntermediateDirectories = true,
        attributes = null,
        error = null,
    )
}

internal actual fun writeFile(
    path: String,
    bytes: ByteArray,
) {
    check(bytes.toNSData().writeToFile(path = path, atomically = true)) { "Cannot write $path" }
}

internal actual fun readFile(path: String): ByteArray {
    val data = checkNotNull(NSData.dataWithContentsOfFile(path)) { "No file at $path" }
    return data.toByteArray()
}

@OptIn(ExperimentalForeignApi::class)
internal actual fun deleteFile(path: String) {
    NSFileManager.defaultManager.removeItemAtPath(path = path, error = null)
}

@OptIn(ExperimentalForeignApi::class)
internal actual fun deleteFilesOlderThan(
    directory: String,
    maxAgeMillis: Long,
) {
    val manager = NSFileManager.defaultManager
    val cutoff = NSDate().timeIntervalSince1970 - maxAgeMillis / MILLIS_PER_SECOND
    manager.contentsOfDirectoryAtPath(path = directory, error = null)
        ?.filterIsInstance<String>()
        ?.map { name -> "$directory/$name" }
        ?.filter { path ->
            val modified = manager.attributesOfItemAtPath(path = path, error = null)?.get(NSFileModificationDate)
            (modified as? NSDate)?.let { date -> date.timeIntervalSince1970 < cutoff } == true
        }
        ?.forEach { path -> manager.removeItemAtPath(path = path, error = null) }
}

@OptIn(ExperimentalForeignApi::class)
private fun NSData.toByteArray(): ByteArray {
    val size = length.toInt()
    if (size == 0) {
        return ByteArray(0)
    }
    val bytes = ByteArray(size)
    val _ = bytes.usePinned { pinned -> memcpy(pinned.addressOf(0), this.bytes, length) }
    return bytes
}

@OptIn(BetaInteropApi::class, ExperimentalForeignApi::class)
private fun ByteArray.toNSData(): NSData {
    if (isEmpty()) {
        return NSData()
    }
    return usePinned { pinned -> NSData.create(bytes = pinned.addressOf(0), length = size.toULong()) }
}

private const val MILLIS_PER_SECOND = 1000.0
