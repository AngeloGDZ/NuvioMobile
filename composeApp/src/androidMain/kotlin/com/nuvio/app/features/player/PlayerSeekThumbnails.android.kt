package com.nuvio.app.features.player

import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.util.concurrent.Executors
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext

private const val WIDTH = 384
private const val HEIGHT = 216
private const val MAX_FRAMES = 40

internal actual fun openSeekThumbnails(url: String, headers: Map<String, String>): SeekThumbnails? =
    // Before Android 8.1 a picture only comes in full size, too much memory for a 4K video.
    if (Build.VERSION.SDK_INT >= 27) RetrieverThumbnails(url, headers) else null

/** Every call blocks while it reads from the network, so all of them run on a thread of their own. */
private class RetrieverThumbnails(
    private val url: String,
    private val headers: Map<String, String>,
) : SeekThumbnails {
    private val executor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "seek-thumbnails").apply { isDaemon = true }
    }
    private val dispatcher = executor.asCoroutineDispatcher()

    // Only touched from the executor's thread.
    private var retriever: MediaMetadataRetriever? = null
    private var hasFailed = false
    private val frames = object : LinkedHashMap<Long, ImageBitmap>(MAX_FRAMES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, ImageBitmap>?) = size > MAX_FRAMES
    }

    @Volatile
    private var isClosed = false

    override suspend fun frameAt(positionMs: Long): ImageBitmap? {
        if (isClosed) return null
        return withContext(dispatcher) { read(positionMs) }
    }

    private fun read(positionMs: Long): ImageBitmap? {
        frames[positionMs]?.let { return it }
        if (hasFailed || isClosed || Build.VERSION.SDK_INT < 27) return null
        val source = retriever ?: open() ?: return null
        val bitmap = try {
            source.getScaledFrameAtTime(
                positionMs * 1000L,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                WIDTH,
                HEIGHT,
            )
        } catch (_: Throwable) {
            null
        }
        return bitmap?.asImageBitmap()?.also { frames[positionMs] = it }
    }

    private fun open(): MediaMetadataRetriever? {
        val created = MediaMetadataRetriever()
        try {
            if (url.startsWith("http", ignoreCase = true)) {
                created.setDataSource(url, headers)
            } else {
                created.setDataSource(if (url.startsWith("/")) url else Uri.parse(url).path)
            }
            retriever = created
            return created
        } catch (_: Throwable) {
            // A source that cannot be read once is not asked again.
            hasFailed = true
            runCatching { created.release() }
            return null
        }
    }

    override fun close() {
        if (isClosed) return
        isClosed = true
        executor.execute {
            frames.clear()
            runCatching { retriever?.release() }
            retriever = null
        }
        executor.shutdown()
    }
}
