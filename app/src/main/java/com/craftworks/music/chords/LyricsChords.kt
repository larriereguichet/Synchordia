package com.craftworks.music.chords

import com.craftworks.music.data.model.Lyrics
import com.craftworks.music.data.model.LyricsLine
import com.craftworks.music.data.model.LyricsRole
import com.craftworks.music.data.model.SyncType
import com.craftworks.music.data.providers.media.subsonic.SubsonicStructuredLyrics
import fr.larriereguichet.chordpro.PlacedChord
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
 * The indexes of the parts of a line its chords are sung on: its main ones, or all of them when it
 * has none. Joined by a space, their texts make the one the chords' offsets are into.
 */
private fun LyricsLine.sungParts(): List<Int> =
    lines.indices.filter { lines[it].role == LyricsRole.MAIN }.ifEmpty { lines.indices.toList() }

/** The chords of the lyrics' sheet, placed on their lines; none without a sheet or synced lyrics. */
fun chordsOf(lyrics: Lyrics, songEndMs: Long): List<PlacedChord> {
    val sheet = lyrics.chordPro
    if (sheet == null || lyrics.syncType == SyncType.NONE) return emptyList()
    val synced = lyrics.lines.map { line ->
        val sung = line.sungParts().map { line.lines[it] }
        // the joining space given to the last word of each part but the last too, as the offsets
        // in the text find their words by length
        val words = sung.flatMapIndexed { i, part ->
            val partWords = part.words.orEmpty()
            partWords.mapIndexed { k, word ->
                val joined = i < sung.lastIndex && k == partWords.lastIndex
                TimedWord(word.startMs.toLong(), if (joined) word.text + " " else word.text)
            }
        }
        SyncedLine(line.startMs.toLong(), sung.joinToString(" ") { it.text }, words)
    }
    return placedChords(sheet, synced, songEndMs)
}

/** The chord playing at a moment, and the next one. */
data class ChordNow(val current: String?, val next: String?)

/** The chord playing at [positionMs] among [chords], which are in the order they are struck. */
fun chordAt(chords: List<PlacedChord>, positionMs: Long): ChordNow {
    val next = chords.indexOfFirst { it.atMs > positionMs }.takeIf { it >= 0 } ?: chords.size
    return ChordNow(chords.getOrNull(next - 1)?.chord, chords.getOrNull(next)?.chord)
}

/** A chord over a text, [offset] characters into it. */
data class ChordOver(val offset: Int, val chord: String)

/**
 * The chords sung on each line of [lines], by its index, then by the index of the part of the line
 * they are on, at offsets into that part's text. A chord on the space between two parts is on the
 * second, before its first word.
 */
fun chordsOverLines(lines: List<LyricsLine>, chords: List<PlacedChord>): Map<Int, List<List<ChordOver>>> =
    chords.filter { it.line != null && it.offset != null }.groupBy { it.line!! }.mapValues { (index, onLine) ->
        val line = lines[index]
        val sung = line.sungParts()
        // where each sung part starts in their joined text, and where the text ends
        val starts = sung.runningFold(0) { start, part -> start + line.lines[part].text.length + 1 }
        val byPart = List(line.lines.size) { mutableListOf<ChordOver>() }
        onLine.forEach { chord ->
            val offset = chord.offset!!
            var k = starts.dropLast(1).indexOfLast { it <= offset }.coerceAtLeast(0)
            if (k < sung.lastIndex && offset >= starts[k + 1] - 1) k++
            byPart[sung[k]] += ChordOver((offset - starts[k]).coerceAtLeast(0), chord.chord)
        }
        byPart
    }

/** Where a chord at [offset] in [text] sits: on the first letter at or after it, or at the end. */
private fun landing(text: String, offset: Int): Int =
    (offset until text.length).firstOrNull { !text[it].isWhitespace() } ?: text.length

/**
 * [text] cut into the pieces a chord sits over: its words, their spaces kept at their ends, each cut
 * again where a chord falls inside it.
 */
fun piecesOf(text: String, chords: List<ChordOver>): List<String> {
    val wordStarts = (1 until text.length).filter { text[it - 1].isWhitespace() && !text[it].isWhitespace() }
    val cuts = (wordStarts + chords.map { landing(text, it.offset) })
        .filter { it in 1 until text.length }.distinct().sorted()
    return (listOf(0) + cuts).zip(cuts + text.length) { from, to -> text.substring(from, to) }
}

/**
 * The chord over each of the [pieces] a text is made of, or null: those landing on it, joined,
 * a chord after the text's end being over its last piece.
 */
fun chordsOver(pieces: List<String>, chords: List<ChordOver>): List<String?> {
    val text = pieces.joinToString("")
    val ends = pieces.runningFold(0) { end, piece -> end + piece.length }.drop(1)
    val over = List(pieces.size) { mutableListOf<String>() }
    chords.forEach { chord ->
        val at = landing(text, chord.offset)
        val piece = ends.indexOfFirst { at < it }.takeIf { it >= 0 } ?: pieces.lastIndex
        if (piece >= 0) over[piece] += chord.chord
    }
    return over.map { it.takeIf { it.isNotEmpty() }?.joinToString(" ") }
}
