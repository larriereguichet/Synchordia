package com.craftworks.music.jam

import android.net.Uri
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.craftworks.music.data.model.MediaModel
import com.craftworks.music.data.model.MediaQuery
import com.craftworks.music.data.model.MusicFolder
import com.craftworks.music.data.model.SongListSort
import com.craftworks.music.data.model.SortOrder
import com.craftworks.music.data.model.getProvider
import com.craftworks.music.data.model.id
import com.craftworks.music.data.model.mbzRecordingId
import com.craftworks.music.data.model.mediaSongId
import com.craftworks.music.data.model.mediaUri
import com.craftworks.music.data.model.providerId
import com.craftworks.music.data.providers.media.MediaProvider
import kotlinx.coroutines.CancellationException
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
    if (variant == null || recording.isNullOrBlank()) return null
    return stems.firstOrNull { it.mbzRecordingId == recording && it.comment?.trim() == variant }
}

/** The backings the song of this [recording] can be played along with: silence, then those [stems] has. */
fun backingsOf(recording: String?, stems: List<MediaModel.Song>): List<Backing> =
    listOf(Backing.SILENCE) + Backing.entries.filter { it.stemOf(recording, stems) != null }

/** Whether this is the server's library of stems, which Synchordia never browses. */
fun MusicFolder.isStems(): Boolean = name.equals("Stems", ignoreCase = true)

/**
 * The stems in the provider's [library] of stems of a song titled [title]: those found by that
 * title, each its own titled after it.
 */
private suspend fun MediaProvider.stemsTitled(title: String, library: MusicFolder): List<MediaModel.Song> =
    getSongList(
        MediaQuery.SongListQuery(
            sortBy = SongListSort.NAME, sortOrder = SortOrder.ASC, startIndex = 0,
            // enough for a short title found in many others, the stems told apart by their recording after
            searchTerm = title, musicFolderId = listOf(library.id), limit = 200,
        ),
    )

/** Whether the player plays a stem of its song rather than the song. */
val Player.playsStem: Boolean
    get() = currentMediaItem?.run { playedId != null && playedId != mediaMetadata.id } ?: false

/** The song an item of a server plays: its own, or a stem of it. */
private val MediaItem.playedId: String?
    get() = localConfiguration?.uri?.mediaSongId

/**
 * Plays the current song from the stem of the [jam]'s backing among [stems], found for it, or from
 * the song itself: the item swapped for one of the same metadata, its lyrics and chords the song's,
 * from the stem's uri, at the same moment.
 */
private fun Player.playBacking(jam: Jam, stems: List<MediaModel.Song>, swapping: (Uri) -> Unit) {
    val item = currentMediaItem ?: return
    val playing = item.playedId ?: return // a radio, or a file of the device
    val metadata = item.mediaMetadata
    val songId = metadata.id ?: return
    val wanted = jam.takeIf { it.on }?.backing?.stemOf(metadata.mbzRecordingId, stems)?.id ?: songId
    if (wanted == playing) return
    val uri = mediaUri(metadata.providerId, wanted)
    swapping(uri)
    playFrom(uri)
}

/**
 * Plays the current item from [uri] instead, at the same moment, the queue in the same order. The
 * new item is added beside it and turned to before it is removed: a player removing the item it
 * plays turns to the next one, another song when shuffled, as it shuffles an added item anywhere.
 */
internal fun Player.playFrom(uri: Uri) {
    val item = currentMediaItem ?: return
    val index = currentMediaItemIndex
    val position = currentPosition
    val exoPlayer = this as? ExoPlayer
    val order = exoPlayer?.shuffleOrder
    addMediaItem(index + 1, item.buildUpon().setUri(uri).build())
    seekTo(index + 1, position)
    removeMediaItem(index)
    if (order != null) exoPlayer.setShuffleOrder(order)
}

/**
 * A jam's backings on [player]: the stems of the song it plays, looked up on [scope] once a jam is
 * on, which the backings it offers ([JamState.backings]) and the stem it plays from follow.
 */
class JamBackings(private val player: Player, private val scope: CoroutineScope) {
    private var stems: List<MediaModel.Song> = emptyList()
    private var stemsOf: String? = null
    private var lookup: Job? = null
    /** A provider's stems library, looked up until it is found: libraries are seldom removed. */
    @Volatile
    private var library: Pair<String, MusicFolder>? = null
    /** The uri the item was last swapped to, until the player turns to it: told whenever it does. */
    private var swappedTo: Uri? = null

    /**
     * Whether the player turned to [item] only as a stem was swapped in for its song, or the song
     * back: the same song, its lyrics and scrobble kept.
     */
    fun isSwap(item: MediaItem?): Boolean {
        val swap = swappedTo != null && item?.localConfiguration?.uri == swappedTo
        swappedTo = null
        return swap
    }

    /**
     * Follows the song playing or the [jam] changing, which [jamChanged] tells: the song's stems
     * looked up if not yet, then played, at the jam's volume and speed.
     */
    fun update(jam: Jam, jamChanged: Boolean) {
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
            val recording = metadata.mbzRecordingId
            lookup = scope.launch {
                val found = runCatching {
                    withContext(Dispatchers.IO) {
                        val provider = metadata.getProvider() ?: return@withContext emptyList()
                        val title = metadata.title?.toString() ?: return@withContext emptyList()
                        val stemsLibrary = library?.takeIf { it.first == provider.id }?.second
                            ?: provider.getMusicFolderList().firstOrNull { it.isStems() }?.also { library = provider.id to it }
                        stemsLibrary?.let { provider.stemsTitled(title, it) }.orEmpty()
                    }
                }.onFailure {
                    if (it is CancellationException) return@onFailure // another song plays
                    Log.w("JamBackings", "No stems looked up", it)
                    stemsOf = null // looked up again as the jam changes
                }.getOrNull().orEmpty()
                ensureActive() // cancelled as another song plays: its own lookup answers
                stems = found
                JamState.backings.value = backingsOf(recording, found)
                play(JamState.jam.value, jamChanged = false)
            }
        }
        play(jam, jamChanged)
    }

    private fun play(jam: Jam, jamChanged: Boolean) {
        player.playBacking(jam, stems) { swappedTo = it }
        player.applyVolumeAndSpeed(jam, jamChanged)
    }
}
