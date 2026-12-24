package com.craftworks.music.ui.playing

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.craftworks.music.jam.Backing
import com.craftworks.music.jam.Jam
import com.craftworks.music.jam.JamState
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Jam mode's controls on a phone, below the player's, as on a TV: turned on, slowed down, a stem
 * chosen. Its look is compared with src/test/screenshots, as [ChordsScreenshotTest]'s.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h640dp-xhdpi")
class JamControlsScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @After
    fun reset() {
        JamState.jam.value = Jam()
        JamState.backings.value = listOf(Backing.SILENCE)
    }

    // as wide as the player's controls on a phone, 24 dp in from each side
    private fun show() = compose.setContent {
        MaterialTheme(colorScheme = darkColorScheme()) {
            JamControls(Color.White, Modifier.background(Color.Black).width(312.dp))
        }
    }

    @Test
    fun turnedOnFromItsButton() {
        show()

        compose.onNodeWithText("Jam").performClick()

        assertTrue(JamState.jam.value.on)
        compose.onNodeWithText("100 %").assertIsDisplayed()
    }

    @Test
    fun slowedDownAndSpedUpByTenPercent() {
        JamState.jam.value = Jam(on = true)
        show()

        compose.onNodeWithContentDescription("Slower").performClick()
        compose.onNodeWithContentDescription("Slower").performClick()
        compose.onNodeWithContentDescription("Faster").performClick()

        assertEquals(0.9f, JamState.jam.value.speed, 0.001f)
        compose.onNodeWithText("90 %").assertIsDisplayed()
    }

    @Test
    fun aBackingChosenAmongTheSongsStems() {
        JamState.jam.value = Jam(on = true)
        JamState.backings.value = listOf(Backing.SILENCE, Backing.NO_GUITAR)
        show()

        compose.onNodeWithText("Silence ▸").performClick()

        assertEquals(Backing.NO_GUITAR, JamState.jam.value.backing)
        compose.onNodeWithText("No guitar ▸").assertIsDisplayed()
    }

    @Test
    fun noBackingButtonForASongWithoutStems() {
        JamState.jam.value = Jam(on = true)
        show()

        compose.onNodeWithText("Silence ▸").assertDoesNotExist()
    }

    @Test
    fun endsAsItsScreenIsLeft() {
        JamState.jam.value = Jam(on = true, speed = 0.8f)
        var shown by mutableStateOf(true)
        compose.setContent {
            if (shown) JamControls(Color.White)
        }

        shown = false
        compose.waitForIdle()

        assertEquals(Jam(on = false, speed = 0.8f), JamState.jam.value)
    }

    @Test
    fun looksLikeThis() {
        // the longest backing, at the widest speed
        JamState.jam.value = Jam(on = true, backing = Backing.GUITAR_ONLY)
        JamState.backings.value = listOf(Backing.SILENCE, Backing.NO_GUITAR, Backing.GUITAR_ONLY)
        show()

        compose.onRoot().captureRoboImage()
    }
}
