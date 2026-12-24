package fr.larriereguichet.chordpro

import org.junit.Assert.assertEquals
import org.junit.Test

// The lyrics here are invented: this repository is public, a real song's words are not ours to publish.
class TimedChordsTest {
    private companion object {
        /** A song end well after its lyrics, for tests that are not about the outro. */
        const val SONG_END = 60_000L
    }

    @Test
    fun aChordAtTheStartOfALineSoundsWhenTheLineIsSung() {
        val song = "[G]Under a paper moon"
        val lyrics = listOf(SyncedLine(startMs = 12_000, text = "Under a paper moon"))

        assertEquals(listOf(TimedChord("G", atMs = 12_000)), timedChords(song, lyrics, SONG_END))
    }

    @Test
    fun aChordWithinALineSoundsWithTheWordItSitsOn() {
        val song = "[G]Under a [D]paper moon"
        val words = listOf(
            TimedWord(12_000, "Under "), TimedWord(12_400, "a "),
            TimedWord(12_700, "paper "), TimedWord(13_300, "moon"),
        )
        val lyrics = listOf(SyncedLine(startMs = 12_000, text = "Under a paper moon", words = words))

        assertEquals(
            listOf(TimedChord("G", atMs = 12_000), TimedChord("D", atMs = 12_700)),
            timedChords(song, lyrics, SONG_END),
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
            timedChords(song, lyrics, SONG_END),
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
            timedChords(song, lyrics, SONG_END),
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
            timedChords(song, lyrics, SONG_END),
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
            timedChords(song, lyrics, SONG_END),
        )
    }

    @Test
    fun anIntroOfChordsAloneIsSpreadUntilTheFirstSungLine() {
        val song = "[G] [D]\n[G]Under a paper moon"
        val lyrics = listOf(SyncedLine(startMs = 12_000, text = "Under a paper moon"))

        assertEquals(
            listOf(TimedChord("G", 0), TimedChord("D", 6_000), TimedChord("G", 12_000)),
            timedChords(song, lyrics, SONG_END),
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
            {start_of_grid shape="2x4"}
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
            timedChords(song, lyrics, SONG_END),
        )
    }

    @Test
    fun chordsSharingABeatSplitIt() {
        val song = """
            {start_of_grid}
            | G~D . C ~A |
            {end_of_grid}
            [G]Under a paper moon
        """.trimIndent()
        val lyrics = listOf(SyncedLine(startMs = 8_000, text = "Under a paper moon"))

        // 4 beats until the first line, two seconds each; D takes the second half of G's beat, A of
        // the last beat, its first half, left empty, holding C
        assertEquals(
            listOf(
                TimedChord("G", 0), TimedChord("D", 1_000), TimedChord("C", 4_000), TimedChord("A", 7_000),
                TimedChord("G", 8_000),
            ),
            timedChords(song, lyrics, SONG_END),
        )
    }

    @Test
    fun aChordWrittenAgainstABarLineIsStillPlayed() {
        val song = """
            {start_of_grid}
            |G . ||D . || C .|.
            {end_of_grid}
            [G]Under a paper moon
        """.trimIndent()
        val lyrics = listOf(SyncedLine(startMs = 6_000, text = "Under a paper moon"))

        assertEquals(
            listOf(
                TimedChord("G", 0), TimedChord("D", 2_000), TimedChord("C", 4_000), TimedChord("G", 6_000),
            ),
            timedChords(song, lyrics, SONG_END),
        )
    }

    @Test
    fun aRepeatIsPlayedTwice() {
        val song = """
            {start_of_grid}
            | C . |:G . | D . :|| A .|.
            {end_of_grid}
            [G]Under a paper moon
        """.trimIndent()
        val lyrics = listOf(SyncedLine(startMs = 12_000, text = "Under a paper moon"))

        assertEquals(
            listOf(
                TimedChord("C", 0), TimedChord("G", 2_000), TimedChord("D", 4_000), TimedChord("G", 6_000),
                TimedChord("D", 8_000), TimedChord("A", 10_000), TimedChord("G", 12_000),
            ),
            timedChords(song, lyrics, SONG_END),
        )
    }

