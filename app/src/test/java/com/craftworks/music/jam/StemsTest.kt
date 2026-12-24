package com.craftworks.music.jam

import com.craftworks.music.data.model.MediaModel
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

    private val original = song("yellow", recording = "rec-1")
    private val stems = listOf(
        song("other-no-guitar", recording = "rec-2", comment = "no-guitar"),
        song("yellow-guitar-only", recording = "rec-1", comment = "guitar-only"),
        song("yellow-no-guitar", recording = "rec-1", comment = "no-guitar"),
    )

    @Test
    fun aSongsStemIsTheOneOfItsRecordingWithTheBackingsVariant() {
        assertEquals("yellow-no-guitar", Backing.NO_GUITAR.stemOf(original, stems)?.id)
        assertEquals("yellow-guitar-only", Backing.GUITAR_ONLY.stemOf(original, stems)?.id)
    }

    @Test
    fun silenceHasNoStem() {
        assertNull(Backing.SILENCE.stemOf(original, stems))
    }

    @Test
    fun aSongWithNoRecordingHasNoStem() {
        // a stem would be any other song's with no recording either
        assertNull(Backing.NO_GUITAR.stemOf(song("x", recording = ""), stems + song("y", recording = "", comment = "no-guitar")))
    }

    @Test
    fun theBackingsOfASongAreSilenceThenThoseItHasAStemFor() {
        assertEquals(listOf(Backing.SILENCE, Backing.GUITAR_ONLY), backingsOf(song("z", "rec-3"), listOf(song("z-g", "rec-3", "guitar-only"))))
    }

    @Test
    fun theNextBackingTurnsAmongThoseASongHasBackToSilence() {
        val backings = listOf(Backing.SILENCE, Backing.NO_GUITAR, Backing.GUITAR_ONLY)
        assertEquals(Backing.NO_GUITAR, Jam(on = true).nextBacking(backings).backing)
        assertEquals(Backing.SILENCE, Jam(on = true, backing = Backing.GUITAR_ONLY).nextBacking(backings).backing)
        // a backing the song has no stem for, chosen on the song before
        assertEquals(Backing.SILENCE, Jam(on = true, backing = Backing.NO_GUITAR).nextBacking(listOf(Backing.SILENCE)).backing)
    }
}
