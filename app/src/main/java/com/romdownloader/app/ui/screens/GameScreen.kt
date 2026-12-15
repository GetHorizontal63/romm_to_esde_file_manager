package com.romdownloader.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.StarHalf
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import coil.compose.AsyncImage
import com.romdownloader.app.data.Achievement
import com.romdownloader.app.data.Consoles
import com.romdownloader.app.data.GameKeys
import com.romdownloader.app.data.PlayStatus
import com.romdownloader.app.data.Rom
import com.romdownloader.app.data.RomUserProps
import com.romdownloader.app.data.formatBytes
import com.romdownloader.app.download.Storage
import com.romdownloader.app.ui.LocalContainer
import com.romdownloader.app.ui.components.ConsoleIcon
import com.romdownloader.app.ui.components.Cover
import com.romdownloader.app.ui.components.EmptyState
import com.romdownloader.app.ui.components.Loading
import com.romdownloader.app.ui.components.Pill
import com.romdownloader.app.ui.components.TileShape
import com.romdownloader.app.ui.components.XbButton
import com.romdownloader.app.ui.components.XbSecondaryButton
import com.romdownloader.app.ui.isWide
import com.romdownloader.app.ui.rememberDeviceIndex
import com.romdownloader.app.ui.rememberDownloadMap
import com.romdownloader.app.ui.theme.Xb
import com.romdownloader.app.ui.theme.GamePalette
import com.romdownloader.app.ui.theme.GlassBackground
import com.romdownloader.app.ui.theme.glass
import com.romdownloader.app.ui.components.rememberGamePalette
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GameScreen(nav: NavHostController, romId: Int, versionIds: List<Int> = emptyList()) {
    val c = LocalContainer.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val user by c.user.collectAsState()
    val platforms by c.platforms.collectAsState()
    val settings by c.settings.collectAsState()
    val wide = isWide()

    var selectedId by rememberSaveable { mutableStateOf(romId) }
    val details = remember { mutableStateMapOf<Int, Rom>() }
    var allIds by remember { mutableStateOf(listOf(romId)) }
    var error by remember { mutableStateOf<String?>(null) }
    var toast by remember { mutableStateOf<String?>(null) }
    var syncing by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    // Load the opened ROM, then every version: ids passed from the grid plus RomM's own siblings.
    LaunchedEffect(romId) {
        try {
            val first = c.api().rom(romId)
            details[romId] = first
            val ids = (listOf(romId) + versionIds + first.siblingIds).distinct()
            coroutineScope {
                ids.filter { it !in details }.map { id -> async { runCatching { c.api().rom(id) }.getOrNull() } }.awaitAll()
                    .filterNotNull().forEach { details[it.id] = it }
            }
            // Only keep siblings that really are the same title (RomM siblings can include DLC / variants).
            val key = GameKeys.groupKey(first)
            allIds = ids.filter { id -> details[id]?.let { it.platformId == first.platformId && (id in versionIds || id == romId || GameKeys.groupKey(it) == key) } == true }
        } catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; error = e.message }
    }

    val r = details[selectedId] ?: return if (error != null) EmptyState(error!!, action = "Back", onAction = { nav.popBackStack() }) else Loading()
    val versions = allIds.mapNotNull { details[it] }.sortedWith(compareByDescending<Rom> { GameKeys.preference(it) }.thenBy { it.fsName })
    val def = remember(r.platformId, platforms) { c.consoleForPlatform(r.platformId) }
    val accent = Color(def?.color ?: 0xFF107C10)
    val index = rememberDeviceIndex()
    val names = index.namesIn(def?.id)
    val own = c.ownership(listOf(r) + versions.filter { it.id != r.id }, def?.id, index)
    val dl = rememberDownloadMap()[r.id]
    val cover = c.coverFor(r)
    var props by remember(r.id) { mutableStateOf(r.user) }
    // Page colours come from the cover art; console-maker colours when there's no cover.
    val pal = rememberGamePalette(cover, def?.maker)

    /** Optimistically applies a tracking change, then syncs it to RomM. */
    fun update(change: Map<String, Any?>, local: RomUserProps, lastPlayed: Boolean = false) {
        val before = props
        props = local
        scope.launch {
            runCatching { c.api().updateRomUser(r.id, change, lastPlayed) }
                .onSuccess { props = it; details[r.id] = r.copy(user = it); toast = null }
                .onFailure { props = before; toast = "Couldn't update RomM: ${it.message}" }
        }
    }

    // ------------------------------------------------------------------ sections

    val titleBlock: @Composable (Boolean) -> Unit = { compact ->
        Row(verticalAlignment = Alignment.Bottom) {
            Cover(cover, r.name, accent, Modifier.width(if (compact) 104.dp else 128.dp).aspectRatio(3f / 4f).clip(TileShape))
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (def != null) { ConsoleIcon(def, Modifier.size(20.dp)); Spacer(Modifier.width(6.dp)) }
                    Text(r.platformName, color = Xb.TextDim, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                // Long names step down a size so the title block stays compact next to the cover.
                val titleStyle = when {
                    r.name.length > 60 -> MaterialTheme.typography.titleMedium
                    compact || r.name.length > 24 -> MaterialTheme.typography.titleLarge
                    else -> MaterialTheme.typography.headlineMedium
                }
                Text(r.name, style = titleStyle, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Text(listOfNotNull(r.releaseYear?.toString(), r.developers.firstOrNull()).joinToString(" · "), color = Xb.TextDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill(formatBytes(r.sizeBytes))
                    r.regions.take(2).forEach { Pill(it) }
                    if (own.exact) Pill("On device", LocalPal.current.primary, LocalPal.current.onPrimary)
                }
            }
        }
    }

    fun LazyListScope.actions() {
        item {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    def == null -> Text("This console isn't one of the supported download targets.", color = Xb.Gold)
                    dl != null -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(if (dl.total > 0) "${dl.phase} · ${formatBytes(dl.done)} of ${formatBytes(dl.total)}" else dl.phase, style = MaterialTheme.typography.labelLarge)
                            Spacer(Modifier.height(6.dp))
                            dl.fraction?.let { f -> LinearProgressIndicator(progress = { f }, Modifier.fillMaxWidth(), color = LocalPal.current.primary, trackColor = Xb.SurfaceTop) }
                                ?: LinearProgressIndicator(Modifier.fillMaxWidth(), color = LocalPal.current.primary, trackColor = Xb.SurfaceTop)
                        }
                        IconButton({ c.downloads.cancel(r.id) }) { Icon(Icons.Filled.Close, "Cancel") }
                    }
                    own.exact -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        XbSecondaryButton("Installed", {}, Modifier.weight(1f), icon = Icons.Filled.CheckCircle)
                        XbSecondaryButton("Re-download", { c.downloads.enqueue(r, def.id) }, icon = Icons.Filled.Refresh)
                        if (c.downloads.installed.get(r.id) != null)
                            IconButton({ confirmDelete = true }) { Icon(Icons.Filled.Delete, "Delete from device", tint = Xb.TextDim) }
                    }
                    else -> XbButton(if (versions.size > 1) "Download this version" else "Download", { c.downloads.enqueue(r, def.id) },
                        Modifier.fillMaxWidth(), icon = Icons.Filled.Download, color = LocalPal.current.primary, contentColor = LocalPal.current.onPrimary)
                }
                // Cross-console / other-version ownership hints.
                if (!own.exact && own.here) OwnedNote("Another version of this game is already on this device.")
                if (own.elsewhere.isNotEmpty()) OwnedNote(
                    "Already on this device for " + own.elsewhere.joinToString { Consoles.get(it)?.shortName ?: it } + "."
                )
                if (def != null) {
                    val cfg = settings.config(def.id)
                    Text("Saves to ${Storage.describe(ctx, settings, def)}" + if (cfg.effectiveUnzip(def)) " · unzips archives" else "",
                        color = Xb.TextFaint, style = MaterialTheme.typography.bodySmall)
                }
                XbSecondaryButton("Mark as played now", {
                    update(mapOf("now_playing" to true), props.copy(nowPlaying = true), lastPlayed = true)
                    toast = "Marked as played"
                }, Modifier.fillMaxWidth(), icon = Icons.Filled.PlayArrow)
                toast?.let { Text(it, color = if (it.startsWith("Couldn't")) Xb.Error else LocalPal.current.primary, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }

    fun LazyListScope.versionPicker() {
        if (versions.size <= 1) return
        item { Header("Versions (${versions.size})") }
        items(versions, key = { "v-${it.id}" }) { v ->
            val sel = v.id == r.id
            val installedHere = c.downloads.installed.isInstalled(v, names)
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 3.dp).fillMaxWidth().clip(TileShape)
                    .glass(TileShape, strength = if (sel) 1.8f else 1f)
                    .border(if (sel) 1.5.dp else 0.dp, if (sel) Color.White else Color.Transparent, TileShape)
                    .clickable { selectedId = v.id }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (sel) Icons.Filled.RadioButtonChecked else Icons.Filled.RadioButtonUnchecked, null, tint = if (sel) Color.White else Xb.TextFaint)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(v.fsName, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(listOfNotNull(v.regions.joinToString().ifBlank { null }, formatBytes(v.sizeBytes), if (v.multiFile) "${v.files.size} files" else null).joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall, color = Xb.TextDim)
                }
                if (installedHere) com.romdownloader.app.ui.components.StatusTag("ON DEVICE", color = LocalPal.current.primary)
            }
        }
    }

    fun LazyListScope.tracking() {
        item { Header("Game tracking") }
        item {
            Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().glass(TileShape).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(props.nowPlaying, { update(mapOf("now_playing" to !props.nowPlaying), props.copy(nowPlaying = !props.nowPlaying)) },
                        { Text("Now playing") }, colors = xbChipColors(LocalPal.current.primary, LocalPal.current.onPrimary), border = null)
                    FilterChip(props.backlogged, { update(mapOf("backlogged" to !props.backlogged), props.copy(backlogged = !props.backlogged)) },
                        { Text("Backlog") }, leadingIcon = { Icon(if (props.backlogged) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder, null, Modifier.size(18.dp)) },
                        colors = xbChipColors(LocalPal.current.primary, LocalPal.current.onPrimary), border = null)
                }
                Column {
                    Label("Status")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PlayStatus.entries.forEach { st ->
                            val sel = props.status == st
                            FilterChip(sel, {
                                val next = if (sel) null else st
                                update(mapOf("status" to next?.api), props.copy(status = next))
                            }, { Text(st.label) }, colors = xbChipColors(LocalPal.current.primary, LocalPal.current.onPrimary), border = null)
                        }
                    }
                }
                Column {
                    Label("Your rating")
                    StarRating(props.rating) { v -> update(mapOf("rating" to v), props.copy(rating = v)) }
                }
                CommitSlider("Difficulty", props.difficulty, 0..10, { "$it / 10" }) { v -> update(mapOf("difficulty" to v), props.copy(difficulty = v)) }
                CommitSlider("Completion", props.completion, 0..100, { "$it%" }) { v -> update(mapOf("completion" to v), props.copy(completion = v)) }
            }
        }
    }

    fun LazyListScope.achievements() {
        val progress = user?.raProgress?.firstOrNull { it.romRaId != null && it.romRaId == r.raId }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { Header("Achievements") }
                if (user?.raUsername != null && r.raId != null) {
                    TextButton({
                        syncing = true
                        scope.launch {
                            runCatching { c.api().refreshAchievements(user!!.id); c.setUser(c.api().me()) }
                                .onFailure { toast = "Couldn't sync achievements: ${it.message}" }
                            syncing = false
                        }
                    }, enabled = !syncing, modifier = Modifier.padding(end = 8.dp, top = 12.dp)) {
                        Icon(Icons.Filled.Refresh, null, Modifier.size(18.dp), tint = LocalPal.current.primary)
                        Text(if (syncing) " Syncing…" else " Sync", color = LocalPal.current.primary)
                    }
                }
            }
        }
        if (r.achievements.isEmpty()) {
            item {
                Text(if (r.raId == null) "RomM hasn't matched this game to RetroAchievements." else "No achievements listed for this game.",
                    Modifier.padding(horizontal = 16.dp), color = Xb.TextDim)
            }
            return
        }
        item {
            val earned = r.achievements.count { progress?.earned?.containsKey(it.badgeId) == true }
            val pts = r.achievements.filter { progress?.earned?.containsKey(it.badgeId) == true }.sumOf { it.points }
            Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().glass(TileShape).padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("$earned of ${r.achievements.size} unlocked", style = MaterialTheme.typography.titleMedium)
                        Text("$pts / ${r.achievements.sumOf { it.points }} points", color = Xb.TextDim, style = MaterialTheme.typography.bodySmall)
                    }
                    Text("${earned * 100 / r.achievements.size}%", style = MaterialTheme.typography.titleLarge, color = LocalPal.current.primary)
                }
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(progress = { earned.toFloat() / r.achievements.size }, Modifier.fillMaxWidth().height(6.dp).clip(CircleShape), color = LocalPal.current.primary, trackColor = Xb.SurfaceTop)
                if (user?.raUsername == null) {
                    Spacer(Modifier.height(10.dp))
                    Text("Link your RetroAchievements username in Profile to track unlocks.", color = Xb.Gold, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        items(r.achievements, key = { "a-" + it.badgeId + it.order }) { a ->
            AchievementRow(a, progress?.earned?.get(a.badgeId), progress?.hardcore?.contains(a.badgeId) == true)
        }
    }

    fun LazyListScope.about() {
        if (!r.summary.isNullOrBlank() || r.genres.isNotEmpty()) {
            item { Header("About") }
            item {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    if (r.genres.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { r.genres.forEach { Pill(it) } }
                        Spacer(Modifier.height(10.dp))
                    }
                    r.summary?.let { Text(it, color = Xb.TextDim, style = MaterialTheme.typography.bodyMedium) }
                }
            }
        }
        if (r.screenshots.isNotEmpty()) {
            item { Header("Screenshots") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(r.screenshots) { s ->
                        AsyncImage(c.api().resolveAsset(s), null, Modifier.height(140.dp).aspectRatio(16f / 10f).clip(TileShape), contentScale = ContentScale.Crop)
                    }
                }
            }
        }
        if (r.files.size > 1) {
            item { Header("Files (${r.files.size})") }
            items(r.files, key = { "f-${it.id}-${it.name}" }) { f ->
                Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Text(f.name, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(formatBytes(f.size), color = Xb.TextDim, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }

    // ------------------------------------------------------------------ layouts

    CompositionLocalProvider(LocalPal provides pal) {
    if (wide) {
        // Console-style game hub: blurred art fills the screen, info + actions left, details right.
        Box(Modifier.fillMaxSize()) {
            GameBackdrop(cover, pal, horizontal = true)
            Row(Modifier.fillMaxSize().statusBarsPadding()) {
                LazyColumn(Modifier.weight(0.44f).fillMaxHeight(), contentPadding = PaddingValues(bottom = 24.dp)) {
                    item {
                        Column {
                            IconButton({ nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                            Box(Modifier.padding(horizontal = 16.dp)) { titleBlock(true) }
                        }
                    }
                    actions()
                    versionPicker()
                }
                LazyColumn(Modifier.weight(0.56f).fillMaxHeight(), contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp, end = 8.dp)) {
                    tracking(); achievements(); about()
                }
            }
        }
    } else {
        Box(Modifier.fillMaxSize()) {
        GameBackdrop(cover, pal, horizontal = false)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
            item {
                Box(Modifier.fillMaxWidth()) {
                    Column(Modifier.statusBarsPadding()) {
                        IconButton({ nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                        Box(Modifier.padding(horizontal = 16.dp)) { titleBlock(false) }
                    }
                }
            }
            actions(); versionPicker(); tracking(); achievements(); about()
        }
        }
    }

    }

    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false }, containerColor = Xb.Solid,
        title = { Text("Delete from device?") },
        text = { Text("Removes the files this app downloaded for ${r.name}. Your RomM library isn't affected.") },
        confirmButton = { TextButton({ confirmDelete = false; if (!c.downloads.deleteLocal(r.id)) toast = "Couldn't delete every file" }) { Text("Delete", color = Xb.Error) } },
        dismissButton = { TextButton({ confirmDelete = false }) { Text("Cancel", color = Xb.TextDim) } },
    )
}

@Composable
private fun OwnedNote(text: String) {
    Row(Modifier.fillMaxWidth().glass(TileShape).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.bodySmall, color = Xb.Text)
    }
}

@Composable
private fun Header(t: String) = Text(t, Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 10.dp), style = MaterialTheme.typography.titleLarge)

