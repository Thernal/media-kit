package io.thernal.mediakit.media.api.data

import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The kit's cache directory, created and swept on the first write of a process. */
internal object MediaCache {
    private val mutex = Mutex()
    private var ready: String? = null

    suspend fun directory(): String {
        return mutex.withLock {
            ready ?: mediaCacheDirectory().also { directory ->
                createDirectory(directory)
                deleteFilesOlderThan(directory = directory, maxAgeMillis = MAX_AGE.inWholeMilliseconds)
                ready = directory
            }
        }
    }
}

private val MAX_AGE = 1.days
