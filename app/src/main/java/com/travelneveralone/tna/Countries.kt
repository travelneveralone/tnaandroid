package com.travelneveralone.tna

import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FlightTakeoff
import android.graphics.Paint
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.hypot

// Port of TNAiOS Countries/ (CountriesMapView, InteractiveWorldMap, CountriesViewModel):
// «Мои страны», Polarsteps-inspired - dark interactive map with flag pins, stat
// tiles, continents, collected flags, wishlist, and a checklist with one-tap statuses.

/// Pure rules of the countries screen: auto-TNA, counters, filters.
object CountryMapRules {
    /// A country visited with TNA counts as «был» unless the person set something else.
    fun display(statuses: Map<String, CountryStatus>, tna: Set<String>): Map<String, CountryStatus> =
        statuses + tna.filter { it !in statuses }.associateWith { CountryStatus.Visited }

    fun beenCount(statuses: Map<String, CountryStatus>, tna: Set<String>): Int =
        display(statuses, tna).values.count { it.isBeen }

    fun wantsCount(statuses: Map<String, CountryStatus>): Int = statuses.values.count { it == CountryStatus.Wants }

    /// One tap on a status button: picks it, or clears it when it's already on.
    fun toggled(current: CountryStatus?, tapped: CountryStatus): CountryStatus? = if (current == tapped) null else tapped

    /// Flags for «Собранные флаги» (been + lives) and «Хочу посетить», alphabetical.
    fun beenCodes(display: Map<String, CountryStatus>): List<String> =
        allCountries.map { it.first }.filter { display[it]?.isBeen == true }

    fun wantsCodes(display: Map<String, CountryStatus>): List<String> =
        allCountries.map { it.first }.filter { display[it] == CountryStatus.Wants }

    /// The checklist. An active search looks across every country regardless of
    /// the scope and continent chips; clearing it brings them back.
    fun filtered(
        all: List<Pair<String, String>>,
        display: Map<String, CountryStatus>,
        scope: CountryListScope,
        continent: Continent?,
        search: String,
        tna: Set<String> = emptySet(),
    ): List<Pair<String, String>> {
        val q = search.trim().lowercase()
        if (q.isNotEmpty()) return all.filter { it.second.lowercase().contains(q) }
        return all.filter { (code, _) ->
            (continent == null || Continent.byCode[code] == continent) && when (scope) {
                CountryListScope.All -> true
                CountryListScope.Mine -> display[code]?.isBeen == true
                CountryListScope.Tna -> code in tna
                CountryListScope.Wants -> display[code] == CountryStatus.Wants
            }
        }
    }

    val allCountries: List<Pair<String, String>> by lazy {
        val collator = java.text.Collator.getInstance(java.util.Locale("ru"))
        CountryNamesRU.map.entries.map { it.key to it.value }.sortedWith(compareBy(collator) { it.second })
    }
}

private val ocean = Color.hex(0x24304F)
private val land = Color.hex(0x46537A)
/// Warm light along the inside of a border - marks TNA countries and the
/// selected one instead of a hard white outline (iOS: WorldMapPalette.glow).
private val glowTint = Color.hex(0xFFEEDD)
/// Veil over the rest of the map while a country is selected.
private val veil = Color.hex(0x151C30).copy(alpha = 0.5f)
private val StatusOrder = listOf(CountryStatus.Visited, CountryStatus.Lives, CountryStatus.Wants)
private val CountryStatus.icon: ImageVector
    get() = when (this) {
        CountryStatus.Lives -> Icons.Filled.Home
        CountryStatus.Visited -> Icons.Filled.Check
        CountryStatus.Wants -> Icons.Filled.Star
    }

