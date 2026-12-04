package com.travelneveralone.tna

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

// Port of TNAiOS Core/DesignSystem/EmptyState.swift. Keep the two in step.
//
// One empty state for the whole app: a little travel scene (a medallion with
// the screen's icon, a dotted route around it with stops in the logo's colours
// and a plane flying the loop), a poster-style title, a line of text and an
// optional CTA. Full size for a whole empty screen (wrap it in [ScreenCentered]),
// `compact` for an empty section inside a longer screen.

private val warmColors = listOf(Color.hex(0xF5C752), Color.hex(0xED7D4D), Color.hex(0xE85C68))
private val mutedColors = listOf(Color.hex(0x79809B).copy(alpha = 0.7f), Color.hex(0x2E3A5C).copy(alpha = 0.8f))

/**
 * [title] null → [text] becomes the title (problems: «Не удалось загрузить…»).
 * [muted] = something went wrong (offline): grey symbol instead of the warm one.
 */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String?,
    text: String?,
    action: String? = null,
    modifier: Modifier = Modifier,
    hashtag: String? = null,
    muted: Boolean = false,
    compact: Boolean = false,
    actionIcon: ImageVector? = null,
    onAction: () -> Unit = {},
) {
    val headline = title?.takeIf { it.isNotBlank() } ?: text.orEmpty()
    val body = if (title.isNullOrBlank()) null else text?.takeIf { it.isNotBlank() }
    val still = rememberReduceMotion()
    val appear = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { if (!still) appear.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 220f)) }
    val a = appear.value

    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        EmptyStateArt(
            icon = icon,
            colors = if (muted) mutedColors else warmColors,
            size = if (compact) 132.dp else 200.dp,
            still = still,
            modifier = Modifier.graphicsLayer {
                alpha = a; scaleX = 0.85f + 0.15f * a; scaleY = 0.85f + 0.15f * a
            },
        )
        Spacer(Modifier.size(if (compact) 14.dp else 22.dp))
        Column(
            Modifier.widthIn(max = 320.dp).graphicsLayer { alpha = a; translationY = (1 - a) * 14.dp.toPx() },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp),
        ) {
            if (hashtag != null) {
                Text(hashtag, color = TnaColor.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Text(headline.uppercase(), style = displayStyle(if (compact) 22 else 30), textAlign = TextAlign.Center)
            if (body != null) {
                Text(
                    body,
                    color = TnaColor.subtle,
                    fontSize = if (compact) 14.sp else 15.sp,
                    lineHeight = if (compact) 19.sp else 21.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                )
            }
        }
        if (action != null) {
            Spacer(Modifier.size(if (compact) 18.dp else 26.dp))
            Row(
                Modifier
                    .graphicsLayer { alpha = a; translationY = (1 - a) * 20.dp.toPx() }
                    .heightIn(min = 52.dp)
                    .shadow(14.dp, CircleShape, ambientColor = TnaColor.accent, spotColor = TnaColor.accent)
                    .clip(CircleShape)
                    .background(TnaColor.accentBrush)
                    .pressable(0.95f, onClick = onAction)
                    .padding(horizontal = 26.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (actionIcon != null) {
                    Icon(actionIcon, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text(action, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        }
    }
}

/**
 * Puts a whole-screen empty state in the middle of the SCREEN, not of the
 * space left under the header, and never lets it climb onto the header.
 *
 * Works inside a scrolling Column ([SheetColumn]) or a lazy item whose content
 * is a Column with the header above: the empty state's position inside its
 * parent is the header height. [chrome] = what is above that parent on screen
 * (a sheet's top gap and drag handle), [bottomInset] = what covers the bottom
 * (the floating tab bar, the column's bottom padding).
 */
@Composable
fun ScreenCentered(bottomInset: Dp = 0.dp, chrome: Dp = 0.dp, content: @Composable () -> Unit) {
    val view = LocalView.current
    var top by remember { mutableIntStateOf(0) }
    Layout(
        content = content,
        modifier = Modifier.fillMaxWidth().onGloballyPositioned { c ->
            // Position inside the parent column: stable while a sheet slides in
            // or the content scrolls, unlike a position on the window.
            val y = c.parentLayoutCoordinates?.localPositionOf(c, Offset.Zero)?.y?.roundToInt() ?: 0
            if (y != top) top = y
        },
    ) { measurables, constraints ->
        val p = measurables.first().measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
        val gap = 12.dp.roundToPx()
        val screen = view.rootView.height - chrome.roundToPx()
        val visible = screen - bottomInset.roundToPx()
        val height = max(p.height + 2 * gap, visible - top)
        // Centre of the content on the centre of what's visible, clamped under the header.
        val y = (visible / 2 - p.height / 2 - top).coerceIn(gap, height - p.height - gap)
        layout(constraints.maxWidth, height) { p.place(0, y) }
    }
}

/** Gap a [SheetHost] sheet leaves above its content on screen (status bar + drag handle). */
@Composable
fun sheetChrome(): Dp {
    val view = LocalView.current
    val density = view.resources.displayMetrics.density
    val insets = androidx.core.view.ViewCompat.getRootWindowInsets(view)
        ?.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars())
    val status = (insets?.top ?: 0) / density
    val nav = (insets?.bottom ?: 0) / density
    return (status + nav + 56f).dp
}

@Composable
private fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

private data class Stop(val angle: Float, val icon: ImageVector, val color: Color)

/** Soft glow, a dotted route with stops and a plane flying it, the icon on a
 *  floating white medallion. Tap it - the icon jumps. */
@Composable
private fun EmptyStateArt(icon: ImageVector, colors: List<Color>, size: Dp, still: Boolean, modifier: Modifier = Modifier) {
    val stops = remember {
        listOf(
            Stop(205f, Icons.Filled.Place, TnaColor.hands[0]),
            Stop(325f, Icons.Filled.PhotoCamera, TnaColor.hands[2]),
            Stop(95f, Icons.Filled.Favorite, TnaColor.hands[4]),
        )
    }
    val loop = rememberInfiniteTransition(label = "emptyArt")
    val plane by loop.animateFloat(0f, 360f, infiniteRepeatable(tween(12000, easing = LinearEasing)), label = "plane")
    val glow by loop.animateFloat(0f, 360f, infiniteRepeatable(tween(30000, easing = LinearEasing)), label = "glow")
    val bob by loop.animateFloat(-1f, 1f, infiniteRepeatable(tween(1900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "bob")
    val beat by loop.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(3100, easing = LinearEasing)), label = "beat")
    val planeTurn = if (still) 0f else plane
    val glowTurn = if (still) 0f else glow
    val float = if (still) 0f else bob
    val pulse = if (still) 0f else beat

    val jump = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    suspend fun bounce() {
        jump.animateTo(1.2f, spring(stiffness = 900f))
        jump.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 300f))
    }
    LaunchedEffect(Unit) { if (!still) { delay(250); bounce() } }

    val route = size * 0.42f
    Box(
        modifier.size(size).pointerInput(Unit) {
            detectTapGestures {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                scope.launch { bounce() }
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        // Glow in the logo's colours, slowly turning.
        Canvas(Modifier.fillMaxSize().graphicsLayer { rotationZ = glowTurn }) {
            val r = this.size.minDimension
            TnaColor.hands.take(3).forEachIndexed { i, c ->
                val a = i * 2 * PI / 3
                val centre = Offset(center.x + cos(a).toFloat() * r * 0.14f, center.y + sin(a).toFloat() * r * 0.14f)
                drawCircle(
                    Brush.radialGradient(listOf(c.copy(alpha = 0.5f), Color.Transparent), center = centre, radius = r * 0.38f),
                    radius = r * 0.38f, center = centre,
                )
            }
        }
        // The route.
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                TnaColor.ink.copy(alpha = 0.16f),
                radius = route.toPx(),
                style = Stroke(
                    width = 1.5.dp.toPx(), cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 6.dp.toPx())),
                ),
            )
        }
        // Stops along it, each breathing on its own beat.
        stops.forEachIndexed { i, stop ->
            val rad = stop.angle * PI / 180
            val s = 1f + sin(pulse + i * 1.7f) * 0.06f
            Box(
                Modifier
                    .offset(x = route * cos(rad).toFloat(), y = route * sin(rad).toFloat())
                    .graphicsLayer { scaleX = s; scaleY = s }
                    .size(size * 0.15f)
                    .shadow(4.dp, CircleShape, ambientColor = stop.color, spotColor = stop.color)
                    .clip(CircleShape)
                    .background(stop.color)
                    .border(size * 0.012f, Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(stop.icon, null, tint = Color.White, modifier = Modifier.size(size * 0.075f)) }
        }
        // The medallion with the screen's icon.
        Box(
            Modifier
                .offset(y = size * 0.02f * float)
                .size(size * 0.52f)
                .shadow(12.dp, CircleShape, ambientColor = TnaColor.ink.copy(alpha = 0.3f), spotColor = TnaColor.ink.copy(alpha = 0.3f))
                .clip(CircleShape)
                .background(TnaColor.surface)
                .border(size * 0.012f, Brush.linearGradient(colors.map { it.copy(alpha = 0.35f) }), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon, null, tint = Color.Black,
                modifier = Modifier
                    .size(size * 0.22f)
                    .graphicsLayer { scaleX = jump.value; scaleY = jump.value }
                    .gradientTint(colors),
            )
        }
        // The plane flying the route, on top of the stops. The Material plane
        // points up; at the top of a clockwise loop it heads right.
        Box(Modifier.fillMaxSize().graphicsLayer { rotationZ = planeTurn }, contentAlignment = Alignment.TopCenter) {
            Box(
                Modifier
                    .offset(y = size / 2 - route - size * 0.06f)
                    .size(size * 0.12f)
                    .clip(CircleShape)
                    .background(TnaColor.bg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Flight, null, tint = TnaColor.ink,
                    modifier = Modifier.size(size * 0.09f).graphicsLayer { rotationZ = 90f },
                )
            }
        }
    }
}

/** Paints whatever is drawn (an icon) with a diagonal gradient. */
private fun Modifier.gradientTint(colors: List<Color>): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithCache {
        val brush = Brush.linearGradient(colors, start = Offset.Zero, end = Offset(size.width, size.height))
        onDrawWithContent {
            drawContent()
            drawRect(brush, blendMode = BlendMode.SrcAtop)
        }
    }
