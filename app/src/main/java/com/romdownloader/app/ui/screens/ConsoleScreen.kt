package com.romdownloader.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.romdownloader.app.data.Consoles
import com.romdownloader.app.data.GameGroup
import com.romdownloader.app.data.Rom
import com.romdownloader.app.data.formatBytes
import com.romdownloader.app.data.groupRoms
import com.romdownloader.app.ui.LocalContainer
import com.romdownloader.app.ui.Routes
import com.romdownloader.app.ui.components.ConsoleIcon
import com.romdownloader.app.ui.components.EmptyState
import com.romdownloader.app.ui.components.GameTile
import com.romdownloader.app.ui.components.Loading
import com.romdownloader.app.ui.isWide
import com.romdownloader.app.ui.rememberDeviceIndex
import com.romdownloader.app.ui.rememberDownloadMap
import com.romdownloader.app.ui.theme.Xb
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private enum class Sort(val label: String, val field: String, val dir: String) {
    NAME("Name", "name", "asc"), NEWEST("Recently added", "id", "desc"), SIZE("Largest", "fs_size_bytes", "desc"),
}

@Composable
fun ConsoleScreen(nav: NavHostController, consoleId: String) {
    val c = LocalContainer.current
    val def = Consoles.get(consoleId) ?: return EmptyState("Unknown console")
    val platforms by c.platforms.collectAsState()
    val platform = c.platformFor(def, platforms)
    val accent = Color(def.color)
    val scope = rememberCoroutineScope()
    val wide = isWide()

    var query by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf(Sort.NAME) }
    var filter by rememberSaveable { mutableStateOf(0) } // 0 all, 1 on device, 2 not on device
    var showSearch by rememberSaveable { mutableStateOf(false) }
    val roms = remember { mutableStateListOf<Rom>() }
    var total by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    var bulk by remember { mutableStateOf<List<Rom>?>(null) }
    var bulkBusy by remember { mutableStateOf(false) }

    val index = rememberDeviceIndex()
    val active = rememberDownloadMap()
    val gridState = rememberLazyGridState()
    val libVersion by c.libraryVersion.collectAsState()
    val hasFolder = c.settings.collectAsState().value.let { it.rootTreeUri != null || it.config(def.id).customTreeUri != null }

    suspend fun loadPage(reset: Boolean) {
        val p = platform ?: return
        if (loading) return
        loading = true; error = null
        try {
            val page = c.api().roms(p.id, query, if (reset) 0 else roms.size, 80, sort.field, sort.dir)
            if (reset) roms.clear()
            roms.addAll(page.items.filter { n -> roms.none { it.id == n.id } })
            total = page.total
        } catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; error = e.message } finally { loading = false }
    }

    LaunchedEffect(platform?.id, query, sort, libVersion) {
        delay(if (query.isEmpty()) 0 else 350)
        loadPage(reset = true)
    }

    // Versions of the same game collapse into one tile; the game page lets the user choose.
    val showUnidentified = c.settings.collectAsState().value.showUnidentified
    val hiddenCount = if (showUnidentified) 0 else roms.count { !it.identified }
    val groups = remember(roms.toList(), showUnidentified) { groupRoms(roms.filter(c::shown)) }
    val owned = remember(groups, index) { groups.associate { it.key to c.ownership(it.versions, def.id, index) } }
    val shown = groups.filter {
        val o = owned[it.key]
        when (filter) { 1 -> o?.here == true; 2 -> o?.here != true; else -> true }
    }

    val nearEnd by remember { derivedStateOf { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index?.let { it >= shown.size - 12 } ?: false } }
    LaunchedEffect(Unit) {
        snapshotFlow { nearEnd }.distinctUntilChanged().collect { if (it && roms.size < total) loadPage(false) }
    }
    // Hidden (unidentified) games can leave a page with too few tiles to scroll; keep fetching.
    LaunchedEffect(shown.size, roms.size, total, loading) {
        if (!loading && error == null && shown.size < 24 && roms.size < total) loadPage(false)
    }

    val filterChips: @Composable () -> Unit = {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("All", "On device", "Not on device").forEachIndexed { i, l ->
                FilterChip(filter == i, { filter = i }, { Text(l) }, colors = xbChipColors(), border = null)
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Xb.Green.copy(alpha = 0.16f), Color.Transparent)))) {
            Column(Modifier.statusBarsPadding().padding(bottom = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                    ConsoleIcon(def, Modifier.size(36.dp))
                    // The title always keeps its share of the row; long names ellipsize instead of
                    // wrapping (a squeezed, unbounded text column used to grow taller than the screen).
                    Column(Modifier.weight(1f).widthIn(min = 120.dp).padding(start = 10.dp)) {
                        Text(def.fullName, style = if (def.fullName.length > 18) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        Text(
                            if (platform == null) "Not found on server" else "${groups.size}${if (roms.size < total) "+" else ""} games · ${owned.values.count { it.here }} on device",
                            style = MaterialTheme.typography.labelMedium, color = Xb.TextDim, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }
                    if (wide) {
                        // Chips and search share what's left after the title and scroll / shrink rather than push it out.
                        Box(Modifier.weight(1.2f, fill = false).padding(horizontal = 8.dp)) { filterChips() }
                        if (showSearch) SearchField(query, def.shortName, Modifier.weight(1f, fill = false).widthIn(max = 300.dp)) { query = it }
                    }
                    IconButton({ showSearch = !showSearch }) { Icon(Icons.Filled.Search, "Search") }
                    Box {
                        IconButton({ sortMenu = true }) { Icon(Icons.AutoMirrored.Filled.Sort, "Sort") }
                        DropdownMenu(sortMenu, { sortMenu = false }) {
                            Sort.entries.forEach { s -> DropdownMenuItem({ Text(s.label) }, { sort = s; sortMenu = false }) }
                        }
                    }
                    Box {
                        IconButton({ menu = true }) { Icon(Icons.Filled.MoreVert, "More") }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem({ Text("Download all missing") }, leadingIcon = { Icon(Icons.Filled.Download, null) }, onClick = {
                                menu = false
                                scope.launch {
                                    val p = platform ?: return@launch
                                    bulkBusy = true
                                    val all = mutableListOf<Rom>()
                                    runCatching {
                                        var off = 0
                                        do {
                                            val page = c.api().roms(p.id, null, off, 500)
                                            all += page.items; off += page.items.size
                                        } while (page.items.isNotEmpty() && off < page.total)
                                    }.onFailure { error = it.message }
                                    // One (preferred) version per game, skipping games already on this console.
                                    bulk = groupRoms(all.filter(c::shown)).filter { !c.ownership(it.versions, def.id).here }.map { it.primary }
                                    bulkBusy = false
                                }
                            })
                            DropdownMenuItem({ Text("Refresh") }, leadingIcon = { Icon(Icons.Filled.Refresh, null) }, onClick = {
                                menu = false
                                scope.launch { c.refreshLibrary()?.let { error = it.message ?: "Can't reach server" } }
                            })
                            DropdownMenuItem({ Text("Console settings") }, leadingIcon = { Icon(Icons.Filled.Settings, null) },
                                onClick = { menu = false; nav.navigate(Routes.consoleSettings(def.id)) })
                        }
                    }
                }
                if (!wide) {
                    if (showSearch) SearchField(query, def.shortName, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) { query = it }
                    Box(Modifier.padding(horizontal = 16.dp)) { filterChips() }
                }
            }
        }

        if (!hasFolder) Text("No ROMs folder set – downloads need one. Set it in Profile.", Modifier.padding(16.dp), color = Xb.Gold)
        error?.let { Text(it, Modifier.padding(16.dp), color = Xb.Error) }
        if (hiddenCount > 0) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("$hiddenCount unidentified ${if (hiddenCount == 1) "game" else "games"} hidden",
                Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = Xb.TextFaint)
            TextButton({ scope.launch { c.settingsRepo.setShowUnidentified(true) } }) { Text("Show", color = Xb.GreenBright) }
        }

        when {
            platform == null -> EmptyState(
                "RomM has no platform matching ${def.fullName}. Pick one manually in console settings.",
                action = "Console settings", onAction = { nav.navigate(Routes.consoleSettings(def.id)) },
            )
            roms.isEmpty() && loading -> Loading()
            shown.isEmpty() && !loading && hiddenCount > 0 && roms.size >= total -> EmptyState(
                "Every game here is unidentified in RomM, so they're hidden.",
                action = "Show unidentified games", onAction = { scope.launch { c.settingsRepo.setShowUnidentified(true) } },
            )
            shown.isEmpty() && !loading -> EmptyState(if (query.isNotEmpty()) "No matches for \"$query\"" else "Nothing here yet")
            else -> LazyVerticalGrid(
                GridCells.Adaptive(if (wide) 124.dp else 112.dp), Modifier.fillMaxSize(), state = gridState,
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(shown, key = { it.key }) { g: GameGroup ->
                    val rom = g.primary
                    val dl = g.ids.firstNotNullOfOrNull { active[it] }
                    GameTile(
                        rom.name, g.subtitle(rom.regions.firstOrNull()), c.coverFor(rom), accent,
                        own = owned[g.key] ?: c.ownership(g.versions, def.id, index),
                        progress = dl?.fraction, downloading = dl != null,
                        onClick = { nav.openGame(g) },
                    )
                }
                if (loading) item { Loading(Modifier.fillMaxWidth().height(80.dp)) }
            }
        }
    }

    if (bulkBusy) AlertDialog({}, confirmButton = {}, title = { Text("Checking library…") }, text = { Loading(Modifier.fillMaxWidth().height(60.dp)) }, containerColor = Xb.Solid)
    bulk?.let { list ->
        AlertDialog(
            onDismissRequest = { bulk = null }, containerColor = Xb.Solid,
            title = { Text("Download ${list.size} games?") },
            text = {
                Text(
                    if (list.isEmpty()) "Everything for ${def.shortName} is already on this device."
                    else "One version per game (USA/World preferred), about ${formatBytes(list.sumOf { it.sizeBytes })}. Downloads run two at a time in the background."
                )
            },
            confirmButton = {
                TextButton({ list.forEach { c.downloads.enqueue(it, def.id) }; bulk = null }, enabled = list.isNotEmpty()) { Text("Download", color = Xb.GreenBright) }
            },
            dismissButton = { TextButton({ bulk = null }) { Text("Cancel", color = Xb.TextDim) } },
        )
    }
}

@Composable
private fun SearchField(value: String, consoleName: String, modifier: Modifier, onChange: (String) -> Unit) =
    OutlinedTextField(
        value, onChange, modifier, placeholder = { Text("Search $consoleName games") }, singleLine = true,
        leadingIcon = { Icon(Icons.Filled.Search, null) }, colors = xbFieldColors(), shape = RoundedCornerShape(12.dp),
    )
