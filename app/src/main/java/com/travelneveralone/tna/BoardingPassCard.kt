package com.travelneveralone.tna

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * «С TNA» on the passport as a boarding pass - a thing from a trip, not a
 * dashboard of equal tiles, and never confused with «Мои страны» above.
 * Field names are nominative plurals («Туры», «Страны») like on a real pass,
 * so they never have to agree with the number. iOS twin: BoardingPassCard.swift.
 */
@Composable
fun BoardingPassCard(stats: List<StatItem>, onPickTour: () -> Unit) {
    fun value(key: String) = stats.firstOrNull { it.many == key }?.value ?: 0
    val tours = value("Туров")
    val countries = value("Стран")
    val days = value("Дней в пути")
    val km = value("Километров")
    val altitude = value("Высшая точка")
    val shape = RoundedCornerShape(18.dp)

    Column(
        Modifier.padding(horizontal = 20.dp).fillMaxWidth()
            .clip(shape).background(TnaColor.surface).border(1.dp, TnaColor.stroke, shape)
    ) {
        Row(
            Modifier.fillMaxWidth().background(TnaColor.accentBrush).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PassLabel("TRAVEL NEVER ALONE", Color.White, 11)
            Spacer(Modifier.weight(1f))
            Icon(Icons.Filled.Flight, null, tint = Color.White, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            PassLabel("BOARDING PASS", Color.White, 11)
        }

        if (tours > 0) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 16.dp)) {
                PassField("Туры", tours, Modifier.weight(1f))
                PassField("Страны", countries, Modifier.weight(1f))
                PassField("Дни в пути", days, Modifier.weight(1f))
            }
        } else {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("ПЕРВЫЙ РЕЙС ВПЕРЕДИ", style = displayStyle(24))
                    Text("Здесь появятся твои туры, страны и километры с TNA",
                        color = TnaColor.subtle, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
                Text(
                    "Выбрать тур", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(CircleShape).background(TnaColor.accent).clickable(onClick = onPickTour)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }

        Perforation()

        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (km > 0) FooterFact("path", km, "км")
            if (altitude > 0) FooterFact("mountain", altitude, "м")
            Spacer(Modifier.weight(1f))
            Barcode(tours * 31 + km * 7 + days, Modifier.width(72.dp).height(26.dp).alpha(if (tours > 0) 1f else 0.35f))
        }
    }
}

@Composable
private fun PassLabel(text: String, color: Color, size: Int) =
    Text(text, color = color, fontSize = size.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp, maxLines = 1)

@Composable
private fun PassField(label: String, value: Int, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        PassLabel(label.uppercase(), TnaColor.subtle, 10)
        RollingNumber(value, 34)
    }
}

@Composable
private fun FooterFact(icon: String, value: Int, unit: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(sfIcon(icon), null, tint = TnaColor.accent, modifier = Modifier.size(14.dp))
        Text(Money.grouped(value), color = TnaColor.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(unit, color = TnaColor.subtle, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

/** Dashed tear line with half-circle notches cut into both edges. */
@Composable
private fun Perforation() {
    val notch = 14.dp
    Box(Modifier.fillMaxWidth().height(notch)) {
        Canvas(Modifier.fillMaxWidth().height(notch)) {
            val r = size.height / 2
            drawLine(
                TnaColor.ink.copy(alpha = 0.15f), Offset(r * 2, r), Offset(size.width - r * 2, r),
                strokeWidth = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx())),
            )
            for (x in listOf(0f, size.width)) {
                drawCircle(TnaColor.bg, r, Offset(x, r))
                drawCircle(TnaColor.stroke, r, Offset(x, r), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
            }
        }
    }
}

/** Decorative barcode: stable bars from a seed. */
@Composable
private fun Barcode(seed: Int, modifier: Modifier) {
    Canvas(modifier) {
        var rng = seed.toLong() + -0x61c8864680b583ebL
        var x = 0f
        val unit = 1.dp.toPx()
        while (x < size.width) {
            rng = rng * 6364136223846793005L + 1442695040888963407L
            val w = (1 + ((rng ushr 33) % 3)).toFloat() * unit
            val gap = (1 + ((rng ushr 40) % 2)).toFloat() * unit
            drawRect(TnaColor.ink.copy(alpha = 0.75f), Offset(x, 0f), Size(minOf(w, size.width - x), size.height))
            x += w + gap
        }
    }
}
