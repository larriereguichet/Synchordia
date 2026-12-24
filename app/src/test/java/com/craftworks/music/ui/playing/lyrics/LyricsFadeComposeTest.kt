package com.craftworks.music.ui.playing.lyrics

import android.app.Application
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.craftworks.music.chords.LyricChord
import com.craftworks.music.data.model.Lyric
import com.craftworks.music.data.model.LyricsLine
import com.craftworks.music.ui.playing.NowPlayingAlignment
import com.craftworks.music.ui.playing.rememberShowing
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.RobolectricTestRunner

/**
 * How much composing a line change costs, line-synced lines in a list as the lyrics' own: their
 * fading and blurring, and the list scrolling to the new line, drawn rather than composed again.
 * The count, printed, is the one to compare between two builds.
 */
// The lyrics here are invented: this repository is public, a real song's words are not ours to publish.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w640dp-h360dp-xhdpi")
class LyricsFadeComposeTest {
    @get:Rule
    val compose = createComposeRule()

    private val lines = (0 until 30).map { LyricsLine(startMs = it * 3000, lines = listOf(Lyric("The paper moon line number $it"))) }

    /** The frames so far in which something was composed again. */
    private fun framesComposed() = Recomposer.runningRecomposers.value.sumOf { it.changeCount }

    @Test
    fun aLineChangeIsDrawnRatherThanComposedAgain() {
        var current by mutableIntStateOf(5)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            val state = rememberLazyListState()
            val currentVisible by state.rememberShowing { current }
            LaunchedEffect(current) { state.animateScrollToItem(current) }
            LazyColumn(state = state, modifier = Modifier.height(360.dp)) {
                itemsIndexed(lines) { i, line ->
                    SyncedLyricItem(line, i, current, useBlur = true, currentVisible = currentVisible, color = Color.White,
                        lyricsAnimationSpeed = 1200, lyricsAlignment = NowPlayingAlignment.CENTER,
                        // every other line with chords over it, drawn as their own
                        chords = if (i % 2 == 0) listOf(LyricChord("G", 0, line = i, part = 0, offset = 4)) else null)
                }
            }
        }
        compose.mainClock.advanceTimeBy(3_000)
        val before = framesComposed()

        current = 6
        Snapshot.sendApplyNotifications() // as a frame does, the clock advanced by hand
        // the fading's 1.2 s, and some
        repeat(100) { compose.mainClock.advanceTimeByFrame() }

        val composed = framesComposed() - before
        println("Frames composed over a line change: $composed of 100")
        assertTrue("$composed frames of 100 composed over a line change", composed <= 5)
    }
}
