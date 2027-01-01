package com.nuvio.app.features.downloads

/** Left free on the device: with a full storage, apps and Android itself stop working well. */
internal const val DOWNLOAD_SPACE_RESERVE_BYTES = 500L * 1024L * 1024L

/** What the downloads in progress still have to write. */
internal fun List<DownloadItem>.pendingDownloadBytes(): Long =
    filter { it.status == DownloadStatus.Downloading }
        .sumOf { item -> ((item.totalBytes ?: 0L) - item.downloadedBytes).coerceAtLeast(0L) }

/**
 * Whether [neededBytes] more fit. An unknown size or an unknown free space never blocks a download:
 * it is checked again once the server tells the size.
 */
internal fun downloadFits(
    neededBytes: Long?,
    freeBytes: Long?,
    pendingBytes: Long = 0L,
    releasedBytes: Long = 0L,
): Boolean {
    if (neededBytes == null || neededBytes <= 0L || freeBytes == null) return true
    return neededBytes + pendingBytes + DOWNLOAD_SPACE_RESERVE_BYTES <= freeBytes + releasedBytes
}

/** The download stopped before filling the device. Trying again without making room cannot help. */
internal class DownloadSpaceException(message: String) : IllegalStateException(message)
