package com.nuvio.app.features.player

/** What to do about a source that stopped while it was being watched. */
internal enum class PlaybackStallAction {
    None,
    /** Nothing arrives any more: open the same link again at the same position. */
    Reopen,
    /** The connection does not keep up with this source: suggest one that needs less. */
    OfferLighter,
}

/**
 * Watches a source that already started. A short pause is normal, and the engine retries by itself;
 * this acts when nothing arrives for a while, or when playback keeps stopping to load.
 */
internal class PlaybackStallMonitor {
    private var loadingSinceMs: Long? = null
    private var loadingAfterSeek = false
    private var lastArrivalMs = 0L
    private var lastBufferedMs = 0L
    private var lastPositionMs: Long? = null
    private var lastTickMs = 0L
    private var playingSinceMs: Long? = null
    private var reopened = false
    private var counted = false
    private var offered = false
    private val stalls = ArrayDeque<Long>()

    fun onTick(
        nowMs: Long,
        isLoading: Boolean,
        positionMs: Long,
        bufferedPositionMs: Long,
    ): PlaybackStallAction {
        val jumped = lastPositionMs?.let { previous ->
            positionMs < previous - SEEK_TOLERANCE_MS ||
                positionMs > previous + (nowMs - lastTickMs) * MAX_SPEED + SEEK_TOLERANCE_MS
        } ?: false
        lastPositionMs = positionMs
        lastTickMs = nowMs

        if (!isLoading) {
            loadingSinceMs = null
            loadingAfterSeek = false
            val playingSince = playingSinceMs ?: nowMs.also { playingSinceMs = it }
            if (nowMs - playingSince >= HEALTHY_MS) reopened = false
            return PlaybackStallAction.None
        }
        playingSinceMs = null

        val loadingSince = loadingSinceMs
        if (loadingSince == null || jumped) {
            loadingSinceMs = nowMs
            loadingAfterSeek = jumped
            counted = false
            lastArrivalMs = nowMs
            lastBufferedMs = bufferedPositionMs
            return PlaybackStallAction.None
        }
        if (bufferedPositionMs >= lastBufferedMs + ARRIVAL_STEP_MS || bufferedPositionMs < lastBufferedMs) {
            lastArrivalMs = nowMs
            lastBufferedMs = bufferedPositionMs
        }

        if (!counted && !loadingAfterSeek && nowMs - loadingSince >= COUNTED_STALL_MS) {
            counted = true
            stalls.addLast(nowMs)
            while (stalls.isNotEmpty() && nowMs - stalls.first() > STALL_WINDOW_MS) stalls.removeFirst()
            if (stalls.size >= STALLS_BEFORE_OFFER) return offer()
        }
        if (nowMs - lastArrivalMs >= (if (reopened) AFTER_REOPEN_MS else NOTHING_ARRIVES_MS)) {
            lastArrivalMs = nowMs
            if (reopened) return offer()
            reopened = true
            return PlaybackStallAction.Reopen
        }
        if (nowMs - loadingSince >= SLOW_LOADING_MS) return offer()
        return PlaybackStallAction.None
    }

    /** Time without being watched, such as a pause, does not count as loading. */
    fun onIdle() {
        loadingSinceMs = null
        loadingAfterSeek = false
        playingSinceMs = null
        lastPositionMs = null
    }

    private fun offer(): PlaybackStallAction {
        if (offered) return PlaybackStallAction.None
        offered = true
        return PlaybackStallAction.OfferLighter
    }

    private companion object {
        const val SEEK_TOLERANCE_MS = 3_000L
        const val MAX_SPEED = 4L
        const val ARRIVAL_STEP_MS = 300L
        /** Longer than the 15 s read timeout, so the engine's own retry goes first. */
        const val NOTHING_ARRIVES_MS = 25_000L
        const val AFTER_REOPEN_MS = 20_000L
        const val SLOW_LOADING_MS = 45_000L
        const val COUNTED_STALL_MS = 3_000L
        const val STALLS_BEFORE_OFFER = 3
        const val STALL_WINDOW_MS = 5L * 60_000L
        const val HEALTHY_MS = 60_000L
    }
}
