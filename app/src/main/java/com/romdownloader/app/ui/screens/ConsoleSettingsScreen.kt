package com.romdownloader.app.ui.screens

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.romdownloader.app.data.ConsoleConfig
import com.romdownloader.app.data.Consoles
import com.romdownloader.app.download.Storage
import com.romdownloader.app.ui.LocalContainer
import com.romdownloader.app.ui.components.EmptyState
import com.romdownloader.app.ui.components.XbSecondaryButton
import com.romdownloader.app.ui.theme.Xb
import kotlinx.coroutines.launch

@Composable
fun ConsoleSettingsScreen(nav: NavHostController, consoleId: String) {
    val c = LocalContainer.current
    val ctx = LocalContext.current
    val def = Consoles.get(consoleId) ?: return EmptyState("Unknown console")
    val scope = rememberCoroutineScope()
    val settings by c.settings.collectAsState()
    val platforms by c.platforms.collectAsState()
    val cfg = settings.config(def.id)
    fun save(n: ConsoleConfig) = scope.launch { c.settingsRepo.updateConsole(n); c.downloads.diskChanged() }
    val pickFolder = rememberFolderPicker { uri -> save(cfg.copy(customTreeUri = uri.toString())) }
    var folderText by remember(cfg.folderName) { mutableStateOf(cfg.folderName ?: def.esdeFolder) }
    var platMenu by remember { mutableStateOf(false) }
    val matched = c.platformFor(def, platforms)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Xb.Green.copy(alpha = 0.16f), Color.Transparent)))) {
            Column(Modifier.statusBarsPadding().padding(bottom = 12.dp)) {
                IconButton({ nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                Text(def.fullName, Modifier.padding(horizontal = 16.dp), style = if (def.fullName.length > 20) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Text("Console settings", Modifier.padding(horizontal = 16.dp), color = Xb.TextDim)
            }
        }

        ToggleRow("Show this console", "Hide it from Home and Library", cfg.enabled) { save(cfg.copy(enabled = it)) }

        SettingsHeader("Download folder")
        Card {
            Text("Current: ${Storage.describe(ctx, settings, def)}", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(12.dp))
            if (cfg.customTreeUri == null) {
                Text("Sub-folder inside your ROMs folder", color = Xb.TextDim, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    folderText, { folderText = it.replace("/", "").replace("\\", "") }, Modifier.fillMaxWidth(), singleLine = true,
                    colors = xbFieldColors(), shape = RoundedCornerShape(12.dp),
                    supportingText = { Text("ES-DE default: ${def.esdeFolder}") },
                    trailingIcon = {
                        if (folderText != (cfg.folderName ?: def.esdeFolder))
                            TextButton({ save(cfg.copy(folderName = folderText.trim().takeIf { it.isNotEmpty() && it != def.esdeFolder })) }) { Text("Save", color = Xb.GreenBright) }
                    },
                )
                Spacer(Modifier.height(8.dp))
                XbSecondaryButton("Use a different folder", pickFolder, icon = Icons.Filled.FolderOpen)
            } else {
                Text("This console uses its own folder: ${Storage.treeLabel(Uri.parse(cfg.customTreeUri))}", color = Xb.TextDim, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                Row {
                    XbSecondaryButton("Change", pickFolder, icon = Icons.Filled.FolderOpen)
                    TextButton({ save(cfg.copy(customTreeUri = null)) }, Modifier.padding(start = 8.dp)) { Text("Use ROMs folder", color = Xb.GreenBright) }
                }
            }
        }

        SettingsHeader("Archives")
        ToggleRow(
            "Unzip after download",
            "Extract .zip and .7z files. ${if (def.defaultUnzip) "On" else "Off"} by default for ${def.shortName}.",
            cfg.effectiveUnzip(def),
        ) { save(cfg.copy(unzip = if (it == def.defaultUnzip) null else it)) }
        if (cfg.effectiveUnzip(def)) {
            ToggleRow("Delete archive after extracting", "Saves space; turn off to keep the original .zip", cfg.deleteArchiveAfterExtract) {
                save(cfg.copy(deleteArchiveAfterExtract = it))
            }
            ToggleRow("Extract into a folder per game", "Puts single-file games in ${def.esdeFolder}/<game name>/ too. Games with several files always get their own folder.", cfg.extractIntoGameFolder) {
                save(cfg.copy(extractIntoGameFolder = it))
            }
        }

        SettingsHeader("RomM platform")
        Card {
            Text("Matched to: ${matched?.let { "${it.name} (${it.slug}, ${it.romCount} games)" } ?: "nothing"}", style = MaterialTheme.typography.titleSmall)
            Text(if (cfg.platformIdOverride == null) "Matched automatically by slug" else "Chosen manually", color = Xb.TextDim, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
            Box {
                XbSecondaryButton("Choose platform", { platMenu = true }, icon = Icons.Filled.ArrowDropDown)
                DropdownMenu(platMenu, { platMenu = false }) {
                    DropdownMenuItem({ Text("Automatic") }, { platMenu = false; save(cfg.copy(platformIdOverride = null)) })
                    HorizontalDivider()
                    platforms.sortedBy { it.name }.forEach { p ->
                        DropdownMenuItem({ Text("${p.name} · ${p.romCount}") }, { platMenu = false; save(cfg.copy(platformIdOverride = p.id)) })
                    }
                }
            }
        }
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
internal fun ToggleRow(title: String, sub: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(sub, color = Xb.TextDim, style = MaterialTheme.typography.bodySmall)
        }
        Switch(value, onChange, colors = SwitchDefaults.colors(checkedTrackColor = Xb.Green, checkedThumbColor = Color.White))
    }
}
