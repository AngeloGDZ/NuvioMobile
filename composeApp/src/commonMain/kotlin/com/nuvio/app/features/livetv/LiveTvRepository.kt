package com.nuvio.app.features.livetv

import co.touchlab.kermit.Logger
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.ManagedAddon
import com.nuvio.app.features.addons.buildAddonResourceUrl
import com.nuvio.app.features.addons.httpGetTextWithHeaders
import com.nuvio.app.features.addons.httpRequestRaw
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.streams.StreamLinkCacheStorage
import com.nuvio.app.features.streams.StreamParser
import com.nuvio.app.features.streams.YouTubeStreamResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class LiveTvUiState(
    val nationalGroup: String = "",
    val channels: List<LiveChannel> = emptyList(),
    val catalogs: List<LiveAddonCatalog> = emptyList(),
    val playlists: List<LivePlaylist> = emptyList(),
    val favorites: Set<String> = emptySet(),
    val hiddenCatalogs: Set<String> = emptySet(),
    val isLoading: Boolean = false,
    /** Names of the playlists and catalogs that could not be read. */
    val failedSources: List<String> = emptyList(),
    val guides: List<String> = emptyList(),
    val guide: LiveGuide = LiveGuide(),
    /** Channels opened last, the newest first. */
    val recents: List<String> = emptyList(),
    val hiddenChannels: Set<String> = emptySet(),
    val preferredSource: LiveSourceKind? = null,
    val channelSources: Map<String, LiveSourceKind> = emptyMap(),
    /** The last check of the channels, running or finished. */
    val check: LiveCheck? = null,
)

object LiveTvRepository {
    private const val STORAGE_KEY = "live_tv_settings"
    private const val SOURCE_TIMEOUT_MS = 12_000L
    // Finding a broadcast on YouTube takes several requests in a row.
    private const val OPEN_TIMEOUT_MS = 35_000L
    private const val MAX_CATALOG_PAGES = 10
    private const val GUIDE_TIMEOUT_MS = 60_000L
    private const val MAX_RECENTS = 8
    private const val CHECK_TIMEOUT_MS = 25_000L
    private const val CHECKS_AT_ONCE = 6
    private val log = Logger.withTag("LiveTv")
    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val pageHeaders = mapOf(
        "Accept" to "text/html,application/xhtml+xml",
        "Accept-Language" to "es-CL,es;q=0.9",
        "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36",
        // Without it, some regions get the cookie notice instead of the page.
        "Cookie" to "SOCS=CAI",
    )

    private val _uiState = MutableStateFlow(LiveTvUiState())
    val uiState: StateFlow<LiveTvUiState> = _uiState.asStateFlow()

    /** Counts the changes made on this device, for the settings sync. */
    val changes = MutableStateFlow(0)

    private var settings = LiveTvSettings()
    private var isLoaded = false
    private var loadJob: Job? = null
    private var checkJob: Job? = null

    /** Loads the active profile's sources. Called again whenever the installed add-ons change. */
    fun load(nationalGroup: String, addons: List<ManagedAddon>) {
        val loaded = stored()
        // Another profile: what the check finds must not be saved in this one.
        if (loaded != settings) cancelCheck()
        settings = loaded
        isLoaded = true
        _uiState.update { it.copy(nationalGroup = nationalGroup, catalogs = addons.liveCatalogs()) }
        refresh()
    }

    private fun stored(): LiveTvSettings = StreamLinkCacheStorage.loadEntry(STORAGE_KEY)
        ?.let { stored -> runCatching { json.decodeFromString<LiveTvSettings>(stored) }.getOrNull() }
        ?: LiveTvSettings()

