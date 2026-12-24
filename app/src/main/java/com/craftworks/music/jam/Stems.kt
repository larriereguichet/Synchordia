package com.craftworks.music.jam

import com.craftworks.music.data.model.MediaModel

/**
 * What a jam plays along with the friends: silence, or a stem of the song, the band without its
 * guitar or its guitar alone. A stem is a song of the server's stems library, tagged as its
 * original with its [variant] as comment.
 */
enum class Backing(val variant: String?) {
    SILENCE(null),
    NO_GUITAR("no-guitar"),
    GUITAR_ONLY("guitar-only"),
}

/**
 * The stem of [song] for this backing among [stems], the songs of the stems library: the one of its
 * recording, by MusicBrainz id, with this backing's variant. None for silence, or a song whose
 * recording is not known.
 */
fun Backing.stemOf(song: MediaModel.Song, stems: List<MediaModel.Song>): MediaModel.Song? {
    val recording = song.mbzRecordingId?.takeIf { it.isNotBlank() } ?: return null
    return stems.firstOrNull { it.mbzRecordingId == recording && it.comment?.trim() == variant }
}

/** The backings [song] can be played along with: silence, then those [stems] has a stem of it for. */
fun backingsOf(song: MediaModel.Song, stems: List<MediaModel.Song>): List<Backing> =
    Backing.entries.filter { it == Backing.SILENCE || it.stemOf(song, stems) != null }
