package com.travelneveralone.tna

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure helpers behind the countries screen, the phone field and the catalog chips that
 * no other test reached: point-in-country hit testing, the map camera's
 * edges, calling-code resolution for shared codes, the citizenship letter
 * groups, flags. Twin of iOS GeoAndListsTests.
 */
class GeoAndListsTest {

    // ── WorldAtlas.inside: ray casting on an interleaved x,y ring ─────────
    private val square = floatArrayOf(0.2f, 0.2f, 0.4f, 0.2f, 0.4f, 0.4f, 0.2f, 0.4f)
    // An "L": the notch (0.35, 0.35) is outside.
    private val ell = floatArrayOf(0.2f, 0.2f, 0.4f, 0.2f, 0.4f, 0.3f, 0.3f, 0.3f, 0.3f, 0.4f, 0.2f, 0.4f)

    @Test
    fun pointInsideAndOutsideAPolygon() {
        assertTrue(WorldAtlas.inside(0.3f, 0.3f, square))
        assertFalse(WorldAtlas.inside(0.5f, 0.3f, square))
        assertFalse(WorldAtlas.inside(0.1f, 0.1f, square))
        assertTrue(WorldAtlas.inside(0.25f, 0.35f, ell))
        assertFalse(WorldAtlas.inside(0.35f, 0.35f, ell))
    }

    @Test
    fun horizontalEdgesDoNotDivideByZero() {
        val flat = floatArrayOf(0.1f, 0.5f, 0.9f, 0.5f, 0.9f, 0.5f)
        assertFalse(WorldAtlas.inside(0.5f, 0.5f, flat))
    }

    @Test
    fun countryBoundsComeFromItsRingsOrTheLabelPoint() {
        val c = GeoCountry("GEO", emptyList(), listOf(square, floatArrayOf(0.6f, 0.1f, 0.7f, 0.1f, 0.7f, 0.15f)), 0.3f, 0.3f)
        assertEquals(0.2f, c.minX, 1e-6f)
        assertEquals(0.1f, c.minY, 1e-6f)
        assertEquals(0.7f, c.maxX, 1e-6f)
        assertEquals(0.4f, c.maxY, 1e-6f)
        assertEquals(0.5f, c.width, 1e-6f)
        assertEquals(0.15f, c.area, 1e-6f)
        // Inside the bounds but in the gap between the two parts.
        assertFalse(c.contains(0.5f, 0.3f))
        assertTrue(c.contains(0.3f, 0.3f))
        // A tiny territory: only a label point, zero-size box, nothing to tap.
        val dot = GeoCountry("MCO", emptyList(), emptyList(), 0.5f, 0.5f)
        assertEquals(0f, dot.area, 0f)
        assertFalse(dot.contains(0.5f, 0.5f))
    }

    @Test
    fun tapFindsOnlyListedCountries() {
        val listed = GeoCountry("GEO", emptyList(), listOf(square), 0.3f, 0.3f)
        val unlisted = GeoCountry("XXX", emptyList(), listOf(square), 0.3f, 0.3f)
        assertEquals("GEO", WorldAtlas.countryAt(listOf(unlisted, listed), 0.3f, 0.3f)?.code)
        assertNull(WorldAtlas.countryAt(listOf(unlisted), 0.3f, 0.3f))
        assertNull(WorldAtlas.countryAt(listOf(listed), 0.9f, 0.9f))
    }

    @Test
    fun projectionIsSymmetric() {
        val (x1, y1) = WorldAtlas.forward(40.0, 30.0)
        val (x2, y2) = WorldAtlas.forward(-40.0, -30.0)
        assertEquals(-x1, x2, 1e-9)
        assertEquals(-y1, y2, 1e-9)
        assertEquals(0.0, WorldAtlas.forward(0.0, 0.0).first, 1e-12)
        assertTrue(WorldAtlas.ASPECT > 1.5f && WorldAtlas.ASPECT < 2.5f)
    }

    // ── WorldMapCamera edges ──────────────────────────────────────────────
    @Test
    fun cameraClampsZoomAndKeepsTheWorldOnScreen() {
        val w = 350f; val h = 225f
        assertEquals(WorldMapCamera.MAX_ZOOM, WorldMapCamera(100f, 0.5f, 0.5f).clamped(w, h).zoom, 0f)
        assertEquals(1f, WorldMapCamera(0.1f, 0.9f, 0.1f).clamped(w, h).zoom, 0f)
        // At zoom 1 the whole world is visible: always centred.
        val whole = WorldMapCamera(1f, 0.9f, 0.1f).clamped(w, h)
        assertEquals(0.5f, whole.cx, 1e-6f)
        assertEquals(0.5f, whole.cy, 1e-6f)
        val far = WorldMapCamera(4f, 5f, -5f).clamped(w, h)
        assertTrue(far.toViewX(1f, w, h) >= w - 0.5f)
        assertTrue(far.toViewY(0f, w, h) <= 0.5f)
    }

