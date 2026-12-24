package fr.larriereguichet.chordpro

import kotlin.math.abs
import kotlin.math.roundToLong

/** A line of synced lyrics, as a lyrics provider times it; its words when it times them too. */
data class SyncedLine(val startMs: Long, val text: String, val words: List<TimedWord> = emptyList())

/** A word of a synced line, its trailing space included as providers give it. */
data class TimedWord(val startMs: Long, val text: String)

/** A chord and the moment it sounds. */
data class TimedChord(val chord: String, val atMs: Long)

/**
 * A chord, the moment it sounds and where to show it: on the synced line at [line], above its
 * character at [offset]; both null for a chord no line sings, an intro's or a solo's.
 */
data class PlacedChord(val chord: String, val atMs: Long, val line: Int?, val offset: Int?)

/**
 * A line of the song as it is played: its lyrics, null for a grid's line, which is never sung; its
 * chords; and how many beats it lasts when no synced line times it, a lyrics line's chords counting
 * one beat each.
 */
private class SongLine(val text: String?, val chords: List<Placed>, val beats: Int)

/** A chord in its line: at a character of the lyrics (0 in a grid), and at a beat, or within one. */
private class Placed(val chord: String, val at: Int, val beat: Double)

// Brackets and braces are escaped even where Java needs it not: Android's ICU regex engine refuses
// a bare "}" or "]".
private val CHORD = Regex("""\[([^\]]+)\]""")

/**
 * Each chord of the song, timed: on its synced line when its line has one, else spread over the
 * time between the synced lines around it, as an intro or a solo is played; from halfway between the
 * last chord of the line before and the next line when no time is left between them.
 */
fun timedChords(chordPro: String, lyrics: List<SyncedLine>, songEndMs: Long): List<TimedChord> =
    placedChords(chordPro, lyrics, songEndMs).map { TimedChord(it.chord, it.atMs) }

/** Each chord of the song, timed as [timedChords] times it, and placed on its synced line if it has one. */
fun placedChords(chordPro: String, lyrics: List<SyncedLine>, songEndMs: Long): List<PlacedChord> {
    val song = sungLines(chordPro)
    val endsMs = endsOf(lyrics, songEndMs)
    val timed = mutableListOf<PlacedChord>()
    val unsung = mutableListOf<SongLine>()
    var lastChordMs = 0L
    var freeFromMs = 0L
    for ((line, j) in song.zip(align(song, lyrics))) {
        if (j == null) {
            unsung += line
            continue
        }
        val startMs = lyrics[j].startMs
        val fromMs = if (freeFromMs < startMs) freeFromMs else (lastChordMs + startMs) / 2
        timed += spread(unsung, fromMs, startMs)
        unsung.clear()
        // within its line, and never before the chord written before it
        var latestMs = startMs
        timed += line.chords.map {
            val at = offsetIn(lyrics[j].text, line.text.orEmpty(), it.at)
            latestMs = maxOf(latestMs, timeAt(at, lyrics[j], endsMs[j]).coerceIn(startMs, endsMs[j]))
            PlacedChord(it.chord, latestMs, line = j, offset = at)
        }
        lastChordMs = latestMs
        freeFromMs = endsMs[j]
    }
    return timed + spread(unsung, freeFromMs, songEndMs.coerceAtLeast(freeFromMs))
}

/**
 * Where the chord at [at] of a chord sheet's line falls in its synced line, the two texts possibly
 * differing: on the same word, the one nearest by rank when the word occurs there more than once;
 * at the same rank among the words when it does not occur there at all; at the same place within
 * the word; right after the word it follows when it comes after the last, the line's end if that
 * word ends the synced line too.
 */
private fun offsetIn(syncedText: String, songText: String, at: Int): Int {
    val songWords = WORD.findAll(normalized(songText)).toList()
    val syncedWords = WORD.findAll(normalized(syncedText)).toList()
    if (songWords.isEmpty() || syncedWords.isEmpty()) return 0
    fun targetOf(k: Int): Int {
        val rank = k.toDouble() / songWords.size
        return syncedWords.indices
            .filter { syncedWords[it].value == songWords[k].value }
            .minByOrNull { abs(it.toDouble() / syncedWords.size - rank) }
            ?: (rank * syncedWords.size).toInt()
    }
    val k = songWords.indexOfFirst { it.range.last >= at }
    if (k < 0) {
        val last = targetOf(songWords.lastIndex)
        return if (last == syncedWords.lastIndex) syncedText.length else syncedWords[last].range.last + 1
    }
    val target = targetOf(k)
    val withinWord = (at - songWords[k].range.first).coerceIn(0, syncedWords[target].value.length - 1)
    return syncedWords[target].range.first + withinWord
}

