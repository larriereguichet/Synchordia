package com.craftworks.music.chords

import com.craftworks.music.data.model.Lyrics
import com.craftworks.music.data.model.Lyric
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
 * index, [part] the index of the part of the line it is on, and [offset] where it falls in that
 * part's text as the line shows it (see [shown]).
 */
data class LyricChord(val chord: String, val atMs: Long, val line: Int? = null, val part: Int = 0, val offset: Int = 0)

/**
 * The indexes of the parts of a line its chords are sung on: its main ones, or all of them when it
 * has none. Joined by a space, their texts as [shown] make the one the sheet's lines are matched against.
 */
private fun LyricsLine.sungParts(): List<Int> =
    lines.indices.filter { lines[it].role == LyricsRole.MAIN }.ifEmpty { lines.indices.toList() }

/** Whether the line is shown word by word, which it is only when each of its parts has words. */
private fun LyricsLine.wordSynced(): Boolean = lines.none { it.words.isNullOrEmpty() }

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
    val chords = runCatching { chordsOf(this, songEndMs) }.onFailure(onFailure).getOrDefault(emptyList())
    return withPassagesOf(chords)
}

/** Whether the line has no words: an interlude, or a passage played between the sung lines. */
fun LyricsLine.isPassage(): Boolean = lines.isEmpty() || lines[0].text.isEmpty()

/**
 * These lyrics with [chords] on them, and the chords sung on no line, an intro, a solo, an outro,
 * on the passage they are played in: the line playing when the first of them is struck if it has
 * no words, else a line of their own from then on, which the lyrics follow as they do a sung one.
 */
fun Lyrics.withPassagesOf(chords: List<LyricChord>): Lyrics {
    // the line playing as each chord sung on none is struck, -1 before the first; those played
    // one after the other in the same line make a passage
    val playing = chords.map { chord -> lines.indexOfLast { it.startMs <= chord.atMs } }
    val passages = chords.indices.filter { chords[it].line == null }
        .fold(mutableListOf<MutableList<Int>>()) { passages, i ->
            val last = passages.lastOrNull()?.last()
            if (last == i - 1 && playing[last] == playing[i]) passages.last() += i else passages += mutableListOf(i)
            passages
        }
    val newLines = mutableListOf<LyricsLine>()
    val newIndex = IntArray(lines.size)
    val lineOf = arrayOfNulls<Int>(chords.size)
    fun addPassagesAfter(line: Int) = passages.filter { playing[it.first()] == line }.forEach { passage ->
        if (line >= 0 && lines[line].isPassage()) {
            passage.forEach { lineOf[it] = newIndex[line] }
        } else {
            passage.forEach { lineOf[it] = newLines.size }
            newLines += LyricsLine(startMs = chords[passage.first()].atMs.toInt(), lines = listOf(Lyric("")))
        }
    }
    addPassagesAfter(-1)
    lines.forEachIndexed { i, line ->
        newIndex[i] = newLines.size
        newLines += line
        addPassagesAfter(i)
    }
    return copy(
        lines = newLines,
        chords = chords.mapIndexed { i, chord ->
            chord.line?.let { chord.copy(line = newIndex[it]) } ?: chord.copy(line = lineOf[i])
        },
    )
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
