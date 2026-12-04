package com.travelneveralone.tna

import androidx.compose.ui.platform.LocalDensity
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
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
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.graphics.vector.VectorPainter
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Star
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.min

// Port of TNAiOS Core/DesignSystem/EmptyState.swift. Keep the two in step.
//
// One empty state for the whole app: a little animated travel scene around a
// medallion with the screen's icon (each screen picks its own [EmptyScene]: a
// plane on a route, a paper plane, walkers, clouds, stamps...), a poster-style
// title, a line of text and an optional CTA. Full size for a whole empty screen (wrap it in [ScreenCentered]),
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
    scene: EmptyScene = EmptyScene.Flight,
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
            scene = scene,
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

/** What moves around the medallion. One style everywhere, but every screen tells
 *  its own little story. Same list as iOS `EmptyScene`. */
enum class EmptyScene {
    /** A plane loops a dotted route with stops. Chats. */
    Flight,
    /** A paper plane draws an infinity, leaving a dotted trail. Private messages. */
    PaperPlane,
    /** Three travellers walk the route one after another. Group, companions. */
    People,
    /** Rings ripple out from the medallion - "we're here". Support, problems. */
    Pulse,
    /** Clouds drift past, the sun turns. News, trip programme. */
    Sky,
    /** A plane takes off along a dashed arc, again and again. Dates, bookings. */
    Takeoff,
    /** A tick ring sways like a compass needle, pins bob. Search, countries. */
    Compass,
    /** Sparkles twinkle around. Reviews, rating. */
    Stars,
    /** Stamps press down one after another. Passport. */
    Stamps,
}

/** Seconds since the art appeared, ticking every frame; stays 0 when motion is off. */
@Composable
private fun rememberSceneTime(still: Boolean): State<Float> = produceState(0f, still) {
    if (still) return@produceState
    val start = withFrameNanos { it }
    while (true) withFrameNanos { value = (it - start) / 1_000_000_000f }
}

private fun frac(x: Float) = x - floor(x)

/** Soft glow, the icon on a floating white medallion, and the scene around it.
 *  Tap it - the icon jumps. Time is read only while drawing, so nothing recomposes per frame. */
@Composable
private fun EmptyStateArt(icon: ImageVector, colors: List<Color>, scene: EmptyScene, size: Dp, still: Boolean, modifier: Modifier = Modifier) {
    val time = rememberSceneTime(still)
    val painters = ScenePainters(
        plane = rememberVectorPainter(Icons.Filled.Flight),
        paper = rememberVectorPainter(Icons.AutoMirrored.Filled.Send),
        pin = rememberVectorPainter(Icons.Filled.Place),
        camera = rememberVectorPainter(Icons.Filled.PhotoCamera),
        heart = rememberVectorPainter(Icons.Filled.Favorite),
        person = rememberVectorPainter(Icons.Filled.Person),
        cloud = rememberVectorPainter(Icons.Filled.Cloud),
        flag = rememberVectorPainter(Icons.Filled.Flag),
        mountain = rememberVectorPainter(Icons.Filled.Terrain),
        star = rememberVectorPainter(Icons.Filled.Star),
    )
    val tint = colors.last()
    // GraphicsLayerScope has its own `size`, so the bob amplitude is taken out here.
    val bobPx = with(LocalDensity.current) { (size * 0.02f).toPx() }

    val jump = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    suspend fun bounce() {
        jump.animateTo(1.2f, spring(stiffness = 900f))
        jump.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 300f))
    }
    LaunchedEffect(Unit) { if (!still) { delay(250); bounce() } }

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
        Canvas(Modifier.fillMaxSize()) {
            val t = time.value
            val r = this.size.minDimension
            rotate(t * 12f) {
                TnaColor.hands.take(3).forEachIndexed { i, c ->
                    val a = i * 2 * PI / 3
                    val centre = Offset(center.x + cos(a).toFloat() * r * 0.14f, center.y + sin(a).toFloat() * r * 0.14f)
                    drawCircle(
                        Brush.radialGradient(listOf(c.copy(alpha = 0.5f), Color.Transparent), center = centre, radius = r * 0.38f),
                        radius = r * 0.38f, center = centre,
                    )
                }
            }
        }
        Canvas(Modifier.fillMaxSize()) { sceneBack(scene, time.value, tint) }
        // The medallion with the screen's icon.
        Box(
            Modifier
                .graphicsLayer { translationY = sin(time.value * 1.6f) * bobPx }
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
        Canvas(Modifier.fillMaxSize()) { sceneFront(scene, time.value, tint, painters) }
    }
}

