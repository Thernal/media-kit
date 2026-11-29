package io.thernal.mediakit.media.impl.domain

import io.thernal.mediakit.media.api.data.fromBytes
import io.thernal.mediakit.media.api.domain.MediaFile
import io.thernal.mediakit.media.api.domain.PickResult
import io.thernal.mediakit.media.api.domain.Rejection
import kotlin.coroutines.cancellation.CancellationException

/** One item a platform picker returned, read or refused. */
internal sealed interface PickedItem {
    data class Accepted(val file: PickedBytes) : PickedItem

    data class Refused(val rejection: Rejection) : PickedItem
}

/**
 * What the caller receives for everything one pick returned, each accepted file written to the cache; one that
 * cannot be written is unreadable. Nothing returned is a cancel.
 */
internal suspend fun List<PickedItem>.toPickResult(): PickResult {
    val files = mutableListOf<MediaFile>()
    val rejections = mutableListOf<Rejection>()
    for (item in this) {
        when (item) {
            is PickedItem.Accepted -> {
                val file = item.file.storeOrNull()
                if (file == null) {
                    rejections += Rejection.Unreadable(item.file.name)
                } else {
                    files += file
                }
            }

            is PickedItem.Refused -> rejections += item.rejection
        }
    }
    return when {
        files.isNotEmpty() -> PickResult.Picked(files = files, rejected = rejections)
        rejections.isNotEmpty() -> PickResult.Rejected(rejections)
        else -> PickResult.Cancelled
    }
}

private suspend fun PickedBytes.storeOrNull(): MediaFile? {
    return try {
        MediaFile.fromBytes(name = name, bytes = bytes, mimeType = mimeType, uri = uri)
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (
        // A full disk or a missing directory: the platforms throw different types, and either way the file is lost.
        @Suppress("TooGenericExceptionCaught") _: Exception,
    ) {
        null
    }
}
