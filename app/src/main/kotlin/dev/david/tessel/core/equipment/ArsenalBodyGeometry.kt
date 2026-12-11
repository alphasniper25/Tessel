package dev.david.tessel.core.equipment

import dev.david.tessel.core.rng.Rng
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Visual IDs for Body equipment. Coordinates are normalized to the Visual Lab's 40-unit hull radius. */
enum class ArsenalBodyGeometry(val id: Int, val title: String, internal val vertices: FloatArray) {
    CIRCLE(0, "Circle", FloatArray(0)),
    TRIANGLE(1, "Triangle", regular(3)),
    HEXAGON(2, "Hexagon", regular(6)),
    SQUARE(3, "Square", regular(4, PI / 4)),
    PENTAGON(4, "Pentagon", regular(5)),
    OCTAGON(5, "Octagon", regular(8, PI / 8)),
    DIAMOND_TRIANGLE(6, "Diamond Triangle", polygon(44, 0, -8, 33, -31, 0, -8, -33)),
    BROAD_DELTA(7, "Broad Delta", polygon(43, 0, -28, 36, -28, -36)),
    CLIPPED_DELTA(8, "Clipped Delta", polygon(39, -6, 39, 6, -23, 34, -31, 27, -31, -27, -23, -34)),
    KITE(9, "Kite", polygon(36, 0, 5, 30, -43, 0, 5, -30)),
    TAPERED_SHIELD(10, "Tapered Shield", polygon(41, 0, 15, 33, -29, 27, -29, -27, 15, -33)),
    TRAPEZOID(11, "Trapezoid", polygon(33, -20, 33, 20, -27, 35, -27, -35)),
    BEVELED_SQUARE(12, "Beveled Square", polygon(32, -22, 22, -32, -22, -32, -32, -22, -32, 22, -22, 32, 22, 32, 32, 22)),
    LONG_HEXAGON(13, "Long Hexagon", polygon(43, 0, 17, 29, -24, 29, -36, 0, -24, -29, 17, -29)),
    CLIPPED_DIAMOND(14, "Clipped Diamond", polygon(40, 9, 9, 38, -9, 38, -40, 9, -40, -9, -9, -38, 9, -38, 40, -9)),
    ROUNDED_DELTA(15, "Rounded Delta", roundedDeltaMountSamples()),
    CAPSULE(16, "Capsule", capsuleMountSamples()),
    DECAGON(17, "Decagon", floatArrayOf(
        40f, 0f, 32.36f, 23.51f, 12.36f, 38.04f, -12.36f, 38.04f, -32.36f, 23.51f,
        -40f, 0f, -32.36f, -23.51f, -12.36f, -38.04f, 12.36f, -38.04f, 32.36f, -23.51f,
    ).apply { for (i in indices) this[i] /= 40f }),
    CRAWLER(18, "Tracked Crawler", polygon(38, -28, -34, -28, -40, -19, -40, 19, -34, 28, 38, 28)),
    HOVER(19, "Hover Chassis", polygon(40, -17, 22, -30, -27, -30, -40, -17, -40, 17, -27, 30, 22, 30, 40, 17)),
    WEDGE(20, "Wedge Chassis", polygon(40, 0, 16, 32, -32, 30, -32, -30, 16, -32));

    val legacy: Boolean get() = id < legacyOrder.size

    companion object {
        const val REFERENCE_RADIUS = 40f
        private val legacyOrder = listOf(CIRCLE, TRIANGLE, HEXAGON, SQUARE, PENTAGON, OCTAGON)
        private val byId = entries.associateBy { it.id }

        fun fromId(id: Int): ArsenalBodyGeometry? = byId[id]

        fun forItem(instanceId: Long, visualId: Int?): ArsenalBodyGeometry =
            visualId?.let(::fromId) ?: legacyOrder[((instanceId - 1) % legacyOrder.size).toInt()]

        fun forRoll(seed: Long): ArsenalBodyGeometry =
            entries[Rng(seed xor 0x54455353424F4459L).int(0, entries.lastIndex)]
    }
}

private fun polygon(vararg points: Int): FloatArray = FloatArray(points.size) { points[it] / 40f }

private fun regular(sides: Int, start: Double = 0.0): FloatArray = FloatArray(sides * 2) { entry ->
    val angle = start + (entry / 2) * 2 * PI / sides
    if (entry % 2 == 0) cos(angle).toFloat() else sin(angle).toFloat()
}

/** Curved hulls use these samples for mounting only. The native outline uses exact quadratic and arc commands. */
private fun roundedDeltaMountSamples(): FloatArray = buildList {
    fun point(x: Float, y: Float) {
        add(x / 40f)
        add(y / 40f)
    }
    fun quadratic(x: Float, y: Float, cx: Float, cy: Float, endX: Float, endY: Float) {
        for (i in 1..12) {
            val t = i / 12f
            val u = 1f - t
            point(u * u * x + 2f * u * t * cx + t * t * endX, u * u * y + 2f * u * t * cy + t * t * endY)
        }
    }
    point(38f, -5f)
    quadratic(38f, -5f, 45f, 0f, 38f, 5f)
    point(-23f, 34f)
    quadratic(-23f, 34f, -32f, 38f, -32f, 28f)
    point(-32f, -28f)
    quadratic(-32f, -28f, -32f, -38f, -23f, -34f)
}.toFloatArray()

private fun capsuleMountSamples(): FloatArray = buildList {
    for (side in 1 downTo -1 step 2) {
        for (i in 0..24) {
            val angle = (i / 24.0 - .5) * PI + if (side > 0) 0.0 else PI
            add((side * 17f + 32f * cos(angle).toFloat()) / 40f)
            add(32f * sin(angle).toFloat() / 40f)
        }
    }
}.toFloatArray()