/**
 * When each synced line ends: the next one's start; for the last, as long after its start as the line
 * before lasted, within the song; never before the line starts.
 */
private fun endsOf(lyrics: List<SyncedLine>, songEndMs: Long): List<Long> {
    val lastMs = lyrics.lastOrNull()?.startMs ?: return emptyList()
    val asLongMs = lyrics.getOrNull(lyrics.size - 2)?.let { 2 * lastMs - it.startMs } ?: songEndMs
    return lyrics.zipWithNext { line, next -> maxOf(line.startMs, next.startMs) } +
        minOf(asLongMs, songEndMs).coerceAtLeast(lastMs)
}

/** The chords of [lines], one after the other, each at its beat, spread from [fromMs] until [toMs]. */
private fun spread(lines: List<SongLine>, fromMs: Long, toMs: Long): List<PlacedChord> {
    val beats = lines.sumOf { it.beats }
    var beatsBefore = 0
    return lines.flatMap { line ->
        line.chords.map {
            PlacedChord(it.chord, fromMs + ((toMs - fromMs) * (beatsBefore + it.beat) / beats).roundToLong(), null, null)
        }
            .also { beatsBefore += line.beats }
    }
}

/**
 * For each sung line, the index of the synced line whose words it shares, in order, for the most
 * likeness overall; null for a line that matches none.
 */
private fun align(song: List<SongLine>, lyrics: List<SyncedLine>): List<Int?> {
    val a = song.map { wordCounts(it.text.orEmpty()) }
    val b = lyrics.map { wordCounts(it.text) }
    // matches[i][j]: how alike song line i and synced line j are, 0 below MATCH
    val matches = Array(a.size) { i -> DoubleArray(b.size) { j -> likeness(a[i], b[j]).takeIf { it >= MATCH } ?: 0.0 } }
    // best[i][j]: the most likeness song[i..] and lyrics[j..] can reach together
    val best = Array(a.size + 1) { DoubleArray(b.size + 1) }
    for (i in a.indices.reversed()) for (j in b.indices.reversed()) {
        best[i][j] = maxOf(best[i + 1][j], best[i][j + 1], matches[i][j] + best[i + 1][j + 1])
    }
    val matched = arrayOfNulls<Int>(a.size)
    var i = 0
    var j = 0
    while (i < a.size && j < b.size) {
        val m = matches[i][j]
        when {
            m > 0 && best[i][j] == m + best[i + 1][j + 1] -> matched[i++] = j++
            best[i][j] == best[i + 1][j] -> i++
            else -> j++
        }
    }
    return matched.toList()
}

/** The share of their words two lines have in common, from 0 to 1. */
private fun likeness(a: Map<String, Int>, b: Map<String, Int>): Double {
    val total = a.values.sum() + b.values.sum()
    if (total == 0) return 0.0
    val common = a.entries.sumOf { (word, n) -> minOf(n, b[word] ?: 0) }
    return 2.0 * common / total
}

private const val MATCH = 0.5

private val WORD = Regex("""[\p{L}\p{N}']+""")

/** A line's words with how many times each occurs. */
private fun wordCounts(text: String) =
    WORD.findAll(normalized(text)).map { it.value }.groupingBy { it }.eachCount()

/** A text lowercased, its apostrophes straight, character for character so its offsets hold. */
private fun normalized(text: String) = buildString(text.length) {
    for (c in text) append(if (c in APOSTROPHES) '\'' else c.lowercaseChar())
}

private const val APOSTROPHES = "’‘ʼ"

/** Where the letters of a timed word end, as a [WORD] is made: before its punctuation and spaces. */
private fun String.lettersEnd() = indexOfLast { it.isLetterOrDigit() || it == '\'' || it in APOSTROPHES } + 1

