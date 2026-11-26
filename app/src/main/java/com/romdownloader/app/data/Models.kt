package com.romdownloader.app.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

// ---- Lenient JSON access: RomM's schema shifts between releases, so every field is optional. ----

internal fun JsonObject.obj(k: String): JsonObject? = this[k] as? JsonObject
internal fun JsonObject.arr(k: String): JsonArray? = this[k] as? JsonArray
internal fun JsonObject.str(k: String): String? =
    (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content
internal fun JsonObject.long(k: String): Long? =
    (this[k] as? JsonPrimitive)?.let { it.longOrNull ?: it.doubleOrNull?.toLong() }
internal fun JsonObject.int(k: String): Int? = long(k)?.toInt()
internal fun JsonObject.bool(k: String): Boolean? = (this[k] as? JsonPrimitive)?.booleanOrNull
internal fun JsonObject.strList(k: String): List<String> =
    arr(k)?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p !is JsonNull }?.content } ?: emptyList()
internal fun JsonElement.objects(): List<JsonObject> = (this as? JsonArray)?.filterIsInstance<JsonObject>() ?: emptyList()

enum class PlayStatus(val api: String, val label: String) {
    INCOMPLETE("incomplete", "Playing / Incomplete"),
    FINISHED("finished", "Finished"),
    COMPLETED_100("completed_100", "100% Completed"),
    RETIRED("retired", "Retired"),
    NEVER_PLAYING("never_playing", "Never playing");

    companion object {
        fun from(v: String?) = entries.firstOrNull { it.api == v }
    }
}

data class RommUser(
    val id: Int,
    val username: String,
    val role: String,
    val avatarPath: String?,
    val raUsername: String?,
    val raProgress: List<RaGameProgress>,
) {
    val totalEarned get() = raProgress.sumOf { it.numAwarded }
    val masteredGames get() = raProgress.count { it.maxPossible > 0 && it.numAwarded >= it.maxPossible }

    companion object {
        fun parse(o: JsonObject): RommUser {
            val prog = o.obj("ra_progression")?.arr("results")?.objects().orEmpty().map { r ->
                RaGameProgress(
                    romRaId = r.int("rom_ra_id"),
                    maxPossible = r.int("max_possible") ?: 0,
                    numAwarded = r.int("num_awarded") ?: 0,
                    numAwardedHardcore = r.int("num_awarded_hardcore") ?: 0,
                    earned = r.arr("earned_achievements")?.objects().orEmpty()
                        .mapNotNull { e -> e.str("id")?.let { it to (e.str("date") ?: "") } }.toMap(),
                    hardcore = r.arr("earned_achievements")?.objects().orEmpty()
                        .filter { it.str("date_hardcore") != null }.mapNotNull { it.str("id") }.toSet(),
                )
            }
            return RommUser(
                id = o.int("id") ?: 0,
                username = o.str("username") ?: "",
                role = o.str("role") ?: "",
                avatarPath = o.str("avatar_path")?.takeIf { it.isNotBlank() },
                raUsername = o.str("ra_username")?.takeIf { it.isNotBlank() },
                raProgress = prog,
            )
        }
    }
}

data class RaGameProgress(
    val romRaId: Int?,
    val maxPossible: Int,
    val numAwarded: Int,
    val numAwardedHardcore: Int,
    /** badge id -> date earned */
    val earned: Map<String, String>,
    val hardcore: Set<String>,
)

data class RommPlatform(
    val id: Int,
    val slug: String,
    val fsSlug: String,
    val name: String,
    val romCount: Int,
) {
    companion object {
        fun parse(o: JsonObject) = RommPlatform(
            id = o.int("id") ?: 0,
            slug = o.str("slug") ?: "",
            fsSlug = o.str("fs_slug") ?: "",
            name = o.str("display_name") ?: o.str("custom_name") ?: o.str("name") ?: "",
            romCount = o.int("rom_count") ?: 0,
        )
    }
}

data class RomUserProps(
    val backlogged: Boolean = false,
    val nowPlaying: Boolean = false,
    val hidden: Boolean = false,
    val rating: Int = 0,
    val difficulty: Int = 0,
    val completion: Int = 0,
    val status: PlayStatus? = null,
    val lastPlayed: String? = null,
) {
    companion object {
        fun parse(o: JsonObject?): RomUserProps = if (o == null) RomUserProps() else RomUserProps(
            backlogged = o.bool("backlogged") ?: false,
            nowPlaying = o.bool("now_playing") ?: false,
            hidden = o.bool("hidden") ?: false,
            rating = o.int("rating") ?: 0,
            difficulty = o.int("difficulty") ?: 0,
            completion = o.int("completion") ?: 0,
            status = PlayStatus.from(o.str("status")),
            lastPlayed = o.str("last_played"),
        )
    }
}

data class Achievement(
    val badgeId: String,
    val title: String,
    val description: String,
    val points: Int,
    val badgeUrl: String?,
    val badgeLockedUrl: String?,
    val type: String?,
    val order: Int,
)

/** [relPath] is the file's path inside the ROM's folder (multi-file ROMs), else just its name. */
data class RomFile(val id: Int, val name: String, val size: Long, val relPath: String = name)

