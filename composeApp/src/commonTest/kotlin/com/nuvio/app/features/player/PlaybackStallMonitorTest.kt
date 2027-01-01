package com.nuvio.app.features.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlaybackStallMonitorTest {
    private val monitor = PlaybackStallMonitor()
    private var now = 0L
    private var position = 60_000L

    private fun play(seconds: Int) = List(seconds) {
        now += 1_000; position += 1_000
        monitor.onTick(now, false, position, position + 5_000)
    }

    private fun load(seconds: Int, arrivingMs: Long = 0) = List(seconds) { second ->
        now += 1_000
        monitor.onTick(now, true, position, position + second * arrivingMs)
    }

    private fun List<PlaybackStallAction>.acted() = filter { it != PlaybackStallAction.None }

    @Test
    fun aShortPauseIsLeftToTheEngine() {
        play(10)
        assertTrue(load(20).acted().isEmpty())
        assertTrue(play(30).acted().isEmpty())
    }

    @Test
    fun reopensASilentConnectionAndThenOffersALighterSourceOnce() {
        play(10)
        assertEquals(listOf(PlaybackStallAction.Reopen), load(40).acted())
        assertEquals(listOf(PlaybackStallAction.OfferLighter), load(100).acted())
    }

    @Test
    fun aSlowConnectionThatKeepsArrivingIsNotReopened() {
        play(10)
        assertEquals(listOf(PlaybackStallAction.OfferLighter), load(60, arrivingMs = 400).acted())
    }

    @Test
    fun repeatedStopsOfferALighterSource() {
        play(10)
        assertTrue(load(5).acted().isEmpty()); play(20)
        assertTrue(load(5).acted().isEmpty()); play(20)
        assertEquals(listOf(PlaybackStallAction.OfferLighter), load(5).acted())
    }

    @Test
    fun stopsFarApartDoNotAddUp() {
        repeat(4) {
            play(200)
            assertTrue(load(5).acted().isEmpty())
        }
    }

    @Test
    fun loadingAfterASeekDoesNotCountAsAStop() {
        play(10)
        repeat(5) {
            position += 120_000
            assertTrue(load(5).acted().isEmpty())
            play(5)
        }
    }

    @Test
    fun pausingStartsOver() {
        play(10); load(20); monitor.onIdle(); now += 600_000
        assertTrue(load(20).acted().isEmpty())
    }

    @Test
    fun loadsFurtherAheadOnWifiThanOnMobileData() {
        val wifi = streamBufferPlan(maxHeapMb = 512, metered = false)
        assertEquals(180_000, wifi.maxBufferMs)
        assertEquals(256, wifi.targetBufferMb)
        assertEquals(50_000, streamBufferPlan(512, metered = true).maxBufferMs)
        assertNull(streamBufferPlan(256, metered = false).targetBufferMb)
        assertEquals(320, streamBufferPlan(1024, metered = false).targetBufferMb)
    }

    @Test
    fun onlyConnectionProblemsAreRetriedForLong() {
        assertTrue(keepsRetryingStartedStream(null, 25))
        assertTrue(keepsRetryingStartedStream(503, 3))
        assertFalse(keepsRetryingStartedStream(403, 4))
    }
}
