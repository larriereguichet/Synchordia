package com.craftworks.music.chords

import fr.larriereguichet.chordpro.PlacedChord
import org.junit.Assert.assertEquals
import org.junit.Test

class ChordNowTest {
    private val chords = listOf(
        PlacedChord("Em", 0, null, null),
        PlacedChord("G", 12_000, 0, 0),
        PlacedChord("D", 13_000, 0, 8),
    )

    @Test
    fun theChordPlayingIsTheLastStruckAndTheNextOneFollows() {
        assertEquals(ChordNow(current = "G", next = "D", nextAtMs = 13_000), chordAt(chords, positionMs = 12_500))
    }

    @Test
    fun aChordIsPlayingFromTheMomentItIsStruck() {
        assertEquals(ChordNow(current = "D", next = null, nextAtMs = null), chordAt(chords, positionMs = 13_000))
    }

    @Test
    fun beforeTheFirstChordNoneIsPlaying() {
        val late = listOf(PlacedChord("G", 12_000, 0, 0))

        assertEquals(ChordNow(current = null, next = "G", nextAtMs = 12_000), chordAt(late, positionMs = 3_000))
    }

    @Test
    fun eachLineShowsItsOwnChordsInOrder() {
        assertEquals(mapOf(0 to listOf("G", "D")), chordNamesByLine(chords))
    }
}
