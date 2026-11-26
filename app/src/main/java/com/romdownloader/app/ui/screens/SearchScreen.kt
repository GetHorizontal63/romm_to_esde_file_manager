package com.romdownloader.app.ui.screens

import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.romdownloader.app.data.Consoles
import com.romdownloader.app.data.GameGroup
import com.romdownloader.app.data.groupRoms
import com.romdownloader.app.ui.LocalContainer
import com.romdownloader.app.ui.components.EmptyState
import com.romdownloader.app.ui.components.GameTile
import com.romdownloader.app.ui.components.Loading
import com.romdownloader.app.ui.rememberDeviceIndex
import com.romdownloader.app.ui.rememberDownloadMap
import com.romdownloader.app.ui.theme.Xb
import kotlinx.coroutines.delay

@Composable
fun SearchScreen(nav: NavHostController) {
    val c = LocalContainer.current
    var q by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<GameGroup>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    val active = rememberDownloadMap()
    val index = rememberDeviceIndex()
    val supported = c.platforms.value.filter { p -> Consoles.all.any { c.platformFor(it)?.id == p.id } }.map { it.id }.toSet()

    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val showUnidentified = c.settings.collectAsState().value.showUnidentified
    LaunchedEffect(q, showUnidentified) {
        if (q.length < 2) { results = emptyList(); return@LaunchedEffect }
        delay(350)
        loading = true; error = null
        runCatching { c.api().roms(search = q, limit = 120, orderBy = "") }
            .onSuccess { results = groupRoms(it.items.filter { r -> r.platformId in supported && c.shown(r) }) }
            .onFailure { error = it.message }
        loading = false
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.statusBarsPadding().padding(end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            OutlinedTextField(
                q, { q = it }, Modifier.weight(1f).focusRequester(focus), singleLine = true,
                placeholder = { Text("Search all games") }, leadingIcon = { Icon(Icons.Filled.Search, null) },
                colors = xbFieldColors(), shape = RoundedCornerShape(24.dp),
            )
        }
        error?.let { Text(it, Modifier.padding(16.dp), color = Xb.Error) }
        when {
            loading && results.isEmpty() -> Loading()
            q.length >= 2 && results.isEmpty() && !loading -> EmptyState("No games found for \"$q\"")
            q.length < 2 -> EmptyState("Search across every console in your RomM library", Icons.Filled.Search)
            else -> LazyVerticalGrid(
                GridCells.Adaptive(112.dp), contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(results, key = { it.key }) { g ->
                    val rom = g.primary
                    val dl = g.ids.firstNotNullOfOrNull { active[it] }
                    GameTile(
                        rom.name, g.subtitle(rom.platformName), c.coverFor(rom), c.accentFor(rom),
                        own = c.ownership(g.versions, c.consoleForPlatform(rom.platformId)?.id, index),
                        progress = dl?.fraction, downloading = dl != null,
                        onClick = { nav.openGame(g) },
                    )
                }
            }
        }
    }
}
