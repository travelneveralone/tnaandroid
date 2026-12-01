package com.travelneveralone.tna

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// Twin of TNAiOS Countries/CountryModels.swift (Continent, CountryStats) and
// WorldMap.swift (WorldMapCamera) - keep them in step.

/// Continents as Polarsteps counts them (seven, Antarctica included).
enum class Continent(val code: String, val title: String) {
    Europe("EU", "Европа"),
    Asia("AS", "Азия"),
    Africa("AF", "Африка"),
    NorthAmerica("NA", "Северная Америка"),
    SouthAmerica("SA", "Южная Америка"),
    Oceania("OC", "Океания"),
    Antarctica("AN", "Антарктида");

    companion object {
        /// ISO-3 codes per continent. Covers every code in [CountryNamesRU].
        /// Russia is Europe, Turkey and the Caucasus are Asia, Cyprus is Europe.
        private val packed = mapOf(
            Europe to "ALA ALB AND AUT BEL BGR BIH BLR CHE CYP CZE DEU DNK ESP EST FIN FRA FRO GBR GGY GIB GRC HRV HUN IMN IRL ISL ITA JEY LIE LTU LUX LVA MCO MDA MKD MLT MNE NLD NOR POL PRT ROU RUS SJM SMR SRB SVK SVN SWE UKR VAT",
            Asia to "AFG ARE ARM AZE BGD BHR BRN BTN CCK CHN CXR GEO HKG IDN IND IOT IRN IRQ ISR JOR JPN KAZ KGZ KHM KOR KWT LAO LBN LKA MAC MDV MMR MNG MYS NPL OMN PAK PHL PRK PSE QAT SAU SGP SYR THA TJK TKM TLS TUR TWN UZB VNM YEM",
            Africa to "AGO BDI BEN BFA BWA CAF CIV CMR COD COG COM CPV DJI DZA EGY ERI ESH ETH GAB GHA GIN GMB GNB GNQ KEN LBR LBY LSO MAR MDG MLI MOZ MRT MUS MWI MYT NAM NER NGA REU RWA SDN SEN SHN SLE SOM SSD STP SWZ SYC TCD TGO TUN TZA UGA ZAF ZMB ZWE",
            NorthAmerica to "ABW AIA ATG BES BHS BLM BLZ BMU BRB CAN CRI CUB CUW CYM DMA DOM GLP GRD GRL GTM HND HTI JAM KNA LCA MAF MEX MSR MTQ NIC PAN PRI SLV SPM SXM TCA TTO USA VCT VGB VIR",
            SouthAmerica to "ARG BOL BRA CHL COL ECU FLK GUF GUY PER PRY SUR URY VEN",
            Oceania to "ASM AUS COK FJI FSM GUM KIR MHL MNP NCL NFK NIU NRU NZL PCN PLW PNG PYF SLB TKL TON TUV UMI VUT WLF WSM",
            Antarctica to "ATA ATF BVT HMD SGS",
        )

        val byCode: Map<String, Continent> = packed.flatMap { (c, codes) -> codes.split(" ").map { it to c } }.toMap()

        /// How many codes of the list sit on each continent (the «из N» part).
        val totals: Map<Continent, Int> = byCode.values.groupingBy { it }.eachCount()
    }
}

/// Pure numbers for the stats block (countries screen + passport card).
data class CountryStats(
    val been: Int,
    val wants: Int,
    val worldPercent: Int,
    /// Continent → countries been to there, only continents with at least one.
    val perContinent: Map<Continent, Int>,
) {
    val continentsVisited: Int get() = perContinent.size

    companion object {
        /// Polarsteps-style "% of the world": UN members + observers.
        const val WORLD_COUNTRIES = 195

        fun of(display: Map<String, CountryStatus>): CountryStats {
            val beenCodes = display.filterValues { it.isBeen }.keys
            return CountryStats(
                been = beenCodes.size,
                wants = display.values.count { it == CountryStatus.Wants },
                worldPercent = min(100, (beenCodes.size * 100.0 / WORLD_COUNTRIES).roundToInt()),
                perContinent = beenCodes.mapNotNull { Continent.byCode[it] }.groupingBy { it }.eachCount(),
            )
        }
    }
}

/// Which part of the checklist is shown.
enum class CountryListScope(val title: String) { All("Все"), Mine("Мои"), Tna("С TNA"), Wants("Хочу") }

/// Zoom + centre of the interactive map, in the atlas' unit space (0…1), which
/// is fitted into the view "contain"-style at zoom 1.
data class WorldMapCamera(val zoom: Float = 1f, val cx: Float = 0.5f, val cy: Float = 0.5f) {

    /// Points per unit at zoom 1 for a w×h view: (width, height).
    private fun base(w: Float, h: Float): Pair<Float, Float> {
        val bw = min(w, h * WorldAtlas.ASPECT)
        return bw to bw / WorldAtlas.ASPECT
    }

    fun scale(w: Float, h: Float): Pair<Float, Float> = base(w, h).let { (bw, bh) -> bw * zoom to bh * zoom }

