package com.nuvio.app.features.player

/** How much of a stream to load ahead when the user set no buffer of their own. */
internal data class StreamBufferPlan(
    val minBufferMs: Int,
    val maxBufferMs: Int,
    val bufferForPlaybackMs: Int,
    val bufferForPlaybackAfterRebufferMs: Int,
    /** Null leaves the engine's own limit. */
    val targetBufferMb: Int?,
)

private const val LARGE_HEAP_MB = 384
private const val MAX_TARGET_MB = 320

/**
 * On Wi-Fi, up to three minutes are loaded ahead to ride out its drops. Mobile data keeps the short
 * buffer, since what is loaded and not watched is paid for. After a stop, playback waits for a few
 * seconds of video instead of resuming at once only to stop again.
 */
internal fun streamBufferPlan(maxHeapMb: Long, metered: Boolean): StreamBufferPlan {
    val roomy = !metered && maxHeapMb >= LARGE_HEAP_MB
    return StreamBufferPlan(
        minBufferMs = if (roomy) 120_000 else 50_000,
        maxBufferMs = if (roomy) 180_000 else 50_000,
        bufferForPlaybackMs = 2_500,
        bufferForPlaybackAfterRebufferMs = 6_000,
        targetBufferMb = if (roomy) (maxHeapMb / 2).toInt().coerceAtMost(MAX_TARGET_MB) else null,
    )
}

/** How often a failed request of a stream that already started is repeated before giving up. */
internal const val STARTED_STREAM_MIN_RETRIES = 30
private const val REFUSED_MAX_RETRIES = 3

/**
 * Whether asking again can help. A server that answers with a refusal, such as an expired link,
 * gives the same answer each time, so only connection problems are worth a long wait.
 */
internal fun keepsRetryingStartedStream(httpStatus: Int?, errorCount: Int): Boolean =
    httpStatus == null || errorCount <= REFUSED_MAX_RETRIES
