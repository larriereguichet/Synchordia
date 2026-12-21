package com.craftworks.music.chords

import com.craftworks.music.data.model.Lyric
import com.craftworks.music.data.model.LyricsLine
import com.craftworks.music.data.model.LyricsRole
import fr.larriereguichet.chordpro.PlacedChord
import org.junit.Assert.assertEquals
import org.junit.Test

// The lyrics here are invented: this repository is public, a real song's words are not ours to publish.
class ChordsOverTest {
    private val g = ChordOver(0, "G")
    private val d = ChordOver(14, "D")

    @Test
    fun aLineIsCutIntoItsWords() {
        assertEquals(listOf("Under ", "a ", "paper ", "moon"), piecesOf("Under a paper moon", listOf(g, d)))
    }

    @Test
    fun aWordIsCutWhereAChordFallsInsideIt() {
        assertEquals(listOf("Pa", "per ", "moon"), piecesOf("Paper moon", listOf(ChordOver(2, "D"))))
    }

    @Test
    fun eachChordIsOverThePieceItFallsOn() {
        assertEquals(listOf("G", null, null, "D"), chordsOver(listOf("Under ", "a ", "paper ", "moon"), listOf(g, d)))
    }

    @Test
    fun aChordOnASpaceIsOverTheWordAfterIt() {
        val pieces = piecesOf("Under a moon", listOf(ChordOver(5, "C")))

        assertEquals(listOf("Under ", "a ", "moon"), pieces)
        assertEquals(listOf(null, "C", null), chordsOver(pieces, listOf(ChordOver(5, "C"))))
    }

    @Test
    fun chordsFallingOnOnePieceAreAllOverIt() {
        // a syllable, which word-synced lyrics do not cut
        assertEquals(listOf("G C", null), chordsOver(listOf("Under ", "a"), listOf(g, ChordOver(2, "C"))))
    }

    @Test
    fun aChordAfterTheLastWordIsOverIt() {
        assertEquals(listOf("D"), chordsOver(listOf("moon"), listOf(ChordOver(4, "D"))))
    }

    @Test
    fun aLinesChordsGoToThePartsTheyAreSungOn() {
        // its main parts read as one text, "Under a b", which the chords' offsets are into
        val line = LyricsLine(
            startMs = 1_000,
            lines = listOf(Lyric("Under"), Lyric("(ooh)", role = LyricsRole.BG), Lyric("a b")),
        )
        val chords = listOf(
            PlacedChord("G", 1_000, 0, 0), PlacedChord("C", 2_000, 0, 5), PlacedChord("D", 3_000, 0, 8),
            PlacedChord("Em", 0, null, null),
        )

        assertEquals(
            // the C on the space between two parts, so on the word after it
            mapOf(0 to listOf(listOf(ChordOver(0, "G")), emptyList(), listOf(ChordOver(0, "C"), ChordOver(2, "D")))),
            chordsOverLines(listOf(line), chords),
        )
    }
}
