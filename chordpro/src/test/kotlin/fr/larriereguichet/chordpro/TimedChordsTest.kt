package fr.larriereguichet.chordpro

import org.junit.Assert.assertEquals
import org.junit.Test

// The lyrics here are invented: this repository is public, a real song's words are not ours to publish.
class TimedChordsTest {
    @Test
    fun aChordAtTheStartOfALineSoundsWhenTheLineIsSung() {
        val song = "[G]Under a paper moon"
        val lyrics = listOf(SyncedLine(startMs = 12_000, text = "Under a paper moon"))

        assertEquals(listOf(TimedChord("G", atMs = 12_000)), timedChords(song, lyrics))
    }

    @Test
    fun aChordWithinALineSoundsWithTheWordItSitsOn() {
        val song = "[G]Under a [D]paper moon"
        val words = listOf(
            SyncedWord(12_000, "Under "), SyncedWord(12_400, "a "),
            SyncedWord(12_700, "paper "), SyncedWord(13_300, "moon"),
        )
        val lyrics = listOf(SyncedLine(startMs = 12_000, text = "Under a paper moon", words = words))

        assertEquals(
            listOf(TimedChord("G", atMs = 12_000), TimedChord("D", atMs = 12_700)),
            timedChords(song, lyrics),
        )
    }

    @Test
    fun withoutWordTimingsAChordWithinALineIsPlacedByItsShareOfTheLine() {
        val song = "Under a [D]paper moon\n[A]Over a river"
        val lyrics = listOf(
            SyncedLine(startMs = 12_000, text = "Under a paper moon"),
            SyncedLine(startMs = 16_000, text = "Over a river"),
        )

        // [D] sits on the 9th of 18 characters: 8/18 of the 4 s until the next line
        assertEquals(
            listOf(TimedChord("D", atMs = 13_777), TimedChord("A", atMs = 16_000)),
            timedChords(song, lyrics),
        )
    }

    @Test
    fun directivesCommentsAndBlankLinesAreNotSungLines() {
        val song = """
            {title: Paper Moon}
            {capo: 2}
            # verse one

            [G]Under a paper moon

            {comment: softly}
            [A]Over a river
        """.trimIndent()
        val lyrics = listOf(
            SyncedLine(startMs = 12_000, text = "Under a paper moon"),
            SyncedLine(startMs = 16_000, text = "Over a river"),
        )

        assertEquals(
            listOf(TimedChord("G", atMs = 12_000), TimedChord("A", atMs = 16_000)),
            timedChords(song, lyrics),
        )
    }

    @Test
    fun aSungLineTheLyricsLackTakesTheSecondHalfOfTheLineBefore() {
        val song = "[G]Under a paper moon\n[E]A line the lyrics forgot\n[A]Over a river"
        val lyrics = listOf(
            SyncedLine(startMs = 12_000, text = "Under a paper moon"),
            SyncedLine(startMs = 16_000, text = "Over a river"),
        )

        assertEquals(
            listOf(TimedChord("G", atMs = 12_000), TimedChord("E", 14_000), TimedChord("A", atMs = 16_000)),
            timedChords(song, lyrics),
        )
    }

    @Test
    fun aLyricsLineTheSongLacksIsPassedOver() {
        val song = "[G]Under a paper moon\n[A]Over a river"
        val lyrics = listOf(
            SyncedLine(startMs = 12_000, text = "Under a paper moon"),
            SyncedLine(startMs = 14_000, text = "Oh, oh, oh"),
            SyncedLine(startMs = 16_000, text = "Over a river"),
        )

        assertEquals(
            listOf(TimedChord("G", atMs = 12_000), TimedChord("A", atMs = 16_000)),
            timedChords(song, lyrics),
        )
    }

    @Test
    fun anIntroOfChordsAloneIsSpreadUntilTheFirstSungLine() {
        val song = "[G] [D]\n[G]Under a paper moon"
        val lyrics = listOf(SyncedLine(startMs = 12_000, text = "Under a paper moon"))

        assertEquals(
            listOf(TimedChord("G", 0), TimedChord("D", 6_000), TimedChord("G", 12_000)),
            timedChords(song, lyrics),
        )
    }

