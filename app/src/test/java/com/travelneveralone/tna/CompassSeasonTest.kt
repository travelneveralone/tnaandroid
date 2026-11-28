package com.travelneveralone.tna

import org.junit.Assert.assertEquals
import org.junit.Test

/// Mirrors the TNA-96 cases in TNATests/Compass/TourMatchEngineTests.swift:
/// «лето» picks the summer tour, not a year-round one with a June date.
class CompassSeasonTest {
    private fun tour(name: String, labels: List<String>, price: Int) = Tour(
        name = name, tagline = "", hashtag = "", region = TourRegion.Russia,
        days = 7, km = 0, priceFrom = price, difficulty = 2, maxAltitude = 0,
        symbol = "mountain.2.fill", colors = emptyList(),
        departures = labels.map { Departure(label = it, spotsLeft = 5) },
        program = emptyList(), includes = emptyList(),
    )

    @Test fun summerAnswerPrefersTheSummerTour() {
        val china = tour("Китай", listOf("3 мар", "4 апр", "5 мая", "6 июн", "9 сен", "10 окт", "11 ноя"), 150_000)
        val kamchatka = tour("Камчатка", listOf("6 июн", "7 июл", "8 авг", "9 сен"), 290_000)
        val answers = QuizAnswers(QuizVibe.Mountains, QuizSeason.Summer, QuizEffort.Medium, QuizBudget.Any)
        assertEquals("Камчатка", TourMatchEngine.best(listOf(china, kamchatka), answers)?.tour?.name)
    }

    @Test fun seasonShareCountsDepartures() {
        val t = tour("T", listOf("6 июн", "7 июл", "9 сен", "10 янв"), 0)
        assertEquals(0.5, TourMatchEngine.seasonShare(t, "Лето"), 0.0001)
        assertEquals(0.0, TourMatchEngine.seasonShare(t, "Весна"), 0.0001)
        assertEquals(0.5, TourMatchEngine.seasonShare(tour("T", emptyList(), 0), "Лето"), 0.0001)
    }
}
