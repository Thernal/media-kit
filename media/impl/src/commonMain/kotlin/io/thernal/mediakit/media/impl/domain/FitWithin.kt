package io.thernal.mediakit.media.impl.domain

import kotlin.math.roundToInt

/** The size scaled down, ratio kept, until neither side exceeds [maxLongestSidePx]; never scaled up. */
internal fun fitWithin(
    width: Int,
    height: Int,
    maxLongestSidePx: Int,
): PixelSize {
    val longest = maxOf(a = width, b = height)
    if (longest <= maxLongestSidePx) {
        return PixelSize(width = width, height = height)
    }
    val scale = maxLongestSidePx.toDouble() / longest
    return PixelSize(
        width = (width * scale).roundToInt().coerceAtLeast(1),
        height = (height * scale).roundToInt().coerceAtLeast(1),
    )
}
