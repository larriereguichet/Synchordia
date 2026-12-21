package com.craftworks.music.chords

import org.junit.Assert.assertEquals
import org.junit.Test

class ChordNowTest {
    private val chords = listOf(
        LyricChord("Em", 0),
        LyricChord("G", 12_000, 0),
        LyricChord("D", 13_000, 0, offset = 8),
    )

    @Test
    fun theChordPlayingIsTheLastStruckAndTheNextOneFollows() {
        assertEquals(ChordNow(current = "G", next = "D"), chordAt(chords, positionMs = 12_500))
    }

    @Test
    fun aChordIsPlayingFromTheMomentItIsStruck() {
        assertEquals(ChordNow(current = "D", next = null), chordAt(chords, positionMs = 13_000))
    }

    @Test
    fun beforeTheFirstChordNoneIsPlaying() {
        val late = listOf(LyricChord("G", 12_000, 0))

        assertEquals(ChordNow(current = null, next = "G"), chordAt(late, positionMs = 3_000))
    }
}