/**
 * The song's lines in the order they are played: the last chorus again at each {chorus}, a grid's
 * lines as beats; no other {directive}, # comment or blank line, nor a section that is not chords,
 * such as a tab. A section ends at its end or where the next one starts.
 */
private fun sungLines(chordPro: String): List<SongLine> {
    val sung = mutableListOf<SongLine>()
    var chorus = mutableListOf<SongLine>()
    var section: String? = null
    var skipped = false // a section in another notation, or for another instrument
    var grid = Grid()
    for (raw in chordPro.lines()) {
        val line = raw.trim()
        val directive = directiveOf(line)
        val name = directive?.name
        val ours = directive?.isOurs() == true
        when {
            name == null -> if (line.isNotEmpty() && !line.startsWith("#") && !skipped) {
                val played = if (section == "grid") grid.line(line) else lyricsLine(line)
                sung += played
                if (section == "chorus") chorus += played
            }
            name.startsWith("start_of_") -> {
                section = name.removePrefix("start_of_")
                skipped = !ours || section in NOT_CHORDS
                if (skipped) continue
                if (section == "chorus") chorus = mutableListOf()
                if (section == "grid") grid = Grid()
            }
            // a mistyped end still ends a section of chords, never a tab
            name.startsWith("end_of_") && (name == "end_of_$section" || !skipped) -> {
                section = null
                skipped = false
            }
            name == "chorus" && ours -> sung += chorus
        }
    }
    return sung
}

/**
 * A {directive}: its [name], the long one for a short one ({soc} is {start_of_chorus}), the
 * [selector] of the instrument it is for, then its [value]: {capo-guitar: 3}.
 */
internal data class Directive(val name: String, val selector: String, val value: String) {
    /** Whether a guitar plays it: for no instrument, the guitar, or another one negated (piano!). */
    fun isOurs() =
        selector.isEmpty() || selector == "guitar" || selector.length > 1 && selector.endsWith("!") && selector != "guitar!"
}

/** The directive a line of a sheet is, if it is one. */
internal fun directiveOf(line: String): Directive? =
    DIRECTIVE.matchEntire(line.trim())?.destructured?.let { (name, selector, value) ->
        Directive(SHORT_DIRECTIVES[name] ?: name, selector, value)
    }

private val DIRECTIVE = Regex("""\{\s*(\w+)(?:-([^\s:\}]+))?(?:\s*[\s:]\s*(.*?))?\s*\}""")

private val SHORT_DIRECTIVES = mapOf(
    "soc" to "start_of_chorus", "eoc" to "end_of_chorus",
    "sov" to "start_of_verse", "eov" to "end_of_verse",
    "sob" to "start_of_bridge", "eob" to "end_of_bridge",
    "sog" to "start_of_grid", "eog" to "end_of_grid",
    "sot" to "start_of_tab", "eot" to "end_of_tab",
)

/** Sections written in another notation, whose brackets are not chords. */
private val NOT_CHORDS = setOf("tab", "abc", "ly", "svg", "textblock")

/** A lyrics line, its chords taken out of its text, and its [*annotations] too. */
private fun lyricsLine(line: String): SongLine {
    val text = StringBuilder()
    val chords = mutableListOf<Placed>()
    var from = 0
    for (m in CHORD.findAll(line)) {
        text.append(line, from, m.range.first)
        val chord = m.groupValues[1]
        if (!chord.startsWith("*")) chords += Placed(chord, text.length, beat = chords.size.toDouble())
        from = m.range.last + 1
    }
    text.append(line, from, line.length)
    return SongLine(text.toString(), chords, chords.size)
}

/**
 * A grid's lines, read one after the other: between its bar lines each symbol is a beat: a chord, or
 * "." or "/" holding the chord before, or several sharing it ("G~D", "~D" holding before D); "%"
 * plays the last measure again, "%%" the last two. Text before the first bar line or after the last
 * is a margin note. A repeat's end, ":|", plays again what came since its start, "|:", or else since
 * the last repeat or the grid's start, its endings left out: the first, "|1", played the first time
 * through, the next, "|2", after the repeat, and so on; the last one lasts until a double or final
 * bar line, "||" or "|.", or the end of its line. A count after the repeat's end, ":| x3", plays it
 * that many times, from 2 to 16.
 */