/// Draws the map for one camera: countries by status, borders, selection, dots
/// for countries too small to see, flag pins for the ones you've been to
/// (biggest first, skipping pins that would overlap - zoom in and more appear).
@Composable
private fun WorldMapCanvas(
    countries: List<GeoCountry>,
    statuses: Map<String, CountryStatus>,
    tna: Set<String>,
    selected: String?,
    camera: WorldMapCamera,
    modifier: Modifier = Modifier,
) {
    val flagPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER } }
    Canvas(modifier) {
        drawRect(ocean)
        val w = size.width
        val h = size.height
        val (sx, _) = camera.scale(w, h)
        fun vx(u: Float) = camera.toViewX(u, w, h)
        fun vy(u: Float) = camera.toViewY(u, w, h)
        fun pathOf(c: GeoCountry) = Path().apply {
            c.unitRings.forEach { r ->
                var i = 0
                while (i < r.size) {
                    if (i == 0) moveTo(vx(r[i]), vy(r[i + 1])) else lineTo(vx(r[i]), vy(r[i + 1]))
                    i += 2
                }
                close()
            }
        }
        val pad = 4f
        fun visible(c: GeoCountry) = vx(c.maxX) >= -pad && vx(c.minX) <= w + pad && vy(c.maxY) >= -pad && vy(c.minY) <= h + pad
        val border = Stroke(0.6.dp.toPx())
        val wantsColor = Color.hex(CountryStatus.Wants.color)
        val dashed = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx())))

        // A soft band of light just inside the border: stacked translucent
        // strokes, clipped to the country (no blur - works on every API level).
        fun innerGlow(path: Path) = clipPath(path) {
            listOf(9f, 6f, 3.5f).forEach { drawPath(path, glowTint.copy(alpha = 0.1f), style = Stroke(it.dp.toPx())) }
        }
        fun drawCountry(c: GeoCountry, path: Path) {
            when (val s = statuses[c.code]) {
                CountryStatus.Wants -> { drawPath(path, land); drawPath(path, wantsColor.copy(alpha = 0.5f)) }
                null -> drawPath(path, land)
                else -> drawPath(path, Color.hex(s.color))
            }
            // Glow goes under the border so the border stays crisp.
            if (c.code in tna) innerGlow(path)
            drawPath(path, ocean, style = border)
            if (statuses[c.code] == CountryStatus.Wants) drawPath(path, wantsColor, style = dashed)
        }

        countries.forEach { c ->
            if (c.unitRings.isEmpty() || !visible(c)) return@forEach
            drawCountry(c, pathOf(c))
        }
        // Selection: a spotlight - the rest of the map is veiled, the country
        // stays bright, lifted by a soft shadow and lit from inside.
        countries.firstOrNull { it.code == selected && it.unitRings.isNotEmpty() }?.let { c ->
            val path = pathOf(c)
            val outside = Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(Rect(0f, 0f, w, h))
                addPath(path)
            }
            drawPath(outside, veil)
            listOf(1f to 6f, 2f to 4f, 3f to 2f).forEach { (dy, width) ->
                translate(top = dy.dp.toPx()) { drawPath(path, Color.Black.copy(alpha = 0.1f), style = Stroke(width.dp.toPx())) }
            }
            drawCountry(c, path)
            innerGlow(path)
        }

        val marked = countries.filter { statuses[it.code] != null || it.code == selected }.sortedByDescending { it.area }
        marked.filter { it.width * sx < 6.dp.toPx() }.forEach { c ->
            val p = Offset(vx(c.labelX), vy(c.labelY))
            if (p.x !in 0f..w || p.y !in 0f..h) return@forEach
            drawCircle(statuses[c.code]?.let { Color.hex(it.color) } ?: Color.White, 4.dp.toPx(), p)
            drawCircle(Color.White, 4.dp.toPx(), p, style = Stroke(1.5.dp.toPx()))
        }
        val placed = mutableListOf<Offset>()
        val pins = marked.filter { statuses[it.code]?.isBeen == true || it.code == selected }
        (pins.filter { it.code == selected } + pins.filter { it.code != selected }).forEach { c ->
            val p = Offset(vx(c.labelX), vy(c.labelY))
            if (p.x !in 0f..w || p.y !in 0f..h) return@forEach
            if (c.code != selected && placed.any { (it - p).getDistance() < 24.dp.toPx() }) return@forEach
            placed += p
            drawFlagPin(CountryFlags.flagOfCode(c.code), p, flagPaint)
        }
    }
}

private fun DrawScope.drawFlagPin(flag: String, p: Offset, paint: Paint) {
    val r = 11.dp.toPx()
    drawCircle(Color.Black.copy(alpha = 0.25f), r + 1.dp.toPx(), p + Offset(0f, 1.dp.toPx()))
    drawCircle(Color.White, r, p)
    paint.textSize = 14.dp.toPx()
    drawIntoCanvas { it.nativeCanvas.drawText(flag, p.x, p.y + paint.textSize * 0.36f, paint) }
}

