package com.craftworks.music.chords

import com.craftworks.music.data.model.Lyrics
import com.craftworks.music.data.model.Lyric
import com.craftworks.music.data.model.LyricsLine
import com.craftworks.music.data.model.LyricsRole
import com.craftworks.music.data.model.SyncType
import fr.larriereguichet.chordpro.SyncedLine
import fr.larriereguichet.chordpro.TimedWord
import fr.larriereguichet.chordpro.placedChords

/**
 * A chord of the sheet, struck at [atMs]. When it is sung on a synced line, [line] is that line's
 * index, [part] the index of the part of the line it is on, and [offset] where it falls in that
 * part's text as the line shows it (see [shown]).
 */
data class LyricChord(val chord: String, val atMs: Long, val line: Int? = null, val part: Int = 0, val offset: Int = 0)

/**
 * The indexes of the parts of a line its chords are sung on: all of them, its backing vocals too,
 * which the sheets write in parentheses as the lyrics do. Joined by a space, their texts as [shown]
 * make the one the sheet's lines are matched against.
 */
private fun LyricsLine.sungParts(): List<Int> = lines.indices.toList()

/** The indexes of the parts of a line its main voice sings, or all of them when it has none. */
private fun LyricsLine.mainParts(): List<Int> =
    lines.indices.filter { lines[it].role == LyricsRole.MAIN }.ifEmpty { lines.indices.toList() }

/**
 * Whether the line is shown word by word, which it is only when each of its parts has words: the
 * text its chords' offsets are into (see [shown]).
 */
fun LyricsLine.wordSynced(): Boolean = lines.none { it.words.isNullOrEmpty() }

/**
 * The text of the line's [part] as the line shows it, which a chord's offset is into: its words when
 * the line is shown word by word, which may differ from its text (a TTML part's has no spaces).
 */
private fun LyricsLine.shown(part: Int): String =
    if (wordSynced()) lines[part].words!!.joinToString("") { it.text } else lines[part].text

