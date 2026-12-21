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
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * End to end, on a device logged in to a Navidrome whose chordpro plugin serves a chord sheet for
 * the song: search its album, play it, and see the chord bar above its lyrics. The album and the
 * song are the library's, so they come as instrumentation arguments; without them the test is
 * skipped:
 *   adb shell am instrument -w -e album "'Pablo Honey'" -e song Creep \
 *     com.craftworks.music.dev.test/androidx.test.runner.AndroidJUnitRunner
 * It acts through the app's semantics, not the remote: on a TV, UI Automator's accessibility
 * connection keeps the navigation drawer open and the focus from leaving the home screen.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class ChordsOnTvTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val args = InstrumentationRegistry.getArguments()

    /** What the test did, for its failure message: a TV's log is too short to keep it. */
    private val trace = mutableListOf<String>()

    @Test
    fun aSongWithAChordSheetShowsItsChordsAboveItsLyrics() {
        val album = args.getString("album")
        val song = args.getString("song")
        assumeTrue("needs the album and song arguments", album != null && song != null)

        clickNear(hasContentDescription(compose.activity.getString(R.string.nav_search)))
        compose.waitUntilAtLeastOneExists(hasSetTextAction(), TIMEOUT)
        compose.onAllNodes(hasSetTextAction()).onFirst().apply {
            performTextInput(album!!)
            performImeAction()
        }
        clickNear(hasText(album!!))
        // the album, not the search, whose results may hold the song too
        compose.waitUntilDoesNotExist(hasSetTextAction(), TIMEOUT)
        clickNear(hasText(song!!))

        // Read off the screen by UI Automator: while a song plays its lyrics never stop moving, and
        // Compose's queries wait for them to. Compose's waitUntil still drives the test's clock,
        // which the app's coroutines, playing the song and opening its screen, run on.
        val device = UiDevice.getInstance(instrumentation)
        val chordBar = runCatching {
            compose.waitUntil(PLAYING_TIMEOUT) { device.hasObject(By.textStartsWith("→ ")) }
        }
        screenshot()
        assertTrue("no chord bar while $song plays, after:\n" + trace.joinToString("\n"), chordBar.isSuccess)
    }

    @After
    fun pause() {
        UiDevice.getInstance(instrumentation).executeShellCommand("input keyevent KEYCODE_MEDIA_PAUSE")
    }

    /**
     * Clicks, through its click action as TV components take no touch, the clickable view nearest
     * to the first node [matcher] finds: the node itself or what holds it, or what stands beside it,
     * as an album's card above its title or a track's number box beside its name.
     */
    private fun clickNear(matcher: SemanticsMatcher) {
        try {
            compose.waitUntilAtLeastOneExists(matcher and !hasSetTextAction(), TIMEOUT)
        } catch (e: ComposeTimeoutException) {
            throw AssertionError("nothing shows $matcher; on screen:\n" + compose.onRoot().printToString(maxDepth = 12), e)
        }
        val found = compose.onAllNodes(matcher and !hasSetTextAction()).onFirst()
        trace += ("found $matcher: ${found.fetchSemanticsNode().let { "${it.boundsInRoot} ${it.config}" }}")
        if (SemanticsActions.OnClick in found.fetchSemanticsNode().config) {
            found.performSemanticsAction(SemanticsActions.OnClick)
            return
        }
        val target = found.fetchSemanticsNode().boundsInRoot
        val clickables = compose.onAllNodes(hasClickAction())
        // the closest, and of those holding it, the smallest rather than a whole screen
        val nearest = clickables.fetchSemanticsNodes().indices.minWith(compareBy({ i ->
            val b = clickables[i].fetchSemanticsNode().boundsInRoot
            maxOf(b.left - target.right, target.left - b.right, 0f) + maxOf(b.top - target.bottom, target.top - b.bottom, 0f)
        }, { i -> clickables[i].fetchSemanticsNode().boundsInRoot.let { it.width * it.height } }))
        trace += ("clicked near it: ${clickables[nearest].fetchSemanticsNode().let { "${it.boundsInRoot} ${it.config}" }}")
        clickables[nearest].performSemanticsAction(SemanticsActions.OnClick)
    }

    /** What the screen showed, for a person to look at: the test cannot tell a chord from its place. */
    private fun screenshot() {
        val dir = instrumentation.targetContext.getExternalFilesDir(null) ?: return
        UiDevice.getInstance(instrumentation).takeScreenshot(File(dir, "chords-on-tv.png"))
    }

    private companion object {
        const val TIMEOUT = 15_000L
        const val PLAYING_TIMEOUT = 45_000L
    }
}
