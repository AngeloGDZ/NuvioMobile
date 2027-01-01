package com.nuvio.app.features.downloads

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Whether downloads wait for Wi-Fi. On by default, since a movie takes several gigabytes. */
internal object DownloadNetworkSettings {
    private val _wifiOnly = MutableStateFlow(true)
    val wifiOnly: StateFlow<Boolean> = _wifiOnly.asStateFlow()

    fun load() {
        _wifiOnly.value = isWifiOnly()
    }

    /** Read from storage each time, as the background transfer may run before the app was opened. */
    fun isWifiOnly(): Boolean =
        DownloadsPlatformDownloader.supportsWifiOnly && (DownloadsStorage.loadWifiOnly() ?: true)

    fun setWifiOnly(enabled: Boolean) {
        if (enabled == isWifiOnly()) return
        DownloadsStorage.saveWifiOnly(enabled)
        _wifiOnly.value = enabled
        DownloadsRepository.restartActiveDownloads()
    }

    fun isWaitingForWifi(): Boolean = isWifiOnly() && !DownloadsPlatformDownloader.isOnUnmeteredNetwork()
}

private const val NETWORK_CHECK_INTERVAL_MS = 3_000L

@Composable
internal fun rememberWaitingForWifi(): Boolean {
    val wifiOnly by DownloadNetworkSettings.wifiOnly.collectAsStateWithLifecycle()
    val waiting by produceState(DownloadNetworkSettings.isWaitingForWifi(), wifiOnly) {
        while (true) {
            value = DownloadNetworkSettings.isWaitingForWifi()
            delay(NETWORK_CHECK_INTERVAL_MS)
        }
    }
    return waiting
}
