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
}
