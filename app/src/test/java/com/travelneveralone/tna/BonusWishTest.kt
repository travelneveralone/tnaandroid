package com.travelneveralone.tna

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * «Списать бонусы» in the request forms (TNA-191), case for case with iOS
 * BonusWishTests and the bonus tests in BookingViewModelTests.
 */
class BonusWishTest {
    private val window = BonusWindow(tour = "Байкал", endsOn = "2026-12-03", until = "2026-12-12", amount = 5_000, doubled = 10_000)

    @Test fun hiddenWithoutBalance() {
        val wish = BonusWish()
        assertFalse(wish.isOffered)
        wish.apply(BonusSummary(available = 0, pending = 6_000, bound = false))
        assertFalse(wish.isOffered)
        wish.wanted = true
        assertFalse(wish.requested)
        assertNull(wish.detailsLine)
    }

    @Test fun nothingIsPreselected() {
        val wish = BonusWish()
        wish.apply(BonusSummary(available = 7_000, pending = 0, bound = true))
        assertTrue(wish.isOffered)
        assertFalse(wish.wanted)
        assertNull(wish.detailsLine)
    }

    @Test fun tickedRequestGoesToTheChat() {
        val wish = BonusWish()
        wish.apply(BonusSummary(available = 7_000, pending = 0, bound = true))
        wish.wanted = true
        assertTrue(wish.requested)
        assertEquals("Бонусы: хочу списать, на счёте ${Money.rubles(7_000)}", wish.detailsLine)
        assertTrue(wish.balanceLine.startsWith("На счёте ${Money.rubles(7_000)}."))
        assertTrue(wish.balanceLine.contains("до 30% цены тура"))
    }

    @Test fun windowLineOnlyWhileOpen() {
        val wish = BonusWish()
        wish.apply(BonusSummary(available = 5_000, pending = 0, bound = true))
        assertNull(wish.windowLine)
        wish.apply(BonusSummary(available = 5_000, pending = 0, bound = true, window = window))
        val line = wish.windowLine.orEmpty()
        assertTrue(line, line.startsWith("Внесёшь предоплату до 12 декабря включительно"))
        assertTrue(line, line.contains("за «Байкал» станут ${Money.rubles(10_000)}"))
        assertFalse(line.contains("—"))
        assertTrue(BonusWish.windowLine(window.copy(tour = " ")).contains("за прошлую поездку станут"))
    }

    @Test fun losingTheBalanceClearsTheTick() {
        val wish = BonusWish()
        wish.apply(BonusSummary(available = 5_000, pending = 0, bound = true))
        wish.wanted = true
        wish.apply(BonusSummary(available = 0, pending = 0, bound = true))
        assertFalse(wish.wanted)
    }

    @Test fun dayMonthInTheGenitive() {
        assertEquals("12 декабря", BonusWish.dayMonth("2026-12-12"))
        assertEquals("1 января", BonusWish.dayMonth("2027-01-01"))
        assertEquals("9 мая", BonusWish.dayMonth("2027-05-09"))
        assertEquals("garbage", BonusWish.dayMonth("garbage"))
        assertEquals("2027-13-01", BonusWish.dayMonth("2027-13-01"))
    }

    @Test fun bookingFormCarriesTheRequest() {
        val tour = Mock.tours.first()
        val form = BookingForm(tour, tour.departures.first(), "Петя", "+79990000014")
        assertFalse(form.showsBonusBox)
        form.bonus.apply(BonusSummary(available = 5_000, pending = 0, bound = true, window = window))
        assertTrue(form.showsBonusBox)
        assertFalse(form.request().bonusWanted)
        assertFalse(form.details().any { it.startsWith("Бонусы:") })
        form.bonus.wanted = true
        assertTrue(form.request().bonusWanted)
        assertEquals("Бонусы: хочу списать, на счёте ${Money.rubles(5_000)}", form.details().last())

        val wait = BookingForm(tour, tour.departures.first().copy(spotsLeft = 0), "Петя", "+79990000014")
        wait.bonus.apply(BonusSummary(available = 5_000, pending = 0, bound = true))
        assertFalse(wait.showsBonusBox)
    }
}
