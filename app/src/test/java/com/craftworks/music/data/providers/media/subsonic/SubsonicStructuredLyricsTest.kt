package com.craftworks.music.data.providers.media.subsonic

import org.junit.Assert.assertEquals
import org.junit.Test

class SubsonicStructuredLyricsTest {

    @Test
    fun aBackgroundLineReadsAsItsWords() {
        val lyrics = SubsonicStructuredLyrics(
            lang = "eng",
            synced = true,
            agents = listOf(SubsonicAgent(id = "v1", role = "main"), SubsonicAgent(id = "v2", role = "bg")),
            cueLine = listOf(
                SubsonicCueLine(
                    start = 1_000, end = 3_000, index = 0, value = "Under a paper moon", agentId = "v1",
                    cue = listOf(SubsonicCue(1_000, 1_500, 0, 5), SubsonicCue(1_500, 3_000, 6, 17)),
                ),
                SubsonicCueLine(
                    start = 1_500, end = 2_500, index = 1, value = "ooh ooh", agentId = "v2",
                    cue = listOf(SubsonicCue(1_500, 2_000, 0, 3), SubsonicCue(2_000, 2_500, 4, 6)),
                ),
            ),
        ).toLyrics()

        val background = lyrics.lines.flatMap { it.lines }.single { it.role.name == "BG" }
        assertEquals("ooh ooh", background.text)
    }
}
