package fr.larriereguichet.chordpro

/**
 * What a chord sheet says of how to play it on a guitar: its key, the first if it changes, and its
 * capo; one meant for the guitar by name before one for any instrument.
 */
data class SheetInfo(val key: String?, val capo: Int?)

fun sheetInfo(chordPro: String): SheetInfo {
    val ours = chordPro.lines()
        .mapNotNull(::directiveOf)
        .filter { it.isOurs() }
        .sortedByDescending { it.selector == "guitar" }
    fun first(name: String) = ours.firstOrNull { it.name == name }?.value
    return SheetInfo(key = first("key"), capo = first("capo")?.toIntOrNull())
}