    @Test
    fun theLastLineLastsAsLongAsTheOneBeforeAndTheOutroUntilTheSongEnds() {
        val song = "[G]Under a paper moon\n[A]Over a [D]river\n[C] [G]"
        val lyrics = listOf(
            SyncedLine(startMs = 12_000, text = "Under a paper moon"),
            SyncedLine(startMs = 16_000, text = "Over a river"),
        )

        // the last line ends at 20 s; [D] sits on the 8th of its 12 characters
        assertEquals(
            listOf(
                TimedChord("G", 12_000), TimedChord("A", 16_000), TimedChord("D", 18_333),
                TimedChord("C", 20_000), TimedChord("G", 25_000),
            ),
            timedChords(song, lyrics, songEndMs = 30_000),
        )
    }

    @Test
    fun aGridSpreadsItsChordsByTheirBeats() {
        val song = """
            {start_of_grid}
            | G . . . | D . C . |
            | % |
            {end_of_grid}
            [G]Under a paper moon
        """.trimIndent()
        val lyrics = listOf(SyncedLine(startMs = 12_000, text = "Under a paper moon"))

        // 12 beats before the first line, one a second; % plays "D . C ." again
        assertEquals(
            listOf(
                TimedChord("G", 0), TimedChord("D", 4_000), TimedChord("C", 6_000),
                TimedChord("D", 8_000), TimedChord("C", 10_000), TimedChord("G", 12_000),
            ),
            timedChords(song, lyrics),
        )
    }

    @Test
    fun aChorusIsSungAgainWhereverTheSongCallsIt() {
        val song = """
            {start_of_chorus}
            [C]Sing it low, [F]sing it slow
            {end_of_chorus}
            [G]Under a paper moon
            {chorus}
            [A]Over a river
            {chorus: Last time}
        """.trimIndent()
        val lyrics = listOf(
            SyncedLine(startMs = 10_000, text = "Sing it low, sing it slow"),
            SyncedLine(startMs = 14_000, text = "Under a paper moon"),
            SyncedLine(startMs = 18_000, text = "Sing it low, sing it slow"),
            SyncedLine(startMs = 22_000, text = "Over a river"),
            SyncedLine(startMs = 26_000, text = "Sing it low, sing it slow"),
        )

        val chorus = { at: Long, f: Long -> listOf(TimedChord("C", at), TimedChord("F", f)) }
        assertEquals(
            chorus(10_000, 12_080) + TimedChord("G", 14_000) + chorus(18_000, 20_080) +
                TimedChord("A", 22_000) + chorus(26_000, 28_080),
            timedChords(song, lyrics),
        )
    }

    @Test
    fun twoUnrelatedLinesInTheSamePlaceAreNotPaired() {
        val song = "[G]Under a paper moon\nA line [E]the lyrics forgot\n[A]Over a river"
        val lyrics = listOf(
            SyncedLine(startMs = 12_000, text = "Under a paper moon"),
            SyncedLine(startMs = 14_000, text = "Oh, oh, oh"),
            SyncedLine(startMs = 16_000, text = "Over a river"),
        )

        // paired, [E] would sit 7 characters into "Oh, oh, oh"; unpaired, it opens the free time
        assertEquals(
            listOf(TimedChord("G", atMs = 12_000), TimedChord("E", 14_000), TimedChord("A", atMs = 16_000)),
            timedChords(song, lyrics),
        )
    }

    @Test
    fun linesMatchDespiteAFewDifferentWords() {
        val song = "[G]Under the paper moon\n[A]Over a river"
        val lyrics = listOf(
            SyncedLine(startMs = 12_000, text = "Under a paper moon, yeah"),
            SyncedLine(startMs = 16_000, text = "Over a river"),
        )

        assertEquals(
            listOf(TimedChord("G", atMs = 12_000), TimedChord("A", atMs = 16_000)),
            timedChords(song, lyrics),
        )
    }
}
