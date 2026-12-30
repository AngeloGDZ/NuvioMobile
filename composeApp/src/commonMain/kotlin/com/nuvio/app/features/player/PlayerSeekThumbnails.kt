package com.nuvio.app.features.player

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nuvio.app.features.livetv.LIVE_TV_CONTENT_TYPE
import kotlinx.coroutines.delay

/** Reads pictures of a video apart from its playback. */
internal interface SeekThumbnails {
    /** The picture closest to [positionMs], or null when it cannot be read. */
    suspend fun frameAt(positionMs: Long): ImageBitmap?

    fun close()
}

/** Null where the platform cannot read pictures of a video that is playing. */
internal expect fun openSeekThumbnails(url: String, headers: Map<String, String>): SeekThumbnails?

private const val STEP_MS = 10_000L
private const val SETTLE_MS = 120L
private const val MIN_DURATION_MS = 2 * 60_000L

/**
 * Whether pictures can be read from [url]: a file, near or far. A playlist has no single file to
 * read, and what the app itself serves (torrents, Usenet) has only what was downloaded.
 */
internal fun canReadSeekThumbnails(url: String, streamType: String?): Boolean {
    if (url.startsWith("file:", ignoreCase = true) || url.startsWith("/")) return true
    if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) return false
    val address = url.substringAfter("://")
    val host = address.substringBefore('/').substringAfterLast('@').substringBefore(':').lowercase()
    if (host == "localhost" || host == "127.0.0.1") return false
    if (streamType?.lowercase() in setOf("hls", "dash", "m3u8", "mpd")) return false
    val path = address.lowercase()
    return ".m3u8" !in path && ".mpd" !in path
}

/** The picture of the point the user is seeking to, over the timeline. */
@Composable
internal fun BoxScope.SeekThumbnailOverlay(runtime: PlayerScreenRuntime, folded: Boolean) {
    val url = runtime.activeSourceUrl
    val durationMs = runtime.playbackSnapshot.durationMs
    val isReadable = remember(url, runtime.activeStreamType, runtime.activeTorrentInfoHash) {
        runtime.activeTorrentInfoHash == null && runtime.contentType != LIVE_TV_CONTENT_TYPE &&
            canReadSeekThumbnails(url, runtime.activeStreamType)
    }
    val positionMs = when {
        !isReadable || durationMs < MIN_DURATION_MS -> null
        runtime.isScrubbingTimeline -> runtime.scrubbingPositionMs
        else -> runtime.liveGestureFeedback?.seekPositionMs
    }
    var thumbnails by remember(url) { mutableStateOf<SeekThumbnails?>(null) }
    var frame by remember(url) { mutableStateOf<ImageBitmap?>(null) }
    DisposableEffect(url) {
        onDispose { thumbnails?.close() }
    }
    val step = positionMs?.let { it / STEP_MS }
    LaunchedEffect(url, step) {
        if (step == null) {
            frame = null
            return@LaunchedEffect
        }
        // Opened on the first seek, so that a video nobody seeks in is never read twice.
        val source = thumbnails ?: openSeekThumbnails(url, runtime.activeSourceHeaders)?.also { thumbnails = it }
            ?: return@LaunchedEffect
        // A finger still moving asks for no picture.
        delay(SETTLE_MS)
        source.frameAt(step * STEP_MS)?.let { frame = it }
    }

    val picture = frame ?: return
    if (positionMs == null) return
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = minOf(maxWidth * 0.32f, 220.dp)
        SeekThumbnailCard(
            picture = picture,
            positionMs = positionMs,
            width = width,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .absoluteOffset(x = seekThumbnailOffset(maxWidth, width, positionMs.toFloat() / durationMs))
                .padding(bottom = if (folded) 24.dp else 116.dp),
        )
    }
}

/** Keeps the card over the seek point without leaving the screen. */
internal fun seekThumbnailOffset(available: Dp, width: Dp, fraction: Float): Dp {
    val margin = 16.dp
    val last = (available - width - margin).coerceAtLeast(margin)
    return (available * fraction.coerceIn(0f, 1f) - width / 2).coerceIn(margin, last)
}

@Composable
private fun SeekThumbnailCard(picture: ImageBitmap, positionMs: Long, width: Dp, modifier: Modifier) {
    val shape = RoundedCornerShape(12.dp)
    Column(modifier = modifier.width(width), horizontalAlignment = Alignment.CenterHorizontally) {
        Image(
            bitmap = picture,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .width(width)
                .aspectRatio(16f / 9f)
                .clip(shape)
                .background(Color.Black)
                .border(1.dp, Color.White.copy(alpha = 0.6f), shape),
        )
        Text(
            text = formatPlaybackTime(positionMs),
            color = Color.White,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .padding(top = 4.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black.copy(alpha = 0.6f))
                .padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}
