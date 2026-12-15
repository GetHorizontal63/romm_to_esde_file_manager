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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.romdownloader.app.data.Consoles
import com.romdownloader.app.data.formatBytes
import com.romdownloader.app.download.DlState
import com.romdownloader.app.download.DownloadItem
import com.romdownloader.app.ui.LocalContainer
import com.romdownloader.app.ui.components.ConsoleIcon
import androidx.compose.foundation.shape.RoundedCornerShape
import com.romdownloader.app.ui.Routes
import com.romdownloader.app.ui.components.EmptyState
import com.romdownloader.app.ui.components.TileShape
import com.romdownloader.app.ui.theme.Xb
import com.romdownloader.app.ui.theme.glass

@Composable
fun DownloadsScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val items by c.downloads.items.collectAsState(initial = emptyList())
    val active = items.filter { it.state == DlState.RUNNING || it.state == DlState.QUEUED }
    val finished = items - active.toSet()

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.statusBarsPadding().padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Downloads", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (finished.isNotEmpty()) TextButton({ c.downloads.clearFinished() }) { Text("Clear finished", color = Xb.GreenBright) }
        }
        if (items.isEmpty()) {
            EmptyState("Nothing downloading. Pick a game from your library to get started.", Icons.Filled.Download)
            return
        }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (active.isNotEmpty()) item { Text("Active (${active.size})", color = Xb.TextDim, style = MaterialTheme.typography.labelLarge) }
            items(active, key = { it.workId }) { DownloadRow(it, onOpen = { nav.navigate(Routes.game(it.romId)) }, onCancel = { c.downloads.cancel(it.romId) }) }
            if (finished.isNotEmpty()) item { Text("Finished", Modifier.padding(top = 12.dp), color = Xb.TextDim, style = MaterialTheme.typography.labelLarge) }
            items(finished, key = { it.workId }) { DownloadRow(it, onOpen = { nav.navigate(Routes.game(it.romId)) }, onCancel = null) }
        }
    }
}

@Composable
private fun DownloadRow(d: DownloadItem, onOpen: () -> Unit, onCancel: (() -> Unit)?) {
    val def = Consoles.get(d.consoleId)
    val (icon, tint) = when (d.state) {
        DlState.RUNNING -> Icons.Filled.Download to Xb.GreenGlow
        DlState.QUEUED -> Icons.Filled.HourglassTop to Xb.TextDim
        DlState.DONE -> Icons.Filled.CheckCircle to Xb.GreenBright
        DlState.FAILED, DlState.CANCELLED -> Icons.Filled.ErrorOutline to Xb.Error
    }
    Row(Modifier.fillMaxWidth().glass(TileShape).clickable(onClick = onOpen).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).background(Xb.SurfaceHi, TileShape).padding(6.dp)) {
            if (def != null) ConsoleIcon(def, Modifier.fillMaxSize())
            Icon(icon, null, Modifier.size(16.dp).align(Alignment.BottomEnd).background(Xb.Surface, RoundedCornerShape(50)), tint = tint)
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(d.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val status = when (d.state) {
                DlState.RUNNING -> if (d.total > 0) "${d.phase} · ${formatBytes(d.done)} / ${formatBytes(d.total)}" else d.phase
                DlState.QUEUED -> "Waiting · ${def?.shortName ?: ""}"
                DlState.DONE -> "Done · ${def?.shortName ?: ""}"
                DlState.FAILED -> d.error ?: "Failed"
                DlState.CANCELLED -> "Cancelled"
            }
            Text(status, style = MaterialTheme.typography.bodySmall, color = if (d.state == DlState.FAILED) Xb.Error else Xb.TextDim, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (d.state == DlState.RUNNING) {
                Spacer(Modifier.height(6.dp))
                d.fraction?.let { f -> LinearProgressIndicator(progress = { f }, Modifier.fillMaxWidth(), color = Xb.GreenGlow, trackColor = Xb.SurfaceTop) }
                    ?: LinearProgressIndicator(Modifier.fillMaxWidth(), color = Xb.GreenGlow, trackColor = Xb.SurfaceTop)
            }
        }
        if (onCancel != null) IconButton(onCancel) { Icon(Icons.Filled.Close, "Cancel", tint = Xb.TextDim) }
    }
}
