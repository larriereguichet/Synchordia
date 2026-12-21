package fr.larriereguichet.chordpro

import org.junit.Assert.assertEquals
import org.junit.Test

// The lyrics here are invented: this repository is public, a real song's words are not ours to publish.
class PlacedChordsTest {

    @Test
    fun aSungChordIsPlacedOnItsSyncedLineAtTheCharacterItSitsOn() {
        val song = "[G]Under a [D]paper moon\n[C]Over a river"
        val lyrics = listOf(
            SyncedLine(startMs = 12_000, text = "Under a paper moon"),
            SyncedLine(startMs = 16_000, text = "over a  river"),
        )

        assertEquals(
            listOf(
                PlacedChord("G", atMs = 12_000, line = 0, offset = 0),
                PlacedChord("D", atMs = 13_777, line = 0, offset = 8),
                PlacedChord("C", atMs = 16_000, line = 1, offset = 0),
            ),
            placedChords(song, lyrics, songEndMs = 20_000),
        )
    }

    @Test
    fun anUnsungChordHasNoLine() {
        val song = "[Em]\n[G]Under a paper moon"
        val lyrics = listOf(SyncedLine(startMs = 12_000, text = "Under a paper moon"))

        assertEquals(
            listOf(
                PlacedChord("Em", atMs = 0, line = null, offset = null),
                PlacedChord("G", atMs = 12_000, line = 0, offset = 0),
            ),
            placedChords(song, lyrics, songEndMs = 20_000),
        )
    }
}
