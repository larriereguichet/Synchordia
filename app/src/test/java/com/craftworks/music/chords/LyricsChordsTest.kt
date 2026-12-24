package com.craftworks.music.chords

import com.craftworks.music.data.model.LyricSource
import com.craftworks.music.data.model.Lyrics
import com.craftworks.music.data.model.LyricsLine
import com.craftworks.music.data.model.LyricsRole
import com.craftworks.music.data.model.Lyric
import com.craftworks.music.data.model.SyncType
import com.craftworks.music.data.model.SyncedWord
import com.craftworks.music.data.providers.media.subsonic.SubsonicAgent
import com.craftworks.music.data.providers.media.subsonic.SubsonicCue
import com.craftworks.music.data.providers.media.subsonic.SubsonicCueLine
import com.craftworks.music.data.providers.media.subsonic.SubsonicLine
import com.craftworks.music.data.providers.media.subsonic.SubsonicStructuredLyrics
import com.craftworks.music.data.providers.media.subsonic.toLyricsWithChordSheet
import org.junit.Assert.assertEquals
import org.junit.Test

// The lyrics here are invented: this repository is public, a real song's words are not ours to publish.
class LyricsChordsTest {
    private val synced = SubsonicStructuredLyrics(
        lang = "xxx",
        synced = true,
        line = listOf(SubsonicLine(1_000, "Under a paper moon"), SubsonicLine(5_000, "Over a sea")),
        cueLine = listOf(
            SubsonicCueLine(
                start = 1_000, end = 5_000, index = 0, value = "Under a paper moon",
                cue = listOf(
                    SubsonicCue(1_000, 1_500, 0, 5), SubsonicCue(1_500, 2_000, 6, 7),
                    SubsonicCue(2_000, 2_500, 8, 13), SubsonicCue(2_500, 5_000, 14, 17),
                ),
            ),
            SubsonicCueLine(
                start = 5_000, end = 8_000, index = 1, value = "Over a sea",
                cue = listOf(SubsonicCue(5_000, 6_000, 0, 4), SubsonicCue(6_000, 7_000, 5, 6), SubsonicCue(7_000, 8_000, 7, 9)),
            ),
        ),
    )
    private val sheet = SubsonicStructuredLyrics(
        lang = "chordpro",
        synced = false,
        line = listOf(SubsonicLine(value = "{capo: 2}"), SubsonicLine(value = "[G]Under a paper [D]moon")),
    )

    @Test
    fun theChordSheetEntryIsTakenOutOfTheLyricsAndJoinsThem() {
        val lyrics = listOf(synced, sheet).toLyricsWithChordSheet()

        assertEquals(1, lyrics.size)
        assertEquals("{capo: 2}\n[G]Under a paper [D]moon", lyrics.single().chordPro)
    }

    @Test
    fun withoutASheetTheLyricsHaveNoChords() {
        assertEquals(listOf(null), listOf(synced).toLyricsWithChordSheet().map { it.chordPro })
    }

    @Test
    fun aSheetsChordsArePlacedOnTheWordsOfTheSyncedLines() {
        val lyrics = listOf(synced, sheet).toLyricsWithChordSheet().single()

        assertEquals(
            listOf(LyricChord("G", 1_000, line = 0, offset = 0), LyricChord("D", 2_500, line = 0, offset = 14)),
            chordsOf(lyrics, songEndMs = 60_000),
        )
    }

    @Test
    fun aChordOnALineInSeveralPartsSitsOnItsWord() {
        // a duet: two singers on the same line, each a main part of it
        val duet = SubsonicStructuredLyrics(
            lang = "xxx",
            synced = true,
            agents = listOf(SubsonicAgent(id = "v1", role = "main"), SubsonicAgent(id = "v2", role = "main")),
            cueLine = listOf(
                SubsonicCueLine(
                    start = 1_000, end = 3_000, index = 0, value = "Under a", agentId = "v1",
                    cue = listOf(SubsonicCue(1_000, 2_000, 0, 5), SubsonicCue(2_000, 3_000, 6, 6)),
                ),
                SubsonicCueLine(
                    start = 3_000, end = 4_000, index = 0, value = "moon", agentId = "v2",
                    cue = listOf(SubsonicCue(3_000, 4_000, 0, 3)),
                ),
            ),
        )
        val lyrics = listOf(duet, sheet.copy(line = listOf(SubsonicLine(value = "Under [C]a [D]moon"))))
            .toLyricsWithChordSheet().single()

        // C on the first singer's "a", D on the second's "moon", and sung when it is
        val chords = chordsOf(lyrics, songEndMs = 60_000)
        assertEquals(listOf(0 to 6, 1 to 0), chords.map { it.part to it.offset })
        assertEquals(3_000L, chords.last().atMs)
    }

