package com.romdownloader.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.romdownloader.app.AppContainer
import com.romdownloader.app.data.ConsoleDef
import com.romdownloader.app.data.Consoles
import com.romdownloader.app.data.GameGroup
import com.romdownloader.app.data.Rom
import com.romdownloader.app.data.groupRoms
import com.romdownloader.app.download.DownloadItem
import com.romdownloader.app.ui.LocalContainer
import com.romdownloader.app.ui.Routes
import com.romdownloader.app.ui.components.Avatar
import com.romdownloader.app.ui.components.ConsoleIcon
import com.romdownloader.app.ui.components.Cover
import com.romdownloader.app.ui.components.GameTile
import com.romdownloader.app.ui.components.Loading
import com.romdownloader.app.ui.components.OwnedElsewhereBadge
import com.romdownloader.app.ui.components.Pill
import com.romdownloader.app.ui.components.SectionHeader
import com.romdownloader.app.ui.components.TileShape
import com.romdownloader.app.ui.isWide
import com.romdownloader.app.ui.navigateTab
import com.romdownloader.app.ui.rememberDeviceIndex
import com.romdownloader.app.ui.rememberDownloadMap
import com.romdownloader.app.ui.theme.Xb
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

fun AppContainer.coverFor(rom: Rom): String? = api().resolveAsset(rom.coverPath) ?: rom.coverUrl
fun AppContainer.accentFor(rom: Rom): Color = Color(consoleForPlatform(rom.platformId)?.color ?: 0xFF107C10)

/** Opens a game; a group with several versions passes them all so the user can choose. */
fun NavHostController.openGame(g: GameGroup) = navigate(Routes.game(g.primary.id, g.ids))

/** "3 versions" when grouped, otherwise the region/platform hint. */
fun GameGroup.subtitle(fallback: String?): String? = if (versions.size > 1) "${versions.size} versions" else fallback

