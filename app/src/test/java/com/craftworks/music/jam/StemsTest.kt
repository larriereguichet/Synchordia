package com.craftworks.music.jam

import com.craftworks.music.data.model.MediaModel
import com.craftworks.music.data.model.MusicFolder
import com.craftworks.music.data.model.ProviderType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StemsTest {
    private fun song(id: String, recording: String?, comment: String? = null) =
        MediaModel.Song(
            id = id, providerId = "p", providerType = ProviderType.SUBSONIC, albumId = "a", artistName = "Coldplay", discNumber = 1,
            durationMs = 266_000, name = "Yellow", trackNumber = 5, mbzRecordingId = recording, comment = comment,
        )

    private val stems = listOf(
        song("other-no-guitar", recording = "rec-2", comment = "no-guitar"),
        song("yellow-guitar-only", recording = "rec-1", comment = "guitar-only"),
        song("yellow-no-guitar", recording = "rec-1", comment = "no-guitar"),
    )

    @Test
    fun aSongsStemIsTheOneOfItsRecordingWithTheBackingsVariant() {
        assertEquals("yellow-no-guitar", Backing.NO_GUITAR.stemOf("rec-1", stems)?.id)
        assertEquals("yellow-guitar-only", Backing.GUITAR_ONLY.stemOf("rec-1", stems)?.id)
    }

    @Test
    fun silenceHasNoStem() {
        // not even a stem of the recording with no variant to tell it
        assertNull(Backing.SILENCE.stemOf("rec-1", stems + song("untold", recording = "rec-1")))
    }

    @Test
    fun aSongWithNoRecordingHasNoStem() {
        // a stem would be any other song's with no recording either
        assertNull(Backing.NO_GUITAR.stemOf("", stems + song("y", recording = "", comment = "no-guitar")))
    }

    @Test
    fun theBackingsOfASongAreSilenceThenThoseItHasAStemFor() {
        assertEquals(listOf(Backing.SILENCE, Backing.GUITAR_ONLY), backingsOf("rec-3", listOf(song("z-g", "rec-3", "guitar-only"))))
    }

    @Test
    fun theStemsLibraryIsTheOneNamedStems() {
        assertEquals(listOf(true, true, false), listOf("Stems", "stems", "Music").map { MusicFolder("1", it).isStems() })
    }

    @Test
    fun theNextBackingTurnsAmongThoseASongHasBackToSilence() {
        val backings = listOf(Backing.SILENCE, Backing.NO_GUITAR, Backing.GUITAR_ONLY)
        assertEquals(Backing.NO_GUITAR, Jam(on = true).nextBacking(backings).backing)
        assertEquals(Backing.SILENCE, Jam(on = true, backing = Backing.GUITAR_ONLY).nextBacking(backings).backing)
        // a backing the song has no stem for, chosen on the song before: from silence, as it plays
        val guitarOnly = listOf(Backing.SILENCE, Backing.GUITAR_ONLY)
        assertEquals(Backing.GUITAR_ONLY, Jam(on = true, backing = Backing.NO_GUITAR).nextBacking(guitarOnly).backing)
    }

    @Test
    fun aBackingTheSongHasNoStemForPlaysAsSilence() {
        // kept for the songs after, which may have it
        val jam = Jam(on = true, backing = Backing.NO_GUITAR)
        assertEquals(Backing.SILENCE, jam.backingIn(listOf(Backing.SILENCE, Backing.GUITAR_ONLY)))
        assertEquals(Backing.NO_GUITAR, jam.backingIn(listOf(Backing.SILENCE, Backing.NO_GUITAR)))
    }
}
