package com.romdownloader.app.data

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

enum class FeaturedKind { ANNIVERSARY, ACCLAIMED }

/** One highlighted game for the Featured carousel. [label] is the short eyebrow ("20 YEARS TODAY"), [detail] the line under the title. */
data class FeaturedGame(val group: GameGroup, val kind: FeaturedKind, val label: String, val detail: String, val rank: Int)

object FeaturedLoader {
    private const val WINDOW_DAYS = 3        // today ± 3 → 7 `released_days` values (RomM allows 12)
    private const val ACCLAIMED_MIN = 80     // score out of 100
    private const val MAX_ITEMS = 10

    /**
     * Anniversaries (games released on/near today's date in past years, milestone years first) followed by
     * the highest-rated games. Results are re-checked client-side so servers that ignore the filters still work.
     */
    suspend fun load(api: RommApi, platformIds: Set<Int>, today: LocalDate = LocalDate.now()): List<FeaturedGame> = coroutineScope {
        val days = (-WINDOW_DAYS..WINDOW_DAYS).map { today.plusDays(it.toLong()) }.map { "${it.monthValue}-${it.dayOfMonth}" }
        val anniv = async {
            runCatching {
                api.roms(limit = 120, orderBy = "", extra = mapOf("released_days" to days, "released_before_year" to today.year)).items
            }.getOrDefault(emptyList())
        }
        val acclaimed = async {
            runCatching { api.roms(limit = 60, orderBy = "average_rating", orderDir = "desc").items }.getOrDefault(emptyList())
        }

        val annivGames = groupRoms(anniv.await().filter { it.platformId in platformIds }).mapNotNull { g ->
            val sec = g.versions.firstNotNullOfOrNull { it.releaseEpoch } ?: return@mapNotNull null
            val released = Instant.ofEpochSecond(sec).atZone(ZoneOffset.UTC).toLocalDate()
            val years = today.year - released.year
            if (years <= 0) return@mapNotNull null
            val thisYear = runCatching { released.withYear(today.year) }.getOrNull() ?: return@mapNotNull null // Feb 29
            val offset = ChronoUnit.DAYS.between(today, thisYear).toInt()
            if (abs(offset) > WINDOW_DAYS) return@mapNotNull null
            val milestone = years % 5 == 0
            val label = when {
                offset == 0 -> "$years ${if (years == 1) "YEAR" else "YEARS"} TODAY"
                else -> "${ordinal(years)} ANNIVERSARY"
            }
            val whenText = when {
                offset == 0 -> "Released ${released.format(DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.getDefault()))}"
                offset > 0 -> "Turns $years in $offset ${if (offset == 1) "day" else "days"}"
                else -> "Turned $years ${-offset} ${if (offset == -1) "day" else "days"} ago"
            }
            // Today first, then milestone years, then closeness to today, then score.
            val rank = (if (offset == 0) 0 else 1000) + (if (milestone) 0 else 500) + abs(offset) * 10 - (g.primary.score ?: 0) / 10
            FeaturedGame(g, FeaturedKind.ANNIVERSARY, label, whenText, rank)
        }.sortedBy { it.rank }

        val acclaimedGames = groupRoms(acclaimed.await().filter { it.platformId in platformIds && (it.score ?: 0) >= ACCLAIMED_MIN })
            .sortedByDescending { it.primary.score ?: 0 }
            .map { g ->
                val s = g.primary.score ?: 0
                FeaturedGame(g, FeaturedKind.ACCLAIMED, if (s >= 90) "MUST PLAY" else "CRITICALLY ACCLAIMED",
                    "Rated $s/100" + (g.primary.releaseYear?.let { " · $it" } ?: ""), 10_000 - s)
            }

        // Anniversaries lead but leave room for acclaimed picks; one entry per title across consoles.
        val lead = annivGames.take(6)
        (lead + acclaimedGames).distinctBy { GameKeys.groupKey(it.group.primary) }.take(MAX_ITEMS)
    }

    private fun ordinal(n: Int): String {
        val suffix = if (n % 100 in 11..13) "TH" else when (n % 10) { 1 -> "ST"; 2 -> "ND"; 3 -> "RD"; else -> "TH" }
        return "$n$suffix"
    }
}
