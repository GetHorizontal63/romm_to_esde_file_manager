package com.romdownloader.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.romdownloader.app.data.Consoles
import com.romdownloader.app.download.Storage
import com.romdownloader.app.ui.LocalContainer
import com.romdownloader.app.ui.components.ConsoleIcon
import com.romdownloader.app.ui.components.XbButton
import com.romdownloader.app.ui.components.XbSecondaryButton
import com.romdownloader.app.ui.theme.Xb
import com.romdownloader.app.ui.theme.glass
import kotlinx.coroutines.launch

/** System folder picker that keeps read/write access across reboots. */
@Composable
fun rememberFolderPicker(onPicked: (Uri) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
            onPicked(uri)
        }
    }
    return { launcher.launch(null) }
}

@Composable
fun StorageSetupScreen(onDone: () -> Unit) {
    val c = LocalContainer.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by c.settings.collectAsState()
    val pick = rememberFolderPicker { uri -> scope.launch { c.settingsRepo.setRootTree(uri.toString()) } }
    val root = settings.rootTreeUri

    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(24.dp))
        Text("Where do your ROMs live?", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            "Pick your emulation ROMs folder (for example Internal/ROMs). Each console gets its own ES-DE style sub-folder, " +
                "so PSP games land in ROMs/psp. You can point any console at a different folder later in Profile → Consoles.",
            color = Xb.TextDim, style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(20.dp))
        Row(
            Modifier.fillMaxWidth().glass().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Folder, null, tint = if (root != null) Xb.GreenBright else Xb.TextFaint, modifier = Modifier.size(32.dp))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text("ROMs folder", style = MaterialTheme.typography.labelMedium, color = Xb.TextDim)
                Text(root?.let { Storage.treeLabel(Uri.parse(it)) } ?: "Not selected", style = MaterialTheme.typography.titleMedium)
            }
            XbSecondaryButton(if (root == null) "Choose" else "Change", pick, icon = Icons.Filled.FolderOpen)
        }

        if (root != null) {
            Text("Folder layout", Modifier.padding(top = 20.dp, bottom = 8.dp), style = MaterialTheme.typography.titleMedium)
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items(Consoles.all) { def ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        ConsoleIcon(def, Modifier.size(24.dp))
                        Text(def.shortName, Modifier.weight(1f).padding(start = 12.dp))
                        Text(Storage.describe(ctx, settings, def), color = Xb.TextDim, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        } else Spacer(Modifier.weight(1f))

        XbButton("Continue", onDone, Modifier.fillMaxWidth().padding(vertical = 16.dp), enabled = root != null)
    }
}