/** The chords of the lyrics' sheet, placed on their lines; none without a sheet or synced lyrics. */
fun chordsOf(lyrics: Lyrics, songEndMs: Long): List<LyricChord> {
    val sheet = lyrics.chordPro
    if (sheet == null || lyrics.syncType == SyncType.NONE) return emptyList()
    val sungParts = lyrics.lines.map { it.sungParts() }
    val synced = lyrics.lines.mapIndexed { index, line ->
        val sung = sungParts[index]
        // timed by its words only when it is shown by them, the text being theirs; the joining space
        // given to the last word of each part but the last too, as the offsets in the text find their
        // words by length
        val words = if (!line.wordSynced()) emptyList() else sung.flatMapIndexed { i, part ->
            val partWords = line.lines[part].words!!
            partWords.mapIndexed { k, word ->
                val joined = i < sung.lastIndex && k == partWords.lastIndex
                TimedWord(word.startMs.toLong(), if (joined) word.text + " " else word.text)
            }
        }
        SyncedLine(line.startMs.toLong(), sung.joinToString(" ") { line.shown(it) }, words)
    }
    return placedChords(sheet, synced, songEndMs).map { placed ->
        val line = placed.line
        val offset = placed.offset
        if (line == null || offset == null) return@map LyricChord(placed.chord, placed.atMs)
        // back from the joined text to its parts: each owns its text and the space after it, which
        // the chord is timed with
        val sung = sungParts[line]
        val starts = sung.runningFold(0) { start, part -> start + lyrics.lines[line].shown(part).length + 1 }
        val k = sung.indices.firstOrNull { offset < starts[it + 1] } ?: sung.lastIndex
        LyricChord(placed.chord, placed.atMs, line, sung[k], (offset - starts[k]).coerceAtLeast(0))
    }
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
fun chordsOver(pieces: List<String>, chords: List<LyricChord>): List<String?> =
    chordsOnSyllables(pieces, chords).map { listOfNotNull(it.on, it.after).joinToString(" ").ifEmpty { null } }

/**
 * These lyrics with their sheet's chords, the passages played with no words among their lines (see
 * [withPassagesOf]), timed until the song ends: after [durationMs], or when it is
 * not known some time after the last line. No chords when timing them fails, told to [onFailure]: they
 * are an extra, and the lyrics and the playback go on without them.
 */
fun Lyrics.withChords(durationMs: Long?, onFailure: (Throwable) -> Unit): Lyrics {
    val songEndMs = durationMs?.takeIf { it > 0 } ?: ((lines.lastOrNull()?.startMs ?: 0) + 10_000L)
    return runCatching { withPassagesOf(chordsOf(this, songEndMs)) }.onFailure(onFailure).getOrDefault(this)
}

/**
 * These lyrics, chosen among those [found], with the chord sheet any of them has: it goes with
 * whichever win, its lines matched by their words.
 */
fun Lyrics.withChordSheetOf(found: List<Lyrics>): Lyrics = copy(chordPro = found.firstNotNullOfOrNull { it.chordPro })

/**
 * Whether the line has no words: an interlude, or a passage played between the sung lines, with
 * its chords. Its first part tells, as Chora draws it.
 */
fun LyricsLine.isWordless(): Boolean = lines.isEmpty() || lines[0].text.isEmpty()

/**
 * This chord on the word of the [line] sung as it is struck, over its start: the first when the
 * line's words are not timed, or none of them is sung yet.
 */
private fun LyricChord.onWordSung(line: LyricsLine): LyricChord {
    val sung = line.sungParts()
    val first = copy(part = sung.first(), offset = 0)
    if (!line.wordSynced()) return first
    val (part, word) = sung
        .flatMap { part -> line.lines[part].words!!.indices.map { part to it } }
        .lastOrNull { (part, word) -> line.lines[part].words!![word].startMs <= atMs } ?: return first
    return copy(part = part, offset = line.lines[part].words!!.take(word).sumOf { it.text.length })
}

/**
 * Until when the line's words are sung, as far as it tells: the start of the last of its main
 * voice's words when they are timed, else its end, or its start when it has none.
 */
private fun LyricsLine.sungUntilMs(): Int =
    if (wordSynced()) mainParts().maxOf { part -> lines[part].words!!.maxOf { it.startMs } } else endMs ?: startMs

/**
 * These lyrics with [chords] on them, and the chords sung on no line, an intro, a solo, an outro,
 * on the passage they are played in: the line playing when the first of them is struck if it has
 * no words, else a line of their own from then on, which the lyrics follow as they do a sung one.
 * A passage starts once a line's words are sung (see [sungUntilMs]): a chord struck before, or as
 * the line starts, is on that line, on the word sung then.
 */
fun Lyrics.withPassagesOf(chords: List<LyricChord>): Lyrics {
    if (lines.isEmpty()) return copy(chords = chords)
    val struck = chords.sortedBy { it.atMs }
    val newLines = mutableListOf<LyricsLine>()
    val newIndex = IntArray(lines.size)
    var copied = 0
    var passage: Int? = null // the line of the passage being played, until a line starts or a chord is sung
    fun copyThrough(line: Int) {
        while (copied <= line) {
            newIndex[copied] = newLines.size
            newLines += lines[copied++]
            passage = null
        }
    }
    val placed = struck.map { chord ->
        val playing = lines.indexOfLast { it.startMs <= chord.atMs }
        copyThrough(playing)
        val line = lines.getOrNull(playing)
        when {
            chord.line != null -> { passage = null; chord.copy(line = newIndex[chord.line]) }
            line == null || !line.isWordless() && chord.atMs > line.sungUntilMs() -> chord.copy(
                line = passage ?: newLines.size.also {
                    passage = it
                    newLines += LyricsLine(startMs = chord.atMs.toInt(), lines = listOf(Lyric("")))
                },
            )
            line.isWordless() -> chord.copy(line = newIndex[playing])
            else -> chord.onWordSung(line).copy(line = newIndex[playing])
        }
    }
    copyThrough(lines.lastIndex)
    return copy(lines = newLines, chords = placed)
}

/** The chords on a syllable's letters, and those after it, joined. */
data class SyllableChords(val on: String? = null, val after: String? = null)

/**
 * The chords of each of the [syllables] a text is made of, which are not cut: on its letters, or after
 * it when they fall on the spaces after it, or past the text's end for the last one.
 */
fun chordsOnSyllables(syllables: List<String>, chords: List<LyricChord>): List<SyllableChords> {
    val starts = syllables.runningFold(0) { start, syllable -> start + syllable.length }.dropLast(1)
    val on = List(syllables.size) { mutableListOf<String>() }
    val after = List(syllables.size) { mutableListOf<String>() }
    chords.forEach { chord ->
        val k = starts.indexOfLast { it <= chord.offset }
        if (k < 0) return@forEach
        val letters = syllables[k].trimEnd(' ').length
        (if (chord.offset - starts[k] < letters) on else after)[k] += chord.chord
    }
    fun List<String>.joined() = takeIf { it.isNotEmpty() }?.joinToString(" ")
    return syllables.indices.map { SyllableChords(on[it].joined(), after[it].joined()) }
}