    @Test
    fun aRepeatGoesBackOverItsLines() {
        val song = """
            {start_of_grid}
            |: G . | D . |
            | A . :|
            {end_of_grid}
            [G]Under a paper moon
        """.trimIndent()
        val lyrics = listOf(SyncedLine(startMs = 12_000, text = "Under a paper moon"))

        assertEquals(
            listOf(
                TimedChord("G", 0), TimedChord("D", 2_000), TimedChord("A", 4_000), TimedChord("G", 6_000),
                TimedChord("D", 8_000), TimedChord("A", 10_000), TimedChord("G", 12_000),
            ),
            timedChords(song, lyrics, SONG_END),
        )
    }

    @Test
    fun anEndRepeatWithoutAStartGoesBackToTheGridsStart() {
        val song = """
            {start_of_grid}
            | G . | D . :|
            {end_of_grid}
            [G]Under a paper moon
        """.trimIndent()
        val lyrics = listOf(SyncedLine(startMs = 8_000, text = "Under a paper moon"))

        assertEquals(
            listOf(
                TimedChord("G", 0), TimedChord("D", 2_000), TimedChord("G", 4_000), TimedChord("D", 6_000),
                TimedChord("G", 8_000),
            ),
            timedChords(song, lyrics, SONG_END),
        )
    }

    @Test
    fun eachEndingIsPlayedOnItsTimeThroughTheRepeat() {
        val song = """
            {start_of_grid}
            |: G . | D . |1 A . :|2 E . |
            {end_of_grid}
            [G]Under a paper moon
        """.trimIndent()
        val lyrics = listOf(SyncedLine(startMs = 12_000, text = "Under a paper moon"))

        // the first ending the first time through, the second after the repeat
        assertEquals(
            listOf(
                TimedChord("G", 0), TimedChord("D", 2_000), TimedChord("A", 4_000), TimedChord("G", 6_000),
                TimedChord("D", 8_000), TimedChord("E", 10_000), TimedChord("G", 12_000),
            ),
            timedChords(song, lyrics, SONG_END),
        )
    }

    @Test
    fun aRepeatWithThreeEndingsIsPlayedThreeTimes() {
        val song = """
            {start_of_grid}
            |: G . |1 A . :|2 C . :|3 E . |
            {end_of_grid}
            [G]Under a paper moon
        """.trimIndent()
        val lyrics = listOf(SyncedLine(startMs = 12_000, text = "Under a paper moon"))

        // G A, G C, G E, a second a beat
        assertEquals(
            listOf("G", "A", "G", "C", "G", "E").mapIndexed { i, c -> TimedChord(c, i * 2_000L) } +
                TimedChord("G", 12_000),
            timedChords(song, lyrics, SONG_END),
        )
    }

    @Test
    fun aDoubleBarLineEndsTheLastEnding() {
        // C, past the ending, is part of what the second repeat plays again
        val song = """
            {start_of_grid}
            |: G . |1 A . :|2 E . || C . :|
            {end_of_grid}
            [G]Under a paper moon
        """.trimIndent()
        val lyrics = listOf(SyncedLine(startMs = 12_000, text = "Under a paper moon"))

        assertEquals(
            listOf("G", "A", "G", "E", "C", "C").mapIndexed { i, c -> TimedChord(c, i * 2_000L) } +
                TimedChord("G", 12_000),
            timedChords(song, lyrics, SONG_END),
        )
    }

    @Test
    fun theLastEndingEndsWithItsLine() {
        // what follows it, on the next line, is what the next repeat plays again
        val song = """
            {start_of_grid}
            |: G . |1 A . :|2 C . |
            | D . :|
            {end_of_grid}
            [G]Under a paper moon
        """.trimIndent()
        val lyrics = listOf(SyncedLine(startMs = 12_000, text = "Under a paper moon"))

        assertEquals(
            listOf("G", "A", "G", "C", "D", "D").mapIndexed { i, c -> TimedChord(c, i * 2_000L) } +
                TimedChord("G", 12_000),
            timedChords(song, lyrics, SONG_END),
        )
    }

    @Test
    fun aRepeatCountIsBounded() {
        // a sheet's typo, at most 16 times through, not 100 million
        val song = """
            {start_of_grid}
            |: G . :|x100000000 D . |
            {end_of_grid}
            [G]Under a paper moon
        """.trimIndent()
        val lyrics = listOf(SyncedLine(startMs = 34_000, text = "Under a paper moon"))

        assertEquals(16, timedChords(song, lyrics, SONG_END).count { it.chord == "G" && it.atMs < 34_000 })
    }

