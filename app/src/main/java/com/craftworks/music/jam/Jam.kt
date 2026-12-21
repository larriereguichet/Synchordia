package com.craftworks.music.jam

import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Playing along with friends: the song silent, at a [speed] they choose, its lyrics and chords still
 * moving word by word. Off, the song plays as it is.
 */
data class Jam(val on: Boolean = false, val speed: Float = 1f) {
    /** Ten percent slower, down to half speed. */
    fun slower(): Jam = copy(speed = step(-1))

    /** Ten percent faster, up to one and a half. */
    fun faster(): Jam = copy(speed = step(+1))

    private fun step(by: Int) = ((speed * 10).roundToInt() + by).coerceIn(5, 15) / 10f

    /** The player's volume: none in a jam, else the song's own, its [replayGain]. */
    fun volume(replayGain: Float): Float = if (on) 0f else replayGain

    /** The speed the song plays at. */
    val playbackSpeed: Float get() = if (on) speed else 1f
}

/** The jam the player is in, set from its controls. */
object JamState {
    val jam = MutableStateFlow(Jam())
}

/** A song's ReplayGain, [gainDb], as the player's volume, at most full. */
fun replayGainVolume(gainDb: Float): Float = 10f.pow(gainDb / 20f).coerceIn(0f, 1f)

/** How long [songMs] of the song lasts while it plays at [speed]. */
fun realTimeMs(songMs: Long, speed: Float): Long = (songMs / speed).roundToLong()