    fun refresh() {
        loadJob?.cancel()
        val current = settings
        val catalogs = _uiState.value.catalogs
        val national = nationalChannels(_uiState.value.nationalGroup)
        _uiState.update {
            it.copy(
                channels = it.channels.ifEmpty { national },
                playlists = current.playlists,
                favorites = current.favorites.toSet(),
                hiddenCatalogs = current.hiddenCatalogs.toSet(),
                guides = current.guides,
                recents = current.recents,
                hiddenChannels = current.hiddenChannels.toSet(),
                preferredSource = current.preferredSource,
                channelSources = current.channelSources,
                isLoading = true,
                failedSources = emptyList(),
            )
        }
        loadJob = scope.launch {
            val playlistGuides = MutableStateFlow(emptyList<String>())
            val results = coroutineScope {
                val fromPlaylists = current.playlists.map { playlist ->
                    async {
                        playlist.name to attempt {
                            val text = get(playlist.url)
                            playlistGuides.update { it + parseM3uGuides(text) }
                            parseM3u(text, playlist.name)
                        }
                    }
                }
                val fromAddons = catalogs.filter { it.key !in current.hiddenCatalogs }.map { catalog ->
                    async { catalog.name to attempt { loadCatalog(catalog) } }
                }
                (fromPlaylists + fromAddons).awaitAll()
            }
            _uiState.update {
                it.copy(
                    channels = (national + results.flatMap { (_, channels) -> channels.orEmpty() }).distinctBy(LiveChannel::id),
                    isLoading = false,
                    failedSources = results.filter { (_, channels) -> channels.isNullOrEmpty() }.map { it.first },
                )
            }
            loadGuides(current.guides, playlistGuides.value)
        }
    }

    /** The channels are usable meanwhile: each guide adds its programmes when it arrives. */
    private suspend fun loadGuides(own: List<String>, fromPlaylists: List<String>) {
        var guide = LiveGuide()
        (own + fromPlaylists + INCLUDED_GUIDE).distinct().forEach { url ->
            val loaded = attempt(GUIDE_TIMEOUT_MS) { LiveTvGuideLoader.load(url) }
            if (loaded != null) {
                guide += loaded
                val merged = guide
                _uiState.update { it.copy(guide = merged) }
            } else if (url in own) {
                _uiState.update { it.copy(failedSources = (it.failedSources + url.guideLabel()).distinct()) }
            }
        }
    }

    fun addGuide(url: String) {
        val address = url.trim()
        if (address in settings.guides) return
        save(settings.copy(guides = settings.guides + address))
        refresh()
    }

    fun removeGuide(url: String) {
        save(settings.copy(guides = settings.guides - url))
        refresh()
    }

    fun rememberOpened(channel: LiveChannel) {
        val recents = (listOf(channel.id) + (settings.recents - channel.id)).take(MAX_RECENTS)
        if (recents == settings.recents) return
        save(settings.copy(recents = recents))
        _uiState.update { it.copy(recents = recents) }
    }

    /** The profile's settings as other devices need them; what was opened here stays here. */
    fun exportForSync(): String = json.encodeToString(stored().copy(recents = emptyList()))

    fun importFromSync(payload: String) {
        val remote = runCatching { json.decodeFromString<LiveTvSettings>(payload) }.getOrNull() ?: return
        val local = stored()
        val merged = remote.copy(recents = local.recents)
        if (merged == local) return
        StreamLinkCacheStorage.saveEntry(STORAGE_KEY, json.encodeToString(merged))
        if (!isLoaded) return
        settings = merged
        refresh()
    }

    fun addPlaylist(name: String, url: String) {
        val address = url.trim()
        if (settings.playlists.any { it.url == address }) return
        val label = name.trim().ifBlank { address.substringAfter("://").substringBefore('/') }
        save(settings.copy(playlists = settings.playlists + LivePlaylist(label, address)))
        refresh()
    }

    fun removePlaylist(playlist: LivePlaylist) {
        save(settings.copy(playlists = settings.playlists - playlist))
        refresh()
    }

    fun setCatalogVisible(catalog: LiveAddonCatalog, visible: Boolean) {
        val hidden = settings.hiddenCatalogs - catalog.key
        save(settings.copy(hiddenCatalogs = if (visible) hidden else hidden + catalog.key))
        refresh()
    }

    fun toggleFavorite(channel: LiveChannel) {
        val favorites = settings.favorites
        save(settings.copy(favorites = if (channel.id in favorites) favorites - channel.id else favorites + channel.id))
        _uiState.update { it.copy(favorites = settings.favorites.toSet()) }
    }

