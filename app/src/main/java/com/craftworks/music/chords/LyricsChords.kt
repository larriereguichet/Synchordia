package com.craftworks.music.chords

import com.craftworks.music.data.model.Lyric
import com.craftworks.music.data.model.Lyrics
import com.craftworks.music.data.model.LyricsLine
import com.craftworks.music.data.model.LyricsRole
import com.craftworks.music.data.model.SyncType
import com.craftworks.music.data.providers.media.subsonic.SubsonicStructuredLyrics
import fr.larriereguichet.chordpro.SyncedLine
import fr.larriereguichet.chordpro.TimedWord
import fr.larriereguichet.chordpro.placedChords

/** The language under which Synchordia's Navidrome plugin hands the song's ChordPro sheet. */
private const val CHORDPRO_LANG = "chordpro"

/** A server's lyrics, the chord sheet among them taken out and joined to each of the others. */
fun List<SubsonicStructuredLyrics>.toLyricsWithChordSheet(): List<Lyrics> {
    val (sheets, lyrics) = partition { it.lang == CHORDPRO_LANG }
    val sheet = sheets.firstOrNull()?.line?.joinToString("\n") { it.value }
    return lyrics.map { it.toLyrics().copy(chordPro = sheet) }
}

/**
 * A chord of the sheet, struck at [atMs]. When it is sung on a synced line, [line] is that line's
 * index, [part] the index of the part of the line it is on, and [offset] how many characters into
 * that part's text it falls.
 */
data class LyricChord(val chord: String, val atMs: Long, val line: Int? = null, val part: Int = 0, val offset: Int = 0)

/**
 * The indexes of the parts of a line its chords are sung on: its main ones, or all of them when it
 * has none. Joined by a space, their [shown] texts make the one the sheet's lines are matched against.
 */
private fun LyricsLine.sungParts(): List<Int> =
    lines.indices.filter { lines[it].role == LyricsRole.MAIN }.ifEmpty { lines.indices.toList() }

/** A part's text as shown, which a chord's offset is into: its words when it has some, as a TTML part's text lacks its spaces. */
private fun Lyric.shown(): String = words?.takeIf { it.isNotEmpty() }?.joinToString("") { it.text } ?: text

/** The chords of the lyrics' sheet, placed on their lines; none without a sheet or synced lyrics. */
fun chordsOf(lyrics: Lyrics, songEndMs: Long): List<LyricChord> {
    val sheet = lyrics.chordPro
    if (sheet == null || lyrics.syncType == SyncType.NONE) return emptyList()
    val sungParts = lyrics.lines.map { it.sungParts() }
    val synced = lyrics.lines.mapIndexed { index, line ->
        val sung = sungParts[index].map { line.lines[it] }
        // the joining space given to the last word of each part but the last too, as the offsets
        // in the text find their words by length
        val words = sung.flatMapIndexed { i, part ->
            val partWords = part.words.orEmpty()
            partWords.mapIndexed { k, word ->
                val joined = i < sung.lastIndex && k == partWords.lastIndex
                TimedWord(word.startMs.toLong(), if (joined) word.text + " " else word.text)
            }
        }
        SyncedLine(line.startMs.toLong(), sung.joinToString(" ") { it.shown() }, words)
    }
    return placedChords(sheet, synced, songEndMs).map { placed ->
        val line = placed.line
        val offset = placed.offset
        if (line == null || offset == null) return@map LyricChord(placed.chord, placed.atMs)
        // back from the joined text to its parts: each owns its text and the space after it, which
        // the chord is timed with
        val sung = sungParts[line]
        val starts = sung.runningFold(0) { start, part -> start + lyrics.lines[line].lines[part].shown().length + 1 }
        val k = sung.indices.firstOrNull { offset < starts[it + 1] } ?: sung.lastIndex
        LyricChord(placed.chord, placed.atMs, line, sung[k], (offset - starts[k]).coerceAtLeast(0))
    }
}

/** The chord playing at a moment, and the next one. */
data class ChordNow(val current: String?, val next: String?)

/** The chord playing at [positionMs] among [chords], which are in the order they are struck. */
fun chordAt(chords: List<LyricChord>, positionMs: Long): ChordNow {
    val next = chords.indexOfFirst { it.atMs > positionMs }.takeIf { it >= 0 } ?: chords.size
    return ChordNow(chords.getOrNull(next - 1)?.chord, chords.getOrNull(next)?.chord)
}

/**
 * [text] cut into its words, their spaces kept at their ends, and each word into the pieces a chord
 * sits over: cut again where one of [chords] falls, inside it, on its space, or after the text's
 * end, where an empty piece holds it.
 */
fun piecesOf(text: String, chords: List<LyricChord>): List<List<String>> {
    val wordStarts = (1 until text.length).filter { text[it - 1].isWhitespace() && !text[it].isWhitespace() }
    val chordCuts = chords.map { it.offset.coerceAtMost(text.length) }
    return (listOf(0) + wordStarts).zip(wordStarts + text.length) { from, to ->
        val last = if (to == text.length) to else to - 1
        val cuts = chordCuts.filter { it in from + 1..last }.distinct().sorted()
        (listOf(from) + cuts).zip(cuts + to) { a, b -> text.substring(a, b) }
    }
}

/**
 * The chord over each of the [pieces] a text is made of, or null: those falling on it, joined,
 * a chord after the text's end being over its last piece.
 */
fun chordsOver(pieces: List<String>, chords: List<LyricChord>): List<String?> {
    val starts = pieces.runningFold(0) { start, piece -> start + piece.length }.dropLast(1)
    val over = List(pieces.size) { mutableListOf<String>() }
    chords.forEach { chord ->
        val piece = starts.indexOfLast { it <= chord.offset }
        if (piece >= 0) over[piece] += chord.chord
    }
    return over.map { it.takeIf { it.isNotEmpty() }?.joinToString(" ") }
}
