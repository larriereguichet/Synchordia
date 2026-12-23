package com.craftworks.music.ui.playing.lyrics

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.craftworks.music.chords.LyricChord
import com.craftworks.music.data.model.Lyric
import com.craftworks.music.data.model.LyricsLine
import com.craftworks.music.data.model.SyncedWord
import com.craftworks.music.ui.playing.NowPlayingAlignment
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The chords over their words, drawn on the JVM and compared with the images in src/test/screenshots:
 *   bin/gradle :app:recordRoborazziDebug   (after a change meant to show)
 *   bin/gradle :app:verifyRoborazziDebug   (fails on any other)
 * A plain Application, not the app's, which needs Hilt and a server.
 */
// The lyrics here are invented: this repository is public, a real song's words are not ours to publish.
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w640dp-h360dp-xhdpi")
class ChordsScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun chord(name: String, offset: Int, part: Int = 0) = LyricChord(name, 0, line = 0, part = part, offset = offset)

    // "Under a paper moon": G on "Under", C on the space before "a", D inside "paper", A after "moon"
    private val chords = listOf(chord("G", 0), chord("C", 5), chord("D", 10), chord("A", 18))

    @Test
    fun lineSyncedLyrics() = capture {
        SyncedLyricItem(
            lyric = LyricsLine(startMs = 0, endMs = 4_000, lines = listOf(Lyric("Under a paper moon"))),
            index = 0, currentLyricIndex = 0, useBlur = false, visibleItemsInfo = emptyList(),
            color = Color.White, lyricsAlignment = NowPlayingAlignment.LEFT, chords = chords,
        )
        SyncedLyricItem(
            lyric = LyricsLine(startMs = 0, endMs = 4_000, lines = listOf(Lyric("Paper moon"))),
            index = 0, currentLyricIndex = 0, useBlur = false, visibleItemsInfo = emptyList(),
            color = Color.White, lyricsAlignment = NowPlayingAlignment.CENTER,
            // a chord name wider than its syllable
            chords = listOf(chord("Cmaj7", 2), chord("G", 6)),
        )
        SyncedLyricItem(
            lyric = LyricsLine(startMs = 0, endMs = 4_000, lines = listOf(Lyric("Hey you"))),
            index = 0, currentLyricIndex = 0, useBlur = false, visibleItemsInfo = emptyList(),
            color = Color.White, lyricsAlignment = NowPlayingAlignment.RIGHT,
            // a wide chord on the last, short word, which must stay on screen
            chords = listOf(chord("Em", 0), chord("Cadd9/E", 4)),
        )
    }

    @Test
    fun wordSyncedLyrics() = capture {
        val words = listOf("Under ", "a ", "pa", "per ", "moon").mapIndexed { i, w -> SyncedWord(w, i * 500, null) }
        WordSyncedLyricItem(
            lyric = LyricsLine(startMs = 0, endMs = 4_000, lines = listOf(Lyric("Under a paper moon", words))),
            index = 0, currentLyricIndex = 0, currentPosition = 0, useBlur = false, useWordBounce = false,
            visibleItemsInfo = emptyList(), color = Color.White, lyricsAlignment = NowPlayingAlignment.LEFT,
            chords = chords,
        )
    }

    @Test
    fun aPassageWithNoWords() = capture {
        // the second chord playing; the same passage not playing, centred, below
        val passage = listOf("B", "F#", "E", "B").mapIndexed { i, name -> LyricChord(name, i * 2_000L, line = 0) }
        PassageChords(passage, 3_000, true, Color.White, NowPlayingAlignment.LEFT, 0) {}
        PassageChords(passage, 3_000, false, Color.White, NowPlayingAlignment.CENTER, 0) {}
    }

    private fun capture(content: @Composable () -> Unit) {
        compose.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Column(Modifier.background(Color(0xFF202020)).width(600.dp).padding(16.dp)) { content() }
            }
        }
        compose.onRoot().captureRoboImage()
    }
}