    @Test
    fun aRepeatCountPlaysItThatManyTimes() {
        val song = """
            {start_of_grid}
            |: G . :|x3 D . |
            {end_of_grid}
            [G]Under a paper moon
        """.trimIndent()
        val lyrics = listOf(SyncedLine(startMs = 8_000, text = "Under a paper moon"))

        assertEquals(
            listOf("G", "G", "G", "D").mapIndexed { i, c -> TimedChord(c, i * 2_000L) } + TimedChord("G", 8_000),
            timedChords(song, lyrics, SONG_END),
        )
    }

    @Test
    fun anEndingCanBeMarkedAsItIsInChordProsSpecification() {
        // "|2>", the ending's number then ">"
        val song = """
            {start_of_grid}
            |: G . |1> A . :|2> E . |
            {end_of_grid}
            [G]Under a paper moon
        """.trimIndent()
        val lyrics = listOf(SyncedLine(startMs = 8_000, text = "Under a paper moon"))

        assertEquals(
            listOf(
                TimedChord("G", 0), TimedChord("A", 2_000), TimedChord("G", 4_000), TimedChord("E", 6_000),
                TimedChord("G", 8_000),
            ),
            timedChords(song, lyrics, SONG_END),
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
            timedChords(song, lyrics, SONG_END),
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
            timedChords(song, lyrics, SONG_END),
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
            timedChords(song, lyrics, SONG_END),
        )
    }

    @Test
    fun aChordSitsOnTheSameWordWhenTheTwoTextsDiffer() {
        val song = "Under the big old paper [D]moon\n[A]Over a river"
        val words = listOf(
            TimedWord(12_000, "Under "), TimedWord(12_400, "a "),
            TimedWord(12_700, "paper "), TimedWord(13_300, "moon"),
        )
        val lyrics = listOf(
            SyncedLine(startMs = 12_000, text = "Under a paper moon", words = words),
            SyncedLine(startMs = 16_000, text = "Over a river"),
        )

        assertEquals(
            listOf(TimedChord("D", 13_300), TimedChord("A", 16_000)),
            timedChords(song, lyrics, SONG_END),
        )
    }

    @Test
    fun chordsComeOutInTheOrderTheySound() {
        val song = "[G]Under a paper [D]moon\n[E]A line the lyrics forgot\n[A]Over a river"
        val lyrics = listOf(
            SyncedLine(startMs = 12_000, text = "Under a paper moon"),
            SyncedLine(startMs = 16_000, text = "Over a river"),
        )

        // [D] at 14/18 of its line; [E] halfway between [D] and the next line
        assertEquals(
            listOf(TimedChord("G", 12_000), TimedChord("D", 15_111), TimedChord("E", 15_555), TimedChord("A", 16_000)),
            timedChords(song, lyrics, SONG_END),
        )
    }

    @Test
    fun aSongEndingBeforeItsLastLineStartsDoesNotTimeAChordEarlier() {
        val song = "[G]Under a paper [D]moon"
        val lyrics = listOf(
            SyncedLine(startMs = 220_000, text = "Over a river"),
            SyncedLine(startMs = 225_400, text = "Under a paper moon"),
        )

        assertEquals(
            listOf(TimedChord("G", 225_400), TimedChord("D", 225_400)),
            timedChords(song, lyrics, songEndMs = 225_000),
        )
    }

    @Test
    fun aCurlyApostropheIsTheSameAsAStraightOne() {
        val song = "[G]I'm gone\n[A]Over a river"
        val lyrics = listOf(
            SyncedLine(startMs = 12_000, text = "I’m gone"),
            SyncedLine(startMs = 16_000, text = "Over a river"),
        )
        val leftQuoted = listOf(lyrics[0].copy(text = "I‘m gone"), lyrics[1])

        assertEquals(
            listOf(TimedChord("G", 12_000), TimedChord("A", 16_000)),
            timedChords(song, lyrics, SONG_END),
        )
        assertEquals(timedChords(song, lyrics, SONG_END), timedChords(song, leftQuoted, SONG_END))
    }