private class Grid {
    /** Each measure played, as its beats: each beat's share of chords, a null one holding the chord before. */
    private val measures = mutableListOf<List<List<String?>>>()
    /** What a repeat's end plays again. */
    private val repeated = mutableListOf<List<List<String?>>>()
    /** Whether the measures read are an ending, which a repeat does not play again. */
    private var inEnding = false
    /** Whether that ending is one after a repeat's end, which may be its last. */
    private var afterRepeat = false
    /** What the last repeat's end played again, for a count after it. */
    private var lastRepeated = emptyList<List<List<String?>>>()

    private fun endRepeat() {
        repeated.clear()
        inEnding = false
        afterRepeat = false
    }

    fun line(line: String): SongLine {
        val tokens = BAR.replace(line) { " ${it.value} " }.trim().split(SPACES)
        val first = tokens.indexOfFirst { BAR.matches(it) }
        // a repeat count after the last bar line is no margin note
        val last = tokens.indexOfLast { BAR.matches(it) }.let { if (tokens.getOrNull(it + 1)?.matches(REPEAT_COUNT) == true) it + 1 else it }
        val beats = mutableListOf<List<String?>>()
        var measure = mutableListOf<List<String?>>()
        fun play(played: List<List<String?>>, again: Boolean = false) {
            beats += played
            measures += played
            if (!again && !inEnding) repeated += played
        }
        fun close() {
            if (measure.isNotEmpty()) play(measure)
            measure = mutableListOf()
        }
        var previous = ""
        for (token in tokens.subList(first.coerceAtLeast(0), last + 1)) {
            when {
                BAR.matches(token) -> {
                    close()
                    if (token.startsWith(":")) {
                        lastRepeated = repeated.toList()
                        lastRepeated.forEach { play(it, again = true) }
                    }
                    when {
                        // an ending, after which the repeated measures are played again for the next
                        token.any { it.isDigit() } -> {
                            inEnding = true
                            afterRepeat = token.startsWith(":")
                        }
                        ':' in token || inEnding && (token == "||" || token == "|.") -> endRepeat()
                    }
                }
                REPEAT_COUNT.matches(token) -> if (BAR.matches(previous) && previous.startsWith(":")) {
                    val times = token.drop(1).toIntOrNull()?.coerceIn(2, 16) ?: 2
                    repeat(times - 2) { lastRepeated.forEach { play(it, again = true) } }
                }
                token == "%" -> measure += measures.lastOrNull().orEmpty()
                token == "%%" -> {
                    val lastTwo = measures.takeLast(2)
                    close()
                    lastTwo.forEach { play(it) }
                }
                else -> measure += token.split('~').map { it.takeUnless { it.isEmpty() || it == "." || it == "/" } }
            }
            previous = token
        }
        if (inEnding && afterRepeat) endRepeat()
        val chords = beats.flatMapIndexed { beat, cell ->
            cell.mapIndexedNotNull { k, chord -> chord?.let { Placed(it, at = 0, beat + k.toDouble() / cell.size) } }
        }
        return SongLine(null, chords, beats.size)
    }
}

private val SPACES = Regex("""\s+""")

/** How many times a repeat is played, written after its end: "x3". */
private val REPEAT_COUNT = Regex("""[xX]\d+""")

/** A bar line of any kind, its repeat marks or ending's number included: "|", "||", "|:", ":|", "|.", "|2", "|2>". */
private val BAR = Regex(""":?\|\|?[.:]?(?:\d+>?)?""")

/**
 * When the character at [offset] of a synced line is sung: its word's start when the words are
 * timed, the next word's past its letters, on its punctuation and spaces, as a chord after a word
 * is struck; else, and past the last word, its share of the line until [endMs].
 */
private fun timeAt(offset: Int, line: SyncedLine, endMs: Long): Long {
    var wordStart = 0
    for ((k, word) in line.words.withIndex()) {
        if (offset < wordStart + word.text.lettersEnd()) return word.startMs
        if (offset < wordStart + word.text.length) return line.words.getOrNull(k + 1)?.startMs ?: break
        wordStart += word.text.length
    }
    if (line.text.isEmpty()) return line.startMs
    return line.startMs + (endMs - line.startMs) * offset / line.text.length
}
