package com.nuvio.app.features.player

import kotlin.test.Test
import kotlin.test.assertEquals

class PlayerVolumeBoostTest {
    private var volume = 0.5f
    private var db = 0
    private val system = object : PlayerGestureController {
        override fun currentBrightness() = 0.5f
        override fun setBrightness(level: Float) = level
        override fun currentVolume() = PlayerAudioLevel(volume, volume == 0f)
        override fun setVolume(level: Float): PlayerAudioLevel {
            volume = level.coerceIn(0f, 1f)
            return currentVolume()
        }
    }
    private val controller = BoostedVolumeController(system, { db }, { db = it })

    @Test
    fun aSingleSwipeStopsAtFullVolume() {
        controller.currentVolume()
        assertEquals(1f, controller.setVolume(1.8f)?.fraction)
        assertEquals(0, db)
    }

    @Test
    fun goesPastFullVolumeFromThere() {
        volume = 1f
        assertEquals(1f, controller.currentVolume()?.fraction)
        assertEquals(1.5f, controller.setVolume(1.5f)?.fraction)
        assertEquals(5, db)
        assertEquals(1.5f, controller.currentVolume()?.fraction)
        assertEquals(2f, controller.setVolume(3f)?.fraction)
        assertEquals(10, db)
    }

    @Test
    fun loweringTakesTheBoostAwayFirst() {
        volume = 1f
        db = 4
        controller.currentVolume()
        assertEquals(1.1f, controller.setVolume(1.1f)?.fraction)
        assertEquals(1f, volume)
        assertEquals(0.7f, controller.setVolume(0.7f)?.fraction)
        assertEquals(0, db)
    }

    @Test
    fun keepsAnAmplificationSetWithTheVolumeDown() {
        db = 3
        assertEquals(0.5f, controller.currentVolume()?.fraction)
        controller.setVolume(0.6f)
        assertEquals(3, db)
    }
}
