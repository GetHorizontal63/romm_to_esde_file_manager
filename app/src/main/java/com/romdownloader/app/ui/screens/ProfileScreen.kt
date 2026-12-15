package com.romdownloader.app.ui.screens

import android.net.Uri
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.romdownloader.app.data.Consoles
import com.romdownloader.app.download.Storage
import com.romdownloader.app.ui.LocalContainer
import com.romdownloader.app.ui.components.ConsoleIcon
import androidx.compose.ui.draw.alpha
import com.romdownloader.app.ui.Routes
import com.romdownloader.app.ui.components.Avatar
import com.romdownloader.app.ui.components.TileShape
import com.romdownloader.app.ui.components.XbButton
import com.romdownloader.app.ui.components.XbSecondaryButton
import com.romdownloader.app.ui.theme.Xb
import com.romdownloader.app.ui.theme.glass
import kotlinx.coroutines.launch
import com.romdownloader.app.update.UpdateState

@Composable
fun ProfileScreen(nav: NavHostController, onSignOut: () -> Unit) {
    val c = LocalContainer.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val user by c.user.collectAsState()
    val settings by c.settings.collectAsState()
    var version by remember { mutableStateOf<String?>(null) }
    var raName by remember(user?.raUsername) { mutableStateOf(user?.raUsername ?: "") }
    var raMsg by remember { mutableStateOf<String?>(null) }
    var raBusy by remember { mutableStateOf(false) }
    val pickRoot = rememberFolderPicker { uri -> scope.launch { c.settingsRepo.setRootTree(uri.toString()); c.downloads.diskChanged() } }

    LaunchedEffect(Unit) { version = runCatching { c.api().heartbeat() }.getOrNull() }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Xb.Green.copy(alpha = 0.30f), Color.Transparent)))) {
                Column(Modifier.statusBarsPadding().padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(user?.username ?: "?", user?.avatarPath?.let { c.api().resolveAsset(it) }, 72.dp)
                        Column(Modifier.weight(1f).padding(start = 16.dp)) {
                            Text(user?.username ?: "Offline", style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            Text(listOfNotNull(user?.role?.replaceFirstChar { it.uppercase() }, version?.let { "RomM $it" }).joinToString(" · "),
                                color = Xb.TextDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            Text(settings.serverUrl, color = Xb.TextFaint, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Stat("${user?.totalEarned ?: 0}", "Achievements", Modifier.weight(1f))
                        Stat("${user?.masteredGames ?: 0}", "Mastered", Modifier.weight(1f))
                        Stat("${user?.raProgress?.size ?: 0}", "Games played", Modifier.weight(1f))
                    }
                }
            }
        }

        item { SettingsHeader("RetroAchievements") }
        item {
            Card {
                Text("RomM pulls your unlocks from RetroAchievements. Link your username, then sync to refresh progress.",
                    color = Xb.TextDim, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(raName, { raName = it }, Modifier.fillMaxWidth(), label = { Text("RetroAchievements username") },
                    singleLine = true, colors = xbFieldColors(), shape = RoundedCornerShape(12.dp))
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    XbButton("Save", {
                        val u = user ?: return@XbButton
                        raBusy = true
                        scope.launch {
                            runCatching { c.api().setRaUsername(u.id, raName.trim()); c.setUser(c.api().me()) }
                                .onSuccess { raMsg = "Saved" }.onFailure { raMsg = "Couldn't save: ${it.message}" }
                            raBusy = false
                        }
                    }, enabled = !raBusy && raName.trim() != (user?.raUsername ?: ""))
                    XbSecondaryButton(if (raBusy) "Syncing…" else "Sync achievements", {
                        val u = user ?: return@XbSecondaryButton
                        raBusy = true
                        scope.launch {
                            runCatching { c.api().refreshAchievements(u.id); c.setUser(c.api().me()) }
                                .onSuccess { raMsg = "Achievements synced" }.onFailure { raMsg = "Sync failed: ${it.message}" }
                            raBusy = false
                        }
                    }, icon = Icons.Filled.Refresh, enabled = !raBusy && user?.raUsername != null)
                }
                raMsg?.let { Text(it, Modifier.padding(top = 8.dp), color = if (it.startsWith("Couldn't") || it.startsWith("Sync failed")) Xb.Error else Xb.GreenBright, style = MaterialTheme.typography.bodySmall) }
            }
        }

        item { SettingsHeader("Storage") }
        item {
            Card(onClick = pickRoot) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Folder, null, tint = Xb.GreenBright)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text("ROMs folder", style = MaterialTheme.typography.titleSmall)
                        Text(settings.rootTreeUri?.let { Storage.treeLabel(Uri.parse(it)) } ?: "Not set – tap to choose", color = Xb.TextDim, style = MaterialTheme.typography.bodySmall)
                    }
                    Text("Change", color = Xb.GreenBright, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        item { SettingsHeader("Library") }
        item {
            ToggleRow(
                "Show unidentified games",
                "Games RomM couldn't match to IGDB, ScreenScraper or another metadata source are hidden by default.",
                settings.showUnidentified,
            ) { v -> scope.launch { c.settingsRepo.setShowUnidentified(v) } }
        }

        item { SettingsHeader("App updates") }
        item {
            val upd by c.updater.state.collectAsState()
            Card {
                Text("Version ${c.updater.currentVersion}", style = MaterialTheme.typography.titleSmall)
                Text(
                    when (val u = upd) {
                        is UpdateState.Checking -> "Checking GitHub…"
                        is UpdateState.UpToDate -> "You're on the latest version."
                        is UpdateState.Available -> "Version ${u.info.version} is available."
                        is UpdateState.Downloading -> "Downloading ${u.info.version}…"
                        is UpdateState.Ready -> "Version ${u.info.version} is ready to install."
                        is UpdateState.Failed -> "Update check failed: ${u.message}"
                        UpdateState.Idle -> "Updates come from the project's GitHub releases."
                    },
                    color = if (upd is UpdateState.Failed) Xb.Error else Xb.TextDim, style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(10.dp))
                val pending = upd is UpdateState.Available || upd is UpdateState.Ready
                XbSecondaryButton(
                    if (pending) "View update" else "Check for updates",
                    { if (pending) c.updater.reopen() else c.updater.check(manual = true) },
                    icon = Icons.Filled.Refresh, enabled = upd !is UpdateState.Checking && upd !is UpdateState.Downloading,
                )
            }
        }
        item {
            ToggleRow("Check for updates on launch", "Shows a prompt when a newer version is published.", settings.checkUpdates) { v ->
                scope.launch { c.settingsRepo.setCheckUpdates(v) }
            }
        }

        item { SettingsHeader("Consoles") }
        items(Consoles.all, key = { it.id }) { def ->
            val cfg = settings.config(def.id)
            val p = c.platformFor(def)
            Row(
                Modifier.fillMaxWidth().clickable { nav.navigate(Routes.consoleSettings(def.id)) }.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(32.dp).alpha(if (cfg.enabled) 1f else 0.35f)) { ConsoleIcon(def, Modifier.fillMaxSize()) }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(def.fullName, style = MaterialTheme.typography.titleSmall, color = if (cfg.enabled) Xb.Text else Xb.TextFaint)
                    Text(
                        listOf(
                            Storage.describe(ctx, settings, def),
                            if (cfg.effectiveUnzip(def)) "Unzip" else "Keep archives",
                            p?.let { "RomM: ${it.name}" } ?: "Not on server",
                        ).joinToString(" · "),
                        color = Xb.TextDim, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                    )
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Xb.TextFaint)
            }
        }

        item {
            XbSecondaryButton("Sign out", {
                scope.launch { c.settingsRepo.signOut(); c.clearSession(); onSignOut() }
            }, Modifier.fillMaxWidth().padding(16.dp), icon = Icons.AutoMirrored.Filled.Logout)
        }
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    Column(modifier.glass(TileShape).padding(14.dp)) {
        Text(value, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        Text(label, color = Xb.TextDim, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

@Composable
fun SettingsHeader(t: String) =
    Text(t, Modifier.padding(start = 16.dp, top = 22.dp, bottom = 8.dp), style = MaterialTheme.typography.titleMedium, color = Xb.GreenBright)

@Composable
fun Card(onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Column(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().glass(TileShape)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }.padding(16.dp)
    ) { content() }
}
