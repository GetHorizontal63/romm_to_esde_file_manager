package com.romdownloader.app.download

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.romdownloader.app.MainActivity
import com.romdownloader.app.RommApp
import com.romdownloader.app.data.Consoles
import com.romdownloader.app.data.RommException
import com.romdownloader.app.data.formatBytes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.runBlocking

/** Downloads one ROM into its console folder, then optionally extracts it. */
class DownloadWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    companion object {
        /** Two transfers at a time keeps NAS throughput high without thrashing SD cards. */
        private val slots = Semaphore(2)
    }

    private val container = (ctx.applicationContext as RommApp).container
    private val romId = inputData.getInt(DownloadQueue.K_ROM, 0)
    private val consoleId = inputData.getString(DownloadQueue.K_CONSOLE) ?: ""
    private val title = inputData.getString(DownloadQueue.K_TITLE) ?: "ROM"
    private val notifId = 1000 + romId
    private var lastReport = 0L

    override suspend fun getForegroundInfo(): ForegroundInfo = foreground("Preparing…", 0, 0)

    override suspend fun doWork(): Result = slots.withPermit {
        try {
            runCatching { setForeground(foreground("Starting…", 0, 0)) }
            withContext(Dispatchers.IO) { run() }
            container.downloads.diskChanged()
            notifyDone("Downloaded", "$title is ready")
            Result.success(workDataOf(DownloadQueue.K_PHASE to "Done"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: InterruptedException) {
            Result.failure(workDataOf(DownloadQueue.K_ERROR to "Cancelled"))
        } catch (e: Exception) {
            notifyDone("Download failed", "$title: ${e.message}")
            // Report as success-with-error so WorkManager doesn't retry a permanently broken item.
            Result.success(workDataOf(DownloadQueue.K_ERROR to (e.message ?: e.javaClass.simpleName)))
        }
    }

    private suspend fun run() {
        val ctx = applicationContext
        val def = Consoles.get(consoleId) ?: error("Unknown console $consoleId")
        val settings = container.settings.value
        val cfg = settings.config(def.id)
        val dir = Storage.consoleDir(ctx, settings, def, create = true)
            ?: error("No folder set for ${def.shortName}. Pick a ROMs folder in Settings.")
        val api = container.api()
        val rom = api.rom(romId)

        val total = rom.sizeBytes.takeIf { it > 0 } ?: rom.files.sumOf { it.size }
        report("Downloading", 0, total)
        var fileName = if (rom.multiFile) "${rom.fsName}.zip" else rom.fsName
        try {
            fetch(dir, fileName, 0, total) { api.openContent(rom) }
        } catch (e: RommException) {
            // RomM's ROM route 404s when its "file on disk" flag is stale (e.g. "ROM 12 has no file to
            // download") even though the files exist. Fall back to fetching each file by its id.
            if (e.code != 404 || rom.files.isEmpty()) throw e
            if (rom.files.size == 1) {
                val f = rom.files.single()
                fileName = f.name
                fetch(dir, fileName, 0, total) { api.openFileContent(f) }
            } else {
                val root = Storage.ensureDir(ctx, dir, rom.fsName)
                var done = 0L
                val archives = mutableListOf<Pair<androidx.documentfile.provider.DocumentFile, String>>()
                for (f in rom.files) {
                    val segs = f.relPath.split('/').filter { it.isNotBlank() && it != "." && it != ".." }
                    val sub = segs.dropLast(1).fold(root) { d, seg -> Storage.ensureDir(ctx, d, seg) }
                    val name = segs.lastOrNull() ?: f.name
                    done += fetch(sub, name, done, total) { api.openFileContent(f) }
                    if (Storage.isArchive(name)) archives += sub to name
                }
                // The game came as a folder of files; any of them that are archives get extracted in place.
                if (cfg.effectiveUnzip(def)) {
                    for ((sub, name) in archives) {
                        val file = Storage.findChild(ctx, sub, name) ?: continue
                        report("Extracting", 0, 0)
                        Storage.extract(ctx, file, sub, { d, t -> report("Extracting", d, t) }, { isStopped })
                        if (cfg.deleteArchiveAfterExtract) file.delete()
                    }
                }
                container.downloads.installed.put(rom.id, InstalledEntry(def.id, dir.uri.toString(), listOf(rom.fsName)))
                return
            }
        }
        val archive = Storage.findChild(ctx, dir, fileName) ?: error("Downloaded file $fileName went missing")

        var names = listOf(fileName)
        if (cfg.effectiveUnzip(def) && Storage.isArchive(fileName)) {
            report("Extracting", 0, 0)
            // Games made of several files always get their own folder; single files follow the setting.
            val gameFolder = when {
                rom.multiFile -> rom.fsName
                cfg.extractIntoGameFolder || Storage.unpacksToMultipleFiles(ctx, archive) -> rom.fsNameNoExt.ifBlank { rom.fsName }
                else -> null
            }
            val target = if (gameFolder != null) Storage.ensureDir(ctx, dir, gameFolder) else dir
            val extracted = Storage.extract(ctx, archive, target, { d, t -> report("Extracting", d, t) }, { isStopped })
            names = if (gameFolder != null) listOf(gameFolder) else extracted
            if (cfg.deleteArchiveAfterExtract) archive.delete() else names = names + fileName
        }
        container.downloads.installed.put(rom.id, InstalledEntry(def.id, dir.uri.toString(), names.distinct()))
    }

    /** Streams [open]'s body to [dir]/[name] via a .part file. Returns bytes written. */
    private fun fetch(dir: androidx.documentfile.provider.DocumentFile, name: String, offset: Long, total: Long, open: () -> okhttp3.Response): Long {
        val ctx = applicationContext
        val partName = "$name.part"
        val part = Storage.createFile(ctx, dir, partName)
        var done = 0L
        try {
            open().use { resp ->
                val body = resp.body ?: error("Empty response")
                val t = if (total > 0) total else body.contentLength()
                Storage.open(ctx, part).use { out ->
                    body.byteStream().use { input ->
                        Storage.copy(input, out, { isStopped }) { n -> done += n; report("Downloading", offset + done, t) }
                    }
                }
            }
        } catch (t: Throwable) {
            part.delete()
            throw t
        }
        Storage.findChild(ctx, dir, name)?.delete()
        if (!part.renameTo(name)) error("Couldn't rename $partName")
        return done
    }

    private fun report(phase: String, done: Long, total: Long) {
        val now = System.currentTimeMillis()
        if (now - lastReport < 500 && done < total) return
        lastReport = now
        runBlocking {
            setProgress(workDataOf(DownloadQueue.K_PHASE to phase, DownloadQueue.K_DONE to done, DownloadQueue.K_TOTAL to total))
            runCatching { setForeground(foreground(phase, done, total)) }
        }
    }

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        applicationContext, 0,
        Intent(applicationContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE,
    )

    private fun foreground(phase: String, done: Long, total: Long): ForegroundInfo {
        val pct = if (total > 0) ((done * 100) / total).toInt() else 0
        val n = NotificationCompat.Builder(applicationContext, DownloadQueue.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(if (total > 0) "$phase · ${formatBytes(done)} / ${formatBytes(total)}" else phase)
            .setProgress(100, pct, total <= 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openApp())
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancel",
                WorkManager.getInstance(applicationContext).createCancelPendingIntent(id))
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            ForegroundInfo(notifId, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else ForegroundInfo(notifId, n)
    }

    private fun notifyDone(head: String, text: String) {
        val nm = applicationContext.getSystemService(android.app.NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 33 && !nm.areNotificationsEnabled()) return
        nm.notify(
            notifId + 500_000,
            NotificationCompat.Builder(applicationContext, DownloadQueue.CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(head).setContentText(text)
                .setContentIntent(openApp()).setAutoCancel(true).build()
        )
    }
}