    @Test
    fun annotationsAndTabOrAbcBlocksAreNotChords() {
        val song = """
            {start_of_abc}
            [CEG]2 [FAc]2
            {end_of_abc}
            {start_of_tab}
            e|---[3]---|
            {end_of_tab}
            [*Riff][G]Under a [D]paper moon
        """.trimIndent()
        val words = listOf(
            TimedWord(12_000, "Under "), TimedWord(12_400, "a "),
            TimedWord(12_700, "paper "), TimedWord(13_300, "moon"),
        )
        val lyrics = listOf(SyncedLine(startMs = 12_000, text = "Under a paper moon", words = words))

        assertEquals(
            listOf(TimedChord("G", 12_000), TimedChord("D", 12_700)),
            timedChords(song, lyrics, SONG_END),
        )
    }

    @Test
    fun aDoublePercentPlaysTheLastTwoMeasuresAgain() {
        val song = """
            {start_of_grid}
            | G . . . | D . . . | %% |
            {end_of_grid}
            [G]Under a paper moon
        """.trimIndent()
        val lyrics = listOf(SyncedLine(startMs = 16_000, text = "Under a paper moon"))

        assertEquals(
            listOf(
                TimedChord("G", 0), TimedChord("D", 4_000), TimedChord("G", 8_000),
                TimedChord("D", 12_000), TimedChord("G", 16_000),
            ),
            timedChords(song, lyrics, SONG_END),
        )
    }

    @Test
    fun theShortDirectivesAreTheLongOnes() {
        val song = """
            {soc}
            [C]Sing it low
            {eoc}
            {sot}
            e|---[3]---|
            {eot}
            [G]Under a paper moon
            {chorus}
        """.trimIndent()
        val lyrics = listOf(
            SyncedLine(startMs = 10_000, text = "Sing it low"),
            SyncedLine(startMs = 14_000, text = "Under a paper moon"),
            SyncedLine(startMs = 18_000, text = "Sing it low"),
        )

        assertEquals(
            listOf(TimedChord("C", 10_000), TimedChord("G", 14_000), TimedChord("C", 18_000)),
            timedChords(song, lyrics, SONG_END),
        )
    }

    @Test
    fun aChorusLeftOpenEndsWhereTheNextSectionStarts() {
        val song = """
            {start_of_chorus}
            [C]Sing it low
            {start_of_verse}
            [G]Under a paper moon
            {end_of_verse}
            {chorus}
        """.trimIndent()
        val lyrics = listOf(
            SyncedLine(startMs = 10_000, text = "Sing it low"),
            SyncedLine(startMs = 14_000, text = "Under a paper moon"),
            SyncedLine(startMs = 18_000, text = "Sing it low"),
        )

        assertEquals(
            listOf(TimedChord("C", 10_000), TimedChord("G", 14_000), TimedChord("C", 18_000)),
            timedChords(song, lyrics, SONG_END),
        )
    }

    @Test
    fun aSectionForOneInstrumentIsStillThatSection() {
        val song = """
            {start_of_chorus-guitar}
            [C]Sing it low
            {end_of_chorus-guitar}
            [G]Under a paper moon
            {chorus}
        """.trimIndent()
        val lyrics = listOf(
            SyncedLine(startMs = 10_000, text = "Sing it low"),
            SyncedLine(startMs = 14_000, text = "Under a paper moon"),
            SyncedLine(startMs = 18_000, text = "Sing it low"),
        )

        assertEquals(
            listOf(TimedChord("C", 10_000), TimedChord("G", 14_000), TimedChord("C", 18_000)),
            timedChords(song, lyrics, SONG_END),
        )
    }

    @Test
    fun aChordSitsOnItsWordWhateverTextFollowsIt() {
        val song = "Under a paper [D]moon, oh yeah oh yeah\n[A]Over a river"
        val words = listOf(
            TimedWord(12_000, "Under "), TimedWord(12_400, "a "),
            TimedWord(12_700, "paper "), TimedWord(13_300, "moon"),
        )
        val lyrics = listOf(
            SyncedLine(startMs = 12_000, text = "Under a paper moon", words = words),
            SyncedLine(startMs = 16_000, text = "Over a river"),
        )

        assertEquals(
            listOf(TimedChord("D", 13_300), TimedChord("A", 16_000)),
            timedChords(song, lyrics, SONG_END),
        )
    }

