package com.nuvio.app.features.downloads

internal expect object DownloadsStorage {
    fun loadPayload(): String?
    fun savePayload(payload: String)

    /** Null until the user chooses. It belongs to the device, not to a profile. */
    fun loadWifiOnly(): Boolean?
    fun saveWifiOnly(enabled: Boolean)
}
