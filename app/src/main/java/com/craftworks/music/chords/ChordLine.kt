package com.craftworks.music.chords

/** A piece of a line, as wide as its [text] and its [chord] over it, if any; the last of its word or not. */
data class PieceSize(val text: Int, val chord: Int?, val endsWord: Boolean)

/** Where each piece of a line goes: its [x] in its row, its row, and each row's width, chords included. */
data class ChordLineLayout(val x: List<Int>, val rows: List<Int>, val rowWidths: List<Int>)

/**
 * The pieces of a line, each with its chord over its start, one after the other: a chord wider than
 * its piece runs over what follows, the text left whole, until the next chord, which waits [gap]
 * after it, its text moving with it. Rows wrap between words, past [maxWidth], chords included.
 */
fun layoutChordLine(pieces: List<PieceSize>, maxWidth: Int, gap: Int): ChordLineLayout {
    val x = IntArray(pieces.size)
    val rows = IntArray(pieces.size)
    val rowWidths = mutableListOf<Int>()
    var cursor = 0
    var chordEnd: Int? = null // where the row's last chord ends
    var width = 0
    var rowEmpty = true

    /** Places the pieces [from] until [to] at the cursor; how far they reach, chords included. */
    fun place(from: Int, to: Int): Int {
        var reach = 0
        for (i in from until to) {
            val chord = pieces[i].chord
            val before = chordEnd
            x[i] = if (chord != null && before != null) maxOf(cursor, before + gap) else cursor
            if (chord != null) chordEnd = x[i] + chord
            cursor = x[i] + pieces[i].text
            reach = maxOf(reach, cursor, chordEnd ?: 0)
        }
        return reach
    }

    val wordEnds = pieces.indices.filter { pieces[it].endsWord || it == pieces.lastIndex }.map { it + 1 }
    var from = 0
    for (to in wordEnds) {
        var reach = place(from, to)
        if (reach > maxWidth && !rowEmpty) {
            rowWidths += width
            width = 0
            cursor = 0
            chordEnd = null
            reach = place(from, to)
        }
        for (i in from until to) rows[i] = rowWidths.size
        width = maxOf(width, reach)
        rowEmpty = false
        from = to
    }
    if (pieces.isNotEmpty()) rowWidths += width
    return ChordLineLayout(x.toList(), rows.toList(), rowWidths)
}

/** A place in a word-synced line: a [syllable], by its index, or the place after one; its chord. */
data class Slot(val syllable: Int?, val chord: String?, val endsWord: Boolean = false)

/**
 * The places of word-synced [syllables] with their [chords]: each syllable, with the chord on it, then
 * a place of its own for a chord after it; a word ending with its last syllable's space, as the words
 * are grouped.
 */
fun syllableSlots(syllables: List<String>, chords: List<SyllableChords>): List<Slot> =
    syllables.indices.flatMap { i ->
        val endsWord = syllables[i].endsWith(" ")
        val after = chords[i].after
        if (after == null) listOf(Slot(i, chords[i].on, endsWord))
        else listOf(Slot(i, chords[i].on), Slot(null, after, endsWord))
    }
