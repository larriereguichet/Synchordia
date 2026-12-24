package com.craftworks.music.ui.playing.tv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import com.craftworks.music.R
import com.craftworks.music.jam.Backing
import com.craftworks.music.jam.Jam
import com.craftworks.music.jam.JamState
import kotlin.math.roundToInt

/**
 * Jam mode, to play along with friends: the song silent, or one of its stems, slowed down by steps
 * of ten percent if it goes too fast, its lyrics and chords still moving word by word.
 */
@Composable
fun JamControls(color: Color, modifier: Modifier = Modifier) {
    val jam by JamState.jam.collectAsStateWithLifecycle()
    val backings by JamState.backings.collectAsStateWithLifecycle()
    val slower = stringResource(R.string.jam_slower)
    val faster = stringResource(R.string.jam_faster)
    fun set(new: Jam) {
        JamState.jam.value = new
    }
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // one button either way, which keeps the remote's focus as it turns the jam on or off
        OutlinedButton(onClick = { set(jam.copy(on = !jam.on)) }) {
            Text((if (jam.on) "✓ " else "") + stringResource(R.string.jam_mode))
        }
        if (jam.on) {
            OutlinedButton(onClick = { set(jam.slower()) }, modifier = Modifier.semantics { contentDescription = slower }) { Text("−", Modifier.clearAndSetSemantics {}) }
            Text("${(jam.speed * 100).roundToInt()} %", color = color)
            OutlinedButton(onClick = { set(jam.faster()) }, modifier = Modifier.semantics { contentDescription = faster }) { Text("+", Modifier.clearAndSetSemantics {}) }
        }
        if (jam.on && backings.size > 1) {
            // one button turning through the song's backings, which keeps the remote's focus
            OutlinedButton(onClick = { set(jam.nextBacking(backings)) }) {
                Text(stringResource(jam.backingIn(backings).label) + " ▸")
            }
        }
    }
}

/** What a backing is called on its button. */
private val Backing.label: Int
    get() = when (this) {
        Backing.SILENCE -> R.string.jam_silence
        Backing.NO_GUITAR -> R.string.jam_no_guitar
        Backing.GUITAR_ONLY -> R.string.jam_guitar_only
    }