private class ScenePainters(
    val plane: VectorPainter, val paper: VectorPainter, val pin: VectorPainter, val camera: VectorPainter,
    val heart: VectorPainter, val person: VectorPainter, val cloud: VectorPainter, val flag: VectorPainter,
    val mountain: VectorPainter, val star: VectorPainter,
)

// MARK: - Drawing helpers

private fun DrawScope.polar(degrees: Float, r: Float): Offset {
    val rad = degrees * PI.toFloat() / 180f
    return Offset(center.x + cos(rad) * r, center.y + sin(rad) * r)
}

/** An icon of size [d] centred on [at], tinted, turned by [degrees]. */
private fun DrawScope.icon(p: VectorPainter, at: Offset, d: Float, color: Color, degrees: Float = 0f, alpha: Float = 1f) {
    withTransform({
        translate(at.x - d / 2, at.y - d / 2)
        rotate(degrees, pivot = Offset(d / 2, d / 2))
    }) {
        with(p) { draw(Size(d, d), alpha = alpha, colorFilter = ColorFilter.tint(color)) }
    }
}

/** A white-ringed coloured circle with a white icon - stops, travellers, pins. */
private fun DrawScope.badge(p: VectorPainter, at: Offset, d: Float, color: Color, scale: Float = 1f) {
    val s = size.minDimension
    val dd = d * scale
    drawCircle(color.copy(alpha = 0.3f), dd / 2, at + Offset(0f, 3.dp.toPx()))
    drawCircle(color, dd / 2, at)
    drawCircle(Color.White, dd / 2 - s * 0.006f, at, style = Stroke(s * 0.012f))
    icon(p, at, dd * 0.5f, Color.White)
}

private fun DrawScope.dashed(width: Float = 1.5.dp.toPx(), phase: Float = 0f) = Stroke(
    width = width, cap = StrokeCap.Round,
    pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 6.dp.toPx()), phase),
)

private fun DrawScope.route() {
    drawCircle(TnaColor.ink.copy(alpha = 0.16f), radius = size.minDimension * 0.42f, style = dashed())
}

/** Lemniscate of Bernoulli through the centre. */
private fun DrawScope.lemniscate(th: Float): Offset {
    val a = size.minDimension * 0.46f
    val d = 1 + sin(th) * sin(th)
    return Offset(center.x + a * cos(th) / d, center.y + a * sin(th) * cos(th) / d)
}

private val arcP0 = Offset(-0.48f, 0.32f)
private val arcC = Offset(-0.05f, -0.8f)
private val arcP1 = Offset(0.5f, -0.05f)

private fun DrawScope.onArc(u: Float): Offset {
    val s = size.minDimension
    val v = 1 - u
    val x = v * v * arcP0.x + 2 * v * u * arcC.x + u * u * arcP1.x
    val y = v * v * arcP0.y + 2 * v * u * arcC.y + u * u * arcP1.y
    return Offset(center.x + x * s, center.y + y * s)
}

private fun headingDeg(from: Offset, to: Offset) = atan2(to.y - from.y, to.x - from.x) * 180f / PI.toFloat()

/** Four-pointed sparkle. */
private fun DrawScope.sparkle(at: Offset, r: Float, color: Color, alpha: Float) {
    val k = r * 0.22f
    val path = Path().apply {
        moveTo(at.x, at.y - r)
        quadraticTo(at.x + k, at.y - k, at.x + r, at.y)
        quadraticTo(at.x + k, at.y + k, at.x, at.y + r)
        quadraticTo(at.x - k, at.y + k, at.x - r, at.y)
        quadraticTo(at.x - k, at.y - k, at.x, at.y - r)
        close()
    }
    drawPath(path, color, alpha = alpha)
}

// MARK: - Layers