    @Test
    fun aChordOverBackingVocalsSitsOnThem() {
        // the sheets keep the parentheses the lyrics put around backing vocals, which are a part of their own
        fun words(vararg w: Pair<String, Int>) = w.map { (text, at) -> SyncedWord(text, at, null) }
        val line = LyricsLine(
            startMs = 1_000,
            lines = listOf(
                Lyric("Under", words("Under " to 1_000)),
                Lyric("ooh", words("ooh" to 2_000), role = LyricsRole.BG),
                Lyric("a moon", words("a " to 3_000, "moon" to 3_500)),
            ),
        )
        val lyrics = lyricsOf(line).copy(syncType = SyncType.WORD, chordPro = "Under [C](ooh) [G]a moon")

        val chords = chordsOf(lyrics, songEndMs = 60_000)

        assertEquals(listOf(Triple(1, 0, 2_000L), Triple(2, 0, 3_000L)), chords.map { Triple(it.part, it.offset, it.atMs) })
    }

    @Test
    fun theChordsOfWordSyncedLyricsAreOnTheirWordsText() {
        // what is shown, the words, may differ from the part's text: a TTML part's has no spaces
        val words = listOf(SyncedWord("Under ", 1_000, null), SyncedWord("a ", 2_000, null), SyncedWord("moon", 3_000, null))
        val lyrics = Lyrics(
            syncType = SyncType.WORD,
            source = LyricSource.MEDIA_PROVIDER,
            lines = listOf(LyricsLine(startMs = 1_000, lines = listOf(Lyric("Underamoon", words)))),
            chordPro = "Under a [D]moon",
        )

        assertEquals(listOf(LyricChord("D", 3_000, line = 0, offset = 8)), chordsOf(lyrics, songEndMs = 60_000))
    }

    @Test
    fun theChordsOfALinePartlyWordSyncedAreOnItsText() {
        // shown line-synced, its text whole: here more than its words, as a Subsonic cue line may be
        val words = listOf(SyncedWord("under ", 2_000, null), SyncedWord("a ", 3_000, null), SyncedWord("moon", 4_000, null))
        val lyrics = Lyrics(
            syncType = SyncType.WORD,
            source = LyricSource.MEDIA_PROVIDER,
            lines = listOf(LyricsLine(startMs = 1_000, lines = listOf(Lyric("Oh"), Lyric("so under a moon", words)))),
            chordPro = "Oh so under a [D]moon",
        )

        assertEquals(listOf(1 to 11), chordsOf(lyrics, songEndMs = 60_000).map { it.part to it.offset })
    }

    @Test
    fun theLastLinesChordsAreTimedUntilTheSongEnds() {
        val lyrics = listOf(synced.copy(line = synced.line.take(1), cueLine = null), sheet).toLyricsWithChordSheet().single()

        // D 14 characters into the 18 of the line, sung from 1 s until the song's end
        assertEquals(46_888L, lyrics.withChords(durationMs = 60_000) { throw it }.chords.last().atMs)
    }

    @Test
    fun withoutTheSongsLengthItEndsSomeTimeAfterItsLastLine() {
        val lyrics = listOf(synced.copy(line = synced.line.take(1), cueLine = null), sheet).toLyricsWithChordSheet().single()

        // 10 s after the line
        assertEquals(8_777L, lyrics.withChords(durationMs = null) { throw it }.chords.last().atMs)
    }

    private fun line(startMs: Int, text: String) = LyricsLine(startMs = startMs, lines = listOf(Lyric(text)))

