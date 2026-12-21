package fr.larriereguichet.chordpro

/** What a chord sheet says of how to play it on a guitar: its key, the first if it changes, and its capo. */
data class SheetInfo(val key: String?, val capo: Int?)

fun sheetInfo(chordPro: String): SheetInfo {
    val ours = chordPro.lines()
        .mapNotNull { DIRECTIVE.matchEntire(it.trim())?.groupValues }
        .filter { isOurs(it[2]) }
    fun first(name: String) = ours.firstOrNull { it[1] == name }?.get(3)
    return SheetInfo(key = first("key"), capo = first("capo")?.toIntOrNull())
}
