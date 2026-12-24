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
    fun aJamIsSpedUpByTenPercentStepsBackToTheSongsOwnSpeed() {
        // played along with, a song is slowed down, never sped up
        assertEquals(0.8f, Jam(on = true, speed = 0.7f).faster().speed, 0.001f)
        assertEquals(1f, Jam(on = true).faster().speed, 0.001f)
    }

    @Test
    fun aSongsReplayGainIsAVolumeFromSilenceToFull() {
        assertEquals(1f, replayGainVolume(gainDb = 0f), 0.001f)
        assertEquals(0.1f, replayGainVolume(gainDb = -20f), 0.001f)
        assertEquals(1f, replayGainVolume(gainDb = 6f), 0.001f)
    }

    @Test
    fun aJamSilencesEachSongAndSlowsItDown() {
        assertEquals(JamPlayback(muted = true, speed = 0.7f), Jam(on = true, speed = 0.7f).playback(radio = false, jamChanged = false))
    }

    @Test
    fun aLiveRadioIsNeverJammed() {
        assertEquals(JamPlayback(muted = false, speed = 1f), Jam(on = true, speed = 0.7f).playback(radio = true, jamChanged = false))
    }

    @Test
    fun outsideAJamASongIsLeftAtTheSpeedItPlaysAt() {
        // set elsewhere, by a media controller say
        assertEquals(JamPlayback(muted = false, speed = null), Jam(on = false, speed = 0.7f).playback(radio = false, jamChanged = false))
    }

    @Test
    fun aJamTurnedOffGivesTheSongBackItsOwnSpeed() {
        assertEquals(JamPlayback(muted = false, speed = 1f), Jam(on = false, speed = 0.7f).playback(radio = false, jamChanged = true))
    }

    @Test
    fun aJamPlayingAStemLetsItBeHeard() {
        assertEquals(JamPlayback(muted = false, speed = 0.7f), Jam(on = true, speed = 0.7f).playback(radio = false, jamChanged = false, stem = true))
    }
}
