package fr.larriereguichet.chordpro

/** A line of synced lyrics, as a lyrics provider times it; its words when it times them too. */
data class SyncedLine(val startMs: Long, val text: String, val words: List<SyncedWord> = emptyList())

/** A word of a synced line, its trailing space included as providers give it. */
data class SyncedWord(val startMs: Long, val text: String)

/** A chord and the moment it sounds. */
data class TimedChord(val chord: String, val atMs: Long)

/**
 * A line of the song as it is played: its lyrics, its chords, and how many beats it lasts when no
 * synced line times it; a lyrics line's chords count one beat each.
 */
private class SongLine(val text: String, val chords: List<Placed>, val beats: Int)

/** A chord in its line: at a character of the lyrics, or at a beat when no synced line times it. */
private class Placed(val chord: String, val at: Int, val beat: Int)

private val CHORD = Regex("""\[([^\]]+)]""")

/**
 * Each chord of the song, timed: on its synced line when its line has one, else spread over the
 * time between the synced lines around it, as an intro or a solo is played; over the second half of
 * the line before when no time is left between them.
 */
fun timedChords(chordPro: String, lyrics: List<SyncedLine>, songEndMs: Long? = null): List<TimedChord> {
    val song = sungLines(chordPro)
    val lastEndMs = lastLineEnd(lyrics, songEndMs)
    val timed = mutableListOf<TimedChord>()
    val unsung = mutableListOf<Pair<String, Int>>() // chords with no synced line, at their beat
    var unsungBeats = 0
    var lastStartMs = 0L
    var freeFromMs = 0L
    song.zip(align(song, lyrics)).forEach { (line, j) ->
        if (j == null) {
            line.chords.forEach { unsung += it.chord to unsungBeats + it.beat }
            unsungBeats += line.beats
            return@forEach
        }
        val startMs = lyrics[j].startMs
        val fromMs = if (freeFromMs < startMs) freeFromMs else (lastStartMs + startMs) / 2
        timed += spread(unsung, unsungBeats, fromMs, startMs)
        unsung.clear()
        unsungBeats = 0
        val endMs = lyrics.getOrNull(j + 1)?.startMs ?: lastEndMs
        timed += line.chords.map { TimedChord(it.chord, timeAt(it.at, lyrics[j], endMs)) }
        lastStartMs = startMs
        freeFromMs = endMs ?: startMs
    }
    return timed + spread(unsung, unsungBeats, freeFromMs, maxOf(freeFromMs, songEndMs ?: freeFromMs))
}

/** When the last synced line ends: as long after it starts as the line before lasted, within the song. */
private fun lastLineEnd(lyrics: List<SyncedLine>, songEndMs: Long?): Long? {
    val lastMs = lyrics.lastOrNull()?.startMs ?: return null
    val asLongMs = lyrics.getOrNull(lyrics.size - 2)?.let { 2 * lastMs - it.startMs }
    return listOfNotNull(asLongMs, songEndMs).minOrNull()
}

/** Chords at their beat of [beats], spread from [fromMs] until [toMs]. */
private fun spread(chords: List<Pair<String, Int>>, beats: Int, fromMs: Long, toMs: Long) =
    chords.map { (chord, beat) -> TimedChord(chord, fromMs + (toMs - fromMs) * beat / beats) }

/**
 * For each sung line, the index of the synced line whose words it shares, in order, for the most
 * likeness overall; null for a line that matches none.
 */
private fun align(song: List<SongLine>, lyrics: List<SyncedLine>): List<Int?> {
    val a = song.map { wordsOf(it.text) }
    val b = lyrics.map { wordsOf(it.text) }
    fun match(i: Int, j: Int) = likeness(a[i], b[j]).takeIf { it >= MATCH }
    // best[i][j]: the most likeness song[i..] and lyrics[j..] can reach together
    val best = Array(a.size + 1) { DoubleArray(b.size + 1) }
    for (i in a.indices.reversed()) for (j in b.indices.reversed()) {
        best[i][j] = maxOf(best[i + 1][j], best[i][j + 1], match(i, j)?.plus(best[i + 1][j + 1]) ?: 0.0)
    }
    val matched = arrayOfNulls<Int>(a.size)
    var i = 0
    var j = 0
    while (i < a.size && j < b.size) {
        val m = match(i, j)
        when {
            m != null && best[i][j] == m + best[i + 1][j + 1] -> matched[i++] = j++
            best[i][j] == best[i + 1][j] -> i++
            else -> j++
        }
    }
    return matched.toList()
}

