package fr.larriereguichet.chordpro

/** A line of synced lyrics, as a lyrics provider times it; its words when it times them too. */
data class SyncedLine(val startMs: Long, val text: String, val words: List<SyncedWord> = emptyList())

/** A word of a synced line, its trailing space included as providers give it. */
data class SyncedWord(val startMs: Long, val text: String)

/** A chord and the moment it sounds. */
data class TimedChord(val chord: String, val atMs: Long)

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
    val unsung = mutableListOf<String>()
    var lastStartMs = 0L
    var freeFromMs = 0L
    song.zip(align(song, lyrics)).forEach { (line, j) ->
        if (j == null) {
            unsung += chordsOf(line).map { it.first }
            return@forEach
        }
        val startMs = lyrics[j].startMs
        val fromMs = if (freeFromMs < startMs) freeFromMs else (lastStartMs + startMs) / 2
        timed += spread(unsung, fromMs, startMs)
        unsung.clear()
        val endMs = lyrics.getOrNull(j + 1)?.startMs ?: lastEndMs
        timed += chordsOf(line).map { (chord, at) -> TimedChord(chord, timeAt(at, lyrics[j], endMs)) }
        lastStartMs = startMs
        freeFromMs = endMs ?: startMs
    }
    return timed + spread(unsung, freeFromMs, maxOf(freeFromMs, songEndMs ?: freeFromMs))
}

/** When the last synced line ends: as long after it starts as the line before lasted, within the song. */
private fun lastLineEnd(lyrics: List<SyncedLine>, songEndMs: Long?): Long? {
    val lastMs = lyrics.lastOrNull()?.startMs ?: return null
    val asLongMs = lyrics.getOrNull(lyrics.size - 2)?.let { 2 * lastMs - it.startMs }
    return listOfNotNull(asLongMs, songEndMs).minOrNull()
}

/** Chords evenly spread from [fromMs] until [toMs]. */
private fun spread(chords: List<String>, fromMs: Long, toMs: Long) =
    chords.mapIndexed { k, chord -> TimedChord(chord, fromMs + (toMs - fromMs) * k / chords.size) }

/**
 * For each sung line, the index of the synced line whose words it shares, in order, for the most
 * likeness overall; null for a line that matches none.
 */
private fun align(song: List<String>, lyrics: List<SyncedLine>): List<Int?> {
    val a = song.map { wordsOf(CHORD.replace(it, "")) }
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
 * The song's lines in the order they are sung: the last chorus again at each {chorus}, and no other
 * {directive}, # comment or blank line.
 */
private fun sungLines(chordPro: String): List<String> {
    val sung = mutableListOf<String>()
    var chorus = mutableListOf<String>()
    var inChorus = false
    for (line in chordPro.lines().map { it.trim() }) {
        when (DIRECTIVE.matchEntire(line)?.groupValues?.get(1)) {
            "start_of_chorus", "soc" -> { chorus = mutableListOf(); inChorus = true }
            "end_of_chorus", "eoc" -> inChorus = false
            "chorus" -> sung += chorus
            null -> if (line.isNotEmpty() && !line.startsWith("#")) {
                sung += line
                if (inChorus) chorus += line
            }
        }
    }
    return sung
}

/** A {directive}, its name captured: {chorus: Last time} is a chorus. */
private val DIRECTIVE = Regex("""\{\s*([\w-]+).*}""")

/** A line's chords, each with its place in the line's text once the chords are taken out. */
private fun chordsOf(line: String): List<Pair<String, Int>> {
    var taken = 0
    return CHORD.findAll(line).map { m ->
        val at = m.range.first - taken
        taken += m.value.length
        m.groupValues[1] to at
    }.toList()
}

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
