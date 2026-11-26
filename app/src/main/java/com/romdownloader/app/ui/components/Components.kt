package com.romdownloader.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import com.romdownloader.app.data.ConsoleDef
import com.romdownloader.app.data.Consoles
import com.romdownloader.app.data.Ownership
import com.romdownloader.app.ui.LocalContainer
import com.romdownloader.app.ui.theme.Xb
import com.romdownloader.app.ui.theme.glass
import com.romdownloader.app.ui.theme.GamePalette

val TileShape = RoundedCornerShape(14.dp)

/** Box art with a gradient placeholder showing the title when no cover exists. */
@Composable
fun Cover(url: String?, title: String, accent: Color, modifier: Modifier = Modifier) {
    val placeholder: @Composable () -> Unit = {
        Box(
            Modifier.fillMaxSize().background(Brush.linearGradient(listOf(accent.copy(alpha = 0.85f), Xb.SurfaceHi))),
            contentAlignment = Alignment.BottomStart,
        ) {
            Text(title, Modifier.padding(8.dp), color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 4, overflow = TextOverflow.Ellipsis)
        }
    }
    if (url == null) Box(modifier) { placeholder() }
    else SubcomposeAsyncImage(
        model = url, contentDescription = title, contentScale = ContentScale.Crop, modifier = modifier,
        loading = { Box(Modifier.fillMaxSize().background(Xb.SurfaceHi)) },
        error = { placeholder() },
    )
}

/** RomM's own platform artwork, loaded from the connected server with the same fallbacks RomM's web UI uses. */
@Composable
fun ConsoleIcon(def: ConsoleDef, modifier: Modifier = Modifier) {
    val c = LocalContainer.current
    val platforms by c.platforms.collectAsState()
    val settings by c.settings.collectAsState()
    val urls = remember(def.id, platforms, settings.serverUrl, settings.config(def.id).platformIdOverride) { c.platformIconUrls(def) }
    var idx by remember(urls) { mutableIntStateOf(0) }
    if (idx >= urls.size) {
        Icon(Icons.Filled.SportsEsports, def.shortName, modifier, tint = Xb.TextDim)
    } else {
        AsyncImage(
            model = urls[idx], contentDescription = def.shortName, modifier = modifier,
            contentScale = ContentScale.Fit, onError = { idx++ },
        )
    }
}

@Composable
fun GameTile(
    title: String,
    subtitle: String?,
    coverUrl: String?,
    accent: Color,
    own: Ownership,
    progress: Float?,
    downloading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp? = null,
) {
    Column(modifier.let { if (width != null) it.width(width) else it }.clip(TileShape).clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f).clip(TileShape)
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.35f), Color.White.copy(alpha = 0.04f))), TileShape)) {
            Cover(coverUrl, "", accent, Modifier.fillMaxSize())
            // Title and details sit on the art, over a fade to black.
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.9f))))
            when {
                own.here -> StatusTag("ON DEVICE", Modifier.align(Alignment.TopStart).padding(6.dp), Xb.Green)
                own.elsewhere.isNotEmpty() -> OwnedElsewhereBadge(own.elsewhere, Modifier.align(Alignment.TopStart).padding(6.dp))
            }
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(8.dp)) {
                Text(title, style = MaterialTheme.typography.labelLarge, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (downloading) {
                    Spacer(Modifier.height(5.dp))
                    if (progress != null) LinearProgressIndicator(progress = { progress }, Modifier.fillMaxWidth(), color = Xb.GreenGlow, trackColor = Color.White.copy(alpha = 0.2f))
                    else LinearProgressIndicator(Modifier.fillMaxWidth(), color = Xb.GreenGlow, trackColor = Color.White.copy(alpha = 0.2f))
                }
            }
        }
    }
}

/** Small uppercase text tag on a frosted chip, used instead of icon badges. */
@Composable
fun StatusTag(text: String, modifier: Modifier = Modifier, color: Color = Color.Black) {
    Text(
        text, modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.78f))
            .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 3.dp),
        style = MaterialTheme.typography.labelSmall, color = Color.White, letterSpacing = 0.6.sp, maxLines = 1,
    )
}

/** "ON PS2 +1": the same title is already on the device for another console. */
@Composable
fun OwnedElsewhereBadge(consoleIds: List<String>, modifier: Modifier = Modifier) {
    val first = Consoles.get(consoleIds.first())?.shortName ?: consoleIds.first()
    StatusTag("ON ${first.uppercase()}" + if (consoleIds.size > 1) " +${consoleIds.size - 1}" else "", modifier)
}

