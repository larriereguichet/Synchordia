package fr.larriereguichet.chordpro

/** A line of synced lyrics, as a lyrics provider times it; its words when it times them too. */
data class SyncedLine(val startMs: Long, val text: String, val words: List<SyncedWord> = emptyList())

/** A word of a synced line, its trailing space included as providers give it. */
data class SyncedWord(val startMs: Long, val text: String)

/** A chord and the moment it sounds. */
data class TimedChord(val chord: String, val atMs: Long)

private val CHORD = Regex("""\[([^\]]+)]""")

fun timedChords(chordPro: String, lyrics: List<SyncedLine>): List<TimedChord> =
    sungLines(chordPro).zip(lyrics).flatMapIndexed { i, (line, synced) ->
        val endMs = lyrics.getOrNull(i + 1)?.startMs
        chordsOf(line).map { (chord, at) -> TimedChord(chord, timeAt(at, synced, endMs)) }
    }

/** The song's lines that are sung: not a {directive}, a # comment, or a blank line. */
private fun sungLines(chordPro: String): List<String> =
    chordPro.lines().map { it.trim() }.filter { line ->
        line.isNotEmpty() && !line.startsWith("{") && !line.startsWith("#")
    }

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
 * timed, else its share of the line until [endMs] (the next line's start); the line's start when
 * the line has no end, the last of the song.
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
