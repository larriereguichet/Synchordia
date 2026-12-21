package com.craftworks.music.chords

import org.junit.Assert.assertEquals
import org.junit.Test

// The lyrics here are invented: this repository is public, a real song's words are not ours to publish.
class ChordsOverTest {
    private fun on(offset: Int, chord: String) = LyricChord(chord, atMs = 0, line = 0, offset = offset)
    private val g = on(0, "G")
    private val d = on(14, "D")

    @Test
    fun aLineIsCutIntoItsWords() {
        assertEquals(
            listOf(listOf("Under "), listOf("a "), listOf("paper "), listOf("moon")),
            piecesOf("Under a paper moon", listOf(g, d)),
        )
    }

    @Test
    fun aWordIsCutWhereAChordFallsInsideIt() {
        assertEquals(listOf(listOf("Pa", "per "), listOf("moon")), piecesOf("Paper moon", listOf(on(2, "D"))))
    }

    @Test
    fun eachChordIsOverThePieceItFallsOn() {
        assertEquals(listOf("G", null, null, "D"), chordsOver(listOf("Under ", "a ", "paper ", "moon"), listOf(g, d)))
    }

    @Test
    fun aChordOnASpaceIsBetweenTheWords() {
        // struck at the end of the word before, which the space belongs to
        val c = on(5, "C")
        val pieces = piecesOf("Under a moon", listOf(c))

        assertEquals(listOf(listOf("Under", " "), listOf("a "), listOf("moon")), pieces)
        assertEquals(listOf(null, "C", null, null), chordsOver(pieces.flatten(), listOf(c)))
    }

    @Test
    fun chordsFallingOnOnePieceAreAllOverIt() {
        assertEquals(listOf("G C", null), chordsOver(listOf("Under ", "a"), listOf(g, on(2, "C"))))
    }

    @Test
    fun aChordAfterTheLastPieceIsOverIt() {
        assertEquals(listOf("D"), chordsOver(listOf("moon"), listOf(on(4, "D"))))
    }

    @Test
    fun aSyllablesChordsAreOnItsLettersOrAfterIt() {
        // word-synced lyrics, whose syllables are not cut: a chord on the space after one, or past
        // the text's end, after it
        assertEquals(
            listOf(SyllableChords("G", "C"), SyllableChords(), SyllableChords(), SyllableChords("D"), SyllableChords(after = "A")),
            chordsOnSyllables(listOf("Under ", "a ", "pa", "per ", "moon"), listOf(g, on(5, "C"), on(10, "D"), on(18, "A"))),
        )
    }

    @Test
    fun aChordAfterTheLastWordIsAfterIt() {
        val pieces = piecesOf("moon", listOf(on(4, "D")))

        assertEquals(listOf(listOf("moon", "")), pieces)
        assertEquals(listOf(null, "D"), chordsOver(pieces.flatten(), listOf(on(4, "D"))))
    }

}
