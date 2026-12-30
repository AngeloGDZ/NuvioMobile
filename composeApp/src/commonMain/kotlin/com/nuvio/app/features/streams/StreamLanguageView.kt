package com.nuvio.app.features.streams

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.stream_language_castellano
import nuvio.composeapp.generated.resources.stream_language_english
import nuvio.composeapp.generated.resources.stream_language_latino
import nuvio.composeapp.generated.resources.stream_language_other
import nuvio.composeapp.generated.resources.stream_language_spanish
import nuvio.composeapp.generated.resources.stream_language_subtitled
import nuvio.composeapp.generated.resources.stream_language_unknown
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The language picked last, kept between titles and app launches. Null shows every language. */
internal object StreamLanguageFilter {
    private const val STORAGE_KEY = "stream_language_filter"

    var selected by mutableStateOf<String?>(null)
        private set

    /** Counts the choices made on this device, for the settings sync. */
    val changes = MutableStateFlow(0)

    /** The choice kept in this profile, even before a source list was opened. */
    fun current(): StreamLanguage? = StreamLanguage.fromKey(StreamLinkCacheStorage.loadEntry(STORAGE_KEY))

    fun load() {
        selected = StreamLanguage.fromKey(StreamLinkCacheStorage.loadEntry(STORAGE_KEY))?.key
    }

    fun select(key: String?) {
        selected = key
        if (key == null) {
            StreamLinkCacheStorage.removeEntry(STORAGE_KEY)
        } else {
            StreamLinkCacheStorage.saveEntry(STORAGE_KEY, key)
        }
        changes.value++
    }
}

/** Keeps the last results, so returning to the list shows it at once and keeps its position. */
private object LanguageGroupingCache {
    private const val MAX_ENTRIES = 2
    private val lock = SynchronizedObject()
    private var entries: List<Pair<List<AddonStreamGroup>, Map<StreamLanguage, List<StreamItem>>>> = emptyList()

    fun get(groups: List<AddonStreamGroup>): Map<StreamLanguage, List<StreamItem>>? =
        synchronized(lock) { entries.firstOrNull { it.first === groups }?.second }

    fun put(groups: List<AddonStreamGroup>, value: Map<StreamLanguage, List<StreamItem>>) {
        synchronized(lock) {
            entries = (listOf(groups to value) + entries.filter { it.first !== groups }).take(MAX_ENTRIES)
        }
    }
}

/**
 * [state] with its groups being languages instead of addons, each sorted by quality. Only for
 * drawing: autoplay and the search itself keep working on the addon groups.
 */
@Composable
internal fun rememberLanguageView(state: StreamsUiState): StreamsUiState {
    remember { StreamLanguageFilter.apply { load() } }
    val sourceGroups = state.groups
    // The previous grouping stays on screen while results that just arrived are being sorted.
    val grouped by produceState(LanguageGroupingCache.get(sourceGroups), sourceGroups) {
        value = LanguageGroupingCache.get(sourceGroups) ?: withContext(Dispatchers.Default) {
            sourceGroups.groupedByLanguage().also { LanguageGroupingCache.put(sourceGroups, it) }
        }
    }
    val isLoading = state.isAnyLoading || sourceGroups.any { it.isLoading }
    if (!state.hasAnyStreams) return state.copy(selectedFilter = null, isAnyLoading = isLoading)

    val languages = grouped?.takeIf { it.isNotEmpty() }
        ?: return state.copy(groups = emptyList(), selectedFilter = null, isAnyLoading = true)
    val groups = languages.map { (language, streams) ->
        AddonStreamGroup(
            addonName = stringResource(language.labelResource),
            addonId = language.key,
            streams = streams,
        )
    }
    return state.copy(
        groups = groups,
        // A title without the remembered language shows everything and keeps the choice for the next.
        selectedFilter = StreamLanguageFilter.selected?.takeIf { key -> groups.any { it.addonId == key } },
        isAnyLoading = isLoading,
    )
}

/** With every language shown, a dual release is listed once, under the first of its languages. */
internal fun StreamsUiState.languageSections(): List<AddonStreamGroup> {
    if (selectedFilter != null) return filteredGroups
    val listed = mutableSetOf<StreamItem>()
    return groups.map { group -> group.copy(streams = group.streams.filter(listed::add)) }
}

internal val StreamLanguage.labelResource: StringResource
    get() = when (this) {
        StreamLanguage.LATINO -> Res.string.stream_language_latino
        StreamLanguage.CASTELLANO -> Res.string.stream_language_castellano
        StreamLanguage.SPANISH -> Res.string.stream_language_spanish
        StreamLanguage.ENGLISH -> Res.string.stream_language_english
        StreamLanguage.SUBTITLED -> Res.string.stream_language_subtitled
        StreamLanguage.OTHER -> Res.string.stream_language_other
        StreamLanguage.UNKNOWN -> Res.string.stream_language_unknown
    }
