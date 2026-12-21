package com.craftworks.music.ui.playing.lyrics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.craftworks.music.chords.ChordNow
import com.craftworks.music.chords.LyricChord
import com.craftworks.music.chords.PieceSize
import com.craftworks.music.chords.SyllableChords
import com.craftworks.music.chords.layoutChordLine
import com.craftworks.music.chords.syllableSlots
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
 * A line's pieces, each drawn by [piece], with its chord of [chords] over its start, placed by
 * [layoutChordLine]: a chord runs over the text after it, the text left whole, and waits for room
 * after the one before; the line wraps between words, [endsWord] telling where they end. The chords
 * keep no room above or below their letters: they read with their words, the room going between
 * the lines.
 */
@Composable
fun ChordedLine(
    chords: List<String?>,
    endsWord: List<Boolean>,
    chordColor: Color,
    alignment: NowPlayingAlignment,
    piece: @Composable (Int) -> Unit,
) {
    val chordStyle = MaterialTheme.typography.titleLarge.copy(
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
    )
    Layout(
        contents = listOf(
            {
                chords.forEach {
                    Text(it.orEmpty(), style = chordStyle, fontWeight = FontWeight.Bold, color = chordColor.copy(alpha = 0.8f))
                }
            },
            // one node a piece, even one drawing nothing
            { chords.indices.forEach { Box { piece(it) } } },
        ),
        modifier = Modifier.fillMaxWidth(),
    ) { (chordMeasurables, pieceMeasurables), constraints ->
        // a piece wider than the line, a long word, wraps inside itself; a chord name never does
        val maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else Int.MAX_VALUE
        val chordPlaceables = chordMeasurables.map { it.measure(Constraints()) }
        val piecePlaceables = pieceMeasurables.map {
            it.measure(Constraints(maxWidth = if (constraints.hasBoundedWidth) maxWidth else Constraints.Infinity))
        }
        val line = layoutChordLine(
            chords.indices.map { i -> PieceSize(piecePlaceables[i].width, chords[i]?.let { chordPlaceables[i].width }, endsWord[i]) },
            maxWidth, CHORD_GAP.roundToPx(),
        )
        val chordHeight = chordPlaceables.maxOfOrNull { it.height } ?: 0
        val rowHeights = line.rowWidths.indices.map { row ->
            chordHeight + (chords.indices.filter { line.rows[it] == row }.maxOfOrNull { piecePlaceables[it].height } ?: 0)
        }
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else line.rowWidths.maxOrNull() ?: 0
        layout(width, rowHeights.sum()) {
            val rowTops = rowHeights.runningFold(0) { top, height -> top + height }
            chords.indices.forEach {
                val row = line.rows[it]
                // the pieces in their text's order; LEFT and RIGHT the line's start and end, which
                // a right-to-left system language swaps, as it does a plain line's; a row too wide
                // starts at the edge
                val rtl = layoutDirection == LayoutDirection.Rtl
                val toStart = (alignment == NowPlayingAlignment.LEFT) != rtl
                val left = when {
                    alignment == NowPlayingAlignment.CENTER -> (width - line.rowWidths[row]) / 2
                    toStart -> 0
                    else -> width - line.rowWidths[row]
                }.coerceAtLeast(0) + line.x[it]
                if (chords[it] != null) chordPlaceables[it].place(left, rowTops[row])
                piecePlaceables[it].place(left, rowTops[row] + chordHeight)
            }
        }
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
    val pieces = remember(words) { words.flatten() }
    val endsWord = remember(words) { words.flatMap { word -> word.indices.map { it == word.lastIndex } } }
    val over = remember(pieces, chords) { chordsOver(pieces, chords) }
    ChordedLine(over, endsWord, chordColor, alignment) {
        Text(text = pieces[it], style = style, fontWeight = FontWeight.SemiBold, color = textColor)
    }
}

/**
 * Word-synced [syllables], each drawn by [syllable], with their [chords]: on a syllable, over its
 * start, or after it, over a place of its own.
 */
@Composable
fun ChordedSyllables(
    syllables: List<String>,
    chords: List<SyllableChords>,
    chordColor: Color,
    alignment: NowPlayingAlignment,
    syllable: @Composable (Int) -> Unit,
) {
    val slots = remember(syllables, chords) { syllableSlots(syllables, chords) }
    ChordedLine(slots.map { it.chord }, slots.map { it.endsWord }, chordColor, alignment) { k ->
        slots[k].syllable?.let { syllable(it) }
    }
}