    fun toViewX(ux: Float, w: Float, h: Float) = w / 2 + (ux - cx) * scale(w, h).first
    fun toViewY(uy: Float, w: Float, h: Float) = h / 2 + (uy - cy) * scale(w, h).second
    fun toUnitX(vx: Float, w: Float, h: Float) = cx + (vx - w / 2) / scale(w, h).first
    fun toUnitY(vy: Float, w: Float, h: Float) = cy + (vy - h / 2) / scale(w, h).second

    /// Keeps the map covering the view: the world can't be panned off-screen.
    fun clamped(w: Float, h: Float): WorldMapCamera {
        val (bw, bh) = base(w, h)
        val z = zoom.coerceIn(1f, MAX_ZOOM)
        val ex = w / (2 * bw * z)
        val ey = h / (2 * bh * z)
        fun clamp(v: Float, half: Float) = if (half >= 0.5f) 0.5f else v.coerceIn(half, 1 - half)
        return WorldMapCamera(z, clamp(cx, ex), clamp(cy, ey))
    }

    /// Zoom by [factor] keeping the point under ([ax], [ay]) in place.
    fun zoomed(factor: Float, ax: Float, ay: Float, w: Float, h: Float): WorldMapCamera {
        val ux = toUnitX(ax, w, h)
        val uy = toUnitY(ay, w, h)
        val z = (zoom * factor).coerceIn(1f, MAX_ZOOM)
        val (bw, bh) = base(w, h)
        return WorldMapCamera(z, ux - (ax - w / 2) / (bw * z), uy - (ay - h / 2) / (bh * z)).clamped(w, h)
    }

    fun panned(dx: Float, dy: Float, w: Float, h: Float): WorldMapCamera {
        val (sx, sy) = scale(w, h)
        return copy(cx = cx - dx / sx, cy = cy - dy / sy).clamped(w, h)
    }

    companion object {
        const val MAX_ZOOM = 14f

        /// Frames a unit-space box with some margin (the «к моим странам» button).
        fun fitting(minX: Float, minY: Float, maxX: Float, maxY: Float, w: Float, h: Float): WorldMapCamera {
            if (w <= 0f || h <= 0f) return WorldMapCamera()
            val bw = min(w, h * WorldAtlas.ASPECT)
            val bh = bw / WorldAtlas.ASPECT
            val z = min(w / (bw * max(maxX - minX, 0.04f)), h / (bh * max(maxY - minY, 0.04f))) * 0.8f
            return WorldMapCamera(z, (minX + maxX) / 2, (minY + maxY) / 2).clamped(w, h)
        }

        fun lerp(a: WorldMapCamera, b: WorldMapCamera, t: Float) = WorldMapCamera(
            a.zoom + (b.zoom - a.zoom) * t, a.cx + (b.cx - a.cx) * t, a.cy + (b.cy - a.cy) * t,
        )
    }
}

/// «Ты в топ 5% путешественников TNA» (TNACloud 0207): the ladder from
/// `traveller_rank()` - how many countries each step takes - and where a
/// given count lands on it. The ladder is rebuilt on the server once a day;
/// the count is the live one, so ticking a country moves the person at once.
/// Empty below the server's threshold of people - then nothing is shown.
/// iOS twin: `TravellerRank` in CountryModels.swift.
class TravellerRank(steps: List<Step>) {
    data class Step(val percent: Int, val countries: Int)

    /// Where a count sits: the best step reached and the closest one above.
    data class Standing(
        /// «топ N%», null below every step (the bottom half).
        val top: Int?,
        /// The next step, null at the top or when it is too far to motivate.
        val next: Goal?,
    ) {
        data class Goal(val percent: Int, val more: Int)

        /// «Ты в топ 5%» or, below the steps, «Ещё 2 страны - и ты в топ 50%».
        val headline: String
            get() = when {
                top != null -> "Ты в топ $top%"
                next != null -> "Ещё ${next.more} ${pluralRU(next.more, "страна", "страны", "стран")} - и ты в топ ${next.percent}%"
                else -> ""
            }

        /// «Ещё 3 страны - и топ 1%» under a reached step.
        val goal: String?
            get() = if (top != null && next != null)
                "Ещё ${next.more} ${pluralRU(next.more, "страна", "страны", "стран")} - и топ ${next.percent}%"
            else null
    }

    /// Ascending by percent: 1% first.
    val steps: List<Step> = steps.sortedBy { it.percent }

    fun standing(been: Int): Standing? {
        if (steps.isEmpty() || been <= 0) return null
        val top = steps.firstOrNull { been >= it.countries }?.percent
        val next = steps
            .filter { it.countries > been && (top == null || it.percent < top) }
            .maxByOrNull { it.percent }
            ?.let { Standing.Goal(it.percent, it.countries - been) }
            ?.takeIf { it.more <= MAX_GAP }
        if (top == null && next == null) return null
        return Standing(top, next)
    }

    override fun equals(other: Any?): Boolean = other is TravellerRank && other.steps == steps
    override fun hashCode(): Int = steps.hashCode()

    companion object {
        val empty = TravellerRank(emptyList())

        /// A goal further than this isn't shown: «ещё 25 стран» doesn't cheer anyone up.
        const val MAX_GAP = 10

        /// Mock ladder, same as iOS MockCountriesService: four countries → «топ 30%».
        val mock = TravellerRank(listOf(
            Step(50, 2), Step(30, 4), Step(20, 6), Step(10, 9), Step(5, 13), Step(1, 25),
        ))
    }
}
