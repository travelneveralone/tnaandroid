package com.travelneveralone.tna

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

// Mirrors TNAiOS TNATests/Catalog/FeaturedDateTests.swift + Profile/CitizenshipTests.swift.
class FeaturedDateTest {

    private fun tour(name: String = "T", days: Int = 1, departures: List<Departure>) = Tour(
        name = name, tagline = "", hashtag = "", region = TourRegion.Russia,
        days = days, km = 0, priceFrom = 0, difficulty = 1, maxAltitude = 0,
        symbol = "x", colors = emptyList(), departures = departures, program = emptyList(), includes = emptyList(),
    )

    private fun dep(label: String, startsOn: String? = null) =
        Departure(label = label, spotsLeft = 3, startsOn = startsOn?.let(LocalDate::parse))

    @Test fun sameYearRange() {
        assertEquals(FeaturedDate("21–23 фев", "2027"), FeaturedDate.make(tour(departures = listOf(dep("21–23 фев 2027")))))
    }

    @Test fun crossYearKeepsBothYears() {
        assertEquals(FeaturedDate("30 дек – 2 янв", "2026–2027"),
            FeaturedDate.make(tour(departures = listOf(dep("30 дек 2026 – 2 янв 2027")))))
    }

    @Test fun markIsDroppedAndOtherDatesCounted() {
        val d = FeaturedDate.make(tour(departures = listOf(
            dep("Сакура · 28 мар – 7 апр 2027"), dep("4–14 апр 2027"), dep("11–21 апр 2027"),
        )))
        assertEquals(FeaturedDate("28 мар – 7 апр", "2027 · ещё 2 даты"), d)
    }

    @Test fun moreDatesPlural() {
        assertEquals("2027 · ещё 1 дата", FeaturedDate.make(tour(departures = listOf(dep("1 мая 2027"), dep("8 мая 2027"))))?.sub)
        assertEquals("2027 · ещё 5 дат", FeaturedDate.make(tour(departures = (1..6).map { dep("$it мая 2027") }))?.sub)
    }

    @Test fun noDepartureNoStamp() {
        assertNull(FeaturedDate.make(tour(departures = emptyList())))
    }

    @Test fun nearestDepartureFirstUndatedKeepOrder() {
        val later = tour("later", departures = listOf(dep("a", "2027-03-01")))
        val soon = tour("soon", departures = listOf(dep("b", "2026-12-30")))
        val undatedA = tour("undatedA", departures = listOf(dep("c")))
        val empty = tour("empty", departures = emptyList())
        val undatedB = tour("undatedB", departures = listOf(dep("d")))
        assertEquals(listOf("soon", "later", "undatedA", "empty", "undatedB"),
            FeaturedDate.byNearest(listOf(undatedA, later, empty, soon, undatedB)).map { it.name })
    }

    @Test fun daysTextAgreesWithNumber() {
        assertEquals("1 день", tour(days = 1, departures = emptyList()).daysText)
        assertEquals("2 дня", tour(days = 2, departures = emptyList()).daysText)
        assertEquals("5 дней", tour(days = 5, departures = emptyList()).daysText)
        assertEquals("11 дней", tour(days = 11, departures = emptyList()).daysText)
        assertEquals("22 дня", tour(days = 22, departures = emptyList()).daysText)
    }

    @Test fun everyCountryHasAFlag() {
        CountryNamesRU.map.keys.forEach { assertNotNull("no alpha-2 for $it", CountryFlags.alpha2[it]) }
        assertEquals("🇬🇪", CountryFlags.flag(name = "Грузия"))
    }

    @Test fun letterGroupsKeepEveryCountryInOrder() {
        val groups = Citizenship.othersByLetter
        assertEquals(Citizenship.others, groups.flatMap { it.second })
        groups.forEach { (letter, names) -> assertTrue(names.all { it.take(1).uppercase() == letter }) }
        assertEquals(groups.size, groups.map { it.first }.toSet().size)
    }
}
