package com.romdownloader.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Where new versions are published: the latest GitHub release with an .apk asset. */
object UpdateSource {
    const val OWNER = "GetHorizontal63"
    const val REPO = "romm_to_esde_file_manager"
    const val LATEST_API = "https://api.github.com/repos/$OWNER/$REPO/releases/latest"
    const val RELEASES_PAGE = "https://github.com/$OWNER/$REPO/releases"
}

data class UpdateInfo(
    val version: String,
    val notes: String,
    val apkUrl: String,
    val sizeBytes: Long,
    val pageUrl: String,
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val current: String) : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(val info: UpdateInfo, val fraction: Float?) : UpdateState
    data class Ready(val info: UpdateInfo, val file: File) : UpdateState
    data class Failed(val message: String, val info: UpdateInfo? = null) : UpdateState
}

/** Checks GitHub for a newer release, downloads its APK and hands it to the system installer. */
class Updater(private val app: Context, private val scope: CoroutineScope) {
    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    val currentVersion: String =
        runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull() ?: "0"

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state = _state.asStateFlow()

    /** True while the "update available" prompt should be shown (automatic checks and manual ones). */
    private val _prompt = MutableStateFlow(false)
    val prompt = _prompt.asStateFlow()

    private var job: Job? = null

    /**
     * Looks for a newer release. Automatic checks stay quiet on failure and respect [skipped];
     * manual checks always report back and ignore it.
     */
    fun check(manual: Boolean, skipped: String? = null) {
        if (job?.isActive == true) return
        job = scope.launch {
            _state.value = UpdateState.Checking
            _state.value = try {
                val info = fetchLatest()
                when {
                    info == null || !isNewer(info.version, currentVersion) -> UpdateState.UpToDate(currentVersion)
                    !manual && info.version == skipped -> UpdateState.Idle
                    else -> { _prompt.value = true; UpdateState.Available(info) }
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (manual) UpdateState.Failed(e.message ?: "Couldn't reach GitHub") else UpdateState.Idle
            }
        }
    }

    fun dismiss() { _prompt.value = false }

    fun reopen() { if (_state.value is UpdateState.Available || _state.value is UpdateState.Ready) _prompt.value = true }

    fun download(info: UpdateInfo) {
        if (job?.isActive == true) return
        _prompt.value = true
        job = scope.launch {
            _state.value = UpdateState.Downloading(info, null)
            _state.value = try {
                UpdateState.Ready(info, fetchApk(info))
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                UpdateState.Failed(e.message ?: "Download failed", info)
            }
        }
    }

    /** Android asks once per app for permission to install other apps. */
    fun canInstall(): Boolean = app.packageManager.canRequestPackageInstalls()

    fun installPermissionIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun install(ctx: Context, file: File) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.updates", file)
        @Suppress("DEPRECATION")
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(intent)
    }

    // ------------------------------------------------------------------ internals

    private suspend fun fetchLatest(): UpdateInfo? = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(UpdateSource.LATEST_API)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "RommDownloader-Updater")
            .build()
        http.newCall(req).execute().use { r ->
            if (r.code == 404) return@withContext null // no releases published yet
            if (!r.isSuccessful) throw IOException("GitHub returned ${r.code}")
            val o = json.parseToJsonElement(r.body?.string().orEmpty()) as? JsonObject ?: return@withContext null
            val tag = o["tag_name"]?.jsonPrimitive?.content ?: return@withContext null
            val apk = (o["assets"] as? kotlinx.serialization.json.JsonArray).orEmpty()
                .mapNotNull { it as? JsonObject }
                .firstOrNull { it["name"]?.jsonPrimitive?.content?.endsWith(".apk", true) == true }
                ?: return@withContext null
            UpdateInfo(
                version = tag.removePrefix("v").removePrefix("V"),
                notes = o["body"]?.jsonPrimitive?.content.orEmpty().trim(),
                apkUrl = apk["browser_download_url"]?.jsonPrimitive?.content ?: return@withContext null,
                sizeBytes = apk["size"]?.jsonPrimitive?.longOrNull ?: 0L,
                pageUrl = o["html_url"]?.jsonPrimitive?.content ?: UpdateSource.RELEASES_PAGE,
            )
        }
    }

    private suspend fun fetchApk(info: UpdateInfo): File = withContext(Dispatchers.IO) {
        val dir = File(app.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() } // keep only the newest download
        val out = File(dir, "RommDownloader-${info.version}.apk")
        val part = File(dir, out.name + ".part")
        val req = Request.Builder().url(info.apkUrl).header("User-Agent", "RommDownloader-Updater").build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw IOException("Download failed (${r.code})")
            val body = r.body ?: throw IOException("Empty download")
            val total = body.contentLength().takeIf { it > 0 } ?: info.sizeBytes
            var done = 0L
            var last = 0L
            part.outputStream().use { os ->
                body.byteStream().use { input ->
                    val buf = ByteArray(128 * 1024)
                    while (isActive) {
                        val n = input.read(buf)
                        if (n < 0) break
                        os.write(buf, 0, n)
                        done += n
                        val now = System.currentTimeMillis()
                        if (now - last > 200) {
                            last = now
                            _state.value = UpdateState.Downloading(info, if (total > 0) done.toFloat() / total else null)
                        }
                    }
                }
            }
        }
        if (!part.renameTo(out)) throw IOException("Couldn't save the update")
        out
    }

    companion object {
        /** Compares dotted versions numerically: 1.10.0 > 1.9.2, and 1.2 == 1.2.0. */
        fun isNewer(candidate: String, current: String): Boolean {
            fun parts(v: String) = v.substringBefore('-').split('.').map { p -> p.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
            val a = parts(candidate); val b = parts(current)
            for (i in 0 until maxOf(a.size, b.size)) {
                val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
                if (x != y) return x > y
            }
            return false
        }
    }
}