    @Test
    fun aPercentAfterADoublePercentPlaysOneMeasure() {
        val song = """
            {start_of_grid}
            | G . . . | D . . . | %% | % |
            {end_of_grid}
            [G]Under a paper moon
        """.trimIndent()
        val lyrics = listOf(SyncedLine(startMs = 20_000, text = "Under a paper moon"))

        assertEquals(
            listOf(
                TimedChord("G", 0), TimedChord("D", 4_000), TimedChord("G", 8_000),
                TimedChord("D", 12_000), TimedChord("D", 16_000), TimedChord("G", 20_000),
            ),
            timedChords(song, lyrics, SONG_END),
        )
    }

    @Test
    fun anotherInstrumentsSectionIsSkipped() {
        val song = """
            {start_of_chorus-guitar}
            [C]Sing it low
            {end_of_chorus-guitar}
            {start_of_chorus-piano}
            [Am]Sing it low
            {end_of_chorus-piano}
            [G]Under a paper moon
            {chorus}
        """.trimIndent()
        val lyrics = listOf(
            SyncedLine(startMs = 10_000, text = "Sing it low"),
            SyncedLine(startMs = 14_000, text = "Under a paper moon"),
            SyncedLine(startMs = 18_000, text = "Sing it low"),
        )

        assertEquals(
            listOf(TimedChord("C", 10_000), TimedChord("G", 14_000), TimedChord("C", 18_000)),
            timedChords(song, lyrics, SONG_END),
        )
    }

    @Test
    fun anEndThatNamesAnotherSectionDoesNotEndTheOneOpen() {
        val song = """
            {start_of_tab}
            {end_of_verse}
            e|---[3]---|
            {end_of_tab}
            [G]Under a paper moon
        """.trimIndent()
        val lyrics = listOf(SyncedLine(startMs = 12_000, text = "Under a paper moon"))

        assertEquals(listOf(TimedChord("G", 12_000)), timedChords(song, lyrics, SONG_END))
    }

    @Test
    fun aLinesChordsNeverGoBackInTime() {
        val song = "[G]baby, [D]I love you\n[A]Over a river"
        val lyrics = listOf(
            SyncedLine(startMs = 12_000, text = "I love you baby"),
            SyncedLine(startMs = 16_000, text = "Over a river"),
        )

        // [G] sits on "baby", 11/15 into the line; [D] on "I", before it, so it waits for [G]
        assertEquals(
            listOf(TimedChord("G", 14_933), TimedChord("D", 14_933), TimedChord("A", 16_000)),
            timedChords(song, lyrics, SONG_END),
        )
    }

    @Test
    fun aChordAfterTheLastWordSoundsAtTheLinesEnd() {
        val song = "[G]Under a paper moon [D]\n[A]Over a river"
        val words = listOf(
            TimedWord(12_000, "Under "), TimedWord(12_400, "a "),
            TimedWord(12_700, "paper "), TimedWord(13_300, "moon"),
        )
        val lyrics = listOf(
            SyncedLine(startMs = 12_000, text = "Under a paper moon", words = words),
            SyncedLine(startMs = 16_000, text = "Over a river"),
        )

        assertEquals(
            listOf(TimedChord("G", 12_000), TimedChord("D", 16_000), TimedChord("A", 16_000)),
            timedChords(song, lyrics, SONG_END),
        )
    }

    @Test
    fun aWordStampedPastItsLineDoesNotPushChordsBackwards() {
        val song = "[G]Under a paper [D]moon\n[E] [F]\n[A]Over a river"
        val words = listOf(
            TimedWord(12_000, "Under "), TimedWord(12_400, "a "),
            TimedWord(12_700, "paper "), TimedWord(16_200, "moon"),
        )
        val lyrics = listOf(
            SyncedLine(startMs = 12_000, text = "Under a paper moon", words = words),
            SyncedLine(startMs = 16_000, text = "Over a river"),
        )

        assertEquals(
            listOf(
                TimedChord("G", 12_000), TimedChord("D", 16_000), TimedChord("E", 16_000),
                TimedChord("F", 16_000), TimedChord("A", 16_000),
            ),
            timedChords(song, lyrics, SONG_END),
        )
    }

