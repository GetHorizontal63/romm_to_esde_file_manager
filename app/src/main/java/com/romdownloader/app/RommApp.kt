package com.romdownloader.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.SvgDecoder
import coil.disk.DiskCache
import com.romdownloader.app.data.AppSettings
import com.romdownloader.app.data.ConsoleDef
import com.romdownloader.app.data.Consoles
import com.romdownloader.app.data.DeviceIndex
import com.romdownloader.app.data.GameKeys
import com.romdownloader.app.data.Ownership
import com.romdownloader.app.data.Rom
import com.romdownloader.app.data.RommApi
import com.romdownloader.app.data.RommPlatform
import com.romdownloader.app.data.RommUser
import com.romdownloader.app.data.ServerConfig
import com.romdownloader.app.data.SettingsRepository
import com.romdownloader.app.download.DownloadQueue
import com.romdownloader.app.download.Storage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

class RommApp : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(DownloadQueue.CHANNEL_ID, "Downloads", NotificationManager.IMPORTANCE_LOW)
        )
    }

    // Cover art is served by RomM and may need auth, so Coil shares the API's OkHttp client.
    // RomM's platform icons are SVG (with .ico fallbacks), hence the SVG decoder.
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .okHttpClient { container.imageClient() }
        .components { add(SvgDecoder.Factory()) }
        .diskCache { DiskCache.Builder().directory(cacheDir.resolve("covers")).maxSizeBytes(256L * 1024 * 1024).build() }
        .crossfade(true)
        .build()
}

class AppContainer(val app: Application) {
    val scope = CoroutineScope(SupervisorJob())
    val settingsRepo = SettingsRepository(app)
    val settings: StateFlow<AppSettings> =
        settingsRepo.settings.stateIn(scope, SharingStarted.Eagerly, runBlocking { settingsRepo.current() })

    private var cachedApi: RommApi? = null

    /** API client for the current settings; rebuilt whenever connection details change. */
    @Synchronized
    fun api(): RommApi {
        val cfg = ServerConfig.from(settings.value)
        cachedApi?.let { if (it.config == cfg) return it }
        return RommApi(cfg).also { cachedApi = it }
    }

    fun imageClient(): OkHttpClient = if (settings.value.serverUrl.isBlank()) OkHttpClient() else api().client

    private val _user = MutableStateFlow<RommUser?>(null)
    val user = _user.asStateFlow()

    private val _platforms = MutableStateFlow<List<RommPlatform>>(emptyList())
    val platforms = _platforms.asStateFlow()

    val downloads = DownloadQueue(app, this)

    val updater = com.romdownloader.app.update.Updater(app, scope)

    private val _deviceIndex = MutableStateFlow(DeviceIndex())
    /** What's on the device across all console folders; rescanned after downloads, deletes and folder changes. */
    val deviceIndex = _deviceIndex.asStateFlow()

    init {
        scope.launch {
            combine(
                downloads.diskVersion,
                settings.map { it.rootTreeUri to it.consoleConfigs }.distinctUntilChanged(),
            ) { v, _ -> v }.collectLatest {
                _deviceIndex.value = withContext(Dispatchers.IO) { runCatching { Storage.buildIndex(app, settings.value) }.getOrDefault(DeviceIndex()) }
            }
        }
    }

    suspend fun refreshSession() {
        val api = api()
        _user.value = api.me()
        _platforms.value = api.platforms()
    }

    private val _refreshing = MutableStateFlow(false)
    /** True while a manual library refresh is running. */
    val refreshing = _refreshing.asStateFlow()

    private val _libraryVersion = MutableStateFlow(0)
    /** Bumped by every manual refresh; screens key their game-list loads on it so they re-fetch. */
    val libraryVersion = _libraryVersion.asStateFlow()

    /**
     * Manual refresh: reloads the user and platform list (game counts) from RomM, rescans the
     * device folders, and tells open screens to re-fetch their games. Returns the error, if any.
     */
    suspend fun refreshLibrary(): Throwable? {
        if (_refreshing.value) return null
        _refreshing.value = true
        return try {
            refreshSession()
            null
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            e
        } finally {
            downloads.diskChanged()
            _libraryVersion.value++
            _refreshing.value = false
        }
    }

    fun setUser(u: RommUser) { _user.value = u }

    /** Resolves which RomM platform backs a console: explicit override first, then slug match. */
    fun platformFor(def: ConsoleDef, all: List<RommPlatform> = platforms.value): RommPlatform? {
        settings.value.config(def.id).platformIdOverride?.let { id -> all.firstOrNull { it.id == id }?.let { return it } }
        for (slug in def.rommSlugs) {
            all.firstOrNull { it.slug.equals(slug, true) }?.let { return it }
            all.firstOrNull { it.fsSlug.equals(slug, true) }?.let { return it }
        }
        // ES-DE folder names are commonly used as RomM fs_slugs too.
        return all.firstOrNull { it.fsSlug.equals(def.esdeFolder, true) }
    }

    fun consoleForPlatform(platformId: Int): ConsoleDef? =
        Consoles.all.firstOrNull { platformFor(it)?.id == platformId }

    /**
     * Candidate URLs for RomM's own platform icon, in the order RomM's web UI tries them:
     * fs_slug.svg, fs_slug.ico, slug.svg, slug.ico, then default.ico.
     */
    fun platformIconUrls(def: ConsoleDef): List<String> {
        val base = settings.value.serverUrl.takeIf { it.isNotBlank() }?.let { ServerConfig.normalizeUrl(it) } ?: return emptyList()
        val p = platformFor(def)
        val extra = if (def.id == "steam") listOf("win") else emptyList()
        val slugs = (listOfNotNull(p?.fsSlug, p?.slug) + def.rommSlugs + extra).map { it.lowercase() }.filter { it.isNotBlank() }.distinct()
        return slugs.flatMap { listOf("$base/assets/platforms/$it.svg", "$base/assets/platforms/$it.ico") } + "$base/assets/platforms/default.ico"
    }

    /** Whether a game (any of its versions) is on this console, and which other consoles have the same title. */
    fun ownership(versions: List<Rom>, consoleId: String?, index: DeviceIndex = deviceIndex.value): Ownership {
        if (versions.isEmpty()) return Ownership.NONE
        val names = index.namesIn(consoleId)
        val exact = downloads.installed.isInstalled(versions.first(), names)
        val anyVersion = exact || versions.drop(1).any { downloads.installed.isInstalled(it, names) }
        val consoles = versions.flatMap { GameKeys.keysFor(it) }.toSet().flatMap { index.keyConsoles[it].orEmpty() }.toSet()
        val elsewhere = Consoles.all.map { it.id }.filter { it in consoles && it != consoleId }
        return Ownership(exact, anyVersion || (consoleId != null && consoleId in consoles), elsewhere)
    }

    /** Whether a ROM should be listed: unidentified games are hidden unless the user opts in. */
    fun shown(r: Rom): Boolean = r.identified || settings.value.showUnidentified

    fun clearSession() {
        _user.value = null
        _platforms.value = emptyList()
    }
}
