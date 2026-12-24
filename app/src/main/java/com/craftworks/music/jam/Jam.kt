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
    /**
     * The backing after the one playing among [backings], the song's (see [backingIn]), back to the
     * first after the last.
     */
    fun nextBacking(backings: List<Backing>): Jam =
        copy(backing = backings.getOrNull(backings.indexOf(backingIn(backings)) + 1) ?: backings.firstOrNull() ?: Backing.SILENCE)

    /**
     * The backing playing among [backings], the song's: the chosen one, silence when the song has no
     * stem for it, the choice kept for the songs after.
     */
    fun backingIn(backings: List<Backing>): Backing = backing.takeIf { it in backings } ?: Backing.SILENCE

    /** Ten percent slower, down to half speed. */
    fun slower(): Jam = copy(speed = step(-1))

    /** Ten percent faster, up to the song's own speed. */
    fun faster(): Jam = copy(speed = step(+1))

    /** The speed in percent of the song's own, as its controls show it. */
    val percent: Int get() = (speed * 100).roundToInt()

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

/**
 * The jam the player is in, set from its controls, which the music service applies; and the
 * [backings] the song playing can be jammed with, which the service finds.
 */
object JamState {
    val jam = MutableStateFlow(Jam())
    val backings = MutableStateFlow(listOf(Backing.SILENCE))

    /** Ends the jam, its speed and backing kept for the next. */
    fun end() {
        jam.value = jam.value.copy(on = false)
    }
}

/** A song's ReplayGain, [gainDb], as the player's volume, at most full. */
fun replayGainVolume(gainDb: Float): Float = 10f.pow(gainDb / 20f).coerceIn(0f, 1f)

/**
 * The [jam] on this player, for the song it plays: its volume, full for a stem, whose gain is not
 * the song's, else the song's ReplayGain; and its speed.
 */
fun Player.applyVolumeAndSpeed(jam: Jam, jamChanged: Boolean) {
    val metadata = currentMediaItem?.mediaMetadata
    val stem = playsStem
    val playback = jam.playback(metadata?.mediaType == MediaMetadata.MEDIA_TYPE_RADIO_STATION, jamChanged, stem)
    volume = when {
        playback.muted -> 0f
        stem -> 1f
        else -> replayGainVolume(metadata?.extras?.getFloat("replayGain") ?: 0f)
    }
    playback.speed?.let { setPlaybackSpeed(it) }
}