    @Test
    fun negatedAndCompoundSelectorsAreRead() {
        val song = """
            {start_of_chorus-piano!}
            [C]Sing it low
            {end_of_chorus-piano!}
            {start_of_verse-ukulele-12}
            [Am]Under a paper moon
            {end_of_verse-ukulele-12}
            [G]Under a paper moon
            {chorus}
        """.trimIndent()
        val lyrics = listOf(
            SyncedLine(startMs = 10_000, text = "Sing it low"),
            SyncedLine(startMs = 14_000, text = "Under a paper moon"),
            SyncedLine(startMs = 18_000, text = "Sing it low"),
        )

        assertEquals(
            listOf(TimedChord("C", 10_000), TimedChord("G", 14_000), TimedChord("C", 18_000)),
            timedChords(song, lyrics, SONG_END),
        )
    }

    @Test
    fun aMistypedEndStillEndsASectionOfChords() {
        val song = """
            {start_of_chorus}
            [C]Sing it low
            {end_of_verse}
            [G]Under a paper moon
            {chorus}
        """.trimIndent()
        val lyrics = listOf(
            SyncedLine(startMs = 10_000, text = "Sing it low"),
            SyncedLine(startMs = 14_000, text = "Under a paper moon"),
            SyncedLine(startMs = 18_000, text = "Sing it low"),
        )

        assertEquals(
            listOf(TimedChord("C", 10_000), TimedChord("G", 14_000), TimedChord("C", 18_000)),
            timedChords(song, lyrics, SONG_END),
        )
    }

    @Test
    fun aChordWithinAWordKeepsItsPlaceInTheWord() {
        val song = "Lo[G]ve is a [D]paper moon\n[A]Over a river"
        val lyrics = listOf(
            SyncedLine(startMs = 12_000, text = "Love is a paper moon"),
            SyncedLine(startMs = 16_000, text = "Over a river"),
        )

        assertEquals(
            listOf(TimedChord("G", 12_400), TimedChord("D", 14_000), TimedChord("A", 16_000)),
            timedChords(song, lyrics, SONG_END),
        )
    }

    @Test
    fun aDoublePercentWithinAMeasureComesAfterItsBeats() {
        val song = """
            {start_of_grid}
            | C . . . | D . . . |
            | G . %% |
            {end_of_grid}
            [G]Under a paper moon
        """.trimIndent()
        val lyrics = listOf(SyncedLine(startMs = 18_000, text = "Under a paper moon"))

        assertEquals(
            listOf(
                TimedChord("C", 0), TimedChord("D", 4_000), TimedChord("G", 8_000),
                TimedChord("C", 10_000), TimedChord("D", 14_000), TimedChord("G", 18_000),
            ),
            timedChords(song, lyrics, SONG_END),
        )
    }

    @Test
    fun aLineStampedBeforeTheOneBeforeItDoesNotBreakTheTiming() {
        val song = "[G]Under a paper [D]moon\n[A]Over a river"
        val lyrics = listOf(
            SyncedLine(startMs = 20_000, text = "Under a paper moon"),
            SyncedLine(startMs = 15_000, text = "Over a river"),
        )

        assertEquals(
            listOf(TimedChord("G", 20_000), TimedChord("D", 20_000)),
            timedChords(song, lyrics, SONG_END).take(2),
        )
    }

    @Test
    fun aChordAfterTheSheetsLastWordFollowsThatWordWhenTheLyricsGoOn() {
        val song = "[G]Under a paper moon [D]\n[A]Over a river"
        val lyrics = listOf(
            SyncedLine(startMs = 12_000, text = "Under a paper moon tonight"),
            SyncedLine(startMs = 16_000, text = "Over a river"),
        )

        // right after "moon", 18 of 26 characters into the line
        assertEquals(
            listOf(TimedChord("G", 12_000), TimedChord("D", 14_769), TimedChord("A", 16_000)),
            timedChords(song, lyrics, SONG_END),
        )
    }

    @Test
    fun aLastWordWithItsTrailingSpaceStillEndsTheLine() {
        val song = "[G]Under a paper moon [D]\n[A]Over a river"
        val words = listOf(
            TimedWord(12_000, "Under "), TimedWord(12_400, "a "),
            TimedWord(12_700, "paper "), TimedWord(13_300, "moon "),
        )
        val lyrics = listOf(
            SyncedLine(startMs = 12_000, text = "Under a paper moon", words = words),
            SyncedLine(startMs = 16_000, text = "Over a river"),
        )

        assertEquals(
            listOf(TimedChord("G", 12_000), TimedChord("D", 16_000), TimedChord("A", 16_000)),
            timedChords(song, lyrics, SONG_END),
        )
    }
}
