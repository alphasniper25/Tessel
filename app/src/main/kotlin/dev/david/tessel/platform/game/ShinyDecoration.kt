package dev.david.tessel.platform.game

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import dev.david.tessel.core.balance.GameBalance
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalPalette
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalShiny
import dev.david.tessel.platform.store.EffectsQuality
import kotlin.math.cos
import kotlin.math.sin

internal class ShinyBudget {
    var left = 0
        private set
    internal var emitted = 0
        private set

    fun reset(quality: EffectsQuality, enabled: Boolean) {
        emitted = 0
        left = if (!enabled) 0 else when (quality) {
            EffectsQuality.LOW -> 0
            EffectsQuality.MEDIUM -> GameBalance.Arsenal.Shiny.mediumParticles
            EffectsQuality.HIGH -> GameBalance.Arsenal.Shiny.highParticles
        }
    }

    fun take(): Boolean {
        if (left <= 0) return false
        left--
        emitted++
        return true
    }
}

/** Recycled path and paint, with bounded procedural lifetimes independent of game RNG. */
internal class ShinyDecoration {
    private val path = Path()
    private val brush = Paint(Paint.ANTI_ALIAS_FLAG)

    fun badge(c: Canvas, x: Float, y: Float, size: Float, ink: Int) {
        draw(c,ArsenalShiny.ELEGANT,x,y,size,ink,255)
    }

    fun emit(c: Canvas, item: ArsenalItem, palette: ArsenalPalette, x: Float, y: Float, size: Float,
        time:Long, budget:ShinyBudget) {
        val style = item.shiny ?: return
        if (budget.left==0 || x + size*1.6f < 0f || y + size*1.6f < 0f ||
            x - size*1.6f > c.width || y - size*1.6f > c.height) return
        val count = when(item.rarity) {
            ArsenalRarity.EPIC -> 1
            ArsenalRarity.LEGENDARY -> 2
            ArsenalRarity.MYTHIC -> 3
            else -> return
        }
        val offset = (item.id % 89L).toInt()
        val tick = (time % 1200L).toInt()
        for (i in 0 until count) {
            val age = (tick+offset+i*29)%82
            if (age >= 32) continue
            if (!budget.take()) return
            val phase = age/32f
            val angle = (offset+i*37)*.169f + phase*(if(style==ArsenalShiny.COSMIC)1.1f else .26f)
            val distance = size*(.72f+phase*.6f)
            val opacity = ((1f-phase)*180f).toInt()
            draw(c,style,x+cos(angle)*distance,y+sin(angle)*distance,
                (size*(.15f-.045f*phase)).coerceAtLeast(.75f),
                if(i%2==0)palette.facet else palette.color,opacity)
        }
    }

    private fun draw(c:Canvas,style:ArsenalShiny,x:Float,y:Float,r:Float,ink:Int,alpha:Int) {
        brush.color=ink
        brush.alpha=alpha
        brush.style=Paint.Style.FILL
        path.rewind()
        when(style) {
            ArsenalShiny.EDGY -> {
                path.moveTo(x-r,y+r*.5f);path.lineTo(x-r*.28f,y-r);path.lineTo(x+r,y+r*.11f)
                path.lineTo(x+r*.26f,y+r*.4f)
            }
            ArsenalShiny.CUTE -> {
                path.moveTo(x,y+r*.92f)
                path.cubicTo(x-r*1.6f,y-r*.05f,x-r*.96f,y-r*1.46f,x,y-r*.44f)
                path.cubicTo(x+r*.96f,y-r*1.46f,x+r*1.6f,y-r*.05f,x,y+r*.92f)
            }
            ArsenalShiny.COSMIC, ArsenalShiny.ELEGANT -> {
                val notch = if (style==ArsenalShiny.COSMIC)r*.4f else r*.22f
                path.moveTo(x,y-r);path.lineTo(x+notch,y-notch);path.lineTo(x+r,y);path.lineTo(x+notch,y+notch)
                path.lineTo(x,y+r);path.lineTo(x-notch,y+notch);path.lineTo(x-r,y);path.lineTo(x-notch,y-notch)
            }
            ArsenalShiny.ELECTRIC -> {
                path.moveTo(x+r*.56f,y-r);path.lineTo(x-r*.82f,y+r*.16f);path.lineTo(x-r*.08f,y+r*.08f)
                path.lineTo(x-r*.5f,y+r);path.lineTo(x+r*.89f,y-r*.24f);path.lineTo(x+r*.14f,y-r*.18f)
            }
            ArsenalShiny.NATURE -> {
                path.moveTo(x-r*.88f,y+r*.78f)
                path.quadTo(x-r*.92f,y-r*.8f,x+r*.91f,y-r*.9f)
                path.quadTo(x+r*.69f,y+r*.78f,x-r*.88f,y+r*.78f)
            }
        }
        path.close()
        c.drawPath(path,brush)
    }
}