    private fun lyricsOf(vararg lines: LyricsLine) =
        Lyrics(syncType = SyncType.LINE, source = LyricSource.MEDIA_PROVIDER, lines = lines.toList())

    @Test
    fun aPassageWithNoWordsGetsALineOfItsChordsFromItsFirst() {
        val lyrics = lyricsOf(line(10_000, "Under a paper moon"), line(14_000, "Over a sea"))
        val chords = listOf(
            LyricChord("A", 2_000), LyricChord("E", 6_000),
            LyricChord("G", 10_000, line = 0), LyricChord("D", 14_000, line = 1),
        )

        val played = lyrics.withPassagesOf(chords)

        assertEquals(listOf(2_000, 10_000, 14_000), played.lines.map { it.startMs })
        assertEquals("", played.lines[0].lines.single().text)
        assertEquals(listOf(0, 0, 1, 2), played.chords.map { it.line })
        assertEquals(chords.map { it.chord to it.atMs }, played.chords.map { it.chord to it.atMs })
    }

    @Test
    fun aPassageAfterASungLineGetsALineOfItsOwn() {
        // the song's end, or a solo between two verses
        val lyrics = lyricsOf(line(1_000, "Under a paper moon"), line(20_000, "Over a sea"))
        val chords = listOf(
            LyricChord("G", 1_000, line = 0), LyricChord("C", 8_000), LyricChord("D", 12_000),
            LyricChord("G", 20_000, line = 1), LyricChord("E", 30_000),
        )

        val played = lyrics.withPassagesOf(chords)

        assertEquals(listOf(1_000, 8_000, 20_000, 30_000), played.lines.map { it.startMs })
        assertEquals(listOf(0, 1, 1, 2, 3), played.chords.map { it.line })
    }

    @Test
    fun aSungLineWithNoChordEndsAPassage() {
        val lyrics = lyricsOf(line(1_000, "Under a paper moon"), line(10_000, "Over a sea"))
        val chords = listOf(LyricChord("C", 2_000), LyricChord("D", 12_000))

        assertEquals(listOf(1_000, 2_000, 10_000, 12_000), lyrics.withPassagesOf(chords).lines.map { it.startMs })
    }

    @Test
    fun aSungChordEndsAPassage() {
        // a chord the sheet has before the line's words, then a solo after them
        val lyrics = lyricsOf(line(1_000, "Under a paper moon"), line(20_000, "Over a sea"))
        val chords = listOf(LyricChord("E", 1_200), LyricChord("G", 3_000, line = 0), LyricChord("C", 8_000))

        val played = lyrics.withPassagesOf(chords)

        assertEquals(listOf(1_000, 1_200, 8_000, 20_000), played.lines.map { it.startMs })
        assertEquals(listOf(1, 0, 2), played.chords.map { it.line })
    }

    @Test
    fun aChordStruckBeforeALinesLastWordIsOnTheWordSungThen() {
        // a passage starts once the words are sung, not within them
        val words = listOf(SyncedWord("Under ", 1_000, null), SyncedWord("a ", 2_000, null), SyncedWord("moon", 3_000, null))
        val lyrics = lyricsOf(LyricsLine(startMs = 1_000, lines = listOf(Lyric("Under a moon", words))), line(20_000, "Over a sea"))
        val chords = listOf(LyricChord("C", 2_500), LyricChord("D", 8_000))

        val played = lyrics.withPassagesOf(chords)

        assertEquals(listOf(1_000, 8_000, 20_000), played.lines.map { it.startMs })
        assertEquals(listOf(LyricChord("C", 2_500, line = 0, offset = 6), LyricChord("D", 8_000, line = 1)), played.chords)
    }

    @Test
    fun theLyricsShownTakeTheChordSheetWhicheverLyricsHadIt() {
        // the server's lyrics are timed by line, another provider's by word
        val server = lyricsOf(line(1_000, "Under a paper moon")).copy(chordPro = "[G]Under a paper moon")
        val byWord = lyricsOf(line(1_000, "Under a paper moon")).copy(syncType = SyncType.WORD, source = LyricSource.LRCLIB)

        assertEquals(byWord.copy(chordPro = "[G]Under a paper moon"), byWord.withChordSheetOf(listOf(server, byWord)))
    }

