package dev.david.tessel.core.content

import kotlin.math.max
import kotlin.math.min

/** Upright presentation of the existing physical weapon mounts.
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
    /** TankArt's upright transform is (localX,localY) -> (localY,-localX).
     * A conservative full hull circle encloses all selectable hull shapes.
     * Reserve outline/AA clearance and the actual transverse carrier width. */
    fun bounds(frame:TankEvolution,projectileRadius:Float=TankWeaponGeometry.baseRadius(frame)):EvolutionPreviewBounds{
        val hull=if(frame.melee)1.41f else 1.03f
        var left=-hull;var top=-hull;var right=hull;var bottom=hull
        fun include(x:Float,y:Float,margin:Float=.04f){
            left=min(left,x-margin);right=max(right,x+margin)
            top=min(top,y-margin);bottom=max(bottom,y+margin)
        }
        val mounts=TankWeaponGeometry.mounts(frame,projectileRadius=projectileRadius)
        if(TankWeaponGeometry.usesYoke(frame)&&mounts.size>1){
            val half=max(.38f,mounts.maxOf{it.width}*.68f)*.5f+.04f
            for(m in listOf(mounts.first(),mounts.last()))include(m.rootY,-m.rootX,half)
        }
        for(m in mounts){
            for(sign in listOf(-1f,1f)){
                val rootHalf=m.width*.5f*sign
                val tipHalf=m.tipWidth*.5f*sign
                // The four polygon vertices used by TankArt, rotated upright.
                include(m.rootY+m.dx*rootHalf,-(m.rootX-m.dy*rootHalf))
                include(m.tipY+m.dx*tipHalf,-(m.tipX-m.dy*tipHalf))
            }
        }
        return EvolutionPreviewBounds(left,top,right,bottom)
    }
}
