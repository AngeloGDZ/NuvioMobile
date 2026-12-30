package com.nuvio.app.features.player

import kotlin.math.roundToInt

private const val FULL_VOLUME = 0.999f

/**
 * Carries the volume gesture on past 100 %: from the device's full volume, up to 200 % raises the
 * player's own amplification. It only starts from full volume, so that turning the volume up in one
 * go stops at 100 % instead of ending in a sudden loud sound.
 */
internal class BoostedVolumeController(
    private val system: PlayerGestureController,
    private val amplificationDb: () -> Int,
    private val setAmplificationDb: (Int) -> Unit,
) : PlayerGestureController by system {
    private var startedAtFullVolume = false

    override fun currentVolume(): PlayerAudioLevel? {
        val level = system.currentVolume() ?: return null
        startedAtFullVolume = level.fraction >= FULL_VOLUME && !level.isMuted
        return if (startedAtFullVolume) level.copy(fraction = 1f + amplificationDb().toLevel()) else level
    }

    override fun setVolume(level: Float): PlayerAudioLevel? {
        if (!startedAtFullVolume) return system.setVolume(level)
        val db = ((level - 1f) * AUDIO_AMPLIFICATION_MAX_DB).roundToInt().coerceIn(0, AUDIO_AMPLIFICATION_MAX_DB)
        if (db != amplificationDb()) setAmplificationDb(db)
        val applied = system.setVolume(level.coerceAtMost(1f)) ?: return null
        return if (db > 0) applied.copy(fraction = 1f + db.toLevel()) else applied
    }

    private fun Int.toLevel(): Float = toFloat() / AUDIO_AMPLIFICATION_MAX_DB
}
