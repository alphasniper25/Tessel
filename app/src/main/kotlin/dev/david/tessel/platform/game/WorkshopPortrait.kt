package dev.david.tessel.platform.game

import android.graphics.Canvas
import android.graphics.Paint
import dev.david.tessel.core.content.*
import kotlin.math.min

/** The shop, garage and home hangar draw the entire loadout on one canvas. */
internal class WorkshopPortrait {
    private val tank = TankArt()
    private val finish = FinishArt()
    private val round = Paint(Paint.ANTI_ALIAS_FLAG)
    private val muzzle = TankWeaponGeometry.projectileMounts(TankEvolution.BASIC).first()
    private val heading = Math.toDegrees(kotlin.math.atan2(AY,AX).toDouble()).toFloat()

    fun draw(c: Canvas, width: Float, height: Float, character: CharacterDef, look: TankLook,
             slots: IntArray, body: Int, facet: Int, ground: Int, phase: Float) {
        val wake = slots[FinishSlot.TRAIL.ordinal]
        val flash = slots[FinishSlot.MUZZLE.ordinal]
        val trail = slots[FinishSlot.DRONE.ordinal]
        val hit = slots[FinishSlot.HIT.ordinal]
        val debris = slots[FinishSlot.BREAK.ordinal]
        val impact = hit >= 0 || debris >= 0
        val shot = trail >= 0 || impact
        // Constant bounds for the whole cycle. Muzzle, round and impact cannot move the chassis.
        val hull = if (slots[FinishSlot.CHARM.ordinal] >= 0) 1.72f else 1.38f
        val rear = if (wake >= 0) 2.60f else hull
        val left = min(-hull,-rear*AX-.22f)
        val bottom = maxOf(hull,-rear*AY+.45f)
        val flashSize = if (flash >= 0) FinishArt.muzzleScale(muzzle.tipWidth)*FinishArt.FLASH_SCALE else 0f
        val flashFront = muzzle.tipX+1.60f*flashSize
        val shotFront = muzzle.tipX+if (shot) 1.55f else 0f
        val shotMargin = if (impact) FinishArt.impactRadius(1f)/Balance.PLAYER_RADIUS*1.12f else .24f
        val right = maxOf(hull,flashFront*AX+.65f*flashSize,shotFront*AX+shotMargin)
        val top = minOf(-hull,flashFront*AY-.85f*flashSize,shotFront*AY-shotMargin)
        val r = min(width*.92f/(right-left),height*.92f/(bottom-top))
        if (r <= 0f) return
        val x = width*.5f-(left+right)*r*.5f
        val y = height*.5f-(top+bottom)*r*.5f
        if (wake >= 0) for (i in 0 until 4) {
            val d = (.65f+(i+phase)*.40f)*r
            finish.mark(c,wake,x-d*AX,y-d*AY,r*.62f,heading,145-i*30)
        }
        tank.draw(c,x,y,r,AX,AY,character,look,body,facet,ground,hullHeading=heading,
            paintOverride=Workshop.paint(slots[FinishSlot.PAINT.ordinal]),overlaySkin=slots[FinishSlot.SKIN.ordinal]>=0)
        finish.body(c,slots,x,y,r,heading)

        val mx = x+r*muzzle.muzzleX(AX,AY)
        val my = y+r*muzzle.muzzleY(AX,AY)
        if (flash >= 0 && phase < .13f) {
            val t = phase/.13f
            c.save()
            c.rotate(heading,mx,my)
            finish.draw(c,flash,mx,my,r*FinishArt.muzzleScale(muzzle.tipWidth)*FinishArt.FLASH_SCALE,t,(250-145*t).toInt())
            c.restore()
        }
        val flight = 1.55f*r
        if (shot && phase in .06f..0.43f) {
            val d = flight*((phase-.06f)/.37f)
            val px = mx+d*AX
            val py = my+d*AY
            if (trail >= 0) finish.shotTrail(c,trail,px,py,AX,AY,r*.15f)
            round.color = facet
            c.drawCircle(px,py,r*.15f,round)
        }
        if (impact && phase in .43f..0.78f) {
            val t = (phase-.43f)/.35f
            val px = mx+flight*AX
            val py = my+flight*AY
            if (hit >= 0) finish.impact(c,hit,px,py,r*FinishArt.impactRadius(t)/Balance.PLAYER_RADIUS,t,(245-195*t).toInt())
            if (debris >= 0) finish.draw(c,debris,px,py,r*(.5f+.5f*t),t,(225-145*t).toInt())
        }
    }

    companion object {
        private const val AX = .8f
        private const val AY = -.6f
        fun samplePhase(slots: IntArray) = when {
            slots[FinishSlot.HIT.ordinal] >= 0 || slots[FinishSlot.BREAK.ordinal] >= 0 -> .57f
            slots[FinishSlot.DRONE.ordinal] >= 0 -> .36f
            else -> .04f
        }
    }
}