private data class HomeData(
    val jumpBack: List<GameGroup> = emptyList(),
    val recent: List<GameGroup> = emptyList(),
    val rows: List<Pair<ConsoleDef, List<GameGroup>>> = emptyList(),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(nav: NavHostController, sessionError: String?) {
    val c = LocalContainer.current
    val user by c.user.collectAsState()
    val platforms by c.platforms.collectAsState()
    var data by remember { mutableStateOf(HomeData()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    val reload by c.libraryVersion.collectAsState()
    val refreshing by c.refreshing.collectAsState()
    val scope = rememberCoroutineScope()
    var refreshError by remember { mutableStateOf<String?>(null) }
    val refresh: () -> Unit = { scope.launch { refreshError = c.refreshLibrary()?.let { it.message ?: "Can't reach server" } } }
    val active = rememberDownloadMap()
    val wide = isWide()
    val tileWidth = if (wide) 132.dp else 120.dp
    var featured by remember { mutableStateOf<List<com.romdownloader.app.data.FeaturedGame>>(emptyList()) }
    val showUnidentified = c.settings.collectAsState().value.showUnidentified

    // Featured: anniversaries + acclaimed games, loaded separately so it never delays the rest of Home.
    LaunchedEffect(platforms, reload, showUnidentified) {
        if (platforms.isEmpty()) return@LaunchedEffect
        val ids = Consoles.all.filter { c.settings.value.config(it.id).enabled }.mapNotNull { c.platformFor(it, platforms)?.id }.toSet()
        featured = runCatching { com.romdownloader.app.data.FeaturedLoader.load(c.api(), ids) }
            .getOrElse { if (it is kotlinx.coroutines.CancellationException) throw it; emptyList() }
    }

    LaunchedEffect(platforms, reload, showUnidentified) {
        loading = true; error = null
        try {
            if (platforms.isEmpty()) c.refreshSession()
            val api = c.api()
            data = coroutineScope {
                val jump = async {
                    runCatching {
                        api.roms(limit = 12, orderBy = "last_played", orderDir = "desc", extra = mapOf("last_played" to true)).items.filter(c::shown)
                    }.getOrDefault(emptyList())
                }
                val recent = async { runCatching { api.roms(limit = 24, orderBy = "id", orderDir = "desc").items.filter(c::shown) }.getOrDefault(emptyList()) }
                val rows = Consoles.all.mapNotNull { def ->
                    val p = c.platformFor(def) ?: return@mapNotNull null
                    if (p.romCount == 0 && platforms.any { it.romCount > 0 }) return@mapNotNull null
                    if (!c.settings.value.config(def.id).enabled) return@mapNotNull null
                    async<Pair<ConsoleDef, List<GameGroup>>> {
                        def to groupRoms(runCatching { api.roms(platformId = p.id, limit = 36).items.filter(c::shown) }.getOrDefault(emptyList())).take(14)
                    }
                }.awaitAll().filter { it.second.isNotEmpty() }
                HomeData(
                    groupRoms(jump.await().filter { it.user.lastPlayed != null || it.user.nowPlaying }),
                    groupRoms(recent.await()).take(16),
                    rows,
                )
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            error = e.message
        } finally { loading = false }
    }

    val screenH = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
    PullToRefreshBox(refreshing, refresh, Modifier.fillMaxSize()) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        if (!wide) item {
            Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Xb.Green.copy(alpha = 0.12f), Color.Transparent)))) {
                Row(Modifier.statusBarsPadding().padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.clickable { nav.navigateTab(Routes.PROFILE) }) {
                        Avatar(user?.username ?: "?", user?.avatarPath?.let { c.api().resolveAsset(it) })
                    }
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(user?.username ?: "Not connected", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(achievementsLabel(user?.totalEarned ?: 0), style = MaterialTheme.typography.labelMedium, color = Xb.TextDim, maxLines = 1)
                    }
                    if (refreshing) CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), color = Xb.GreenBright, strokeWidth = 2.dp)
                    else IconButton(refresh) { Icon(Icons.Filled.Refresh, "Refresh library") }
                    IconButton({ nav.navigate(Routes.SEARCH) }) { Icon(Icons.Filled.Search, "Search") }
                }
            }
        }
        (refreshError ?: sessionError?.takeIf { reload == 0 } ?: error)?.let { msg ->
            item { Text(msg, Modifier.padding(16.dp).fillMaxWidth().background(Xb.Error.copy(alpha = 0.15f), TileShape).padding(12.dp), color = Xb.Error) }
        }

        if (!wide && featured.isNotEmpty()) {
            item { SectionHeader("Featured") }
            item { FeaturedPager(featured, 210.dp) { nav.openGame(it.group) } }
        }

        if (wide && (featured.isNotEmpty() || data.jumpBack.isNotEmpty() || data.recent.isNotEmpty())) {
            // Console-dashboard row: featured cards lead, then jump-back-in / recent tiles.
            val dash = (data.jumpBack + data.recent).distinctBy { it.key }.take(14)
            val h = (screenH * 0.5f).coerceIn(150f, 320f).dp
            item {
                LazyRow(
                    Modifier.padding(top = 8.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(featured, key = { "f-" + it.group.key }) { f -> FeaturedDashCard(f, h) { nav.openGame(f.group) } }
                    items(dash, key = { "d-" + it.key }) { g ->
                        val first = featured.isEmpty() && g.key == dash.first().key
                        DashTile(g, c, if (first) h * 1.78f else h, h, label = if (first) (if (data.jumpBack.isNotEmpty()) "Jump back in" else "Recently added") else null, active) { nav.openGame(g) }
                    }
                }
            }
        }

        if (!wide && data.jumpBack.isNotEmpty()) {
            item { SectionHeader("Jump back in") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(data.jumpBack, key = { it.key }) { g -> HeroCard(g, c, if (wide) 340 else 300) { nav.openGame(g) } }
                }
            }
        }

        if (!wide && data.recent.isNotEmpty()) {
            item { SectionHeader("Recently added") }
            item { RomRow(data.recent, nav, active, tileWidth) }
        }

        data.rows.forEach { (def, groups) ->
            item(key = "h-${def.id}") {
                SectionHeader(def.fullName, "See all", leading = { ConsoleIcon(def, Modifier.fillMaxSize()) }) { nav.navigate(Routes.console(def.id)) }
            }
            item(key = "r-${def.id}") { RomRow(groups, nav, active, tileWidth, def.id) }
        }

        if (loading && data.rows.isEmpty()) item { Loading(Modifier.fillMaxWidth().height(240.dp)) }
        if (!loading && data.rows.isEmpty() && data.recent.isEmpty() && error == null) {
            item { Text("No games found for the supported consoles on this server.", Modifier.padding(16.dp), color = Xb.TextDim) }
        }
    }
    }
}

