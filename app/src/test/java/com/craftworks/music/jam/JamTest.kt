package com.craftworks.music.jam

import org.junit.Assert.assertEquals
import org.junit.Test

class JamTest {
    @Test
    fun aJamIsSlowedDownByTenPercentStepsToHalfSpeed() {
        assertEquals(0.9f, Jam(on = true).slower().speed, 0.001f)
        assertEquals(0.5f, Jam(on = true, speed = 0.5f).slower().speed, 0.001f)
    }

    @Test
    fun aJamIsSpedUpByTenPercentStepsToOneAndAHalf() {
        assertEquals(1.1f, Jam(on = true).faster().speed, 0.001f)
        assertEquals(1.5f, Jam(on = true, speed = 1.5f).faster().speed, 0.001f)
    }

    @Test
    fun aJamIsSilentWhateverTheSongsReplayGain() {
        assertEquals(0f, Jam(on = true).volume(replayGain = 0.8f), 0f)
        assertEquals(0.8f, Jam(on = false).volume(replayGain = 0.8f), 0f)
    }

    @Test
    fun outsideAJamTheSongPlaysAtItsOwnSpeed() {
        assertEquals(1f, Jam(on = false, speed = 0.7f).playbackSpeed, 0f)
        assertEquals(0.7f, Jam(on = true, speed = 0.7f).playbackSpeed, 0f)
    }

    @Test
    fun aSongsReplayGainIsAVolumeFromSilenceToFull() {
        assertEquals(1f, replayGainVolume(gainDb = 0f), 0.001f)
        assertEquals(0.1f, replayGainVolume(gainDb = -20f), 0.001f)
        assertEquals(1f, replayGainVolume(gainDb = 6f), 0.001f)
    }

    @Test
    fun aWaitInTheSongIsShorterInRealTimeWhenItPlaysFaster() {
        assertEquals(500L, realTimeMs(songMs = 750, speed = 1.5f))
        assertEquals(2_000L, realTimeMs(songMs = 1_000, speed = 0.5f))
    }
}