    fun setChannelHidden(channel: LiveChannel, hidden: Boolean) {
        val others = settings.hiddenChannels - channel.id
        saveHidden(if (hidden) others + channel.id else others)
    }

    fun showAllChannels() = saveHidden(emptyList())

    private fun saveHidden(hidden: List<String>) {
        save(settings.copy(hiddenChannels = hidden))
        _uiState.update { it.copy(hiddenChannels = hidden.toSet()) }
    }

    fun setPreferredSource(kind: LiveSourceKind?) {
        save(settings.copy(preferredSource = kind))
        _uiState.update { it.copy(preferredSource = kind) }
    }

    /** Null makes [channel] follow the general preference again. */
    fun setChannelSource(channel: LiveChannel, kind: LiveSourceKind?) {
        val others = settings.channelSources - channel.id
        save(settings.copy(channelSources = if (kind == null) others else others + (channel.id to kind)))
        _uiState.update { it.copy(channelSources = settings.channelSources) }
    }

    /** Opens every channel that is not hidden, without playing it, and hides the ones that fail. */
    fun checkChannels() {
        if (checkJob?.isActive == true) return
        val channels = _uiState.value.let { state -> state.channels.filter { it.id !in state.hiddenChannels } }
        if (channels.isEmpty()) return
        _uiState.update { it.copy(check = LiveCheck(done = 0, total = channels.size)) }
        checkJob = scope.launch {
            val turns = Semaphore(CHECKS_AT_ONCE)
            val failed = coroutineScope {
                channels.map { channel ->
                    async {
                        turns.withPermit {
                            val opens = resolve(channel)?.let { attempt(CHECK_TIMEOUT_MS) { deliversVideo(it, ::fetch) } }
                            _uiState.update { it.copy(check = it.check?.let { check -> check.copy(done = check.done + 1) }) }
                            channel.id.takeIf { opens != true }
                        }
                    }
                }.awaitAll().filterNotNull()
            }
            val result = LiveCheck(channels.size, channels.size, isRunning = false, failed = failed.size)
            if (failed.isNotEmpty() && !result.nothingAnswered) {
                saveHidden((settings.hiddenChannels + failed).distinct())
            }
            _uiState.update { it.copy(check = result) }
        }
    }

    fun cancelCheck() {
        checkJob?.cancel()
        checkJob = null
        _uiState.update { it.copy(check = null) }
    }

    private suspend fun fetch(url: String, headers: Map<String, String>, maxBytes: Int): LiveResponse? {
        val response = httpRequestRaw(
            method = "GET",
            url = url,
            headers = mapOf("Accept" to "*/*") + headers,
            body = "",
            maxResponseBodyBytes = maxBytes,
        )
        return if (response.status in 200..299) LiveResponse(response.url, response.bodyBytes) else null
    }

    /** The first source of [channel] that is on air, the preferred kind before the others, or null when none answers. */
    suspend fun resolve(channel: LiveChannel): LiveStream? = withContext(Dispatchers.Default) {
        val preferred = settings.channelSources[channel.id] ?: settings.preferredSource
        channel.sourcesPreferring(preferred).firstNotNullOfOrNull { source ->
            attempt(if (source is LiveSource.Direct) SOURCE_TIMEOUT_MS else OPEN_TIMEOUT_MS) {
                when (source) {
                    is LiveSource.Direct -> resolveDirect(source, isOnlySource = channel.sources.size == 1)
                    is LiveSource.YouTube -> resolveYouTube(source.url)
                    is LiveSource.Addon -> resolveAddon(source)
                }
            }
        }
    }

    private suspend fun resolveDirect(source: LiveSource.Direct, isOnlySource: Boolean): LiveStream? {
        val stream = LiveStream(source.url, source.headers)
        // With nothing to fall back to, the player finds out by itself, and it opens formats that are
        // not a text playlist.
        if (isOnlySource || !source.url.substringBefore('?').endsWith(".m3u8", ignoreCase = true)) return stream
        return stream.takeIf { deliversVideo(it, ::fetch) }
    }