@Composable
private fun Label(t: String) = Text(t, Modifier.padding(bottom = 6.dp), style = MaterialTheme.typography.labelLarge, color = Xb.TextDim)

/** Five stars mapped onto RomM's 0–10 scale (each half star = 1). */
@Composable
private fun StarRating(value: Int, onChange: (Int) -> Unit) {
    Row {
        for (i in 1..5) {
            val full = value >= i * 2
            val half = !full && value == i * 2 - 1
            IconButton({ onChange(when { full -> i * 2 - 1; half -> (i - 1) * 2; else -> i * 2 }) }, Modifier.size(40.dp)) {
                Icon(when { full -> Icons.Filled.Star; half -> Icons.AutoMirrored.Filled.StarHalf; else -> Icons.Filled.StarBorder }, "Rate $i", tint = Xb.Gold)
            }
        }
        if (value > 0) Text("${value / 2.0}", Modifier.align(Alignment.CenterVertically).padding(start = 8.dp), color = Xb.TextDim)
    }
}

/** Slider that only calls the server once the thumb is released. */
@Composable
private fun CommitSlider(label: String, value: Int, range: IntRange, fmt: (Int) -> String, onCommit: (Int) -> Unit) {
    var local by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Column {
        Row {
            Label(label); Spacer(Modifier.weight(1f))
            Text(fmt(local.toInt()), style = MaterialTheme.typography.labelLarge)
        }
        Slider(
            local, { local = it }, valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = if (range.last <= 10) range.last - range.first - 1 else 0,
            onValueChangeFinished = { if (local.toInt() != value) onCommit(local.toInt()) },
            colors = SliderDefaults.colors(thumbColor = LocalPal.current.primary, activeTrackColor = LocalPal.current.primary.copy(alpha = 0.75f), inactiveTrackColor = Xb.SurfaceTop),
        )
    }
}