data class Rom(
    val id: Int,
    val name: String,
    val fsName: String,
    val fsNameNoExt: String,
    val fsExtension: String,
    val platformId: Int,
    val platformSlug: String,
    val platformName: String,
    val sizeBytes: Long,
    val coverPath: String?,
    val coverUrl: String?,
    val multiFile: Boolean,
    val user: RomUserProps,
    /** False when RomM couldn't match the file to any metadata source (IGDB, ScreenScraper, …). */
    val identified: Boolean = true,
    // detail-only fields
    val summary: String? = null,
    val genres: List<String> = emptyList(),
    val regions: List<String> = emptyList(),
    val developers: List<String> = emptyList(),
    val releaseYear: Int? = null,
    /** Release date as epoch seconds (UTC). */
    val releaseEpoch: Long? = null,
    /** Critic/user score normalised to 0–100, from RomM's merged metadata. */
    val score: Int? = null,
    val raId: Int? = null,
    val achievements: List<Achievement> = emptyList(),
    val files: List<RomFile> = emptyList(),
    val screenshots: List<String> = emptyList(),
    /** Other versions RomM itself considers the same game on this platform. */
    val siblingIds: List<Int> = emptyList(),
) {
    companion object {
        private val METADATA_IDS = listOf(
            "igdb_id", "moby_id", "ss_id", "ra_id", "launchbox_id", "hasheous_id", "tgdb_id",
            "flashpoint_id", "hltb_id", "gamelist_id", "sgdb_id",
        )

        /** Uses RomM's own flag when present, else "matched to at least one metadata source". */
        private fun identified(o: JsonObject): Boolean {
            o.bool("is_unidentified")?.let { return !it }
            o.bool("is_identified")?.let { return it }
            val present = METADATA_IDS.filter { o.containsKey(it) }
            if (present.isEmpty()) return true // server too old to tell; never hide
            return present.any { o[it] !is kotlinx.serialization.json.JsonNull }
        }

        fun parse(o: JsonObject): Rom {
            val meta = o.obj("metadatum")
            val ra = o.obj("merged_ra_metadata")
            val release = meta?.long("first_release_date") ?: o.obj("igdb_metadata")?.long("first_release_date")
            // first_release_date is epoch millis in newer releases and seconds in older ones.
            val releaseSec = release?.let { if (it > 100_000_000_000L) it / 1000 else it }
            val rawScore = (meta?.get("average_rating") as? kotlinx.serialization.json.JsonPrimitive)?.doubleOrNull
                ?: (o.obj("igdb_metadata")?.get("total_rating") as? kotlinx.serialization.json.JsonPrimitive)?.doubleOrNull
            val fsName = o.str("fs_name") ?: ""
            return Rom(
                id = o.int("id") ?: 0,
                name = o.str("name")?.takeIf { it.isNotBlank() } ?: o.str("fs_name_no_tags") ?: fsName,
                fsName = fsName,
                fsNameNoExt = o.str("fs_name_no_ext") ?: fsName.substringBeforeLast('.'),
                fsExtension = o.str("fs_extension") ?: fsName.substringAfterLast('.', ""),
                platformId = o.int("platform_id") ?: 0,
                platformSlug = o.str("platform_slug") ?: "",
                platformName = o.str("platform_display_name") ?: o.str("platform_name") ?: "",
                sizeBytes = o.long("fs_size_bytes") ?: o.long("file_size_bytes") ?: 0L,
                coverPath = o.str("path_cover_large") ?: o.str("path_cover_small"),
                coverUrl = o.str("url_cover"),
                multiFile = o.bool("has_multiple_files") ?: o.bool("multi") ?: false,
                user = RomUserProps.parse(o.obj("rom_user")),
                identified = identified(o),
                summary = o.str("summary"),
                genres = meta?.strList("genres").orEmpty(),
                regions = o.strList("regions"),
                developers = meta?.strList("developers").orEmpty().ifEmpty { meta?.strList("companies").orEmpty() },
                releaseYear = releaseSec?.let { java.time.Instant.ofEpochSecond(it).atZone(java.time.ZoneOffset.UTC).year },
                releaseEpoch = releaseSec,
                score = rawScore?.let { if (it <= 10.0) it * 10 else it }?.toInt()?.takeIf { it > 0 },
                raId = o.int("ra_id"),
                achievements = ra?.arr("achievements")?.objects().orEmpty().mapIndexed { i, a ->
                    Achievement(
                        badgeId = a.str("badge_id") ?: a.str("ra_id") ?: "$i",
                        title = a.str("title") ?: "",
                        description = a.str("description") ?: "",
                        points = a.int("points") ?: 0,
                        badgeUrl = a.str("badge_path") ?: a.str("badge_url"),
                        badgeLockedUrl = a.str("badge_path_lock") ?: a.str("badge_url_lock"),
                        type = a.str("type"),
                        order = a.int("display_order") ?: i,
                    )
                }.sortedBy { it.order },
                files = (o.arr("files") ?: o.arr("included_files"))?.objects().orEmpty().map {
                    val fname = it.str("file_name") ?: ""
                    val romDir = listOfNotNull(o.str("fs_path"), fsName).joinToString("/").trim('/')
                    val full = it.str("full_path") ?: listOfNotNull(it.str("file_path"), fname).joinToString("/")
                    val rel = full.trim('/').let { f -> if (romDir.isNotEmpty() && f.startsWith("$romDir/")) f.removePrefix("$romDir/") else fname }
                    RomFile(it.int("id") ?: 0, fname, it.long("file_size_bytes") ?: 0, rel.ifBlank { fname })
                },
                screenshots = o.strList("merged_screenshots"),
                siblingIds = o.arr("sibling_roms")?.objects().orEmpty().mapNotNull { it.int("id") },
            )
        }
    }
}

data class RomPage(val items: List<Rom>, val total: Int)

fun formatBytes(b: Long): String {
    if (b <= 0) return "—"
    val units = listOf("B", "KB", "MB", "GB", "TB")
    var v = b.toDouble(); var i = 0
    while (v >= 1024 && i < units.lastIndex) { v /= 1024; i++ }
    return if (i == 0) "$b B" else String.format(java.util.Locale.US, "%.1f %s", v, units[i])
}
