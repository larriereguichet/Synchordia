package com.craftworks.music.ui.playing.tv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import com.craftworks.music.R
import com.craftworks.music.jam.Jam
import com.craftworks.music.jam.JamState
import com.craftworks.music.jam.replayGainVolume
import kotlin.math.roundToInt

/**
 * Jam mode, to play along with friends: the song silent, at the speed chosen, slower or faster by
 * ten percent, its lyrics and chords still moving word by word.
 */
@Composable
fun JamControls(player: Player, color: Color, modifier: Modifier = Modifier) {
    val jam by JamState.jam.collectAsStateWithLifecycle()
    fun set(new: Jam) {
        JamState.jam.value = new
        player.volume = new.volume(replayGainVolume(player.mediaMetadata.extras?.getFloat("replayGain") ?: 0f))
        player.setPlaybackSpeed(new.playbackSpeed)
    }
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // one button either way, which keeps the remote's focus as it turns the jam on or off
        OutlinedButton(onClick = { set(jam.copy(on = !jam.on)) }) {
            Text(if (jam.on) "✓ " + stringResource(R.string.jam_mode) else stringResource(R.string.jam_mode))
        }
        if (jam.on) {
            OutlinedButton(onClick = { set(jam.slower()) }) { Text("−") }
            Text("${(jam.speed * 100).roundToInt()} %", color = color)
            OutlinedButton(onClick = { set(jam.faster()) }) { Text("+") }
        }
    }
}
