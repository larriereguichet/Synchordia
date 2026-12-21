package com.craftworks.music.jam

import androidx.media3.common.Player
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Playing along with friends: the song silent, at a [speed] they choose, its own or slower, down to
 * half, its lyrics and chords still moving word by word. Off, the song plays as it is.
 */
data class Jam(val on: Boolean = false, val speed: Float = 1f) {
    /** Ten percent slower, down to half speed. */
    fun slower(): Jam = copy(speed = step(-1))

    /** Ten percent faster, up to the song's own speed. */
    fun faster(): Jam = copy(speed = step(+1))

    private fun step(by: Int) = ((speed * 10).roundToInt() + by).coerceIn(5, 10) / 10f

    /** The player's volume: none in a jam, else the song's own, its [replayGain]. */
    fun volume(replayGain: Float): Float = if (on) 0f else replayGain

    /** The speed the song plays at. */
    val playbackSpeed: Float get() = if (on) speed else 1f
}

/** The jam the player is in, set from its controls, which the music service applies. */
object JamState {
    val jam = MutableStateFlow(Jam())
}

/** A song's ReplayGain, [gainDb], as the player's volume, at most full. */
fun replayGainVolume(gainDb: Float): Float = 10f.pow(gainDb / 20f).coerceIn(0f, 1f)

/** The player's volume in [jam] for the song it plays, over its ReplayGain. */
fun Player.jamVolume(jam: Jam): Float =
    jam.volume(replayGainVolume(currentMediaItem?.mediaMetadata?.extras?.getFloat("replayGain") ?: 0f))

/** The [jam], as it is set, on this player: its volume and its speed. */
fun Player.applyJam(jam: Jam) {
    volume = jamVolume(jam)
    setPlaybackSpeed(jam.playbackSpeed)
}
