package fr.larriereguichet.chordpro

import org.junit.Assert.assertEquals
import org.junit.Test

class SheetInfoTest {

    @Test
    fun theKeyAndTheCapoAreReadFromTheirDirectives() {
        val song = """
            {title: A Paper Moon}
            {key: Am}
            {capo: 2}
            [Am]Under a paper moon
        """.trimIndent()

        assertEquals(SheetInfo(key = "Am", capo = 2), sheetInfo(song))
    }

    @Test
    fun withoutThemTheSheetSaysNothing() {
        assertEquals(SheetInfo(key = null, capo = null), sheetInfo("[G]Under a paper moon"))
    }

    @Test
    fun theFirstKeyIsTheSongsAndAnotherInstrumentsCapoIsNotOurs() {
        val song = """
            {capo-piano: 5}
            {capo-guitar: 3}
            {key: G}
            [G]Under a paper moon
            {key: A}
            [A]Over a cardboard sea
        """.trimIndent()

        assertEquals(SheetInfo(key = "G", capo = 3), sheetInfo(song))
    }

    @Test
    fun spacesAroundTheColonAreAllowed() {
        assertEquals(SheetInfo(key = "G", capo = 3), sheetInfo("{key : G}\n{capo :3}"))
    }

    @Test
    fun aCapoForTheGuitarWinsOverOneForAnyInstrument() {
        assertEquals(SheetInfo(key = null, capo = 3), sheetInfo("{capo: 0}\n{capo-guitar: 3}"))
    }

    @Test
    fun aCapoThatIsNoNumberIsIgnored() {
        assertEquals(SheetInfo(key = null, capo = null), sheetInfo("{capo: second fret}"))
    }
}