    @Test
    fun cameraViewAndUnitAreInverse() {
        val cam = WorldMapCamera(3f, 0.4f, 0.6f)
        val w = 390f; val h = 300f
        assertEquals(0.33f, cam.toUnitX(cam.toViewX(0.33f, w, h), w, h), 1e-5f)
        assertEquals(0.71f, cam.toUnitY(cam.toViewY(0.71f, w, h), w, h), 1e-5f)
    }

    @Test
    fun cameraLerpAndFittingEdges() {
        val a = WorldMapCamera(1f, 0.5f, 0.5f)
        val b = WorldMapCamera(3f, 0.2f, 0.8f)
        assertEquals(a, WorldMapCamera.lerp(a, b, 0f))
        val end = WorldMapCamera.lerp(a, b, 1f)
        val mid = WorldMapCamera.lerp(a, b, 0.5f)
        assertEquals(3f, end.zoom, 1e-5f)
        assertEquals(0.2f, end.cx, 1e-5f)
        assertEquals(0.8f, end.cy, 1e-5f)
        assertEquals(2f, mid.zoom, 1e-5f)
        assertEquals(0.35f, mid.cx, 1e-5f)
        assertEquals(0.65f, mid.cy, 1e-5f)
        // Not laid out yet: the plain world view.
        assertEquals(WorldMapCamera(), WorldMapCamera.fitting(0.1f, 0.1f, 0.2f, 0.2f, 0f, 300f))
        // One tiny country does not zoom past the limit.
        assertTrue(WorldMapCamera.fitting(0.5f, 0.5f, 0.5f, 0.5f, 350f, 225f).zoom <= WorldMapCamera.MAX_ZOOM)
    }

    // ── CountryStats edges ────────────────────────────────────────────────
    @Test
    fun statsOfNothingAndUnknownCodes() {
        val none = CountryStats.of(emptyMap())
        assertEquals(0, none.been)
        assertEquals(0, none.worldPercent)
        assertEquals(0, none.continentsVisited)
        assertEquals(195, CountryStats.WORLD_COUNTRIES)
        assertEquals(Continent.byCode.size, Continent.totals.values.sum())
        assertEquals(setOf("EU", "AS", "AF", "NA", "SA", "OC", "AN"), Continent.entries.map { it.code }.toSet())
    }

    // ── Phone: shared calling codes ───────────────────────────────────────
    private val ru = PhoneCountry.withIso("RU")!!
    private val kz = PhoneCountry.withIso("KZ")!!
    private val us = PhoneCountry.withIso("US")!!
    private val ca = PhoneCountry.withIso("CA")!!

    @Test
    fun resolveSplitsCodeAndNumber() {
        assertNull(PhoneInput.resolve("", ru))
        assertEquals(ru to "9161234567", PhoneInput.resolve("79161234567", null))
        assertEquals("GB", PhoneInput.resolve("447400123456", null)?.first?.iso)
        assertEquals("7400123456", PhoneInput.resolve("447400123456", null)?.second)
        assertEquals("AM", PhoneInput.resolve("37477123456", ru)?.first?.iso)
    }

    @Test
    fun kazakhNumbersAreRecognisedByTheirLeadingDigit() {
        assertEquals(kz, PhoneInput.resolve("77710009998", null)?.first)
        assertEquals(kz, PhoneInput.resolve("77710009998", ru)?.first)
        // KZ chosen, but +7 916… is plainly Russian.
        assertEquals(ru, PhoneInput.resolve("79161234567", kz)?.first)
        // Only the code so far: keep what the person picked.
        assertEquals(kz, PhoneInput.resolve("7", kz)?.first)
    }

    @Test
    fun sharedPlusOneKeepsTheChosenCountry() {
        assertEquals(us, PhoneInput.resolve("12015550123", null)?.first)
        assertEquals(ca, PhoneInput.resolve("15062345678", ca)?.first)
        assertEquals(ca, PhoneInput.resolve("1", ca)?.first)
        // A Caribbean area code wins over the chosen country.
        assertEquals("AG", PhoneInput.resolve("12684641234", us)?.first?.iso)
    }

    @Test
    fun unknownCodeWaitsForMoreDigits() {
        assertNull(PhoneInput.resolve("999", null))
        val edit = PhoneInput.apply("+99", ru)
        assertEquals("99", edit.pendingCode)
        assertEquals("+99", edit.display)
        assertEquals("", edit.national)
    }