private val grayscale = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

@Composable
private fun AchievementRow(a: Achievement, earnedDate: String?, hardcore: Boolean) {
    val c = LocalContainer.current
    val unlocked = earnedDate != null
    Row(Modifier.padding(horizontal = 16.dp, vertical = 5.dp).fillMaxWidth().glass(TileShape).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(4.dp)).background(Xb.SurfaceTop), contentAlignment = Alignment.Center) {
            val img = c.api().resolveAsset(if (unlocked) a.badgeUrl else a.badgeLockedUrl ?: a.badgeUrl)
            if (img != null) AsyncImage(img, a.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, colorFilter = if (unlocked) null else grayscale)
            if (!unlocked) Icon(Icons.Filled.Lock, null, Modifier.size(18.dp).align(Alignment.BottomEnd).padding(2.dp), tint = Xb.TextDim)
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(a.title, style = MaterialTheme.typography.titleSmall, color = if (unlocked) Xb.Text else Xb.TextDim)
            Text(a.description, style = MaterialTheme.typography.bodySmall, color = Xb.TextDim, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (unlocked) Text("Unlocked ${earnedDate!!.take(10)}" + if (hardcore) " · Hardcore" else "",
                style = MaterialTheme.typography.labelSmall, color = LocalPal.current.primary)
        }
        Text("${a.points} pts", fontWeight = FontWeight.Bold, color = if (unlocked) LocalPal.current.primary else Xb.TextFaint, style = MaterialTheme.typography.labelMedium)
    }
}

private val LocalPal = compositionLocalOf { GamePalette.App }

/**
 * Full-screen game backdrop: the palette's ambient glow plus the cover itself, decoded at ~28px and
 * stretched so it is naturally blurred on every Android version (RenderEffect blur is added on 12+).
 */
@Composable
private fun GameBackdrop(cover: String?, pal: GamePalette, horizontal: Boolean) {
    val ctx = LocalContext.current
    Box(Modifier.fillMaxSize()) {
        GlassBackground(pal)
        if (cover != null) {
            AsyncImage(
                coil.request.ImageRequest.Builder(ctx).data(cover).size(28).build(), null,
                Modifier.fillMaxSize().blur(30.dp).alpha(0.6f), contentScale = ContentScale.Crop,
            )
        }
        val shade = listOf(Color.Black.copy(alpha = 0.10f), Color.Black.copy(alpha = 0.45f), Color.Black.copy(alpha = 0.78f))
        Box(Modifier.fillMaxSize().background(if (horizontal) Brush.horizontalGradient(shade.reversed()) else Brush.verticalGradient(shade)))
    }
}
