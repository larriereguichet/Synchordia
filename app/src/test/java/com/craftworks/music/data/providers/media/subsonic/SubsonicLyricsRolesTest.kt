package com.craftworks.music.data.providers.media.subsonic

import com.craftworks.music.data.model.LyricsRole
import org.junit.Assert.assertEquals
import org.junit.Test

class SubsonicLyricsRolesTest {
    private fun lyricsOf(value: String, vararg cues: SubsonicCue) = SubsonicStructuredLyrics(
        lang = "eng",
        synced = true,
        cueLine = listOf(SubsonicCueLine(start = 1_000, end = 4_000, index = 0, value = value, cue = cues.toList())),
    ).toLyrics()

    @Test
    fun aLineOfLyricsDeclaringNoSingersIsTheMainVoice() {
        // as most word-timed lyrics are, an enhanced LRC for one
        val lyrics = lyricsOf("Under a paper moon", SubsonicCue(1_000, 2_000, 0, 5), SubsonicCue(2_000, 4_000, 6, 17))

        assertEquals(listOf(LyricsRole.MAIN), lyrics.lines.flatMap { it.lines }.map { it.role })
    }

    @Test
    fun itsWordsInParenthesesAreTheBackingVocals() {
        // the household's convention: Navidrome declares no backing singers for an .lrc
        val structured = SubsonicStructuredLyrics(
            lang = "eng",
            synced = true,
            cueLine = listOf(
                SubsonicCueLine(
                    start = 1_000, end = 4_000, index = 0, value = "Under (ooh) a moon",
                    cue = listOf(
                        SubsonicCue(1_000, 2_000, 0, 5), SubsonicCue(2_000, 3_000, 6, 10),
                        SubsonicCue(3_000, 3_500, 12, 12), SubsonicCue(3_500, 4_000, 14, 17),
                    ),
                ),
            ),
        )

        val parts = listOf(structured).toLyricsWithChordSheet().single().lines.single().lines

        assertEquals(listOf(LyricsRole.MAIN, LyricsRole.BG, LyricsRole.MAIN), parts.map { it.role })
        assertEquals(listOf("Under", "ooh", "a moon"), parts.map { it.text })
        // each lit until the line ends, as the words of a line are
        assertEquals(listOf(4_000, 4_000, 4_000), parts.map { it.endMs })
    }

    private fun partsOf(value: String, vararg cues: SubsonicCue) = listOf(
        SubsonicStructuredLyrics(
            lang = "eng",
            synced = true,
            cueLine = listOf(SubsonicCueLine(start = 1_000, end = 4_000, index = 0, value = value, cue = cues.toList())),
        ),
    ).toLyricsWithChordSheet().single().lines.single().lines

    @Test
    fun aParenthesisWithinAWordIsNoBackingVocal() {
        val parts = partsOf("Her love(s) a moon", SubsonicCue(1_000, 2_000, 0, 3), SubsonicCue(2_000, 3_000, 4, 11), SubsonicCue(3_000, 4_000, 12, 17))

        assertEquals(listOf("Her love(s) a moon"), parts.map { it.text })
    }

    @Test
    fun theBackingVocalsEndWithTheirParenthesisWhateverFollowsIt() {
        val parts = partsOf(
            "Under (ooh)! a moon",
            SubsonicCue(1_000, 2_000, 0, 5), SubsonicCue(2_000, 3_000, 6, 11),
            SubsonicCue(3_000, 3_500, 13, 13), SubsonicCue(3_500, 4_000, 15, 18),
        )

        assertEquals(listOf(LyricsRole.MAIN, LyricsRole.BG, LyricsRole.MAIN), parts.map { it.role })
        assertEquals("a moon", parts.last().text)
    }
}