/** Large dashboard tile (landscape Home): cover filling the tile, title on a gradient, ownership + progress. */
@Composable
private fun DashTile(
    g: GameGroup, c: AppContainer, w: androidx.compose.ui.unit.Dp, h: androidx.compose.ui.unit.Dp,
    label: String?, active: Map<Int, DownloadItem>, onClick: () -> Unit,
) {
    val rom = g.primary
    val index = rememberDeviceIndex()
    val own = c.ownership(g.versions, c.consoleForPlatform(rom.platformId)?.id, index)
    val dl = g.ids.firstNotNullOfOrNull { active[it] }
    Box(Modifier.width(w).height(h).clip(TileShape).clickable(onClick = onClick)) {
        Cover(c.coverFor(rom), "", c.accentFor(rom), Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.92f))))
        if (own.here) com.romdownloader.app.ui.components.StatusTag("ON DEVICE", Modifier.align(Alignment.TopStart).padding(8.dp), Xb.Green)
        else if (own.elsewhere.isNotEmpty()) OwnedElsewhereBadge(own.elsewhere, Modifier.align(Alignment.TopStart).padding(8.dp))
        Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
            if (label != null) Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = Xb.GreenGlow)
            Text(rom.name, style = if (label != null) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleSmall,
                color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(g.subtitle(rom.platformName) ?: "", style = MaterialTheme.typography.labelSmall, color = Xb.TextDim, maxLines = 1)
            if (dl != null) {
                Spacer(Modifier.height(6.dp))
                dl.fraction?.let { f -> androidx.compose.material3.LinearProgressIndicator(progress = { f }, Modifier.fillMaxWidth(), color = Xb.GreenGlow, trackColor = Xb.SurfaceTop) }
                    ?: androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth(), color = Xb.GreenGlow, trackColor = Xb.SurfaceTop)
            }
        }
    }
}

@Composable
private fun HeroCard(g: GameGroup, c: AppContainer, widthDp: Int, onClick: () -> Unit) {
    val rom = g.primary
    val index = rememberDeviceIndex()
    val own = c.ownership(g.versions, c.consoleForPlatform(rom.platformId)?.id, index)
    Box(Modifier.width(widthDp.dp).height((widthDp * 0.56f).dp).clip(TileShape).clickable(onClick = onClick)) {
        Cover(c.coverFor(rom), rom.name, c.accentFor(rom), Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.9f)))))
        if (!own.here && own.elsewhere.isNotEmpty()) OwnedElsewhereBadge(own.elsewhere, Modifier.align(Alignment.TopStart).padding(8.dp))
        Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
            Text(rom.name, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.PlayArrow, null, tint = Xb.GreenGlow, modifier = Modifier.size(16.dp))
                Text(rom.platformName, style = MaterialTheme.typography.labelMedium, color = Xb.TextDim)
                if (rom.user.completion > 0) Pill("${rom.user.completion}%", Xb.Green.copy(alpha = 0.6f))
            }
        }
    }
}

@Composable
fun RomRow(
    groups: List<GameGroup>, nav: NavHostController, active: Map<Int, DownloadItem>,
    tileWidth: androidx.compose.ui.unit.Dp = 120.dp, consoleId: String? = null,
) {
    val c = LocalContainer.current
    val index = rememberDeviceIndex()
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(groups, key = { it.key }) { g ->
            val rom = g.primary
            val dl = g.ids.firstNotNullOfOrNull { active[it] }
            GameTile(
                title = rom.name, subtitle = g.subtitle(if (consoleId == null) rom.platformName else rom.regions.firstOrNull()),
                coverUrl = c.coverFor(rom), accent = c.accentFor(rom),
                own = c.ownership(g.versions, consoleId ?: c.consoleForPlatform(rom.platformId)?.id, index),
                progress = dl?.fraction, downloading = dl != null,
                onClick = { nav.openGame(g) }, width = tileWidth,
            )
        }
    }
}

fun achievementsLabel(n: Int) = if (n == 1) "1 achievement" else "$n achievements"
