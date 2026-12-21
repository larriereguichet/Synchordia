package com.craftworks.music.chords

import org.junit.Assert.assertEquals
import org.junit.Test

class ChordLineTest {
    private fun piece(text: Int, chord: Int? = null, endsWord: Boolean = false) = PieceSize(text, chord, endsWord)

    @Test
    fun aChordWiderThanItsPieceRunsOverTheTextAfterIt() {
        // the word's text left whole: nothing else has a chord
        val line = layoutChordLine(listOf(piece(10, chord = 30), piece(40, endsWord = true)), maxWidth = 500, gap = 12)

        assertEquals(listOf(0, 10), line.x)
        assertEquals(listOf(50), line.rowWidths)
    }

    @Test
    fun aChordWaitsUntilTheOneBeforeHasRoom() {
        // even two pieces further on: the text moves with it
        val line = layoutChordLine(
            listOf(piece(10, chord = 50), piece(10), piece(10, chord = 30, endsWord = true)),
            maxWidth = 500, gap = 12,
        )

        assertEquals(listOf(0, 10, 62), line.x)
        assertEquals(listOf(92), line.rowWidths)
    }

    @Test
    fun aRowIsAsWideAsItsLastChord() {
        // so that a centred or right-aligned line keeps it on screen
        val line = layoutChordLine(listOf(piece(10, chord = 40, endsWord = true)), maxWidth = 500, gap = 12)

        assertEquals(listOf(40), line.rowWidths)
    }

    @Test
    fun aLineWrapsBetweenWords() {
        val line = layoutChordLine(
            listOf(piece(30), piece(30, chord = 20, endsWord = true), piece(60, chord = 20, endsWord = true)),
            maxWidth = 100, gap = 12,
        )

        assertEquals(listOf(0, 0, 1), line.rows)
        assertEquals(listOf(0, 30, 0), line.x)
        assertEquals(listOf(60, 60), line.rowWidths)
    }

    @Test
    fun aChordOnTheNextRowIsNotHeldBackByTheLastRows() {
        val line = layoutChordLine(
            listOf(piece(90, chord = 95, endsWord = true), piece(10, chord = 10, endsWord = true)),
            maxWidth = 100, gap = 12,
        )

        assertEquals(listOf(0, 1), line.rows)
        assertEquals(listOf(0, 0), line.x)
    }

    @Test
    fun aRowStartedByAPieceWithNoWidthStillWraps() {
        val line = layoutChordLine(
            listOf(piece(0, chord = 10, endsWord = true), piece(120, endsWord = true)),
            maxWidth = 100, gap = 12,
        )

        assertEquals(listOf(0, 1), line.rows)
    }

    @Test
    fun aSyllablesChordAfterItHasAPlaceOfItsOwnBeforeTheWordEnds() {
        assertEquals(
            listOf(
                Slot(syllable = 0, chord = "G"), Slot(syllable = null, chord = "C", endsWord = true),
                Slot(syllable = 1, chord = null), Slot(syllable = 2, chord = null, endsWord = true),
            ),
            syllableSlots(listOf("Under ", "pa", "per "), listOf(SyllableChords("G", "C"), SyllableChords(), SyllableChords())),
        )
    }
}