/// The map with gestures and controls. Selection is owned by the caller, so the
/// country card can live below the map (inline) or over it (full screen).
@Composable
private fun InteractiveWorldMap(
    statuses: Map<String, CountryStatus>,
    tna: Set<String>,
    selected: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
    onExpand: (() -> Unit)? = null,
    showsLegend: Boolean = true,
) {
    val context = LocalContext.current
    var countries by remember { mutableStateOf<List<GeoCountry>>(emptyList()) }
    LaunchedEffect(Unit) { countries = withContext(Dispatchers.Default) { WorldAtlas.load(context) } }
    var camera by remember { mutableStateOf(WorldMapCamera()) }
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    val scope = rememberCoroutineScope()
    val w = viewSize.width.toFloat()
    val h = viewSize.height.toFloat()

    fun glide(target: WorldMapCamera) {
        val from = camera
        scope.launch { animate(0f, 1f, animationSpec = spring(dampingRatio = 0.9f, stiffness = 300f)) { v, _ -> camera = WorldMapCamera.lerp(from, target, v) } }
    }

    // Box around everything marked - the target of «к моим странам».
    val markedBox = remember(statuses, countries) {
        countries.filter { statuses[it.code] != null }.takeIf { it.isNotEmpty() }?.let { list ->
            floatArrayOf(list.minOf { it.minX }, list.minOf { it.minY }, list.maxOf { it.maxX }, list.maxOf { it.maxY })
        }
    }

    // Small countries (Malta, San Marino) win when the finger is right on their
    // dot - otherwise a tap on San Marino would always pick Italy (TNA-139: a tap
    // only selects; the status changes on the card, which names the country first).
    fun select(at: Offset) {
        val (sx, _) = camera.scale(w, h)
        val near = countries.filter { CountryNamesRU.map.containsKey(it.code) }.map {
            it to hypot((camera.toViewX(it.labelX, w, h) - at.x).toDouble(), (camera.toViewY(it.labelY, w, h) - at.y).toDouble()).toFloat()
        }
        val density = context.resources.displayMetrics.density
        val hit = near.filter { it.first.width * sx < 14 * density && it.second < 16 * density }.minByOrNull { it.second }?.first
            ?: WorldAtlas.countryAt(countries, camera.toUnitX(at.x, w, h), camera.toUnitY(at.y, w, h))
            ?: near.filter { it.second < 24 * density }.minByOrNull { it.second }?.first
        onSelect(if (hit?.code == selected) null else hit?.code)
    }

    Box(modifier.clip(RoundedCornerShape(24.dp)).semantics { contentDescription = "Карта стран" }) {
        WorldMapCanvas(
            countries, statuses, tna, selected, camera,
            Modifier.fillMaxSize()
                .onSizeChanged { viewSize = it; camera = camera.clamped(it.width.toFloat(), it.height.toFloat()) }
                // Two fingers zoom and pan; one finger pans only once zoomed in -
                // at the whole-world zoom it belongs to the page scroll.
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.count { it.pressed }
                            val sw = size.width.toFloat()
                            val sh = size.height.toFloat()
                            if (pressed >= 2) {
                                val c = event.calculateCentroid()
                                val pan = event.calculatePan()
                                camera = camera.zoomed(event.calculateZoom(), c.x, c.y, sw, sh).panned(pan.x, pan.y, sw, sh)
                                event.changes.forEach { it.consume() }
                            } else if (pressed == 1 && camera.zoom > 1.01f) {
                                val pan = event.calculatePan()
                                if (pan != Offset.Zero) {
                                    camera = camera.panned(pan.x, pan.y, sw, sh)
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
                .pointerInput(countries, selected, viewSize) {
                    detectTapGestures(
                        onDoubleTap = { glide(camera.zoomed(2.2f, it.x, it.y, size.width.toFloat(), size.height.toFloat())) },
                        onTap = { select(it) },
                    )
                },
        )
        Column(Modifier.align(Alignment.TopEnd).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (onExpand != null) {
                MapButton(Icons.Filled.OpenInFull, "На весь экран", onClick = onExpand)
                Spacer(Modifier.height(4.dp))
            }
            MapButton(Icons.Filled.Add, "Приблизить", enabled = camera.zoom < WorldMapCamera.MAX_ZOOM - 0.01f) {
                glide(camera.zoomed(2f, w / 2, h / 2, w, h))
            }
            MapButton(Icons.Filled.Remove, "Отдалить", enabled = camera.zoom > 1.01f) {
                glide(camera.zoomed(0.5f, w / 2, h / 2, w, h))
            }
            markedBox?.let { b ->
                MapButton(Icons.Filled.GpsFixed, "К моим странам") {
                    val target = WorldMapCamera.fitting(b[0], b[1], b[2], b[3], w, h)
                    // Already framed → a second press goes back to the whole world.
                    val framed = kotlin.math.abs(camera.zoom - target.zoom) < 0.05f &&
                        hypot((camera.cx - target.cx).toDouble(), (camera.cy - target.cy).toDouble()) < 0.01
                    glide(if (framed) WorldMapCamera() else target)
                }
            }
        }
        if (showsLegend) {
            Row(
                Modifier.align(Alignment.BottomStart).padding(10.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.25f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusOrder.forEach { s ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(Color.hex(s.color)))
                        Spacer(Modifier.width(4.dp))
                        Text(s.title, color = Color.White.copy(alpha = 0.85f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(Color.hex(CountryStatus.Visited.color)).border(2.dp, glowTint.copy(alpha = 0.8f), CircleShape))
                    Spacer(Modifier.width(4.dp))
                    Text("TNA", color = Color.White.copy(alpha = 0.85f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun MapButton(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.size(34.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f))
            .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .pressable(0.9f, enabled = enabled, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
}

/// A flag in a circle, Polarsteps-style.
@Composable
fun FlagCircle(code: String, size: Int = 40, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size.dp).clip(CircleShape).background(TnaColor.bg).border(1.dp, TnaColor.ink.copy(alpha = 0.08f), CircleShape)
            .semantics { contentDescription = CountryNamesRU.map[code] ?: code },
        contentAlignment = Alignment.Center,
    ) {
        Text(CountryFlags.flagOfCode(code), fontSize = (size * 1.2f).sp, maxLines = 1, softWrap = false)
    }
}

/// The tapped country: flag, name, continent, and (own map) one-tap status buttons.
@Composable
private fun CountryCard(
    code: String,
    status: CountryStatus?,
    shown: CountryStatus?,
    withTna: Boolean,
    editable: Boolean,
    onToggle: (CountryStatus) -> Unit,
    onClose: () -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(TnaColor.surface).border(1.dp, TnaColor.stroke, shape).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FlagCircle(code, 40)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(CountryNamesRU.map[code] ?: code, color = TnaColor.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Row {
                    Continent.byCode[code]?.let { Text(it.title, color = TnaColor.subtle, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                    if (withTna) {
                        Text(" · был с TNA", color = TnaColor.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    } else if (shown != null && !editable) {
                        Text(" · ${shown.title.lowercase()}", color = Color.hex(shown.color), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Box(
                Modifier.size(30.dp).clip(CircleShape).background(TnaColor.bg).pressable(0.9f, onClick = onClose)
                    .semantics { contentDescription = "Закрыть" },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Close, null, tint = TnaColor.subtle, modifier = Modifier.size(14.dp)) }
        }
        if (editable) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusOrder.forEach { s ->
                    val on = status == s
                    val fg = if (on) (if (s == CountryStatus.Lives) TnaColor.ink else Color.White) else TnaColor.ink
                    Row(
                        Modifier.weight(1f).clip(CircleShape).background(if (on) Color.hex(s.color) else TnaColor.bg)
                            .border(1.dp, if (on) Color.Transparent else TnaColor.stroke, CircleShape)
                            .pressable(0.95f) { onToggle(s) }.padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(s.icon, null, tint = fg, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(s.title, color = fg, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// MARK: - Blocks

@Composable
private fun SectionTitle(text: String, trailing: String? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Text(text.uppercase(), style = displayStyle(20), modifier = Modifier.weight(1f))
        trailing?.let { Text(it, color = TnaColor.subtle, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
    }
}

/// «49 стран» + «25% мира» hero tiles and a row of smaller counters.
@Composable
private fun StatTiles(stats: CountryStats, tnaCount: Int, compact: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val shape = RoundedCornerShape(22.dp)
            Box(Modifier.weight(1f).fillMaxHeight().clip(shape).background(TnaColor.accentBrush).padding(16.dp)) {
                Column {
                    Text("${stats.been}", style = displayStyle(if (compact) 34 else 46, Color.White))
                    Text(pluralRU(stats.been, "страна", "страны", "стран"), color = Color.White.copy(alpha = 0.9f), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
                Icon(Icons.Filled.Flag, null, tint = Color.White.copy(alpha = 0.35f), modifier = Modifier.align(Alignment.TopEnd).size(20.dp))
            }
            Row(
                Modifier.weight(1f).fillMaxHeight().clip(shape).background(TnaColor.ink).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val ring = if (compact) 34.dp else 44.dp
                Canvas(Modifier.size(ring)) {
                    val stroke = 6.dp.toPx()
                    val inset = stroke / 2
                    val arcSize = Size(size.width - stroke, size.height - stroke)
                    drawArc(Color.White.copy(alpha = 0.15f), 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                    drawArc(TnaColor.hands[2], -90f, 360f * stats.worldPercent / 100f, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("${stats.worldPercent}%", style = displayStyle(if (compact) 28 else 34, Color.White))
                    Text("мира", color = Color.White.copy(alpha = 0.8f), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SmallStat("${stats.continentsVisited} из 7", "континентов", Icons.Filled.Public, TnaColor.ink, Modifier.weight(1f))
            SmallStat("$tnaCount", "с TNA", Icons.Filled.Flight, TnaColor.accent, Modifier.weight(1f))
            SmallStat("${stats.wants}", "хочу", Icons.Filled.Star, Color.hex(0x4FA58E), Modifier.weight(1f))
        }
    }
}

@Composable
private fun SmallStat(value: String, title: String, icon: ImageVector, color: Color, modifier: Modifier) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.clip(shape).background(TnaColor.surface).border(1.dp, TnaColor.stroke, shape).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(14.dp))
        Text(value, style = displayStyle(20))
        Text(title, color = TnaColor.subtle, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/// «Ты в топ 5%» among TNA travellers, or how many countries are left to the
/// next step. A personal cheer-up: there is no list of places anywhere.
@Composable
private fun TravellerRankCard(standing: TravellerRank.Standing) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(TnaColor.surface).border(1.dp, TnaColor.stroke, shape).padding(16.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(TnaColor.accentBrush), contentAlignment = Alignment.Center) {
            Icon(if (standing.top == null) Icons.Filled.Flag else Icons.Filled.EmojiEvents, null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(standing.headline, style = displayStyle(if (standing.top == null) 18 else 22))
            Text("среди путешественников TNA по числу стран", color = TnaColor.subtle, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            standing.goal?.let { Text(it, color = TnaColor.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

/// One bar per continent: «Европа 30 из 52». Untouched ones stay grey.
@Composable
private fun ContinentsBlock(stats: CountryStats) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle("Континенты", "${stats.continentsVisited} из 7")
        val shape = RoundedCornerShape(20.dp)
        Column(
            Modifier.fillMaxWidth().clip(shape).background(TnaColor.surface).border(1.dp, TnaColor.stroke, shape).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Continent.entries.forEach { c ->
                val been = stats.perContinent[c] ?: 0
                val total = Continent.totals[c] ?: 1
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row {
                        Text(c.title, color = if (been > 0) TnaColor.ink else TnaColor.subtle, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text("$been из $total", color = TnaColor.subtle, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    BoxWithConstraints(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(TnaColor.ink.copy(alpha = 0.07f))) {
                        if (been > 0) {
                            Box(Modifier.width(maxOf(8.dp, maxWidth * (been.toFloat() / total))).fillMaxHeight().clip(CircleShape).background(TnaColor.accentBrush))
                        }
                    }
                }
            }
        }
    }
}

/// A grid of circle flags. Tapping one selects that country on the map.
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlagsBlock(title: String, codes: List<String>, empty: String, onTap: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle(title, codes.takeIf { it.isNotEmpty() }?.size?.toString())
        if (codes.isEmpty()) {
            Text(empty, color = TnaColor.subtle, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        } else {
            val shape = RoundedCornerShape(20.dp)
            FlowRow(
                Modifier.fillMaxWidth().clip(shape).background(TnaColor.surface).border(1.dp, TnaColor.stroke, shape).padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                codes.forEach { code -> FlagCircle(code, 40, Modifier.pressable(0.9f) { onTap(code) }) }
            }
        }
    }
}

// MARK: - Screens

/// Someone else's countries in their mini-profile: stats, read-only map, flags.
@Composable
fun CountriesCompact(statuses: Map<String, CountryStatus>, tna: Set<String>) {
    val display = CountryMapRules.display(statuses, tna)
    var selected by remember { mutableStateOf<String?>(null) }
    var full by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StatTiles(CountryStats.of(display), tna.size, compact = true)
        InteractiveWorldMap(display, tna, selected, { selected = it }, Modifier.fillMaxWidth().aspectRatio(1.55f), onExpand = { full = true })
        SelectedCard(selected, statuses, display, tna, editable = false, onToggle = { _, _ -> }) { selected = null }
        CountryMapRules.beenCodes(display).takeIf { it.isNotEmpty() }?.let { codes -> FlagsBlock("Флаги", codes, "") { selected = it } }
    }
    if (full) CountryMapFullScreen(statuses, tna, editable = false, onToggle = { _, _ -> }) { full = false }
}

@Composable
private fun SelectedCard(
    selected: String?,
    statuses: Map<String, CountryStatus>,
    display: Map<String, CountryStatus>,
    tna: Set<String>,
    editable: Boolean,
    onToggle: (String, CountryStatus) -> Unit,
    onClose: () -> Unit,
) {
    AnimatedVisibility(selected != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        val code = selected ?: return@AnimatedVisibility
        CountryCard(code, statuses[code], display[code], code in tna, editable, { onToggle(code, it) }, onClose)
    }
}

@Composable
fun CountriesSheet(app: AppModel) {
    var search by remember { mutableStateOf("") }
    var scope by remember { mutableStateOf(CountryListScope.All) }
    var continent by remember { mutableStateOf<Continent?>(null) }
    var selected by remember { mutableStateOf<String?>(null) }
    var full by remember { mutableStateOf(false) }
    var mapTop by remember { mutableFloatStateOf(0f) }
    val scroll = rememberScrollState()
    val coroutines = rememberCoroutineScope()
    LaunchedEffect(Unit) { app.loadCountries() }
    fun toggle(code: String, s: CountryStatus) {
        val c = code.uppercase()
        val next = CountryMapRules.toggled(app.countries[c], s)
        app.countries = if (next == null) app.countries - c else app.countries + (c to next)
        app.launch { app.repo.setCountry(c, next) }
    }
    // Selects a country from a flag or a list row and scrolls up to the map, where its card opens.
    fun show(code: String) {
        selected = code
        coroutines.launch { scroll.animateScrollTo(mapTop.toInt()) }
    }
    val display = CountryMapRules.display(app.countries, app.tnaCountryCodes)
    val stats = CountryStats.of(display)
    Column(
        Modifier.fillMaxWidth().verticalScroll(scroll).padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        Column(Modifier.padding(end = 40.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("МОИ СТРАНЫ", style = displayStyle(30))
            Text(
                "Где был, где живёшь и куда мечтаешь. Нажми на страну на карте или найди её в списке ниже.",
                color = TnaColor.subtle, fontSize = 14.sp, fontWeight = FontWeight.Medium,
            )
        }
        Column(Modifier.onGloballyPositioned { mapTop = it.positionInParent().y }, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            InteractiveWorldMap(display, app.tnaCountryCodes, selected, { selected = it }, Modifier.fillMaxWidth().aspectRatio(1.55f), onExpand = { full = true })
            SelectedCard(selected, app.countries, display, app.tnaCountryCodes, editable = true, onToggle = ::toggle) { selected = null }
        }
        StatTiles(stats, app.tnaCountryCodes.size)
        val standing = app.travellerRank.standing(stats.been)
        // Keep the last card on screen while it animates away.
        var shownStanding by remember { mutableStateOf(standing) }
        if (standing != null) shownStanding = standing
        AnimatedVisibility(standing != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            shownStanding?.let { TravellerRankCard(it) }
        }
        ContinentsBlock(stats)
        FlagsBlock("Собранные флаги", CountryMapRules.beenCodes(display), "Отметь страны, где ты был, - здесь появятся их флаги.", ::show)
        CountryMapRules.wantsCodes(display).takeIf { it.isNotEmpty() }?.let { FlagsBlock("Хочу посетить", it, "", ::show) }

        // Checklist.
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionTitle("Отметить страны")
            SearchBox(search) { search = it }
            Row(
                Modifier.horizontalScroll(rememberScrollState()).graphicsLayer { alpha = if (search.isBlank()) 1f else 0.4f },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CountryListScope.entries.forEach { s -> Chip(s.title, scope == s, dark = true) { scope = s } }
                Box(Modifier.width(1.dp).height(22.dp).background(TnaColor.stroke))
                Chip("Все континенты", continent == null) { continent = null }
                Continent.entries.forEach { c -> Chip(c.title, continent == c) { continent = if (continent == c) null else c } }
            }
            val items = CountryMapRules.filtered(CountryMapRules.allCountries, display, scope, continent, search, app.tnaCountryCodes)
            if (items.isEmpty()) {
                // Its own scene per chip.
                val pad = Modifier.padding(vertical = 16.dp)
                when (scope) {
                    CountryListScope.Wants -> EmptyState(Icons.Filled.Favorite, "Список «Хочу» пуст", "Отмечай страны мечты - потом подберём под них тур", compact = true, scene = EmptyScene.Stars, modifier = pad)
                    CountryListScope.Tna -> EmptyState(Icons.Filled.FlightTakeoff, "Стран с TNA пока нет", "Первый тур с нами - и здесь появится первый флаг", compact = true, scene = EmptyScene.Stamps, modifier = pad)
                    else -> EmptyState(Icons.Filled.Public, "Ничего не нашлось", "Проверь, нет ли опечатки, или сбрось фильтр", compact = true, scene = EmptyScene.Compass, modifier = pad)
                }
            }
            items.forEach { (code, name) ->
                CountryRow(code, name, app.countries[code], display[code], code in app.tnaCountryCodes, onOpen = { show(code) }) { toggle(code, it) }
            }
        }
    }
    if (full) {
        CountryMapFullScreen(app.countries, app.tnaCountryCodes, editable = true, onToggle = ::toggle) { full = false }
    }
}

@Composable
private fun Chip(title: String, on: Boolean, dark: Boolean = false, onClick: () -> Unit) {
    val fill = when {
        !on -> TnaColor.surface
        dark -> TnaColor.ink
        else -> TnaColor.accent.copy(alpha = 0.16f)
    }
    Text(
        title,
        color = if (on) (if (dark) Color.White else TnaColor.ink) else TnaColor.subtle,
        fontSize = 13.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.pressable(0.95f, onClick = onClick).clip(CircleShape).background(fill)
            .border(1.dp, if (on) Color.Transparent else TnaColor.stroke, CircleShape)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    )
}

@Composable
private fun SearchBox(value: String, onChange: (String) -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(TnaColor.surface).border(1.dp, TnaColor.stroke, shape).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(sfIcon("magnifyingglass"), null, tint = TnaColor.subtle, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text("Поиск страны", color = TnaColor.subtle.copy(alpha = 0.6f), fontSize = 16.sp)
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(color = TnaColor.ink, fontSize = 16.sp),
                cursorBrush = SolidColor(TnaColor.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            Icon(
                Icons.Filled.Cancel, "Очистить", tint = TnaColor.subtle,
                modifier = Modifier.size(18.dp).pressable(0.9f) { onChange("") },
            )
        }
    }
}

/// Flag, name, continent, and three one-tap status buttons. A status that comes
/// only from a TNA trip shows as a ring, not a fill.
@Composable
private fun CountryRow(
    code: String,
    name: String,
    status: CountryStatus?,
    shown: CountryStatus?,
    tna: Boolean,
    onOpen: () -> Unit,
    onToggle: (CountryStatus) -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(TnaColor.surface).border(1.dp, TnaColor.stroke, shape)
            .pressable(0.99f, onClick = onOpen).padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FlagCircle(code, 34)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, color = TnaColor.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Row {
                Continent.byCode[code]?.let { Text(it.title, color = TnaColor.subtle, fontSize = 12.sp, fontWeight = FontWeight.Medium) }
                if (tna) Text(" · с TNA", color = TnaColor.accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }
        Spacer(Modifier.width(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            StatusOrder.forEach { s ->
                val on = status == s
                val auto = status == null && shown == s
                val color = Color.hex(s.color)
                Box(
                    Modifier.size(32.dp).clip(CircleShape).background(if (on) color else TnaColor.bg)
                        .border(1.5.dp, if (auto) color else Color.Transparent, CircleShape)
                        .pressable(0.88f) { onToggle(s) }
                        .semantics { contentDescription = s.title },
                    contentAlignment = Alignment.Center,
                ) {
                    val tint = when {
                        on -> if (s == CountryStatus.Lives) TnaColor.ink else Color.White
                        auto -> color
                        else -> TnaColor.subtle.copy(alpha = 0.6f)
                    }
                    Icon(s.icon, null, tint = tint, modifier = Modifier.size(14.dp))
                }
            }
        }
    }
}

/// The same map on the whole screen; the country card floats over it.
@Composable
private fun CountryMapFullScreen(
    statuses: Map<String, CountryStatus>,
    tna: Set<String>,
    editable: Boolean,
    onToggle: (String, CountryStatus) -> Unit,
    onDismiss: () -> Unit,
) {
    var selected by remember { mutableStateOf<String?>(null) }
    val display = CountryMapRules.display(statuses, tna)
    val stats = CountryStats.of(display)
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(ocean)) {
            InteractiveWorldMap(display, tna, selected, { selected = it }, Modifier.fillMaxSize().statusBarsPadding().padding(top = 56.dp))
            Text(
                "${stats.been} ${pluralRU(stats.been, "страна", "страны", "стран")} · ${stats.worldPercent}% мира",
                color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.statusBarsPadding().padding(start = 20.dp, top = 16.dp),
            )
            Box(
                Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 10.dp, end = 16.dp).size(34.dp).clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f)).pressable(0.9f, onClick = onDismiss)
                    .semantics { contentDescription = "Закрыть" },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Close, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
            Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp)) {
                SelectedCard(selected, statuses, display, tna, editable, onToggle) { selected = null }
            }
        }
    }
}

/// «Мои страны» on the passport: headline numbers and the first flags; opens the sheet.
@Composable
fun CountriesPassportCard(
    statuses: Map<String, CountryStatus>,
    tna: Set<String>,
    rank: TravellerRank = TravellerRank.empty,
    onOpen: () -> Unit,
) {
    val display = CountryMapRules.display(statuses, tna)
    val stats = CountryStats.of(display)
    val top = rank.standing(stats.been)?.top
    val codes = CountryMapRules.beenCodes(display)
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier.padding(horizontal = 20.dp).fillMaxWidth().pressable(0.98f, onClick = onOpen).clip(shape).background(TnaColor.ink).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("МОИ СТРАНЫ", style = displayStyle(20, Color.White), modifier = Modifier.weight(1f))
            Icon(Icons.Filled.ChevronRight, null, tint = Color.White.copy(alpha = 0.7f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            PassportFigure("${stats.been}", pluralRU(stats.been, "страна", "страны", "стран"))
            PassportFigure("${stats.worldPercent}%", "мира")
            PassportFigure("${stats.continentsVisited}", "из 7 континентов")
        }
        if (top != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.EmojiEvents, null, tint = TnaColor.hands[2], modifier = Modifier.size(16.dp))
                Text("Топ $top% путешественников TNA", color = TnaColor.hands[2], fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (codes.isEmpty()) {
            Text("Отметь, где ты уже был, - соберёшь флаги и процент мира.", color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
        } else {
            Row {
                codes.take(9).forEachIndexed { i, code ->
                    FlagCircle(code, 32, Modifier.offset(x = (-8 * i).dp).border(2.dp, TnaColor.ink, CircleShape))
                }
                if (codes.size > 9) {
                    Box(
                        Modifier.offset(x = (-8 * 9).dp).size(32.dp).clip(CircleShape).background(Color.White).border(2.dp, TnaColor.ink, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Text("+${codes.size - 9}", color = TnaColor.ink, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold) }
                }
            }
        }
    }
}

@Composable
private fun PassportFigure(value: String, title: String) {
    Column {
        Text(value, style = displayStyle(30, Color.White))
        Text(title, color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}
