package com.romdownloader.app.ui

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.IconButton
import androidx.compose.ui.draw.clip
import com.romdownloader.app.ui.components.Avatar
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.ripple
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.romdownloader.app.AppContainer
import com.romdownloader.app.data.DeviceIndex
import com.romdownloader.app.data.RommException
import com.romdownloader.app.download.DlState
import com.romdownloader.app.download.DownloadItem
import com.romdownloader.app.ui.screens.ConnectScreen
import com.romdownloader.app.ui.screens.ConsoleScreen
import com.romdownloader.app.ui.screens.ConsoleSettingsScreen
import com.romdownloader.app.ui.screens.DownloadsScreen
import com.romdownloader.app.ui.screens.GameScreen
import com.romdownloader.app.ui.screens.HomeScreen
import com.romdownloader.app.ui.screens.LibraryScreen
import com.romdownloader.app.ui.screens.ProfileScreen
import com.romdownloader.app.ui.screens.SearchScreen
import com.romdownloader.app.ui.screens.StorageSetupScreen
import com.romdownloader.app.ui.theme.Xb
import com.romdownloader.app.ui.theme.glass
import com.romdownloader.app.ui.theme.GlassBackground

val LocalContainer = staticCompositionLocalOf<AppContainer> { error("no container") }

object Routes {
    const val CONNECT = "connect"
    const val STORAGE = "storage"
    const val HOME = "home"
    const val LIBRARY = "library"
    const val DOWNLOADS = "downloads"
    const val PROFILE = "profile"
    const val SEARCH = "search"
    fun console(id: String) = "console/$id"
    /** [versions] are other ROM ids for the same game on the same console; the user picks one on the game page. */
    fun game(id: Int, versions: List<Int> = emptyList()) =
        "game/$id" + if (versions.size > 1) "?v=" + versions.joinToString(",") else ""
    fun consoleSettings(id: String) = "console_settings/$id"
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.HOME, "Home", Icons.Filled.Home),
    Tab(Routes.LIBRARY, "Library", Icons.Filled.VideoLibrary),
    Tab(Routes.DOWNLOADS, "Downloads", Icons.Filled.Download),
    Tab(Routes.PROFILE, "Profile", Icons.Filled.Person),
)

/**
 * Landscape = console-dashboard layout (top tab bar, big horizontal tiles, two-pane game hub).
 * Driven by the live orientation: MainActivity handles rotation itself, so LocalConfiguration
 * updates and the whole UI recomposes into the other layout without restarting.
 */
@Composable
fun isWide(): Boolean = LocalConfiguration.current.let {
    it.orientation == Configuration.ORIENTATION_LANDSCAPE || (it.screenWidthDp > it.screenHeightDp && it.screenWidthDp >= 560)
}

@Composable
fun AppRoot(container: AppContainer) {
    CompositionLocalProvider(LocalContainer provides container) {
        val nav = rememberNavController()
        val settings by container.settings.collectAsState()
        val start = remember {
            when {
                !settings.hasServer -> Routes.CONNECT
                settings.rootTreeUri == null -> Routes.STORAGE
                else -> Routes.HOME
            }
        }
        var sessionError by remember { mutableStateOf<String?>(null) }

        LaunchedEffect(Unit) {
            if (settings.hasServer) runCatching { container.refreshSession() }.onFailure {
                if (it is RommException && it.code == 401) {
                    container.settingsRepo.signOut()
                    nav.navigate(Routes.CONNECT) { popUpTo(0) }
                } else sessionError = it.message ?: "Can't reach server"
            }
        }

        // Look for a newer app release once per launch (quietly; failures are ignored).
        LaunchedEffect(Unit) {
            if (settings.checkUpdates) container.updater.check(manual = false, skipped = settings.skippedUpdate)
        }

        val backStack by nav.currentBackStackEntryAsState()
        val route = backStack?.destination?.route
        val downloads by container.downloads.items.collectAsState(initial = emptyList())
        val active = downloads.count { it.state == DlState.RUNNING || it.state == DlState.QUEUED }
        val showNav = tabs.any { it.route == route }
        val wide = isWide()

        // Landscape = console mode: hide the status bar (swipe to peek); portrait shows it again.
        val view = androidx.compose.ui.platform.LocalView.current
        LaunchedEffect(wide) {
            val window = (view.context as? android.app.Activity)?.window ?: return@LaunchedEffect
            val ctl = androidx.core.view.WindowCompat.getInsetsController(window, view)
            ctl.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (wide) ctl.hide(androidx.core.view.WindowInsetsCompat.Type.statusBars())
            else ctl.show(androidx.core.view.WindowInsetsCompat.Type.statusBars())
        }

        val host: @Composable (Modifier) -> Unit = { m ->
            Box(m) {
                NavHost(nav, startDestination = start) {
                    composable(Routes.CONNECT) {
                        ConnectScreen(onConnected = {
                            sessionError = null
                            val next = if (container.settings.value.rootTreeUri == null) Routes.STORAGE else Routes.HOME
                            nav.navigate(next) { popUpTo(0) }
                        })
                    }
                    composable(Routes.STORAGE) { StorageSetupScreen(onDone = { nav.navigate(Routes.HOME) { popUpTo(0) } }) }
                    composable(Routes.HOME) { HomeScreen(nav, sessionError) }
                    composable(Routes.LIBRARY) { LibraryScreen(nav) }
                    composable(Routes.DOWNLOADS) { DownloadsScreen(nav) }
                    composable(Routes.PROFILE) { ProfileScreen(nav, onSignOut = { nav.navigate(Routes.CONNECT) { popUpTo(0) } }) }
                    composable(Routes.SEARCH) { SearchScreen(nav) }
                    composable("console/{id}") { e -> ConsoleScreen(nav, e.arguments?.getString("id") ?: "") }
                    composable(
                        "game/{id}?v={v}",
                        arguments = listOf(navArgument("v") { type = NavType.StringType; defaultValue = "" }),
                    ) { e ->
                        val id = e.arguments?.getString("id")?.toIntOrNull() ?: 0
                        val versions = e.arguments?.getString("v").orEmpty().split(',').mapNotNull { it.toIntOrNull() }
                        GameScreen(nav, id, versions)
                    }
                    composable("console_settings/{id}") { e -> ConsoleSettingsScreen(nav, e.arguments?.getString("id") ?: "") }
                }
            }
        }

        // Keep content clear of side navigation bars / camera cutouts in landscape.
        val sideInsets = WindowInsets.navigationBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal)
        // Ambient glow behind every screen; glass panels on top let it show through.
        Box(Modifier.fillMaxSize()) {
        GlassBackground()
        Box(Modifier.fillMaxSize().windowInsetsPadding(sideInsets)) {
            if (wide) {
                Column(Modifier.fillMaxSize()) {
                    if (showNav) ConsoleTopBar(route, active, onTab = { nav.navigateTab(it) }, onSearch = { nav.navigate(Routes.SEARCH) })
                    // The top bar already sits below the status bar, so screens shouldn't pad for it again.
                    host(Modifier.weight(1f).fillMaxWidth().let { if (showNav) it.consumeWindowInsets(WindowInsets.statusBars) else it })
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    host(Modifier.weight(1f).fillMaxWidth())
                    if (showNav) BottomBar(route, active) { nav.navigateTab(it) }
                }
            }
        }
        }
        com.romdownloader.app.ui.components.UpdatePrompt()
    }
}

