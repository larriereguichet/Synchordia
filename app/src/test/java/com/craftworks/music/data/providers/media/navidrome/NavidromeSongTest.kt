package com.craftworks.music.data.providers.media.navidrome

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class NavidromeSongTest {
    @Test
    fun aSongsRecordingIsItsMusicBrainzRecordingNotItsReleaseTrack() {
        // as Navidrome's native API names them
        val song = Json { ignoreUnknownKeys = true }.decodeFromString<NavidromeSong>(
            """{"id": "s", "title": "Under a moon", "album": "Moons", "albumId": "a", "artist": "Nobody",
               "discNumber": 1, "duration": 200.0, "size": 1, "trackNumber": 1, "year": 2000,
               "mbzRecordingID": "recording", "mbzReleaseTrackId": "release-track"}""",
        )

        val model = song.toMediaModel("p")

        assertEquals("recording", model.mbzRecordingId)
        assertEquals("release-track", model.mbzTrackId)
    }
}
