package com.craftworks.music.chords

import com.craftworks.music.data.model.Lyrics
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

/** The chords of the lyrics' sheet, placed on their lines; none without a sheet or synced lyrics. */
fun chordsOf(lyrics: Lyrics, songEndMs: Long): List<PlacedChord> {
    val sheet = lyrics.chordPro
    if (sheet == null || lyrics.syncType == SyncType.NONE) return emptyList()
    val synced = lyrics.lines.map { line ->
        val sung = line.lines.filter { it.role == LyricsRole.MAIN }.ifEmpty { line.lines }
        // the parts joined by a space, given to the last word of each but the last too, as the
        // offsets in the text find their words by length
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

/** The chords sung on each synced line, by its index, in order. */
fun chordNamesByLine(chords: List<PlacedChord>): Map<Int, List<String>> =
    chords.filter { it.line != null }.groupBy({ it.line!! }, { it.chord })
