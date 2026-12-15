package com.romdownloader.app.data

import kotlinx.serialization.Serializable

/**
 * A console the app knows how to sync.
 *
 * @param esdeFolder default sub-folder name under the ROMs root, following ES-DE's folder layout.
 * @param rommSlugs RomM platform slugs (or fs_slugs) that map to this console, in priority order.
 * @param defaultUnzip whether archives are extracted by default (disc-based systems mostly need it).
 */
data class ConsoleDef(
    val id: String,
    val shortName: String,
    val fullName: String,
    val maker: String,
    val esdeFolder: String,
    val rommSlugs: List<String>,
    val defaultUnzip: Boolean,
    val color: Long,
)

object Consoles {
    private const val NINTENDO = 0xFFE4000FL
    private const val SONY = 0xFF0070D1L
    private const val MICROSOFT = 0xFF107C10L
    private const val SEGA = 0xFF1F5FB4L
    private const val ATARI = 0xFFE0571BL
    private const val VALVE = 0xFF2A475EL

    val all: List<ConsoleDef> = listOf(
        ConsoleDef("nes", "NES", "Nintendo Entertainment System", "Nintendo", "nes", listOf("nes", "famicom"), false, NINTENDO),
        ConsoleDef("snes", "SNES", "Super Nintendo", "Nintendo", "snes", listOf("snes", "sfam"), false, NINTENDO),
        ConsoleDef("gb", "Game Boy", "Game Boy", "Nintendo", "gb", listOf("gb"), false, NINTENDO),
        ConsoleDef("gbc", "Game Boy Color", "Game Boy Color", "Nintendo", "gbc", listOf("gbc"), false, NINTENDO),
        ConsoleDef("gba", "Game Boy Advance", "Game Boy Advance", "Nintendo", "gba", listOf("gba"), false, NINTENDO),
        ConsoleDef("nds", "DS", "Nintendo DS", "Nintendo", "nds", listOf("nds"), false, NINTENDO),
        ConsoleDef("n3ds", "3DS", "Nintendo 3DS", "Nintendo", "n3ds", listOf("3ds", "n3ds"), true, NINTENDO),
        ConsoleDef("n64", "N64", "Nintendo 64", "Nintendo", "n64", listOf("n64"), false, NINTENDO),
        ConsoleDef("gc", "GameCube", "Nintendo GameCube", "Nintendo", "gc", listOf("ngc", "gc", "gamecube"), true, NINTENDO),
        ConsoleDef("wii", "Wii", "Nintendo Wii", "Nintendo", "wii", listOf("wii"), true, NINTENDO),
        ConsoleDef("wiiu", "Wii U", "Nintendo Wii U", "Nintendo", "wiiu", listOf("wiiu"), true, NINTENDO),
        ConsoleDef("switch", "Switch", "Nintendo Switch", "Nintendo", "switch", listOf("switch"), true, NINTENDO),
        ConsoleDef("switch2", "Switch 2", "Nintendo Switch 2", "Nintendo", "switch-2", listOf("switch-2", "switch2", "nintendo-switch-2"), true, NINTENDO),
        ConsoleDef("psx", "PS1", "PlayStation", "Sony", "psx", listOf("psx", "ps", "ps1"), true, SONY),
        ConsoleDef("ps2", "PS2", "PlayStation 2", "Sony", "ps2", listOf("ps2"), true, SONY),
        ConsoleDef("ps3", "PS3", "PlayStation 3", "Sony", "ps3", listOf("ps3"), true, SONY),
        ConsoleDef("psp", "PSP", "PlayStation Portable", "Sony", "psp", listOf("psp"), true, SONY),
        ConsoleDef("psvita", "PS Vita", "PlayStation Vita", "Sony", "psvita", listOf("psvita"), true, SONY),
        ConsoleDef("xbox", "Xbox", "Xbox", "Microsoft", "xbox", listOf("xbox"), true, MICROSOFT),
        ConsoleDef("xbox360", "Xbox 360", "Xbox 360", "Microsoft", "xbox360", listOf("xbox360"), true, MICROSOFT),
        ConsoleDef("steam", "Steam", "Steam", "Valve", "steam", listOf("steam"), false, VALVE),
        ConsoleDef("atari2600", "Atari 2600", "Atari 2600", "Atari", "atari2600", listOf("atari2600"), false, ATARI),
        ConsoleDef("atari5200", "Atari 5200", "Atari 5200", "Atari", "atari5200", listOf("atari5200"), false, ATARI),
        ConsoleDef("genesis", "Genesis", "Sega Genesis / Mega Drive", "Sega", "genesis", listOf("genesis", "megadrive", "genesis-slash-megadrive"), false, SEGA),
        ConsoleDef("gamegear", "Game Gear", "Sega Game Gear", "Sega", "gamegear", listOf("gamegear", "gg"), false, SEGA),
    )

    private val byId = all.associateBy { it.id }
    fun get(id: String): ConsoleDef? = byId[id]
}

/** User-editable, per-console behaviour. Null fields fall back to the console defaults. */
@Serializable
data class ConsoleConfig(
    val consoleId: String,
    val enabled: Boolean = true,
    /** Sub-folder created under the ROMs root. Null = ES-DE default. */
    val folderName: String? = null,
    /** A specific SAF tree picked for this console; overrides root + folderName. */
    val customTreeUri: String? = null,
    val unzip: Boolean? = null,
    val deleteArchiveAfterExtract: Boolean = true,
    /** Extract into "<folder>/<game name>/" instead of directly into the console folder. */
    val extractIntoGameFolder: Boolean = false,
    /** Force a specific RomM platform id instead of matching by slug. */
    val platformIdOverride: Int? = null,
) {
    fun effectiveUnzip(def: ConsoleDef) = unzip ?: def.defaultUnzip
    fun effectiveFolder(def: ConsoleDef) = folderName?.takeIf { it.isNotBlank() } ?: def.esdeFolder
}
