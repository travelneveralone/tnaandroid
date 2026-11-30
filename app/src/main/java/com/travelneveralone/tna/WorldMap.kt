package com.travelneveralone.tna

import android.content.Context
import org.json.JSONObject
import kotlin.math.PI

// Twin of TNAiOS Countries/WorldMap.swift. Natural Earth 1:50m (public domain),
// simplified, overseas parts split to their own ISO codes; `l` = label point
// (lon, lat) where the flag sits. Small territories have only the label point.

/// One country. [rings] are raw lon/lat pairs (the passport map projects them
/// itself); [unitRings] / [labelX] / [labelY] / bounds are in the «Мои страны»
/// unit space (Natural Earth, cropped 58°S…84°N, 0…1 × 0…1).
internal class GeoCountry(
    val code: String,
    val rings: List<FloatArray>,
    val unitRings: List<FloatArray>,
    val labelX: Float,
    val labelY: Float,
) {
    val minX: Float
    val minY: Float
    val maxX: Float
    val maxY: Float

    init {
        var x0 = labelX; var y0 = labelY; var x1 = labelX; var y1 = labelY
        if (unitRings.isNotEmpty()) {
            x0 = Float.MAX_VALUE; y0 = Float.MAX_VALUE; x1 = -Float.MAX_VALUE; y1 = -Float.MAX_VALUE
            unitRings.forEach { r ->
                var i = 0
                while (i < r.size) {
                    x0 = minOf(x0, r[i]); x1 = maxOf(x1, r[i]); y0 = minOf(y0, r[i + 1]); y1 = maxOf(y1, r[i + 1]); i += 2
                }
            }
        }
        minX = x0; minY = y0; maxX = x1; maxY = y1
    }

    val width: Float get() = maxX - minX
    val area: Float get() = (maxX - minX) * (maxY - minY)

    fun contains(ux: Float, uy: Float): Boolean =
        ux in minX..maxX && uy in minY..maxY && unitRings.any { WorldAtlas.inside(ux, uy, it) }
}

internal object WorldAtlas {
    @Volatile private var cached: List<GeoCountry>? = null

    /// Natural Earth projection (Šavrič et al., 2011).
    fun forward(lon: Double, lat: Double): Pair<Double, Double> {
        val l = lon * PI / 180
        val p = lat * PI / 180
        val p2 = p * p
        val p4 = p2 * p2
        val x = l * (0.8707 - 0.131979 * p2 + p4 * (-0.013791 + p4 * p2 * (0.003971 - 0.001529 * p2)))
        val y = p * (1.007226 + p2 * (0.015085 + p4 * (-0.044475 + 0.028874 * p2 - 0.005916 * p4)))
        return x to y
    }

    private val HALF_WIDTH = forward(180.0, 0.0).first
    private val WIDTH = HALF_WIDTH * 2
    private val TOP = forward(0.0, 84.0).second
    private val HEIGHT = TOP - forward(0.0, -58.0).second

    /// Width / height of the cropped projection.
    val ASPECT: Float = (WIDTH / HEIGHT).toFloat()

    /// lon/lat → unit space. x: 0 = 180°W; y: 0 = 84°N, 1 = 58°S.
    fun projectX(lon: Double, lat: Double): Float = ((forward(lon, lat).first + HALF_WIDTH) / WIDTH).toFloat()
    fun projectY(lon: Double, lat: Double): Float = ((TOP - forward(lon, lat).second) / HEIGHT).toFloat()

    fun load(context: Context): List<GeoCountry> {
        cached?.let { return it }
        val text = context.assets.open("world.geo.json").bufferedReader().use { it.readText() }
        val features = JSONObject(text).getJSONArray("features")
        val countries = ArrayList<GeoCountry>(features.length())
        for (i in 0 until features.length()) {
            val feature = features.getJSONObject(i)
            val code = feature.optString("id")
            if (code.isBlank()) continue
            val rings = mutableListOf<FloatArray>()
            val geometry = feature.optJSONObject("geometry")
            if (geometry != null) {
                val coordinates = geometry.getJSONArray("coordinates")
                if (geometry.getString("type") == "Polygon") {
                    rings += ring(coordinates.getJSONArray(0))
                } else {
                    for (part in 0 until coordinates.length()) rings += ring(coordinates.getJSONArray(part).getJSONArray(0))
                }
            }
            val unit = rings.map { r ->
                FloatArray(r.size).also { out ->
                    var k = 0
                    while (k < r.size) {
                        out[k] = projectX(r[k].toDouble(), r[k + 1].toDouble())
                        out[k + 1] = projectY(r[k].toDouble(), r[k + 1].toDouble())
                        k += 2
                    }
                }
            }
            val label = feature.optJSONObject("properties")?.optJSONArray("l")
            val (lx, ly) = when {
                label != null && label.length() == 2 ->
                    projectX(label.getDouble(0), label.getDouble(1)) to projectY(label.getDouble(0), label.getDouble(1))
                unit.isNotEmpty() -> unit[0][0] to unit[0][1]
                else -> continue
            }
            countries += GeoCountry(code, rings, unit, lx, ly)
        }
        cached = countries
        return countries
    }

    /// The listed country under a unit-space point, if any.
    fun countryAt(countries: List<GeoCountry>, ux: Float, uy: Float): GeoCountry? =
        countries.firstOrNull { CountryNamesRU.map.containsKey(it.code) && it.contains(ux, uy) }

    private fun ring(points: org.json.JSONArray): FloatArray {
        val out = FloatArray(points.length() * 2)
        for (i in 0 until points.length()) {
            val pair = points.getJSONArray(i)
            out[i * 2] = pair.getDouble(0).toFloat()
            out[i * 2 + 1] = pair.getDouble(1).toFloat()
        }
        return out
    }

    /// Ray-casting point-in-polygon on an interleaved x,y ring.
    fun inside(x: Float, y: Float, ring: FloatArray): Boolean {
        var hits = false
        var j = ring.size - 2
        var i = 0
        while (i < ring.size) {
            val xi = ring[i]
            val yi = ring[i + 1]
            val xj = ring[j]
            val yj = ring[j + 1]
            val crosses = (yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / ((yj - yi).takeIf { it != 0f } ?: 1e-6f) + xi
            if (crosses) hits = !hits
            j = i
            i += 2
        }
        return hits
    }
}
