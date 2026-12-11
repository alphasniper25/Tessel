package dev.david.tessel.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import dev.david.tessel.core.content.DepotCurrency
import dev.david.tessel.ui.theme.Theme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal enum class CrateDesign(val title: String) {
    STANDARD("Standard Crate"),
    LEGENDARY("Legendary Crate");

    companion object {
        fun forCurrency(currency: DepotCurrency) = if (currency == DepotCurrency.GOLD) STANDARD else LEGENDARY
    }
}

private data class CrateColors(val side: Color, val face: Color, val top: Color, val trim: Color, val seam: Color, val spark: Color)

@Composable
internal fun R4CrateArt(design: CrateDesign, modifier: Modifier, opening: Float = 0f) {
    val c = Theme.colors
    val colors = when (design) {
        CrateDesign.STANDARD -> CrateColors(
            lerp(c.ground, c.ink2, .34f), lerp(c.surface, c.ink2, .55f), lerp(c.surface, c.ink, .52f),
            lerp(c.surface, c.ink, .63f), c.ground, c.ink,
        )
        CrateDesign.LEGENDARY -> {
            val gem = depotTint(DepotCurrency.GEMS)
            CrateColors(lerp(c.ground, c.coin, .36f), lerp(c.surface, c.coin, .54f), lerp(c.ink, c.coin, .60f),
                c.coin, c.ground, gem)
        }
    }
    Canvas(modifier) {
        val lift = opening.coerceIn(0f, 1f)
        if (lift > 0f) drawCrateBurst(design, colors, lift)
        val lidLift = size.height * .24f * lift
        when (design) {
            CrateDesign.STANDARD -> drawStandardCrate(colors, lidLift)
            CrateDesign.LEGENDARY -> drawLegendaryCrate(colors, lidLift)
        }
    }
}

private fun DrawScope.polygon(color: Color, vararg points: Float) {
    val shape = Path().apply {
        moveTo(points[0] * size.width, points[1] * size.height)
        for (i in 2 until points.size step 2) lineTo(points[i] * size.width, points[i + 1] * size.height)
        close()
    }
    drawPath(shape, color)
}

private fun DrawScope.drawStandardCrate(c: CrateColors, lidLift: Float) {
    polygon(c.seam, .10f,.51f, .22f,.33f, .75f,.33f, .91f,.49f, .91f,.76f, .80f,.87f, .22f,.87f, .10f,.78f)
    polygon(c.side, .12f,.52f, .23f,.59f, .23f,.83f, .12f,.76f)
    polygon(c.face, .25f,.56f, .88f,.51f, .88f,.75f, .79f,.84f, .25f,.84f)
    polygon(c.side, .29f,.62f, .84f,.57f, .84f,.73f, .78f,.79f, .29f,.79f)
    for (x in listOf(.32f, .70f)) polygon(c.trim, x,.61f, x+.06f,.60f, x+.06f,.83f, x,.83f)
    polygon(c.seam, .49f,.65f, .61f,.64f, .61f,.75f, .49f,.76f)
    polygon(c.trim, .51f,.67f, .59f,.66f, .59f,.71f, .51f,.72f)
    translate(top = -lidLift) {
        polygon(c.seam, .09f,.48f, .22f,.30f, .74f,.29f, .92f,.42f, .91f,.54f, .25f,.62f)
        polygon(c.top, .12f,.47f, .24f,.32f, .73f,.32f, .89f,.43f, .25f,.55f)
        polygon(c.face, .25f,.55f, .89f,.43f, .89f,.52f, .25f,.59f)
        polygon(c.side, .12f,.47f, .25f,.55f, .25f,.59f, .12f,.52f)
        for (x in listOf(.30f, .63f)) polygon(c.trim, x,.50f, x+.09f,.49f, x-.01f,.34f, x-.08f,.34f)
    }
}

private fun DrawScope.drawLegendaryCrate(c: CrateColors, lidLift: Float) {
    polygon(c.seam, .12f,.51f, .31f,.34f, .73f,.34f, .88f,.49f, .88f,.72f, .69f,.88f, .29f,.88f, .12f,.72f)
    polygon(c.side, .14f,.54f, .33f,.65f, .32f,.85f, .15f,.70f)
    polygon(c.face, .35f,.61f, .67f,.60f, .85f,.52f, .85f,.70f, .68f,.85f, .35f,.85f)
    polygon(c.trim, .15f,.69f, .34f,.78f, .68f,.78f, .85f,.69f, .68f,.85f, .34f,.85f)
    polygon(c.seam, .36f,.61f, .63f,.61f, .72f,.68f, .61f,.79f, .39f,.79f, .29f,.69f)
    polygon(c.spark, .50f,.60f, .64f,.69f, .50f,.80f, .36f,.69f)
    polygon(lerp(c.spark, Color.White, .56f), .50f,.60f, .55f,.69f, .50f,.80f, .45f,.69f)
    translate(top = -lidLift) {
        polygon(c.seam, .10f,.49f, .27f,.30f, .69f,.28f, .90f,.44f, .90f,.55f, .70f,.65f, .31f,.66f)
        polygon(c.top, .13f,.48f, .30f,.32f, .69f,.30f, .87f,.45f, .69f,.56f, .31f,.57f)
        polygon(c.trim, .31f,.57f, .69f,.56f, .87f,.45f, .87f,.53f, .69f,.62f, .31f,.63f)
        polygon(c.side, .13f,.48f, .31f,.57f, .31f,.63f, .13f,.54f)
        polygon(c.face, .30f,.43f, .49f,.33f, .67f,.41f, .50f,.53f)
        polygon(c.spark, .49f,.35f, .62f,.42f, .50f,.50f, .35f,.43f)
    }
}

private fun DrawScope.drawCrateBurst(design: CrateDesign, c: CrateColors, opening: Float) {
    val origin = Offset(size.width * .5f, size.height * .49f)
    val alpha = sin(opening * PI).toFloat().coerceIn(0f, 1f)
    val premium = design == CrateDesign.LEGENDARY
    val ring = size.minDimension * (.12f + .30f * opening)
    drawCircle(c.spark.copy(alpha = alpha * .52f), ring, origin, style = Stroke(size.minDimension * .012f))
    if (premium) drawCircle(c.trim.copy(alpha = alpha * .48f), ring * .78f, origin, style = Stroke(size.minDimension * .009f))
    val count = if (premium) 12 else 7
    repeat(count) { i ->
        val angle = (i.toDouble() / count * 2.0 + .11) * PI
        val radius = ring * (.84f + (i % 3) * .15f)
        val point = origin + Offset(cos(angle).toFloat(), sin(angle).toFloat()) * radius
        val side = size.minDimension * (if (premium) .028f else .020f)
        drawRect((if (premium && i % 2 == 0) c.trim else c.spark).copy(alpha = alpha),
            topLeft = point, size = Size(side, side))
    }
}