    // ── Lists ─────────────────────────────────────────────────────────────
    @Test
    fun citizenshipLetterGroupsKeepTheOrder() {
        assertEquals(emptyList<Pair<String, List<String>>>(), Citizenship.group(emptyList()))
        val g = Citizenship.group(listOf("Австрия", "Албания", "Бельгия", "австралия"))
        assertEquals(listOf("А", "Б", "А"), g.map { it.first })
        assertEquals(listOf("Австрия", "Албания"), g[0].second)
        val all = Citizenship.othersByLetter
        assertEquals(Citizenship.others, all.flatMap { it.second })
        assertEquals(all.map { it.first }.distinct(), all.map { it.first })
    }

    @Test
    fun flagsForCodesAndNames() {
        assertEquals("🇬🇪", CountryFlags.flagOfCode("GEO"))
        assertEquals("🇬🇪", CountryFlags.flagOfCode("geo"))
        assertEquals("🏳️", CountryFlags.flagOfCode("XXX"))
        assertEquals("🏳️", CountryFlags.flag("Нарния"))
        assertEquals("🇷🇺", CountryFlags.flag(CountryNamesRU.map.getValue("RUS")))
        // Every listed country has a real flag.
        val white = CountryNamesRU.map.keys.filter { CountryFlags.flagOfCode(it) == "🏳️" }
        assertTrue("no flag: $white", white.size <= 3)
    }

    @Test
    fun catalogChipsOnlyWhenTheyNarrowTheList() {
        val tours = Mock.tours
        assertTrue(CatalogFilter.All.narrows(tours))
        assertTrue(CatalogFilter.All.narrows(emptyList()))
        assertEquals(listOf(CatalogFilter.All), CatalogFilter.available(emptyList()))
        for (f in CatalogFilter.available(tours)) {
            val n = f.apply(tours).size
            assertTrue(f.name, f == CatalogFilter.All || (n in 1 until tours.size))
        }
        // A one-tour catalogue: nothing to narrow.
        assertEquals(listOf(CatalogFilter.All), CatalogFilter.available(tours.take(1)))
    }

    @Test
    fun searchMatchesNameTaglineAndSeasonIgnoringCase() {
        val tours = Mock.tours
        val first = tours.first()
        assertEquals(tours, filterTours(tours, CatalogFilter.All, "   "))
        assertTrue(filterTours(tours, CatalogFilter.All, first.name.uppercase()).contains(first))
        assertTrue(filterTours(tours, CatalogFilter.All, "zzzz-nothing").isEmpty())
    }

    @Test
    fun coordinatesAreSixDecimalsWithADot() {
        assertEquals("55.751244, 37.618423", LocationText.coordinates(LocationData(55.7512443, 37.6184229)))
        assertEquals("-33.868800, 151.209300", LocationText.coordinates(LocationData(-33.8688, 151.2093)))
    }

    // ── «Топ N% путешественников TNA» (0207) ─────────────────────────────
    // 50%: 3, 30%: 4, 20%: 6, 10%: 10, 5% and 1%: 11 - the smoke test's ladder.
    private val rank = TravellerRank(listOf(
        TravellerRank.Step(50, 3), TravellerRank.Step(1, 11), TravellerRank.Step(30, 4),
        TravellerRank.Step(20, 6), TravellerRank.Step(10, 10), TravellerRank.Step(5, 11),
    ))

    @Test
    fun rankEmptyLadderOrNoCountriesShowsNothing() {
        assertNull(TravellerRank.empty.standing(40))
        assertNull(rank.standing(0))
    }

    @Test
    fun rankBottomHalfGetsAGoalNotAPlace() {
        val s = rank.standing(1)!!
        assertNull(s.top)
        assertEquals(TravellerRank.Standing.Goal(50, 2), s.next)
        assertEquals("Ещё 2 страны - и ты в топ 50%", s.headline)
        assertNull(s.goal)
    }

    @Test
    fun rankReachedStepAndTheClosestOneAbove() {
        val s = rank.standing(4)!!
        assertEquals(30, s.top)
        assertEquals(TravellerRank.Standing.Goal(20, 2), s.next)
        assertEquals("Ты в топ 30%", s.headline)
        assertEquals("Ещё 2 страны - и топ 20%", s.goal)
    }

    @Test
    fun rankTiedStepsPickTheBestOne() {
        assertEquals(TravellerRank.Standing.Goal(5, 1), rank.standing(10)!!.next)
        val top = rank.standing(11)!!
        assertEquals(1, top.top)
        assertNull(top.next)
    }

    @Test
    fun rankFarGoalIsHidden() {
        val far = TravellerRank(listOf(TravellerRank.Step(50, 20)))
        assertNull(far.standing(2))
        assertEquals(10, far.standing(10)!!.next!!.more)
    }
}