/** The share of their words two lines have in common, from 0 to 1. */
private fun likeness(a: List<String>, b: List<String>): Double {
    if (a.isEmpty() || b.isEmpty()) return 0.0
    val left = b.groupingBy { it }.eachCount().toMutableMap()
    val common = a.count { w ->
        val n = left[w] ?: 0
        if (n > 0) left[w] = n - 1
        n > 0
    }
    return 2.0 * common / (a.size + b.size)
}

private const val MATCH = 0.5

private val WORD = Regex("""[\p{L}\p{N}']+""")

private fun wordsOf(text: String) = WORD.findAll(text.lowercase()).map { it.value }.toList()

/**
 * The song's lines in the order they are played: the last chorus again at each {chorus}, a grid's
 * lines as beats, and no other {directive}, # comment or blank line.
 */
private fun sungLines(chordPro: String): List<SongLine> {
    val sung = mutableListOf<SongLine>()
    var chorus = mutableListOf<SongLine>()
    var inChorus = false
    var grid: Grid? = null
    for (line in chordPro.lines().map { it.trim() }) {
        when (DIRECTIVE.matchEntire(line)?.groupValues?.get(1)) {
            "start_of_chorus", "soc" -> { chorus = mutableListOf(); inChorus = true }
            "end_of_chorus", "eoc" -> inChorus = false
            "chorus" -> sung += chorus
            "start_of_grid", "sog" -> grid = Grid()
            "end_of_grid", "eog" -> grid = null
            null -> if (line.isNotEmpty() && !line.startsWith("#")) {
                val played = grid?.line(line) ?: lyricsLine(line)
                sung += played
                if (inChorus) chorus += played
            }
        }
    }
    return sung
}

/** A lyrics line, its chords taken out of its text. */
private fun lyricsLine(line: String): SongLine {
    var taken = 0
    val chords = CHORD.findAll(line).mapIndexed { k, m ->
        val at = m.range.first - taken
        taken += m.value.length
        Placed(m.groupValues[1], at, beat = k)
    }.toList()
    return SongLine(CHORD.replace(line, ""), chords, chords.size)
}

/**
 * A grid's lines, read one after the other: between its bar lines each symbol is a beat, a chord or
 * "." or "/" holding the chord before; "%" plays the last measure again. Text before the first bar
 * line or after the last is a margin note.
 */
private class Grid {
    private var lastMeasure = emptyList<String?>()

    fun line(line: String): SongLine {
        val tokens = line.split(SPACES)
        val bars = tokens.indices.filter { '|' in tokens[it] }
        val beats = mutableListOf<String?>()
        var measure = mutableListOf<String?>()
        for (token in tokens.subList(bars.firstOrNull() ?: 0, (bars.lastOrNull() ?: -1) + 1)) {
            when {
                '|' in token -> if (measure.isNotEmpty()) {
                    beats += measure
                    lastMeasure = measure
                    measure = mutableListOf()
                }
                token == "%" -> measure += lastMeasure
                token == "." || token == "/" -> measure += null
                else -> measure += token
            }
        }
        val chords = beats.mapIndexedNotNull { beat, chord -> chord?.let { Placed(it, beat, beat) } }
        return SongLine("", chords, beats.size)
    }
}

private val SPACES = Regex("""\s+""")

/** A {directive}, its name captured: {chorus: Last time} is a chorus. */
private val DIRECTIVE = Regex("""\{\s*([\w-]+).*}""")

/**
 * When the character at [offset] of a synced line is sung: its word's start when the words are
 * timed, else its share of the line until [endMs]; the line's start when its end is unknown.
 */
private fun timeAt(offset: Int, line: SyncedLine, endMs: Long?): Long {
    var wordStart = 0
    for (word in line.words) {
        if (offset < wordStart + word.text.length) return word.startMs
        wordStart += word.text.length
    }
    if (endMs == null || line.text.isEmpty()) return line.startMs
    return line.startMs + (endMs - line.startMs) * offset / line.text.length
}
