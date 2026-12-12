package dev.david.tessel.core.content

import kotlin.math.max
import kotlin.math.min

/** Presentation of the existing physical weapon mounts.
 * This is a menu-only camera, never a new barrel or projectile model. */
internal data class EvolutionPreviewBounds(val left:Float,val top:Float,val right:Float,val bottom:Float){
    val width get()=right-left
    val height get()=bottom-top

    /** Uniform scale and optical centering. Includes every weapon corner,
     * hull, carrier and shield, rather than only the farthest muzzle. */
    fun fit(widthPx:Float,heightPx:Float):EvolutionPreviewPose{
        if(widthPx<=0f||heightPx<=0f)return EvolutionPreviewPose(0f,0f,0f)
        val r=min(widthPx*.86f/width,heightPx*.86f/height)
        return EvolutionPreviewPose(widthPx*.5f-(left+right)*.5f*r,
            heightPx*.5f-(top+bottom)*.5f*r,r)
    }
}
internal data class EvolutionPreviewPose(val x:Float,val y:Float,val radius:Float){
    // Identical cardinal aim given to TankArt and the bounds calculation.
    val aimX get()=0f
    val aimY get()=-1f
}
internal object EvolutionPreviewGeometry{
    /** The default aim is upright. A conservative hull circle encloses all selectable shapes.
     * Reserve outline/AA clearance and the actual transverse carrier width. */
    fun bounds(
        frame: TankEvolution,
        projectileRadius: Float = TankWeaponGeometry.baseRadius(frame),
        aimX: Float = 0f,
        aimY: Float = -1f,
        minimumHullExtent: Float = 0f,
        weaponEffectReach: Float = 0f,
        weaponEffectMargin: Float = 0f,
        ramPreviewPadding: Float = 0f,
    ): EvolutionPreviewBounds {
        val hull = max(if (frame.melee) 1.41f else 1.03f, minimumHullExtent)
        var left=-hull;var top=-hull;var right=hull;var bottom=hull
        fun include(localX: Float, localY: Float, margin: Float = .04f) {
            val x = localX * aimX - localY * aimY
            val y = localX * aimY + localY * aimX
            left=min(left,x-margin);right=max(right,x+margin)
            top=min(top,y-margin);bottom=max(bottom,y+margin)
        }
        if (frame.melee) {
            val face = max(projectileRadius, RamGeometry.baseRadius(frame))
            val outer = RamGeometry.outer(frame,face) / Balance.PLAYER_RADIUS
            if (RamGeometry.weapon(frame) == RamWeapon.WEDGE)
                include(outer-face/Balance.PLAYER_RADIUS+ramPreviewPadding,0f,face/Balance.PLAYER_RADIUS+.04f)
            else include(0f,0f,outer+.24f)
        }
        val mounts=TankWeaponGeometry.mounts(frame,projectileRadius=projectileRadius)
        if(TankWeaponGeometry.usesYoke(frame)&&mounts.size>1){
            val half=max(.38f,mounts.maxOf{it.width}*.68f)*.5f+.04f
            for(m in listOf(mounts.first(),mounts.last()))include(m.rootX,m.rootY,half)
        }
        for(m in mounts){
            for(sign in listOf(-1f,1f)){
                val rootHalf=m.width*.5f*sign
                val tipHalf=m.tipWidth*.5f*sign
                // The four polygon vertices used by TankArt, in mount space.
                include(m.rootX-m.dy*rootHalf,m.rootY+m.dx*rootHalf)
                include(m.tipX-m.dy*tipHalf,m.tipY+m.dx*tipHalf)
            }
            if (weaponEffectReach > 0f && !frame.melee && !frame.drones) {
                include(m.tipX + m.dx * weaponEffectReach, m.tipY + m.dy * weaponEffectReach, weaponEffectMargin)
            }
        }
        return EvolutionPreviewBounds(left,top,right,bottom)
    }
}
