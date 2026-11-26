package com.romdownloader.app.ui.screens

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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.romdownloader.app.data.FeaturedGame
import com.romdownloader.app.ui.LocalContainer
import com.romdownloader.app.ui.components.Cover
import com.romdownloader.app.ui.components.OwnedElsewhereBadge
import com.romdownloader.app.ui.components.StatusTag
import com.romdownloader.app.ui.components.rememberGamePalette
import com.romdownloader.app.ui.rememberDeviceIndex
import com.romdownloader.app.ui.theme.Xb
import kotlinx.coroutines.delay

private val FeaturedShape = RoundedCornerShape(22.dp)

/** Wide glass card: box art on the left, details on a blurred, cover-tinted backdrop. */
@Composable
fun FeaturedCard(f: FeaturedGame, modifier: Modifier, onClick: () -> Unit) {
    val c = LocalContainer.current
    val ctx = LocalContext.current
    val rom = f.group.primary
    val def = c.consoleForPlatform(rom.platformId)
    val cover = c.coverFor(rom)
    val pal = rememberGamePalette(cover, def?.maker)
    val own = c.ownership(f.group.versions, def?.id, rememberDeviceIndex())

    Box(
        modifier.clip(FeaturedShape)
            .background(Brush.linearGradient(listOf(pal.deep, pal.primary.copy(alpha = 0.55f), pal.deep)))
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.40f), Color.White.copy(alpha = 0.05f))), FeaturedShape)
            .clickable(onClick = onClick)
    ) {
        if (cover != null) AsyncImage(
            ImageRequest.Builder(ctx).data(cover).size(24).build(), null,
            Modifier.fillMaxSize().blur(24.dp).alpha(0.55f), contentScale = ContentScale.Crop,
        )
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.15f), Color.Black.copy(alpha = 0.65f)))))
        Row(Modifier.fillMaxSize().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(cover, "", pal.primary, Modifier.fillMaxHeight().aspectRatio(3f / 4f).clip(RoundedCornerShape(14.dp))
                .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(14.dp)))
            Column(Modifier.weight(1f).fillMaxHeight().padding(start = 16.dp), verticalArrangement = Arrangement.Bottom) {
                when {
                    own.here -> StatusTag("ON DEVICE", color = Xb.Green)
                    own.elsewhere.isNotEmpty() -> OwnedElsewhereBadge(own.elsewhere)
                }
                Spacer(Modifier.weight(1f))
                Text(f.label, style = MaterialTheme.typography.labelMedium, color = pal.primary, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Spacer(Modifier.height(4.dp))
                Text(rom.name, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), color = Color.White,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Text(f.detail, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f), maxLines = 1)
                Text(
                    rom.platformName + if (f.group.versions.size > 1) " · ${f.group.versions.size} versions" else "",
                    style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.6f), maxLines = 1,
                )
            }
        }
    }
}

/** Portrait: swipeable, auto-advancing carousel with page dots. */
@Composable
fun FeaturedPager(items: List<FeaturedGame>, height: Dp, onOpen: (FeaturedGame) -> Unit) {
    val state = rememberPagerState { items.size }
    LaunchedEffect(state, items.size) {
        while (items.size > 1) {
            delay(7_000)
            if (!state.isScrollInProgress) state.animateScrollToPage((state.currentPage + 1) % items.size)
        }
    }
    Column {
        HorizontalPager(state, contentPadding = PaddingValues(horizontal = 16.dp), pageSpacing = 10.dp) { i ->
            FeaturedCard(items[i], Modifier.fillMaxWidth().height(height)) { onOpen(items[i]) }
        }
        if (items.size > 1) Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.Center) {
            repeat(items.size) { i ->
                val sel = i == state.currentPage
                Box(Modifier.padding(horizontal = 3.dp).size(if (sel) 18.dp else 6.dp, 6.dp).clip(CircleShape)
                    .background(Color.White.copy(alpha = if (sel) 0.95f else 0.3f)))
            }
        }
    }
}

/** Landscape dashboard: featured cards sized to the dashboard row. */
@Composable
fun FeaturedDashCard(f: FeaturedGame, h: Dp, onClick: () -> Unit) =
    FeaturedCard(f, Modifier.width(h * 1.9f).height(h), onClick)
