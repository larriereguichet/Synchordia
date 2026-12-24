package com.craftworks.music.jam

import android.net.Uri
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.craftworks.music.data.model.MediaModel
import com.craftworks.music.data.model.MediaQuery
import com.craftworks.music.data.model.MusicFolder
import com.craftworks.music.data.model.SongListSort
import com.craftworks.music.data.model.SortOrder
import com.craftworks.music.data.model.id
import com.craftworks.music.data.model.providerId
import com.craftworks.music.data.providers.media.MediaProvider
import com.craftworks.music.managers.MediaProviderManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
 * The stem for this backing, among [stems], the songs of the stems library, of the song whose
 * [recording] this is, by MusicBrainz id. None for silence, or a song whose recording is not known.
 */
fun Backing.stemOf(recording: String?, stems: List<MediaModel.Song>): MediaModel.Song? {
    if (recording.isNullOrBlank()) return null
    return stems.firstOrNull { it.mbzRecordingId == recording && it.comment?.trim() == variant }
}

/** The backings the song of this [recording] can be played along with: silence, then those [stems] has. */
fun backingsOf(recording: String?, stems: List<MediaModel.Song>): List<Backing> =
    Backing.entries.filter { it == Backing.SILENCE || it.stemOf(recording, stems) != null }

/** Whether this is the server's library of stems, which Synchordia never browses. */
fun MusicFolder.isStems(): Boolean = name.equals("Stems", ignoreCase = true)

/**
 * The stems the provider has of a song titled [title]: the songs of its stems library found by that
 * title, each its own titled after it. None without a stems library.
 */
suspend fun MediaProvider.stemsTitled(title: String): List<MediaModel.Song> {
    val library = getMusicFolderList().firstOrNull { it.isStems() } ?: return emptyList()
    return getSongList(
        MediaQuery.SongListQuery(
            sortBy = SongListSort.NAME, sortOrder = SortOrder.ASC, startIndex = 0,
            searchTerm = title, musicFolderId = listOf(library.id), limit = 20,
        ),
    )
}

/** The key under which a song's item keeps its MusicBrainz recording id, to find its stems. */
const val RECORDING_EXTRA = "mbzRecordingId"

/** The song an item of a server plays: the last segment of its media uri, its own id or a stem's. */
private val MediaItem.playedId: String?
    get() = localConfiguration?.uri?.takeIf { it.scheme == "media" }?.lastPathSegment

/** Whether the player plays a stem of its song rather than the song. */
val Player.playsStem: Boolean
    get() = currentMediaItem?.let { item -> item.playedId?.let { it != item.mediaMetadata.id } } == true

/**
 * Plays the current song from the stem of the [jam]'s backing among [stems], found for it, or from
 * the song itself: the item swapped for one of the same metadata, its lyrics and chords the song's,
 * from the stem's uri, at the same moment.
 */
fun Player.playBacking(jam: Jam, stems: List<MediaModel.Song>) {
    val item = currentMediaItem ?: return
    val playing = item.playedId ?: return // a radio, or a file of the device
    val metadata = item.mediaMetadata
    val songId = metadata.id ?: return
    val wanted = (if (jam.on) jam.backing.stemOf(metadata.extras?.getString(RECORDING_EXTRA), stems)?.id else null) ?: songId
    if (wanted == playing) return
    val uri = Uri.Builder().scheme("media").authority(metadata.providerId).appendPath(wanted).build()
    val index = currentMediaItemIndex
    val position = currentPosition
    replaceMediaItem(index, item.buildUpon().setUri(uri).build())
    seekTo(index, position)
}

/**
 * A jam's backings on [player]: the stems of the song it plays, looked up on [scope] once a jam is
 * on, which the backings it offers ([JamState.backings]) and the stem it plays from follow.
 */
class JamBackings(private val player: Player, private val scope: CoroutineScope) {
    private var stems: List<MediaModel.Song> = emptyList()
    private var stemsOf: String? = null
    private var lookup: Job? = null

    /** Whether the player's item is being swapped for its song's stem or back: the same song. */
    var swapping = false
        private set

    /** Follows the song playing or the [jam] changing: its stems looked up if not yet, then played. */
    fun update(jam: Jam) {
        val metadata = player.currentMediaItem?.mediaMetadata ?: return
        val songId = metadata.id
        if (songId != stemsOf) {
            stemsOf = null
            stems = emptyList()
            JamState.backings.value = listOf(Backing.SILENCE)
            lookup?.cancel()
        }
        if (jam.on && songId != null && stemsOf == null) {
            stemsOf = songId
            lookup = scope.launch {
                val found = runCatching {
                    withContext(Dispatchers.IO) {
                        MediaProviderManager.getProvider(metadata.providerId ?: "")?.stemsTitled(metadata.title.toString())
                    }
                }.onFailure { Log.w("JamBackings", "No stems looked up", it) }.getOrNull().orEmpty()
                ensureActive() // cancelled as another song plays: its own lookup answers
                stems = found
                JamState.backings.value = backingsOf(metadata.extras?.getString(RECORDING_EXTRA), found)
                play(JamState.jam.value)
            }
        }
        play(jam)
    }

    private fun play(jam: Jam) {
        swapping = true
        try {
            player.playBacking(jam, stems)
        } finally {
            swapping = false
        }
        player.applyVolumeAndSpeed(jam, jamChanged = false)
    }
}
