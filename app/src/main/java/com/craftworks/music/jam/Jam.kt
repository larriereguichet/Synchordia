package com.craftworks.music.jam

import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Playing along with friends: the song silent, or one of its stems as [backing], at a [speed] they
 * choose, its own or slower, down to half, its lyrics and chords still moving word by word. Off, the
 * song plays as it is.
 */
data class Jam(val on: Boolean = false, val speed: Float = 1f, val backing: Backing = Backing.SILENCE) {
    /** The backing after this one among [backings], the song's, back to the first after the last. */
    fun nextBacking(backings: List<Backing>): Jam =
        copy(backing = backings.getOrNull(backings.indexOf(backing) + 1) ?: backings.firstOrNull() ?: Backing.SILENCE)

    /** Ten percent slower, down to half speed. */
    fun slower(): Jam = copy(speed = step(-1))

    /** Ten percent faster, up to the song's own speed. */
    fun faster(): Jam = copy(speed = step(+1))

    private fun step(by: Int) = ((speed * 10).roundToInt() + by).coerceIn(5, 10) / 10f
}

/** What a jam does to the player: whether it is [muted], and the [speed] to set, null to leave it. */
data class JamPlayback(val muted: Boolean, val speed: Float?)

/**
 * What this jam does to the player for the song it plays, or a live [radio], never jammed: the song
 * muted, unless it plays one of its [stem]s, and slowed down. Its speed is set while a jam is on, and
 * as one starts, changes or ends ([jamChanged]); otherwise left as it is, set elsewhere maybe.
 */
fun Jam.playback(radio: Boolean, jamChanged: Boolean, stem: Boolean = false): JamPlayback {
    val jammed = on && !radio
    return JamPlayback(muted = jammed && !stem, speed = if (on || jamChanged) (if (jammed) speed else 1f) else null)
}

/** The jam the player is in, set from its controls, which the music service applies. */
object JamState {
    val jam = MutableStateFlow(Jam())
}

/** A song's ReplayGain, [gainDb], as the player's volume, at most full. */
fun replayGainVolume(gainDb: Float): Float = 10f.pow(gainDb / 20f).coerceIn(0f, 1f)

/** The [jam] on this player, for the song it plays: its volume, else the song's ReplayGain, and its speed. */
fun Player.applyVolumeAndSpeed(jam: Jam, jamChanged: Boolean) {
    val metadata = currentMediaItem?.mediaMetadata
    val playback = jam.playback(metadata?.mediaType == MediaMetadata.MEDIA_TYPE_RADIO_STATION, jamChanged)
    volume = if (playback.muted) 0f else replayGainVolume(metadata?.extras?.getFloat("replayGain") ?: 0f)
    playback.speed?.let { setPlaybackSpeed(it) }
}
