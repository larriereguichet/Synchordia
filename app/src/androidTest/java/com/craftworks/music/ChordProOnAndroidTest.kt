package com.craftworks.music

import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.larriereguichet.chordpro.PlacedChord
import fr.larriereguichet.chordpro.SyncedLine
import fr.larriereguichet.chordpro.placedChords
import fr.larriereguichet.chordpro.sheetInfo
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The chordpro module on Android's own regex engine, ICU, which refuses patterns the JVM its tests
 * run on accepts, a bare "}" for one: a sheet that goes through each of its patterns. No server.
 */
// The lyrics here are invented: this repository is public, a real song's words are not ours to publish.
@RunWith(AndroidJUnit4::class)
class ChordProOnAndroidTest {

    @Test
    fun aSheetGoesThroughEveryPatternOfTheModule() {
        val sheet = """
            {title: A Paper Moon}
            {capo-guitar: 2}
            {start_of_grid}
            |: G . D~A . :|
            {end_of_grid}
            [G]Under a [*soft]paper [D]moon
        """.trimIndent()
        val lyrics = listOf(SyncedLine(startMs = 8_000, text = "Under a paper moon"))

        assertEquals(
            listOf(
                PlacedChord("G", 0, null, null), PlacedChord("D", 4_000, null, null),
                PlacedChord("A", 5_000, null, null), PlacedChord("G", 8_000, 0, 0),
                PlacedChord("D", 11_111, 0, 14),
            ),
            // the grid over the 4 beats before the line; D at 14 of its 18 characters, until the song ends
            placedChords(sheet, lyrics, songEndMs = 12_000),
        )
        assertEquals(2, sheetInfo(sheet).capo)
    }
}
