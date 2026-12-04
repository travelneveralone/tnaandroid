package com.travelneveralone.tna

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.LocalFlorist
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Port of TNAiOS TourDetailComponents.swift `TourFacts`. Keep the two in step.

/** Difficulty 1...5 in a word - the dots alone said nothing. */
object TourDifficulty {
    fun word(level: Int): String = when {
        level <= 1 -> "Легко"
        level == 2 -> "Комфортно"
        level == 3 -> "Умеренно"
        level == 4 -> "Активно"
        else -> "Сложно"
    }

    fun hint(level: Int): String = when {
        level <= 1 -> "Почти без нагрузки - подойдёт всем"
        level == 2 -> "Прогулки в спокойном темпе"
        level == 3 -> "Несколько часов на ногах в день"
        level == 4 -> "Нужна хорошая форма"
        else -> "Для подготовленных и выносливых"
    }
}

private class Fact(val icon: ImageVector, val number: Int?, val text: String, val label: String, val color: Color)

/**
 * What a tour is like at a glance: colourful tiles for what is known - zeros
 * are hidden, «0 км» tells nothing - and the difficulty as a meter with a word.
 */
@Composable
fun TourFacts(tour: Tour, modifier: Modifier = Modifier) {
    val d = tour.days
    var daysLabel = pluralRU(d, "день", "дня", "дней")
    if (d > 1) daysLabel += " · ${d - 1} ${pluralRU(d - 1, "ночь", "ночи", "ночей")}"
    val facts = buildList {
        add(Fact(Icons.Filled.CalendarMonth, d, "", daysLabel, TnaColor.hands[0]))
        if (tour.seasonText.isNotEmpty()) add(Fact(seasonIcon(tour.seasonText), null, tour.seasonText, "сезон", TnaColor.hands[3]))
        if (tour.km > 0) add(Fact(Icons.Filled.Timeline, tour.km, "", "км маршрута", TnaColor.hands[2]))
        if (tour.maxAltitude > 0) add(Fact(Icons.Filled.Terrain, tour.maxAltitude, "", "м высшая точка", TnaColor.hands[1]))
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Pairs; a lone last tile takes the whole row.
        facts.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { FactTile(it, Modifier.weight(1f)) }
            }
        }
        if (tour.difficulty > 0) DifficultyCard(tour.difficulty.coerceIn(1, 5))
    }
}

private fun seasonIcon(text: String): ImageVector = when {
    "·" in text || text == "Круглый год" -> Icons.Filled.Public
    text == "Зима" -> Icons.Filled.AcUnit
    text == "Весна" -> Icons.Filled.LocalFlorist
    text == "Лето" -> Icons.Filled.WbSunny
    else -> Icons.Filled.Eco
}

@Composable
private fun IconDot(icon: ImageVector, color: Color, background: Modifier) {
    Box(
        Modifier.size(38.dp).shadow(6.dp, CircleShape, ambientColor = color, spotColor = color).clip(CircleShape).then(background),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(19.dp)) }
}

@Composable
private fun FactTile(f: Fact, modifier: Modifier) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier.clip(shape).background(f.color.copy(alpha = 0.14f)).padding(16.dp)
            .clearAndSetSemantics { contentDescription = "${f.number ?: f.text} ${f.label}" },
    ) {
        IconDot(f.icon, f.color, Modifier.background(f.color))
        Spacer(Modifier.height(10.dp))
        if (f.number != null) RollingNumber(f.number, 30) else Text(f.text, style = displayStyle(26), maxLines = 1)
        Text(f.label, color = TnaColor.subtle, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun DifficultyCard(level: Int) {
    val shape = RoundedCornerShape(22.dp)
    val shown = remember { Animatable(0f) }
    LaunchedEffect(level) { kotlinx.coroutines.delay(200); shown.animateTo(level.toFloat(), spring(dampingRatio = 0.7f, stiffness = 120f)) }
    Row(
        Modifier.fillMaxWidth().clip(shape).background(TnaColor.surface).border(1.dp, TnaColor.stroke, shape).padding(16.dp)
            .clearAndSetSemantics { contentDescription = "Сложность: ${TourDifficulty.word(level)}, $level из 5" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconDot(Icons.Filled.LocalFireDepartment, TnaColor.accent, Modifier.background(TnaColor.accentBrush))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("сложность", color = TnaColor.subtle, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(TourDifficulty.word(level).uppercase(), style = displayStyle(24))
            Text(TourDifficulty.hint(level), color = TnaColor.subtle, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.width(8.dp))
        // Five rising bars, filled up to the level.
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            for (i in 1..5) {
                val on = i <= shown.value + 0.01f
                Box(
                    Modifier.width(10.dp).height((12 + i * 7).dp).clip(RoundedCornerShape(4.dp))
                        .then(if (on) Modifier.background(TnaColor.accentBrush) else Modifier.background(TnaColor.elevated)),
                )
            }
        }
    }
}
