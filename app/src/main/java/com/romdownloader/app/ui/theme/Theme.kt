package com.romdownloader.app.ui.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

/**
 * Glass palette: near-black base, Xbox greens, and translucent white "glass" layers.
 * Surfaces are deliberately see-through so the ambient background (or a game's blurred cover) shows through.
 */
object Xb {
    val Green = Color(0xFF107C10)
    val GreenBright = Color(0xFF4CD964)
    val GreenGlow = Color(0xFF9BF00B)
    val Bg = Color(0xFF040705)
    val Surface = Color(0x14FFFFFF)      // 8% white glass
    val SurfaceHi = Color(0x1FFFFFFF)    // 12%
    val SurfaceTop = Color(0x2EFFFFFF)   // 18%
    val Outline = Color(0x33FFFFFF)
    val Solid = Color(0xF2141815)        // dialogs / menus: frosted but readable
    val Text = Color(0xFFF4F6F4)
    val TextDim = Color(0xFFB4BAB5)
    val TextFaint = Color(0xFF7D847E)
    val Gold = Color(0xFFFFC83D)
    val Error = Color(0xFFFF6B6B)
}

val GlassShape = RoundedCornerShape(16.dp)

/** Frosted glass panel: translucent gradient fill plus a light top edge, like light catching a pane. */
fun Modifier.glass(shape: Shape = GlassShape, tint: Color = Color.White, strength: Float = 1f): Modifier =
    this.clip(shape)
        .background(Brush.verticalGradient(listOf(tint.copy(alpha = 0.13f * strength), tint.copy(alpha = 0.05f * strength))), shape)
        .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.30f * strength), Color.White.copy(alpha = 0.05f))), shape)

/** Colours for a page: [primary] drives buttons/accents, [glow] and [deep] paint the background. */
data class GamePalette(val primary: Color, val glow: Color, val deep: Color) {
    val onPrimary: Color get() = if (primary.luminance() > 0.55f) Color.Black else Color.White

    companion object {
        val App = GamePalette(Xb.Green, Color(0xFF1E9E3A), Color(0xFF07240C))

        /** Console-maker colours, used when a game has no usable cover. */
        fun forMaker(maker: String?): GamePalette = when (maker) {
            "Nintendo" -> GamePalette(Color(0xFFE4000F), Color(0xFFFF4D4D), Color(0xFF3D0005))
            "Sony" -> GamePalette(Color(0xFF0070D1), Color(0xFF3DA0FF), Color(0xFF001F45))
            "Microsoft" -> GamePalette(Color(0xFF107C10), Color(0xFF3FBF3F), Color(0xFF06290A))
            "Sega" -> GamePalette(Color(0xFF1F5FB4), Color(0xFF4F8EE8), Color(0xFF0A1C40))
            "Atari" -> GamePalette(Color(0xFFE0571B), Color(0xFFFF8A4C), Color(0xFF3D1404))
            "Valve" -> GamePalette(Color(0xFF2A82C9), Color(0xFF66C0F4), Color(0xFF0E1A28))
            else -> App
        }
    }
}

/**
 * Ambient, slowly drifting glow behind everything – this is what the glass panels "frost".
 */
@Composable
fun GlassBackground(palette: GamePalette = GamePalette.App, modifier: Modifier = Modifier.fillMaxSize()) {
    val t by rememberInfiniteTransition(label = "ambient").animateFloat(
        0f, (2 * Math.PI).toFloat(), infiniteRepeatable(tween(40_000, easing = LinearEasing), RepeatMode.Restart), label = "drift",
    )
    Canvas(modifier.background(Brush.verticalGradient(listOf(Color(0xFF020302), palette.deep.copy(alpha = 0.30f).compositeOverBlack(), Color(0xFF020302))))) {
        val w = size.width; val h = size.height; val r = maxOf(w, h)
        fun blob(cx: Float, cy: Float, radius: Float, c: Color) =
            drawCircle(Brush.radialGradient(listOf(c, Color.Transparent), Offset(cx, cy), radius), radius, Offset(cx, cy))
        blob(w * (0.15f + 0.08f * cos(t)), h * (0.10f + 0.05f * sin(t)), r * 0.55f, palette.primary.copy(alpha = 0.26f))
        blob(w * (0.90f + 0.06f * sin(t * 2)), h * (0.45f + 0.08f * cos(t)), r * 0.55f, palette.glow.copy(alpha = 0.10f))
        blob(w * (0.30f + 0.10f * sin(t)), h * (0.95f + 0.04f * cos(t * 2)), r * 0.6f, palette.deep.copy(alpha = 0.9f))
        blob(w * 0.6f, h * 0.25f, r * 0.35f, Color.White.copy(alpha = 0.04f))
    }
}

private fun Color.compositeOverBlack() = Color(red * alpha, green * alpha, blue * alpha, 1f)

private val scheme = darkColorScheme(
    primary = Xb.Green,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF0B4F0B),
    onPrimaryContainer = Color.White,
    secondary = Xb.GreenBright,
    onSecondary = Color.Black,
    background = Xb.Bg,
    onBackground = Xb.Text,
    surface = Color(0xFF101411),
    onSurface = Xb.Text,
    surfaceVariant = Xb.SurfaceHi,
    onSurfaceVariant = Xb.TextDim,
    // Menus and dialogs draw on these – keep them nearly opaque so text stays readable.
    surfaceContainer = Color(0xF2161A17),
    surfaceContainerHigh = Color(0xF21C211D),
    surfaceContainerHighest = Color(0xF2242A25),
    surfaceContainerLow = Color(0xF2121513),
    outline = Xb.Outline,
    outlineVariant = Xb.Outline,
    error = Xb.Error,
)

private val typography = Typography(
    headlineLarge = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp),
    bodyMedium = TextStyle(fontSize = 14.sp),
    bodySmall = TextStyle(fontSize = 12.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun XboxTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = scheme, typography = typography) {
        // No Scaffold/Surface at the root (the glass background replaces it), so set the default text/icon colour here.
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides Xb.Text, content = content)
    }
