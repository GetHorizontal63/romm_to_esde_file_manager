package com.romdownloader.app.download

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.romdownloader.app.AppContainer
import com.romdownloader.app.data.Rom
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

enum class DlState { QUEUED, RUNNING, DONE, FAILED, CANCELLED }

data class DownloadItem(
    val workId: java.util.UUID,
    val romId: Int,
    val title: String,
    val consoleId: String,
    val state: DlState,
    val phase: String,
    val done: Long,
    val total: Long,
    val error: String?,
) {
    val fraction: Float? get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else null
}

class DownloadQueue(private val ctx: Context, private val container: AppContainer) {
    companion object {
        const val CHANNEL_ID = "downloads"
        const val TAG = "romdl"
        const val K_ROM = "rom_id"
        const val K_CONSOLE = "console_id"
        const val K_TITLE = "title"
        const val K_PHASE = "phase"
        const val K_DONE = "done"
        const val K_TOTAL = "total"
        const val K_ERROR = "error"
        private const val T_ROM = "rid:"
        private const val T_TITLE = "ttl:"
        private const val T_CONSOLE = "con:"
        fun uniqueName(romId: Int) = "dl-$romId"
    }

    private val wm get() = WorkManager.getInstance(ctx)
    val installed = InstalledStore(ctx)

    /** Bumped whenever on-disk content changes, so screens re-scan folders. */
    private val _diskVersion = MutableStateFlow(0)
    val diskVersion = _diskVersion.asStateFlow()
    fun diskChanged() { _diskVersion.value++ }

    fun enqueue(rom: Rom, consoleId: String) {
        val req = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(workDataOf(K_ROM to rom.id, K_CONSOLE to consoleId, K_TITLE to rom.name))
            // No network constraint on purpose: WorkManager's CONNECTED needs an internet-validated
            // network, which LAN-only Wi-Fi (a common RomM setup) never gets, so work would never start.
            .addTag(TAG).addTag(T_ROM + rom.id).addTag(T_TITLE + rom.name).addTag(T_CONSOLE + consoleId)
            .build()
        wm.enqueueUniqueWork(uniqueName(rom.id), ExistingWorkPolicy.REPLACE, req)
    }

    fun cancel(romId: Int) = wm.cancelUniqueWork(uniqueName(romId))
    fun clearFinished() = wm.pruneWork()

    val items: Flow<List<DownloadItem>> = wm.getWorkInfosByTagFlow(TAG).map { list ->
        list.map(::toItem).sortedWith(compareBy<DownloadItem> { it.state.ordinal.let { o -> if (o <= 1) 0 else 1 } }.thenBy { it.title })
    }

    private fun toItem(w: WorkInfo): DownloadItem {
        fun tag(p: String) = w.tags.firstOrNull { it.startsWith(p) }?.removePrefix(p)
        val state = when (w.state) {
            WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> DlState.QUEUED
            WorkInfo.State.RUNNING -> DlState.RUNNING
            WorkInfo.State.SUCCEEDED -> if (w.outputData.getString(K_ERROR) != null) DlState.FAILED else DlState.DONE
            WorkInfo.State.FAILED -> DlState.FAILED
            WorkInfo.State.CANCELLED -> DlState.CANCELLED
        }
        val data = if (state == DlState.RUNNING) w.progress else w.outputData
        return DownloadItem(
            workId = w.id,
            romId = tag(T_ROM)?.toIntOrNull() ?: 0,
            title = tag(T_TITLE) ?: "ROM",
            consoleId = tag(T_CONSOLE) ?: "",
            state = state,
            phase = data.getString(K_PHASE) ?: if (state == DlState.QUEUED) "Waiting" else "",
            done = data.getLong(K_DONE, 0),
            total = data.getLong(K_TOTAL, 0),
            error = w.outputData.getString(K_ERROR),
        )
    }

    /** Deletes the files this app wrote for a ROM. */
    fun deleteLocal(romId: Int): Boolean {
        val e = installed.get(romId) ?: return false
        // fromTreeUri resolves child-document URIs inside a granted tree, not just the tree root.
        val folder = DocumentFile.fromTreeUri(ctx, Uri.parse(e.dirUri)) ?: return false
        var ok = true
        for (n in e.names) {
            val f = Storage.findChild(ctx, folder, n)
            if (f != null && !f.delete()) ok = false
        }
        if (ok) installed.remove(romId)
        diskChanged()
        return ok
    }
}
