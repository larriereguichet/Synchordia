package com.craftworks.music.ui.playing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.craftworks.music.R
import com.craftworks.music.jam.Backing
import com.craftworks.music.jam.Jam
import com.craftworks.music.jam.JamState

/**
 * Jam mode on a phone, below the player's controls as on a TV (see the TV's own JamControls): the
 * song silent, or one of its stems, slowed down by steps of ten percent.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JamControls(color: Color, modifier: Modifier = Modifier) {
    EndJamOnLeaving()
    val jam by JamState.jam.collectAsStateWithLifecycle()
    val backings by JamState.backings.collectAsStateWithLifecycle()
    val slower = stringResource(R.string.jam_slower)
    val faster = stringResource(R.string.jam_faster)
    fun set(new: Jam) {
        JamState.jam.value = new
    }
    val buttonColors = ButtonDefaults.outlinedButtonColors(contentColor = color)
    val padding = PaddingValues(horizontal = 12.dp)
    @Composable
    fun StepButton(symbol: String, description: String, onClick: () -> Unit) =
        OutlinedButton(onClick = onClick, colors = buttonColors, contentPadding = PaddingValues(0.dp),
            modifier = Modifier.size(40.dp).semantics { contentDescription = description }) { Text(symbol, Modifier.clearAndSetSemantics {}) }
    // the backing on a line of its own when a phone is too narrow for all of them
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedButton(onClick = { set(jam.copy(on = !jam.on)) }, colors = buttonColors, contentPadding = padding) {
            Text((if (jam.on) "✓ " else "") + stringResource(R.string.jam_mode))
        }
        if (jam.on) {
            // together on a line, the speed as wide at any value, the buttons kept under the finger
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                StepButton("−", slower) { set(jam.slower()) }
                Text("${jam.percent} %", color = color, textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 48.dp))
                StepButton("+", faster) { set(jam.faster()) }
            }
            if (backings.size > 1) {
                OutlinedButton(onClick = { set(jam.nextBacking(backings)) }, colors = buttonColors, contentPadding = padding) {
                    Text(stringResource(jam.backingIn(backings).label) + " ▸")
                }
            }
        }
    }
}

/**
 * Ends the jam as one leaves the screen it is played from, or the app, by Home or standby, not as
 * the activity is only made again: its controls out of sight, it would keep the song silent.
 */
@Composable
fun EndJamOnLeaving() {
    val activity = LocalActivity.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        fun end() {
            if (activity?.isChangingConfigurations != true) JamState.end()
        }
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) end() }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            end()
        }
    }
}

/** What a backing is called on its button, on a phone or a TV. */
internal val Backing.label: Int
    get() = when (this) {
        Backing.SILENCE -> R.string.jam_silence
        Backing.NO_GUITAR -> R.string.jam_no_guitar
        Backing.GUITAR_ONLY -> R.string.jam_guitar_only
    }
