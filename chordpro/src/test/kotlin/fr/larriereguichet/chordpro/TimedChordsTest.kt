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
    fun aSungLineTheLyricsLackIsSkippedWithoutShiftingTheOthers() {
        val song = "[G]Under a paper moon\n[E]A line the lyrics forgot\n[A]Over a river"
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
    fun twoUnrelatedLinesInTheSamePlaceAreNotPaired() {
        val song = "[G]Under a paper moon\n[E]A line the lyrics forgot\n[A]Over a river"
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
