package com.nuvio.app.features.streams

import kotlin.test.Test
import kotlin.test.assertEquals

class StreamLanguageTest {
    private fun languages(text: String) = detectStreamLanguages(text)

    @Test
    fun readsAudioLanguageFromReleaseNames() {
        assertEquals(setOf(StreamLanguage.LATINO), languages("Pelicula.2024.1080p.WEB-DL.LATINO.x264"))
        assertEquals(setOf(StreamLanguage.LATINO), languages("Pelicula 2024 1080p Español Latino"))
        assertEquals(setOf(StreamLanguage.LATINO), languages("Movie 2024 Spanish (Latin America)"))
        assertEquals(setOf(StreamLanguage.LATINO), languages("Movie 2024 1080p 🇲🇽"))
        assertEquals(setOf(StreamLanguage.CASTELLANO), languages("Pelicula 2024 1080p Castellano"))
        assertEquals(setOf(StreamLanguage.SPANISH), languages("Movie.2024.SPANISH.1080p.BluRay"))
        assertEquals(setOf(StreamLanguage.ENGLISH), languages("Movie 2024 1080p ENG"))
        assertEquals(setOf(StreamLanguage.OTHER), languages("Movie 2024 1080p TRUEFRENCH"))
        assertEquals(setOf(StreamLanguage.UNKNOWN), languages("Movie.2024.1080p.WEB-DL.x264-GRP"))
    }

    @Test
    fun dualReleasesBelongToEachLanguage() {
        assertEquals(
            setOf(StreamLanguage.LATINO, StreamLanguage.ENGLISH),
            languages("Movie 2024 1080p Dual-Lat English"),
        )
        assertEquals(
            setOf(StreamLanguage.LATINO, StreamLanguage.CASTELLANO, StreamLanguage.ENGLISH),
            languages("Movie 1080p Latino / Castellano / Ingles"),
        )
    }

    @Test
    fun subtitlesAreNotAudio() {
        assertEquals(setOf(StreamLanguage.SUBTITLED), languages("Movie 2024 1080p VOSE"))
        assertEquals(setOf(StreamLanguage.SUBTITLED), languages("Movie 2024 1080p Subs Latino"))
        assertEquals(setOf(StreamLanguage.SUBTITLED), languages("Movie 2024 1080p subtitulado"))
        assertEquals(
            setOf(StreamLanguage.ENGLISH, StreamLanguage.SUBTITLED),
            languages("Movie 2024 1080p English Sub Español"),
        )
        assertEquals(setOf(StreamLanguage.LATINO), languages("Movie 2024 1080p Latino Subs English"))
        assertEquals(setOf(StreamLanguage.UNKNOWN), languages("Movie 2024 1080p English Subs"))
    }

    @Test
    fun ordinaryWordsAreNotLanguages() {
        assertEquals(setOf(StreamLanguage.UNKNOWN), languages("The.Platform.2019.1080p"))
        assertEquals(setOf(StreamLanguage.UNKNOWN), languages("Castle.S01E01.720p"))
        assertEquals(setOf(StreamLanguage.UNKNOWN), languages("Flat.Earth.1080p"))
        assertEquals(setOf(StreamLanguage.UNKNOWN), languages("Cast.Away.2000.1080p"))
    }

    @Test
    fun usesLanguagesDeclaredByTheAddon() {
        assertEquals(setOf(StreamLanguage.LATINO), detectStreamLanguages("Movie 1080p", listOf("es-419")))
        assertEquals(setOf(StreamLanguage.ENGLISH), detectStreamLanguages("Movie 1080p", listOf("en")))
    }

    @Test
    fun ordersByQualityAcrossAddons() {
        fun stream(id: String, addon: String, text: String) =
            StreamItem(name = id, description = text, url = "https://example.com/$id", addonName = addon, addonId = addon)
        val groups = listOf(
            AddonStreamGroup(
                "A", "a",
                listOf(
                    stream("hd", "a", "Latino 720p WEB-DL 1.5 GB"),
                    stream("cam", "a", "Latino 2160p HDCAM 9 GB"),
                    stream("small", "a", "Latino 1080p WEB-DL 2 GB"),
                ),
            ),
            AddonStreamGroup(
                "B", "b",
                listOf(
                    stream("uhd", "b", "Latino 4K WEB-DL 14 GB"),
                    stream("big", "b", "Latino 1080p WEB-DL 6,5 GB"),
                    stream("remux", "b", "Latino 1080p BDRemux 20 GB"),
                    stream("eng", "b", "English 1080p"),
                ),
            ),
        )
        val result = groups.groupedByLanguage()
        assertEquals(listOf(StreamLanguage.LATINO, StreamLanguage.ENGLISH), result.keys.toList())
        assertEquals(
            listOf("uhd", "remux", "big", "small", "hd", "cam"),
            result.getValue(StreamLanguage.LATINO).map { it.name },
        )
    }
}