@Composable
private fun TabIcon(t: Tab, color: Color, active: Int) {
    if (t.route == Routes.DOWNLOADS && active > 0)
        BadgedBox(badge = { Badge(containerColor = Xb.GreenBright, contentColor = Color.Black) { Text("$active") } }) { Icon(t.icon, t.label, tint = color) }
    else Icon(t.icon, t.label, tint = color)
}

/** Compact bar: grey items, white when selected, no indicator pill, minimal space above the gesture handle. */
@Composable
private fun BottomBar(route: String?, active: Int, onTab: (String) -> Unit) {
    val density = LocalDensity.current
    val inset = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
    // Gesture navigation reserves ~24dp; items may sit partly inside it. 3-button nav keeps its full inset.
    val bottomPad = if (inset <= 32.dp) (inset - 14.dp).coerceAtLeast(0.dp) else inset
    Row(
        Modifier.fillMaxWidth().glass(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp), strength = 1.2f)
            .padding(bottom = bottomPad).height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEach { t ->
            val sel = route == t.route
            val color = if (sel) Color.White else Xb.TextFaint
            Column(
                Modifier.weight(1f).fillMaxHeight()
                    .clickable(remember { MutableInteractionSource() }, ripple(bounded = false, radius = 40.dp)) { onTab(t.route) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                TabIcon(t, color, active)
                Text(t.label, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1)
            }
        }
    }
}

/** Xbox-dashboard style header for landscape: avatar, text tabs (grey / white when selected), search, achievements, clock. */
@Composable
private fun ConsoleTopBar(route: String?, active: Int, onTab: (String) -> Unit, onSearch: () -> Unit) {
    val c = LocalContainer.current
    val user by c.user.collectAsState()
    var now by remember { mutableStateOf(LocalTime.now()) }
    LaunchedEffect(Unit) { while (true) { now = LocalTime.now(); delay(15_000) } }
    val clock = remember(now) { now.format(DateTimeFormatter.ofPattern("h:mm")) }
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp)
            .glass(RoundedCornerShape(22.dp)).height(56.dp).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.clip(CircleShape).clickable { onTab(Routes.PROFILE) }) {
            Avatar(user?.username ?: "?", user?.avatarPath?.let { c.api().resolveAsset(it) }, 38.dp)
        }
        Spacer(Modifier.width(18.dp))
        tabs.forEach { t ->
            val sel = route == t.route
            Row(
                Modifier.clip(RoundedCornerShape(50)).clickable { onTab(t.route) }.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(t.label, style = MaterialTheme.typography.titleMedium, color = if (sel) Color.White else Xb.TextFaint, maxLines = 1)
                if (t.route == Routes.DOWNLOADS && active > 0) {
                    Spacer(Modifier.width(6.dp))
                    Badge(containerColor = Xb.GreenBright, contentColor = Color.Black) { Text("$active") }
                }
            }
        }
        Spacer(Modifier.weight(1f))
        IconButton(onSearch) { Icon(Icons.Filled.Search, "Search", tint = Xb.Text) }
        Text(com.romdownloader.app.ui.screens.achievementsLabel(user?.totalEarned ?: 0), style = MaterialTheme.typography.labelLarge, color = Xb.TextDim, maxLines = 1)
        Spacer(Modifier.width(18.dp))
        Text(clock, style = MaterialTheme.typography.titleMedium, color = Xb.Text)
    }
}

fun NavHostController.navigateTab(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

@Composable
fun rememberDeviceIndex(): DeviceIndex = LocalContainer.current.deviceIndex.collectAsState().value

@Composable
fun rememberDownloadMap(): Map<Int, DownloadItem> {
    val c = LocalContainer.current
    val items by c.downloads.items.collectAsState(initial = emptyList())
    return remember(items) {
        items.filter { it.state == DlState.RUNNING || it.state == DlState.QUEUED }.associateBy { it.romId }
    }
}
