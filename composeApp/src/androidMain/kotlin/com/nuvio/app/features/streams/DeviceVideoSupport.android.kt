package com.nuvio.app.features.streams

import android.content.res.Resources
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Build
import kotlin.math.min

private val support by lazy { runCatching { readVideoSupport() }.getOrDefault(DeviceVideoSupport()) }

internal actual fun deviceVideoSupport(): DeviceVideoSupport = support

private fun readVideoSupport(): DeviceVideoSupport {
    val decoders = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { !it.isEncoder && it.isHardware() }
    fun tallest(mimeType: String): Int = decoders
        .filter { info -> info.supportedTypes.any { it.equals(mimeType, ignoreCase = true) } }
        .mapNotNull { runCatching { it.getCapabilitiesForType(mimeType).videoCapabilities }.getOrNull() }
        .maxOfOrNull { video ->
            listOf(3840 to 2160, 2560 to 1440, 1920 to 1080, 1280 to 720)
                .firstOrNull { (width, height) -> video.isSizeSupported(width, height) }
                ?.second ?: 0
        } ?: 0

    val metrics = Resources.getSystem().displayMetrics
    // A 1220p or 1440p phone screen already shows the difference; a 1080p one does not.
    val target = if (min(metrics.widthPixels, metrics.heightPixels) > 1200) 2160 else 1080
    val avc = tallest(MediaFormat.MIMETYPE_VIDEO_AVC)
    return DeviceVideoSupport(
        targetResolution = target,
        // Every Android device plays AVC; without a listed decoder nothing is known.
        maxAvc = if (avc > 0) avc else 2160,
        maxHevc = tallest(MediaFormat.MIMETYPE_VIDEO_HEVC),
        maxAv1 = tallest("video/av01"),
        dolbyVision = decoders.any { info -> info.supportedTypes.any { it.equals("video/dolby-vision", ignoreCase = true) } },
    )
}

private fun MediaCodecInfo.isHardware(): Boolean =
    if (Build.VERSION.SDK_INT >= 29) {
        isHardwareAccelerated
    } else {
        !name.startsWith("OMX.google.", ignoreCase = true) && !name.startsWith("c2.android.", ignoreCase = true)
    }
