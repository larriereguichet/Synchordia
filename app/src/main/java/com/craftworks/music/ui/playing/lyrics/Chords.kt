package com.craftworks.music.ui.playing.lyrics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.craftworks.music.chords.ChordNow
import com.craftworks.music.chords.LyricChord
import com.craftworks.music.chords.chordsOver
import com.craftworks.music.chords.piecesOf
import com.craftworks.music.ui.playing.NowPlayingAlignment

/** The chord playing now, large, and the next one beside it: what a guitarist reads while playing. */
@Composable
fun ChordBar(now: ChordNow, color: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = now.current ?: "–",
            style = MaterialTheme.typography.displayMedium,
            fontWeight = FontWeight.Bold,
            color = color,
        )
        now.next?.let {
            Text(
                text = "→ $it",
                style = MaterialTheme.typography.headlineMedium,
                color = color.copy(alpha = 0.6f),
            )
        }
    }
}

/**
 * [chord] over the start of [content], a piece of a line; without one, the height it would take, so
 * that the pieces of a line keep their text on one level. A chord wider than its piece runs over what
 * follows, the text left whole, unless [nextHasChord]: then its piece widens to keep room between them.
 */
@Composable
fun ChordAbove(chord: String?, color: Color, nextHasChord: Boolean = false, content: @Composable () -> Unit = {}) {
    Column {
        Text(
            text = chord.orEmpty(),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = color.copy(alpha = 0.8f),
            modifier = Modifier.layout { measurable, constraints ->
                val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity))
                val width = if (nextHasChord) placeable.width + CHORD_GAP.roundToPx() else 0
                layout(width.coerceIn(constraints.minWidth, constraints.maxWidth), placeable.height) {
                    placeable.place(0, 0)
                }
            },
        )
        content()
    }
}

/** The least room between two chords. */
private val CHORD_GAP = 12.dp

/** [text] with [chords] over the words they fall on, wrapping between words as a line's text does. */
@Composable
fun ChordedText(
    text: String,
    chords: List<LyricChord>,
    style: TextStyle,
    textColor: Color,
    chordColor: Color,
    alignment: NowPlayingAlignment,
) {
    val words = remember(text, chords) { piecesOf(text, chords) }
    val over = remember(words, chords) { chordsOver(words.flatten(), chords) }
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = when (alignment) {
            NowPlayingAlignment.LEFT -> Arrangement.Start
            NowPlayingAlignment.CENTER -> Arrangement.Center
            NowPlayingAlignment.RIGHT -> Arrangement.End
        },
    ) {
        var piece = 0
        words.forEach { word ->
            // a word's pieces kept together, as a chord inside one cuts it
            Row {
                word.forEach { text ->
                    ChordAbove(over[piece], chordColor, nextHasChord = over.getOrNull(++piece) != null) {
                        Text(text = text, style = style, fontWeight = FontWeight.SemiBold, color = textColor)
                    }
                }
            }
        }
    }
}
