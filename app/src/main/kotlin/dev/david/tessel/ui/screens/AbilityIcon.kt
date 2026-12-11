package dev.david.tessel.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.TechniqueDef
import dev.david.tessel.core.content.TechniqueKind
import dev.david.tessel.core.content.TechniqueKind.*
import dev.david.tessel.core.content.Techniques

internal data class AbilitySymbol(val kind: TechniqueKind?, val mark: Int = 0)

// Shared abilities have one glyph. Named variants in the same family have a distinct
// eight-dot mark drawn from their first stable frame/choice position.
private val abilitySymbols = TankEvolution.entries.flatMap { frame ->
    (0..3).map { choice -> Techniques.of(frame, choice) to (frame.ordinal * 4 + choice + 1) }
}.distinctBy { it.first }.let { abilities ->
    val counts = abilities.groupingBy { it.first.kind }.eachCount()
    abilities.associate { (ability, id) -> ability to AbilitySymbol(ability.kind, if (counts.getValue(ability.kind) > 1) id else 0) }
}

internal fun abilitySymbol(ability: TechniqueDef?) = if (ability == null) AbilitySymbol(null) else abilitySymbols.getValue(ability)

/** The surrounding button or row supplies the ability's accessible name. */
@Composable
internal fun AbilityIcon(ability: TechniqueDef?, tint: Color, modifier: Modifier = Modifier) {
    val symbol = abilitySymbol(ability)
    Canvas(modifier) {
        val span = size.minDimension / 16f
        val origin = center - Offset(span * 8, span * 8)
        val badge = symbol.mark != 0
        val yShift = if (badge) -1f else 0f
        fun point(x: Number, y: Number) = origin + Offset(x.toFloat() * span, (y.toFloat() + yShift) * span)
        fun line(x: Number, y: Number, toX: Number, toY: Number, width: Float = 1.15f) =
            drawLine(tint, point(x, y), point(toX, toY), width * span, cap = StrokeCap.Round)
        fun ring(radius: Float, x: Number = 8, y: Number = 8) = drawCircle(tint, radius * span, point(x, y), style = Stroke(span))
        fun dot(x: Number, y: Number, radius: Float = 1f) = drawCircle(tint, radius * span, point(x, y))
        fun shape(vararg points: Int, solid: Boolean = false) {
            val path = Path()
            for (i in points.indices step 2) {
                val p = point(points[i], points[i+1])
                if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            }
            path.close()
            if (solid) drawPath(path, tint) else drawPath(path, tint, style = Stroke(span))
        }
        when (symbol.kind) {
            AUTO_AIM -> { ring(4.5f); line(8, 1, 8, 5); line(8, 11, 8, 15); line(1, 8, 5, 8); line(11, 8, 15, 8); dot(8, 8) }
            FIELD_REPAIR -> { line(8, 3, 8, 13, 3f); line(3, 8, 13, 8, 3f) }
            PULSE -> { ring(5.5f); shape(8, 4, 12, 8, 8, 12, 4, 8, solid = true) }
            WING_SURGE -> { shape(8, 3, 14, 11, 8, 9, 2, 11, solid = true); line(8, 9, 8, 14) }
            BARREL_CYCLE -> { line(3, 5, 11, 5); line(5, 8, 13, 8); line(3, 11, 11, 11); dot(13, 4, .75f); dot(3, 8, .75f) }
            STREAMLINE -> { line(3, 4, 13, 4); line(2, 7, 11, 7); line(4, 10, 14, 10); line(5, 13, 10, 13) }
            OVERCHARGE -> shape(8, 2, 3, 9, 7, 9, 6, 14, 13, 6, 9, 6, solid = true)
            DRIVE_SURGE -> { line(3, 8, 8, 3); line(8, 3, 13, 8); line(3, 13, 8, 8); line(8, 8, 13, 13) }
            SPECIALIST -> { shape(8, 2, 14, 8, 8, 14, 2, 8); line(5, 8, 11, 8); line(8, 5, 8, 11) }
            STEALTH -> { shape(2, 8, 5, 5, 11, 5, 14, 8, 11, 11, 5, 11); line(3, 13, 13, 3, 1.8f) }
            RAIL_BURST -> { line(2, 11, 12, 3); line(5, 13, 15, 5); line(7, 3, 12, 3); line(15, 5, 15, 10) }
            SHOCKWAVE -> { ring(2.2f); ring(5.5f); dot(8, 8, .7f) }
            PHASE_WING -> { shape(2, 5, 7, 9, 2, 13); shape(14, 5, 9, 9, 14, 13); line(8, 3, 8, 7) }
            SWARM_BROOD -> { shape(8, 2, 11, 7, 5, 7, solid = true); shape(4, 8, 7, 13, 1, 13, solid = true); shape(12, 8, 15, 13, 9, 13, solid = true) }
            RAPID_FIRE -> { shape(2, 4, 8, 8, 2, 12, solid = true); shape(8, 4, 14, 8, 8, 12, solid = true) }
            null -> { shape(3, 4, 8, 2, 13, 4, 12, 10, 8, 14, 4, 10); dot(8, 7); line(8, 8, 8, 11) }
        }
        if (badge) for (bit in 0..7) {
            val x = 1.35f + bit * 1.9f
            val on = symbol.mark and (1 shl bit) != 0
            drawCircle(tint, (if (on) .72f else .35f) * span, origin + Offset(x * span, 14.45f * span), alpha = if (on) 1f else .6f)
        }
    }
}