/** Square platform card in the style of RomM's platform grid. */
@Composable
fun ConsoleTile(def: ConsoleDef, count: Int?, available: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.aspectRatio(1f).glass(TileShape).clickable(onClick = onClick).padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Soft light halo so RomM's darker icons (e.g. PS2's black pad) stay visible on glass.
        Box(Modifier.weight(1f).fillMaxWidth().padding(4.dp)
            .background(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.16f), Color.Transparent)))
            .padding(4.dp).alpha(if (available) 1f else 0.35f), contentAlignment = Alignment.Center) {
            ConsoleIcon(def, Modifier.fillMaxSize(0.8f))
        }
        Text(def.shortName, style = MaterialTheme.typography.titleSmall, color = if (available) Xb.Text else Xb.TextFaint,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        Text(
            when { !available -> "Not on server"; count == null -> ""; count == 1 -> "1 game"; else -> "$count games" },
            style = MaterialTheme.typography.labelSmall, color = Xb.TextDim, maxLines = 1,
        )
    }
}

@Composable
fun SectionHeader(title: String, action: String? = null, leading: (@Composable () -> Unit)? = null, onAction: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 20.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (leading != null) { Box(Modifier.size(28.dp)) { leading() }; Spacer(Modifier.width(10.dp)) }
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (action != null && onAction != null) {
            Text(action, Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onAction).padding(8.dp), color = Xb.GreenBright, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
fun XbButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true,
    color: Color = Xb.Green, contentColor: Color = Color.White,
) {
    // Glossy accent button: colour gradient with a glass highlight edge.
    val shape = RoundedCornerShape(14.dp)
    Button(
        onClick,
        modifier.height(50.dp).clip(shape)
            .background(if (enabled) Brush.verticalGradient(listOf(color.copy(alpha = 0.95f), color.copy(alpha = 0.7f))) else Brush.linearGradient(listOf(Xb.SurfaceTop, Xb.SurfaceTop)), shape)
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.05f))), shape),
        enabled = enabled, shape = shape,
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = contentColor, disabledContainerColor = Color.Transparent),
        contentPadding = PaddingValues(horizontal = 20.dp),
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun XbSecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) {
    OutlinedButton(
        onClick, modifier.height(50.dp).glass(RoundedCornerShape(14.dp)), enabled = enabled, shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.Transparent, contentColor = Xb.Text),
        border = null, contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun Avatar(name: String, url: String?, size: Dp = 40.dp) {
    Box(
        Modifier.size(size).clip(CircleShape).background(Xb.Green).border(2.dp, Xb.GreenGlow.copy(alpha = 0.6f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(name.take(1).uppercase().ifEmpty { "?" }, color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.42f).sp)
        if (url != null) SubcomposeAsyncImage(url, name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, error = {}, loading = {})
    }
}

@Composable
fun Loading(modifier: Modifier = Modifier.fillMaxSize()) =
    Box(modifier, contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Xb.GreenBright) }

@Composable
fun EmptyState(text: String, icon: ImageVector = Icons.Filled.SportsEsports, action: String? = null, onAction: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, Modifier.size(56.dp), tint = Xb.TextFaint)
        Spacer(Modifier.height(12.dp))
        Text(text, color = Xb.TextDim, textAlign = TextAlign.Center)
        if (action != null && onAction != null) { Spacer(Modifier.height(16.dp)); XbButton(action, onAction) }
    }
}

@Composable
fun Pill(text: String, color: Color = Xb.SurfaceTop, textColor: Color = Xb.Text) {
    Text(
        text, Modifier.clip(RoundedCornerShape(50)).background(color).padding(horizontal = 10.dp, vertical = 4.dp),
        style = MaterialTheme.typography.labelMedium, color = textColor,
    )
}

/**
 * Colours pulled from a game's cover art (vibrant swatch for accents, dark swatches for the backdrop).
 * Falls back to the console maker's colours while loading or when there's no usable cover.
 */
@Composable
fun rememberGamePalette(coverUrl: String?, maker: String?): GamePalette {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val fallback = remember(maker) { GamePalette.forMaker(maker) }
    val p by androidx.compose.runtime.produceState(fallback, coverUrl, maker) {
        if (coverUrl == null) return@produceState
        val result = coil.Coil.imageLoader(ctx).execute(
            coil.request.ImageRequest.Builder(ctx).data(coverUrl).size(160).allowHardware(false).build()
        )
        val bmp = (result.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap ?: return@produceState
        val pal = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { androidx.palette.graphics.Palette.from(bmp).generate() }
        val accent = (pal.vibrantSwatch ?: pal.lightVibrantSwatch ?: pal.dominantSwatch)?.rgb ?: return@produceState
        val glow = (pal.lightVibrantSwatch ?: pal.mutedSwatch ?: pal.vibrantSwatch)?.rgb ?: accent
        val deep = (pal.darkMutedSwatch ?: pal.darkVibrantSwatch)?.rgb ?: android.graphics.Color.BLACK
        value = GamePalette(readableAccent(Color(accent)), Color(glow), Color(deep))
    }
    return p
}

/** Keeps a cover-derived accent usable for buttons and progress bars: not muddy-dark, not washed-out white. */
private fun readableAccent(c: Color): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(android.graphics.Color.argb(255, (c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt()), hsv)
    hsv[1] = hsv[1].coerceAtLeast(0.35f)
    hsv[2] = hsv[2].coerceIn(0.55f, 0.92f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}
