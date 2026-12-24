package com.craftworks.music.jam

import android.app.Application
import android.net.Uri
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A stem swapped in for the song playing, on a real player: the queue played as it was. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class StemSwapTest {
    private val player = ExoPlayer.Builder(ApplicationProvider.getApplicationContext<Application>())
        .setLooper(Looper.getMainLooper())
        .build()

    @After
    fun release() = player.release()

    private fun queue(size: Int) = player.setMediaItems((0 until size).map { MediaItem.fromUri("media://p/song$it") })

    /** The queue's items in the order it plays them. */
    private fun playOrder(): List<String> {
        val timeline = player.currentTimeline
        val order = generateSequence(timeline.getFirstWindowIndex(player.shuffleModeEnabled)) {
            timeline.getNextWindowIndex(it, Player.REPEAT_MODE_OFF, player.shuffleModeEnabled).takeIf { next -> next >= 0 }
        }
        return order.map { player.getMediaItemAt(it).localConfiguration!!.uri.toString() }.toList()
    }

    /** Five songs shuffled, the last playing, third in the order. */
    private fun shuffledAtTheLast() {
        queue(5)
        player.setShuffleOrder(DefaultShuffleOrder(intArrayOf(3, 0, 4, 1, 2), 0))
        player.shuffleModeEnabled = true
        player.seekTo(4, 0)
    }

    @Test
    fun aShuffledQueueKeepsItsOrder() {
        shuffledAtTheLast()

        player.playFrom(Uri.parse("media://p/stem4"))

        assertEquals(
            listOf("media://p/song3", "media://p/song0", "media://p/stem4", "media://p/song1", "media://p/song2"),
            playOrder(),
        )
        assertEquals(4, player.currentMediaItemIndex)
    }

    @Test
    fun aShuffledQueuePassesByNoOtherSong() {
        shuffledAtTheLast()
        val turnedTo = mutableListOf<String>()
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                turnedTo += mediaItem?.localConfiguration?.uri.toString()
            }
        })

        player.playFrom(Uri.parse("media://p/stem4"))

        assertEquals(listOf("media://p/stem4"), turnedTo)
    }

    @Test
    fun aQueueInOrderStaysSo() {
        queue(3)
        player.seekTo(1, 0)

        player.playFrom(Uri.parse("media://p/stem1"))

        assertEquals(listOf("media://p/song0", "media://p/stem1", "media://p/song2"), playOrder())
    }
}
