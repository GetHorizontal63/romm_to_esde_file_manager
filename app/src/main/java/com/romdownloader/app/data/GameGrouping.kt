package com.romdownloader.app.data

/**
 * Title normalisation shared by version grouping (same game, same console) and
 * cross-console ownership ("you already have this on PS2").
 *
 * "Test Drive Unlimited (USA) (Rev 1).iso" and "Test Drive: Unlimited [EU]" both become "testdriveunlimited".
 */
object GameKeys {
    private val tags = Regex("""[(\[{][^)\]}]*[)\]}]""")
    private val ext = Regex("""\.[A-Za-z0-9]{1,5}$""")
    private val disc = Regex("""\b(disc|disk|cd)\s*\d+\b""")
    private val leadingThe = Regex("""^the\s+""")
    private val trailingThe = Regex(""",\s*the\b""")

    fun key(raw: String, stripExtension: Boolean = false): String {
        var s = raw
        if (stripExtension) s = s.replace(ext, "")
        s = s.replace(tags, " ").lowercase().replace("&", " and ")
        s = s.replace(disc, " ").replace(trailingThe, " ").trim().replace(leadingThe, "")
        return s.filter { it.isLetterOrDigit() }
    }

    /** All keys a ROM can be recognised by: metadata title and file name. Very short keys are ignored to avoid false hits. */
    fun keysFor(rom: Rom): Set<String> =
        setOf(key(rom.name), key(rom.fsNameNoExt), key(rom.fsName, stripExtension = true)).filter { it.length >= 3 }.toSet()

    /** Key used to group versions on one console: the matched title, falling back to the file name. */
    fun groupKey(rom: Rom): String = key(rom.name).ifEmpty { key(rom.fsNameNoExt) }.ifEmpty { "id${rom.id}" }

    private val good = Regex("""usa|\bus\b|world|\(u\)|\(w\)|en\b""")
    private val ok = Regex("""europe|\beu\b|\(e\)|uk\b|australia""")
    private val jp = Regex("""japan|\(j\)""")
    private val bad = Regex("""beta|proto|demo|sample|kiosk|\[b\]|hack|pirate|unl\b""")

    /** Higher = better default pick when a game has several versions. */
    fun preference(r: Rom): Int {
        val n = (r.fsName + " " + r.regions.joinToString(" ")).lowercase()
        var s = when {
            good.containsMatchIn(n) -> 30
            ok.containsMatchIn(n) -> 20
            jp.containsMatchIn(n) -> 5
            else -> 10
        }
        if (bad.containsMatchIn(n)) s -= 50
        return s
    }
}

/** One game on one console, possibly with several versions (regions, revisions, dumps). */
data class GameGroup(val key: String, val versions: List<Rom>) {
    val primary: Rom get() = versions.first()
    val ids: List<Int> get() = versions.map { it.id }
}

/** Groups ROMs by (platform, normalised title), keeping first-seen order and putting the preferred version first. */
fun groupRoms(roms: List<Rom>): List<GameGroup> {
    val map = LinkedHashMap<String, MutableList<Rom>>()
    for (r in roms) map.getOrPut("${r.platformId}|${GameKeys.groupKey(r)}") { mutableListOf() } += r
    return map.map { (k, v) ->
        GameGroup(k, v.distinctBy { it.id }.sortedWith(compareByDescending<Rom> { GameKeys.preference(it) }.thenBy { it.fsName }))
    }
}

/** Snapshot of what is on the device, across every console folder. */
data class DeviceIndex(
    /** console id -> lower-cased entry names in that console's folder */
    val byConsole: Map<String, Set<String>> = emptyMap(),
    /** normalised title -> console ids that have it */
    val keyConsoles: Map<String, Set<String>> = emptyMap(),
) {
    fun namesIn(consoleId: String?): Set<String> = consoleId?.let { byConsole[it] }.orEmpty()
}

/**
 * @param exact this exact ROM file is on the device in this console's folder
 * @param here some version of this game is on this console
 * @param elsewhere other consoles (ids) that have the same game
 */
data class Ownership(val exact: Boolean, val here: Boolean, val elsewhere: List<String>) {
    companion object { val NONE = Ownership(false, false, emptyList()) }
}
