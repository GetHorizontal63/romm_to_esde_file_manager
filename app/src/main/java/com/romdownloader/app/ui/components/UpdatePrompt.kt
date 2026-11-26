package com.romdownloader.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.romdownloader.app.data.formatBytes
import com.romdownloader.app.ui.LocalContainer
import com.romdownloader.app.ui.theme.Xb
import com.romdownloader.app.update.UpdateState
import kotlinx.coroutines.launch

/** "Update available" prompt: download the new APK in the app, then hand it to Android's installer. */
@Composable
fun UpdatePrompt() {
    val c = LocalContainer.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val updater = c.updater
    val visible by updater.prompt.collectAsState()
    val state by updater.state.collectAsState()
    if (!visible) return

    when (val s = state) {
        is UpdateState.Available -> AlertDialog(
            onDismissRequest = updater::dismiss,
            title = { Text("Update available") },
            text = {
                Column {
                    Text("Version ${s.info.version} is out. You have ${updater.currentVersion}." +
                        if (s.info.sizeBytes > 0) " Download size ${formatBytes(s.info.sizeBytes)}." else "",
                        color = Xb.TextDim)
                    if (s.info.notes.isNotBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Text("What's new", style = MaterialTheme.typography.titleSmall)
                        Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                            Text(s.info.notes, style = MaterialTheme.typography.bodySmall, color = Xb.TextDim)
                        }
                    }
                }
            },
            confirmButton = { XbButton("Update", { updater.download(s.info) }) },
            dismissButton = {
                Column {
                    TextButton(updater::dismiss) { Text("Later", color = Xb.Text) }
                    TextButton({
                        scope.launch { c.settingsRepo.skipUpdate(s.info.version) }
                        updater.dismiss()
                    }) { Text("Skip this version", color = Xb.TextFaint) }
                }
            },
        )

        is UpdateState.Downloading -> AlertDialog(
            onDismissRequest = updater::dismiss,
            title = { Text("Downloading ${s.info.version}") },
            text = {
                Column(Modifier.fillMaxWidth()) {
                    val f = s.fraction
                    if (f != null) LinearProgressIndicator(progress = { f }, Modifier.fillMaxWidth(), color = Xb.GreenGlow, trackColor = Color.White.copy(alpha = 0.15f))
                    else LinearProgressIndicator(Modifier.fillMaxWidth(), color = Xb.GreenGlow, trackColor = Color.White.copy(alpha = 0.15f))
                    Spacer(Modifier.height(8.dp))
                    Text(f?.let { "${(it * 100).toInt()}%" } ?: "Starting…", color = Xb.TextDim, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(updater::dismiss) { Text("Hide", color = Xb.Text) } },
        )

        is UpdateState.Ready -> {
            // Re-read the permission when the user comes back from Android's "install unknown apps" screen.
            var resumes by remember { mutableIntStateOf(0) }
            LifecycleResumeEffect(Unit) { resumes++; onPauseOrDispose { } }
            val allowed = remember(resumes) { updater.canInstall() }
            AlertDialog(
                onDismissRequest = updater::dismiss,
                title = { Text("Ready to install") },
                text = {
                    Text(
                        if (allowed) "Version ${s.info.version} has downloaded. Android will ask you to confirm the update; your settings and downloads are kept."
                        else "Android needs your OK for this app to install updates. Turn on \"Allow from this source\", come back, then tap Install.",
                        color = Xb.TextDim,
                    )
                },
                confirmButton = {
                    XbButton(if (allowed) "Install" else "Allow installs", {
                        if (updater.canInstall()) updater.install(ctx, s.file) else ctx.startActivity(updater.installPermissionIntent())
                    })
                },
                dismissButton = { TextButton(updater::dismiss) { Text("Later", color = Xb.Text) } },
            )
        }

        is UpdateState.Failed -> AlertDialog(
            onDismissRequest = updater::dismiss,
            title = { Text("Update failed") },
            text = { Text(s.message, color = Xb.TextDim) },
            confirmButton = {
                val info = s.info
                if (info != null) XbButton("Retry", { updater.download(info) })
                else TextButton(updater::dismiss) { Text("Close", color = Xb.Text) }
            },
            dismissButton = { if (s.info != null) TextButton(updater::dismiss) { Text("Close", color = Xb.Text) } },
        )

        else -> Unit
    }
}