private fun DrawScope.sceneBack(scene: EmptyScene, t: Float, tint: Color) {
    val s = size.minDimension
    when (scene) {
        EmptyScene.Flight, EmptyScene.People -> route()
        EmptyScene.PaperPlane -> {
            val path = Path()
            for (k in 0..120) {
                val p = lemniscate(k / 120f * 2 * PI.toFloat())
                if (k == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            }
            drawPath(path, TnaColor.ink.copy(alpha = 0.1f), style = dashed())
        }
        EmptyScene.Pulse -> repeat(3) { i ->
            val phase = frac(t / 2.4f + i / 3f)
            drawCircle(tint.copy(alpha = 0.4f * (1 - phase)), radius = s * (0.26f + phase * 0.23f), style = Stroke(s * 0.012f))
        }
        EmptyScene.Sky -> {
            val sun = Offset(center.x + s * 0.3f, center.y - s * 0.3f)
            rotate(t * 20f, pivot = sun) {
                repeat(8) { i ->
                    rotate(i * 45f, pivot = sun) {
                        drawLine(TnaColor.hands[1], Offset(sun.x, sun.y - s * 0.08f), Offset(sun.x, sun.y - s * 0.12f), strokeWidth = s * 0.018f, cap = StrokeCap.Round)
                    }
                }
            }
            drawCircle(TnaColor.hands[1], s * 0.06f, sun)
        }
        EmptyScene.Takeoff -> {
            val path = Path().apply {
                moveTo(center.x + arcP0.x * s, center.y + arcP0.y * s)
                quadraticTo(center.x + arcC.x * s, center.y + arcC.y * s, center.x + arcP1.x * s, center.y + arcP1.y * s)
            }
            drawPath(path, TnaColor.ink.copy(alpha = 0.16f), style = dashed(phase = -t * 12.dp.toPx()))
        }
        EmptyScene.Compass -> rotate(sin(t * 0.7f) * 28f) {   // sways like a needle settling
            repeat(36) { i ->
                val major = i % 9 == 0
                rotate(i * 10f) {
                    drawLine(
                        if (major) tint else TnaColor.ink.copy(alpha = 0.2f),
                        Offset(center.x, center.y - s * 0.39f), Offset(center.x, center.y - s * if (major) 0.45f else 0.42f),
                        strokeWidth = s * if (major) 0.016f else 0.008f, cap = StrokeCap.Round,
                    )
                }
            }
        }
        EmptyScene.Stars, EmptyScene.Stamps -> Unit
    }
}

private fun DrawScope.sceneFront(scene: EmptyScene, t: Float, tint: Color, p: ScenePainters) {
    val s = size.minDimension
    when (scene) {
        EmptyScene.Flight -> {
            listOf(Triple(205f, p.pin, TnaColor.hands[0]), Triple(325f, p.camera, TnaColor.hands[2]), Triple(95f, p.heart, TnaColor.hands[4]))
                .forEachIndexed { i, (a, ic, c) -> badge(ic, polar(a, s * 0.42f), s * 0.15f, c, 1f + sin(t * 2 + i * 1.7f) * 0.06f) }
            // Clockwise loop; the Material plane points up, so turn it onto the tangent.
            val a = t * 30f - 90f
            val at = polar(a, s * 0.42f)
            drawCircle(TnaColor.bg, s * 0.06f, at)
            icon(p.plane, at, s * 0.09f, TnaColor.ink, a + 180f)
        }
        EmptyScene.PaperPlane -> {
            val th = t * 0.9f
            for (k in 1 until 10) {
                val q = lemniscate(th - k * 0.11f)
                drawCircle(tint.copy(alpha = 0.55f * (1 - k / 10f)), s * 0.015f * (1 - k / 12f), q)
            }
            val here = lemniscate(th)
            icon(p.paper, here, s * 0.1f, TnaColor.ink, headingDeg(here, lemniscate(th + 0.01f)))
        }
        EmptyScene.People -> {
            val palette = listOf(TnaColor.hands[0], TnaColor.hands[2], TnaColor.hands[4])
            repeat(3) { i ->
                val hop = abs(sin(t * 5 + i * 0.9f)) * s * 0.022f
                badge(p.person, polar(t * 18f - 90f - i * 26f, s * 0.42f) - Offset(0f, hop), s * 0.14f, palette[i])
            }
        }
        EmptyScene.Pulse -> Unit
        EmptyScene.Sky -> {
            listOf(Triple(-0.12f, 0.05f, 0.1f to 0.17f), Triple(0.22f, 0.035f, 0.6f to 0.2f), Triple(0.34f, 0.06f, 0.95f to 0.13f))
                .forEach { (y, speed, startSize) ->
                    val (start, d) = startSize
                    val x = (frac(start + t * speed) * 1.3f - 0.65f) * s   // drifts left to right, wraps
                    val fade = ((s * 0.65f - abs(x)) / (s * 0.15f)).coerceIn(0f, 1f)
                    val at = Offset(center.x + x, center.y + y * s)
                    icon(p.cloud, at + Offset(0f, 2.dp.toPx()), s * d, TnaColor.ink, alpha = 0.12f * fade)
                    icon(p.cloud, at, s * d, Color.White, alpha = fade)
                }
        }
        EmptyScene.Takeoff -> {
            listOf(Triple(-0.32f, 0.38f, 0.13f), Triple(0.36f, 0.3f, 0.1f)).forEachIndexed { i, (x, y, d) ->
                val at = Offset(center.x + x * s, center.y + y * s + sin(t * 1.2f + i) * s * 0.01f)
                icon(p.cloud, at + Offset(0f, 2.dp.toPx()), s * d, TnaColor.ink, alpha = 0.12f)
                icon(p.cloud, at, s * d, Color.White)
            }
            val u = frac(t / 3.6f)
            val here = onArc(u)
            val heading = headingDeg(here, onArc(min(1f, u + 0.01f)))
            // Grows as it climbs towards you, fades in at the start and out at the end.
            icon(p.plane, here, s * 0.1f * (0.8f + 0.3f * u), TnaColor.ink, heading + 90f, alpha = sin(u * PI.toFloat()))
        }
        EmptyScene.Compass -> {
            badge(p.pin, polar(215f, s * 0.36f) - Offset(0f, abs(sin(t * 2.2f)) * s * 0.03f), s * 0.14f, TnaColor.hands[0])
            badge(p.flag, polar(330f, s * 0.36f) - Offset(0f, abs(sin(t * 2.2f + 1.4f)) * s * 0.03f), s * 0.13f, TnaColor.hands[2])
        }
        EmptyScene.Stars -> rotate(t * 6f) {
            listOf(-100f to (0.4f to 0.05f), -30f to (0.36f to 0.035f), 20f to (0.44f to 0.04f), 80f to (0.38f to 0.05f),
                140f to (0.43f to 0.035f), 190f to (0.37f to 0.045f), 250f to (0.45f to 0.03f))
                .forEachIndexed { i, (a, rr) ->
                    val (r, d) = rr
                    val twinkle = (sin(t * 2.2f + i * 1.3f) + 1) / 2
                    sparkle(polar(a, s * r), s * d * (0.55f + 0.45f * twinkle), if (i % 2 == 0) tint else TnaColor.hands[1], 0.35f + 0.65f * twinkle)
                }
        }
        EmptyScene.Stamps -> listOf(
            Triple(200f, p.mountain, TnaColor.hands[0] to -12f), Triple(330f, p.plane, TnaColor.hands[3] to 10f), Triple(90f, p.star, TnaColor.hands[4] to -6f),
        ).forEachIndexed { i, (a, ic, ct) ->
            val (c, tilt) = ct
            val phase = frac(t / 3f - i / 3f)
            val press = if (phase < 0.12f) 1 - phase / 0.12f else 0f   // slams down, then rests
            val at = polar(a, s * 0.4f)
            val d = s * 0.17f * (1 + 0.35f * press)
            rotate(tilt - press * 10f, pivot = at) {
                drawCircle(c.copy(alpha = 0.3f), d / 2, at + Offset(0f, (3 + press * 4).dp.toPx()))
                drawCircle(c, d / 2, at)
                drawCircle(Color.White.copy(alpha = 0.9f), d / 2 - s * 0.02f, at, style = Stroke(s * 0.008f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(s * 0.012f, s * 0.01f))))
                icon(ic, at, d * 0.42f, Color.White)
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