    private suspend fun resolveYouTube(url: String): LiveStream? {
        val livePage = youTubeLivePage(url)
        val videoId = if (livePage == null) youTubeVideoId(url) else parseLiveVideoId(get(livePage, pageHeaders))
        return videoId?.let { resolveVideo(it) }
    }

    private suspend fun resolveVideo(videoId: String): LiveStream? =
        YouTubeStreamResolver.Default
            .resolve(StreamItem(ytId = videoId, addonName = "YouTube", addonId = "youtube"))
            ?.url?.let { LiveStream(it) }

    private suspend fun resolveAddon(source: LiveSource.Addon): LiveStream? {
        val payload = get(buildAddonResourceUrl(source.manifestUrl, "stream", source.type, source.channelId))
        return StreamParser.parse(payload, addonName = source.addonName, addonId = source.addonId)
            .firstNotNullOfOrNull { stream -> stream.toLiveStream() }
    }

    private suspend fun StreamItem.toLiveStream(): LiveStream? {
        url?.takeIf { it.startsWith("http", ignoreCase = true) }?.let { address ->
            return if (isYouTubeUrl(address)) {
                resolveYouTube(address)
            } else {
                LiveStream(address, behaviorHints.proxyHeaders?.request.orEmpty())
            }
        }
        return ytId?.let { resolveVideo(it) }
    }

    private suspend fun loadCatalog(catalog: LiveAddonCatalog): List<LiveChannel> {
        val channels = LinkedHashMap<String, LiveChannel>()
        for (page in 0 until MAX_CATALOG_PAGES) {
            val url = buildAddonResourceUrl(
                manifestUrl = catalog.manifestUrl,
                resource = "catalog",
                type = catalog.type,
                id = catalog.catalogId,
                extraPathSegment = if (page == 0) null else "skip=${channels.size}",
            )
            val before = channels.size
            parseAddonChannels(get(url), catalog).forEach { channels[it.id] = it }
            if (!catalog.supportsPaging || channels.size == before) break
        }
        return channels.values.toList()
    }

    private suspend fun get(url: String, headers: Map<String, String> = emptyMap()): String =
        httpGetTextWithHeaders(url, mapOf("Accept" to "*/*") + headers)

    /** Null when [block] fails or takes too long, so one broken source never hides the others. */
    private suspend fun <T : Any> attempt(
        timeoutMs: Long = SOURCE_TIMEOUT_MS,
        block: suspend () -> T?,
    ): T? = try {
        withTimeoutOrNull(timeoutMs) { block() }
    } catch (error: CancellationException) {
        throw error
    } catch (error: Throwable) {
        log.w { "Live TV source failed: ${error::class.simpleName}" }
        null
    }

    private fun save(value: LiveTvSettings) {
        settings = value
        StreamLinkCacheStorage.saveEntry(STORAGE_KEY, json.encodeToString(value))
        changes.value++
    }

    fun ensureAddonsLoaded() = AddonRepository.initialize()
}

/** The server of a guide or playlist. Its full link may hold a password. */
internal fun String.guideLabel(): String = substringAfter("://").substringBefore('/').substringAfterLast('@')

private val liveCatalogTypes = setOf("tv", "channel")

internal fun List<ManagedAddon>.liveCatalogs(): List<LiveAddonCatalog> =
    filter { it.isActive }.flatMap { addon ->
        val manifest = addon.manifest ?: return@flatMap emptyList()
        manifest.catalogs
            .filter { catalog ->
                catalog.type.lowercase() in liveCatalogTypes &&
                    // A catalog that needs a search or a genre has nothing to list by itself.
                    catalog.extra.none { it.isRequired } && catalog.extraRequired.isEmpty()
            }
            .map { catalog ->
                LiveAddonCatalog(
                    key = "${manifest.id}:${catalog.type}:${catalog.id}",
                    manifestUrl = addon.manifestUrl,
                    addonId = manifest.id,
                    addonName = addon.displayTitle,
                    type = catalog.type,
                    catalogId = catalog.id,
                    name = catalog.name,
                    supportsPaging = catalog.extra.any { it.name == "skip" },
                )
            }
    }
