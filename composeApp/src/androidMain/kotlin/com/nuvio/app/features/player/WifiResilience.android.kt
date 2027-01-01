package com.nuvio.app.features.player

import android.content.Context
import android.net.ConnectivityManager
import android.net.wifi.WifiManager
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Waits for the connection to come back once [started] is set, instead of giving up after a few
 * tries. A source that never played still fails fast, so that another one can take its place.
 */
@UnstableApi
internal class StartedStreamErrorPolicy(private val started: AtomicBoolean) : DefaultLoadErrorHandlingPolicy() {
    override fun getMinimumLoadableRetryCount(dataType: Int): Int {
        val standard = super.getMinimumLoadableRetryCount(dataType)
        return if (started.get()) maxOf(standard, STARTED_STREAM_MIN_RETRIES) else standard
    }

    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
        val status = (loadErrorInfo.exception as? HttpDataSource.InvalidResponseCodeException)?.responseCode
        if (started.get() && !keepsRetryingStartedStream(status, loadErrorInfo.errorCount)) return C.TIME_UNSET
        return super.getRetryDelayMsFor(loadErrorInfo)
    }
}

internal fun Context.isOnMeteredNetwork(): Boolean =
    (getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager)?.isActiveNetworkMetered ?: false

/**
 * Keeps the Wi-Fi radio from saving power while a video plays. Its naps delay the packets, which
 * shows up as latency peaks.
 */
@Composable
internal fun KeepWifiAwake(active: Boolean) {
    val context = LocalContext.current.applicationContext
    val lock = remember(context) {
        @Suppress("DEPRECATION")
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            WifiManager.WIFI_MODE_FULL_LOW_LATENCY
        } else {
            WifiManager.WIFI_MODE_FULL_HIGH_PERF
        }
        runCatching {
            (context.getSystemService(Context.WIFI_SERVICE) as? WifiManager)
                ?.createWifiLock(mode, "Butaca:playback")
                ?.apply { setReferenceCounted(false) }
        }.getOrNull()
    }
    DisposableEffect(lock, active) {
        if (active) runCatching { lock?.acquire() }
        onDispose { runCatching { if (lock?.isHeld == true) lock.release() } }
    }
}
