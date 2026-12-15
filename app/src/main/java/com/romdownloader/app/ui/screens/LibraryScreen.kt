package com.romdownloader.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import kotlinx.coroutines.launch
import androidx.navigation.NavHostController
import com.romdownloader.app.data.Consoles
import com.romdownloader.app.ui.LocalContainer
import com.romdownloader.app.ui.Routes
import com.romdownloader.app.ui.components.ConsoleTile
import com.romdownloader.app.ui.theme.Xb

@Composable
fun xbChipColors(accent: Color = Xb.Green, onAccent: Color = Color.White) = FilterChipDefaults.filterChipColors(
    containerColor = Xb.SurfaceHi, labelColor = Xb.TextDim, iconColor = Xb.TextDim,
    selectedContainerColor = accent.copy(alpha = 0.85f), selectedLabelColor = onAccent, selectedLeadingIconColor = onAccent,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val platforms by c.platforms.collectAsState()
    val settings by c.settings.collectAsState()
    var maker by rememberSaveable { mutableStateOf("All") }
    var onServerOnly by rememberSaveable { mutableStateOf(false) }
    val makers = listOf("All") + Consoles.all.map { it.maker }.distinct()
    val refreshing by c.refreshing.collectAsState()
    val scope = rememberCoroutineScope()
    var refreshError by rememberSaveable { mutableStateOf<String?>(null) }
    val refresh: () -> Unit = { scope.launch { refreshError = c.refreshLibrary()?.let { it.message ?: "Can't reach server" } } }

    val consoles = Consoles.all.filter { settings.config(it.id).enabled }
        .filter { maker == "All" || it.maker == maker }
        .map { it to c.platformFor(it, platforms) }
        .filter { !onServerOnly || (it.second?.romCount ?: 0) > 0 }

    PullToRefreshBox(refreshing, refresh, Modifier.fillMaxSize()) {
    LazyVerticalGrid(
        GridCells.Adaptive(128.dp), Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.statusBarsPadding(), verticalAlignment = Alignment.CenterVertically) {
                Text("My library", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (refreshing) CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), color = Xb.GreenBright, strokeWidth = 2.dp)
                else IconButton(refresh) { Icon(Icons.Filled.Refresh, "Refresh library") }
                // Landscape has search in the top bar already.
                if (!com.romdownloader.app.ui.isWide()) IconButton({ nav.navigate(Routes.SEARCH) }) { Icon(Icons.Filled.Search, "Search") }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(onServerOnly, { onServerOnly = !onServerOnly }, { Text("Has games") }, colors = xbChipColors(), border = null)
                makers.forEach { m -> FilterChip(maker == m, { maker = m }, { Text(m) }, colors = xbChipColors(), border = null) }
            }
        }
        refreshError?.let { msg ->
            item(span = { GridItemSpan(maxLineSpan) }) { Text("Refresh failed: $msg", color = Xb.Error, style = MaterialTheme.typography.bodySmall) }
        }
        items(consoles, key = { it.first.id }) { (def, p) ->
            ConsoleTile(def, p?.romCount, p != null, onClick = { nav.navigate(Routes.console(def.id)) })
        }
    }
    }
}
