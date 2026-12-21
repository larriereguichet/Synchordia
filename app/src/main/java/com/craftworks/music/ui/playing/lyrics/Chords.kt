package com.craftworks.music.ui.playing.lyrics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.craftworks.music.chords.chordAt
import com.craftworks.music.ui.playing.NowPlayingAlignment
import fr.larriereguichet.chordpro.PlacedChord

/** The chord playing now, large, and the next one beside it: what a guitarist reads while playing. */
@Composable
fun ChordBar(chords: List<PlacedChord>, positionMs: Int, color: Color) {
    val now = chordAt(chords, positionMs.toLong())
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

/** A line's chords, in order, above it. */
@Composable
fun LineChords(names: List<String>, color: Color, alignment: NowPlayingAlignment) {
    Text(
        text = names.joinToString("   "),
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = color.copy(alpha = 0.8f),
        modifier = Modifier.fillMaxWidth(),
        textAlign = when (alignment) {
            NowPlayingAlignment.LEFT -> TextAlign.Start
            NowPlayingAlignment.CENTER -> TextAlign.Center
            NowPlayingAlignment.RIGHT -> TextAlign.End
        },
    )
}