    @Test
    fun aPassageStartsOnceTheMainWordsAreSungWhateverTheBackingVoicesSing() {
        val main = Lyric("Under a moon", listOf(SyncedWord("Under ", 1_000, null), SyncedWord("a moon", 5_000, null)))
        val echo = Lyric("(moon)", listOf(SyncedWord("(moon)", 7_000, null)), role = LyricsRole.BG)
        val lyrics = lyricsOf(LyricsLine(startMs = 1_000, lines = listOf(main, echo)), line(20_000, "Over a sea"))

        val played = lyrics.withPassagesOf(listOf(LyricChord("E", 6_000)))

        assertEquals(listOf(1_000, 6_000, 20_000), played.lines.map { it.startMs })
    }

    @Test
    fun aChordStruckBeforeALinesFirstWordIsOnIt() {
        // a line timed before its words: a TTML paragraph beginning before its first span
        val words = listOf(SyncedWord("Under ", 1_200, null), SyncedWord("a moon", 2_000, null))
        val lyrics = lyricsOf(LyricsLine(startMs = 1_000, lines = listOf(Lyric("Under a moon", words))))

        val played = lyrics.withPassagesOf(listOf(LyricChord("C", 1_100)))

        assertEquals(listOf(LyricChord("C", 1_100, line = 0, offset = 0)), played.chords)
    }

    @Test
    fun aChordStruckAsALineStartsIsOnIt() {
        // a line the sheet's did not match: a passage starting with it would take its place
        val lyrics = lyricsOf(line(1_000, "Under a paper moon"), line(14_000, "Over a sea"))
        val chords = listOf(LyricChord("G", 1_000, line = 0), LyricChord("D", 14_000))

        val played = lyrics.withPassagesOf(chords)

        assertEquals(lyrics.lines, played.lines)
        assertEquals(LyricChord("D", 14_000, line = 1, offset = 0), played.chords.last())
    }

    @Test
    fun chordsOutOfOrderArePlacedInTheOrderTheyAreStruck() {
        val lyrics = lyricsOf(line(1_000, "Under a paper moon"), line(30_000, "Over a sea"))
        val chords = listOf(LyricChord("D", 30_000, line = 1), LyricChord("C", 25_000))

        val played = lyrics.withPassagesOf(chords)

        assertEquals(listOf(1_000, 25_000, 30_000), played.lines.map { it.startMs })
        assertEquals(listOf("C" to 1, "D" to 2), played.chords.map { it.chord to it.line })
    }

    @Test
    fun lyricsWithNoLinesGetNoPassage() {
        val lyrics = lyricsOf()

        assertEquals(lyrics.copy(chords = listOf(LyricChord("C", 5_000))), lyrics.withPassagesOf(listOf(LyricChord("C", 5_000))))
    }

    @Test
    fun aPassageOnALineWithNoWordsIsOnIt() {
        val lyrics = lyricsOf(line(1_000, "Under a paper moon"), line(6_000, ""), line(20_000, "Over a sea"))
        val chords = listOf(LyricChord("G", 1_000, line = 0), LyricChord("C", 8_000), LyricChord("D", 20_000, line = 2))

        val played = lyrics.withPassagesOf(chords)

        assertEquals(lyrics.lines, played.lines)
        assertEquals(listOf(0, 1, 2), played.chords.map { it.line })
    }

    @Test
    fun lyricsWithEveryChordSungAreLeftAsTheyAre() {
        val lyrics = lyricsOf(line(1_000, "Under a paper moon"))
        val chords = listOf(LyricChord("G", 1_000, line = 0))

        assertEquals(lyrics.copy(chords = chords), lyrics.withPassagesOf(chords))
    }

    @Test
    fun unsyncedLyricsTimeNoChord() {
        val lyrics = Lyrics(
            syncType = SyncType.NONE,
            source = LyricSource.MEDIA_PROVIDER,
            lines = listOf(LyricsLine(startMs = -1, lines = listOf(Lyric("Under a paper moon")))),
            chordPro = "[G]Under a paper moon",
        )

        assertEquals(emptyList<LyricChord>(), chordsOf(lyrics, songEndMs = 60_000))
    }
}
