package com.craftworks.music

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import android.view.KeyEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.craftworks.music.jam.Jam
import com.craftworks.music.jam.JamState
import com.craftworks.music.jam.playsStem
import com.craftworks.music.player.ChoraMediaLibraryService
import androidx.test.platform.app.InstrumentationRegistry
import androidx.media3.common.Player
import androidx.test.uiautomator.By
import com.craftworks.music.data.model.id
import com.craftworks.music.data.repository.LyricsState
import com.craftworks.music.ui.playing.lyrics.CHORDS_TAG
import androidx.test.uiautomator.UiDevice
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * End to end, on a device logged in to a Navidrome whose chordpro plugin serves a chord sheet for
 * the song: search its album, play it, and see its chords among its lyrics. The album and the
 * song are the library's, so they come as instrumentation arguments; without them the test is
 * skipped:
 *   adb shell am instrument -w -e album "'Pablo Honey'" -e song Creep \
 *     com.craftworks.music.dev.test/androidx.test.runner.AndroidJUnitRunner
 * With -e at <ms>, its screenshot is taken at that moment of the song, a chorus say. With -e jam <n>,
 * it turns jam mode on from the player's controls and slows it down n times: the song silent, slower;
 * with -e backing <k> too, it presses the backing button k times: one of the song's stems heard,
 * and with -e shuffle true, the album shuffled first, played on in the same order.
 * It acts through the app's semantics, not the remote: on a TV, UI Automator's accessibility
 * connection keeps the navigation drawer open and the focus from leaving the home screen.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class ChordsOnTvTest {
    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    /** Out of standby or the screensaver first, which a TV starts after a few idle minutes. */
    @get:Rule(order = 0)
    val awake = object : ExternalResource() {
        override fun before() {
            UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
                .executeShellCommand("input keyevent KEYCODE_WAKEUP")
        }
    }

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val args = InstrumentationRegistry.getArguments()

    /** Whether the test started a song, which it then pauses: the TV is the household's. */
    private var played = false

    /** What the test clicked, for its failure messages: a TV's log is too short to keep it. */
    private val trace = mutableListOf<String>()

    @Test
    fun aSongWithAChordSheetShowsItsChordsAboveItsLyrics() {
        val album = args.getString("album")
        val song = args.getString("song")
        assumeTrue("needs the album and song arguments", album != null && song != null)
        album!!
        song!!

        clickNear(hasContentDescription(compose.activity.getString(R.string.nav_search)))
        compose.waitUntilAtLeastOneExists(hasSetTextAction(), TIMEOUT)
        compose.onAllNodes(hasSetTextAction()).onFirst().apply {
            performTextInput(album)
            performImeAction()
        }
        clickNear(hasText(album))
        // the album, not the search, whose results may hold the song too
        compose.waitUntilDoesNotExist(hasSetTextAction(), TIMEOUT)
        LyricsState.lyrics.value = null // none left of a song played before, restored as the app starts
        clickNear(hasText(song))
        played = true

        // Read off the lyrics the app holds, the screenshot showing where they are drawn: while a
        // song plays its lyrics never stop moving, which Compose's queries wait for, and UI
        // Automator misses one time in a few the chords on screen. Compose's waitUntil still drives
        // the test's clock, which the app's coroutines, playing the song and opening its screen, run on.
        val chords = runCatching {
            compose.waitUntil(PLAYING_TIMEOUT) {
                playingTitle() == song && LyricsState.lyrics.value?.chords.orEmpty().isNotEmpty()
            }
        }
        if (chords.isSuccess) {
            // the player screen open, its chords drawn, for the screenshot and the keys to reach
            // its controls; past the timeout too, as UI Automator may miss them
            runCatching { compose.waitUntil(TIMEOUT) { device.hasObject(By.res(CHORDS_TAG)) } }
        }
        if (args.getString("shuffle").toBoolean()) {
            shuffled = true
            onPlayer { it.shuffleModeEnabled = true }
        }
        // without chords, the player screen may not be open for the keys: the test fails on them
        args.getString("jam")?.toIntOrNull()?.takeIf { chords.isSuccess }?.let { slower ->
            val order = playOrder()
            // with the remote: the player screen never idles for Compose's queries. A key shows the
            // controls, the focus on play; down to the progress bar, down to Jam, then right to −
            fun press(vararg keys: Int) = keys.forEach {
                device.pressKeyCode(it)
                runCatching { compose.waitUntil(KEY_PAUSE) { false } }
            }
            jammed = true // reset after, even should a key fail
            press(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_CENTER)
            press(KeyEvent.KEYCODE_DPAD_RIGHT)
            repeat(slower) { press(KeyEvent.KEYCODE_DPAD_CENTER) }
            val backing = args.getString("backing")?.toIntOrNull()
            if (backing != null) {
                // right of +, the backing button, there once the song's stems are found; pressed
                // before the controls hide, which they do after a few idle seconds
                runCatching { compose.waitUntil(TIMEOUT) { JamState.backings.value.size > 1 } }
                press(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_RIGHT)
                repeat(backing) { press(KeyEvent.KEYCODE_DPAD_CENTER) }
            }
            runCatching { compose.waitUntil(SETTLE) { false } }
            var volume = -1f
            var speed = -1f
            var stem = false
            onPlayer {
                volume = it.volume
                speed = it.playbackParameters.speed
                stem = it.playsStem
            }
            assertEquals(maxOf(0.5f, 1f - slower / 10f), speed, 0.001f)
            if (backing == null) {
                assertEquals(0f, volume, 0f)
            } else {
                assertTrue("no stem plays after $backing presses on the backing: ${JamState.jam.value}, backings ${JamState.backings.value}", stem)
                assertEquals(1f, volume, 0f)
                assertEquals("the queue's order once a stem plays", order, playOrder())
            }
        }
        args.getString("at")?.toLongOrNull()?.let { at ->
            onPlayer { it.seekTo(at) }
            // waiting on the test's clock, which the app's coroutines run on
            runCatching { compose.waitUntil(SETTLE) { false } }
        }
        screenshot()
        assertTrue("no chords while $song plays, after:\n${trace.joinToString("\n")}", chords.isSuccess)
    }

    @After
    fun pause() {
        if (jammed) JamState.jam.value = Jam()
        if (shuffled) onPlayer { it.shuffleModeEnabled = false }
        if (played) device.executeShellCommand("input keyevent KEYCODE_MEDIA_PAUSE")
    }

    /** Whether the test turned jam mode on, which it turns off: the TV is the household's. */
    private var jammed = false

    /** Whether the test shuffled the queue, which it then plays in order again. */
    private var shuffled = false

    private fun onPlayer(action: (Player) -> Unit) =
        instrumentation.runOnMainSync { ChoraMediaLibraryService.getInstance()?.player?.let(action) }

    private fun playingTitle(): String? {
        var title: String? = null
        onPlayer { title = it.currentMediaItem?.mediaMetadata?.title?.toString() }
        return title
    }

    /** The queue's songs in the order the player plays them, shuffled or not. */
    private fun playOrder(): List<String?> {
        var order = emptyList<String?>()
        onPlayer { player ->
            val timeline = player.currentTimeline
            val shuffled = player.shuffleModeEnabled
            order = generateSequence(timeline.getFirstWindowIndex(shuffled).takeIf { it >= 0 }) {
                timeline.getNextWindowIndex(it, Player.REPEAT_MODE_OFF, shuffled).takeIf { next -> next >= 0 }
            }.map { player.getMediaItemAt(it).mediaMetadata.id }.toList()
        }
        return order
    }

    /**
     * Clicks, through its click action as TV components take no touch, the clickable view nearest
     * to the first node [matcher] finds: the node itself or what holds it, or what stands beside it,
     * as an album's card above its title or a track's number box beside its name.
     */
    private fun clickNear(matcher: SemanticsMatcher) {
        val shown = matcher and !hasSetTextAction() // not the search field the text was typed in
        try {
            compose.waitUntilAtLeastOneExists(shown, TIMEOUT)
        } catch (e: ComposeTimeoutException) {
            throw AssertionError("nothing shows $matcher, after:\n${trace.joinToString("\n")}\non screen:\n" +
                compose.onRoot().printToString(maxDepth = 12), e)
        }
        val found = compose.onAllNodes(shown).onFirst()
        val node = found.fetchSemanticsNode()
        if (SemanticsActions.OnClick in node.config) {
            trace += "clicked ${node.boundsInRoot}"
            found.performSemanticsAction(SemanticsActions.OnClick)
            return
        }
        val target = node.boundsInRoot
        val clickables = compose.onAllNodes(hasClickAction())
        val bounds = clickables.fetchSemanticsNodes().map { it.boundsInRoot }
        // the closest, and of those holding it, the smallest rather than a whole screen
        val nearest = bounds.indices.minWith(compareBy({ i ->
            val b = bounds[i]
            maxOf(b.left - target.right, target.left - b.right, 0f) + maxOf(b.top - target.bottom, target.top - b.bottom, 0f)
        }, { i -> bounds[i].width * bounds[i].height }))
        trace += "clicked ${bounds[nearest]}, near ${target}"
        clickables[nearest].performSemanticsAction(SemanticsActions.OnClick)
    }

    /** What the screen showed, for a person to look at: the test cannot tell a chord from its place. */
    private fun screenshot() {
        val dir = instrumentation.targetContext.getExternalFilesDir(null) ?: return
        device.takeScreenshot(File(dir, "chords-on-tv.png"))
    }

    private companion object {
        const val TIMEOUT = 15_000L
        const val PLAYING_TIMEOUT = 45_000L
        /** How long the lyrics take to scroll to where the song was moved. */
        const val SETTLE = 4_000L
        /** How long the screen takes to answer a key. */
        const val KEY_PAUSE = 700L
    }
}
