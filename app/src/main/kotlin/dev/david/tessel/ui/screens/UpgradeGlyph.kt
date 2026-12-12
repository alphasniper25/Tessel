package dev.david.tessel.ui.screens

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import dev.david.tessel.core.content.*

/** Vector-only upgrade symbols; no platform-dependent unicode glyphs. */
internal fun DrawScope.upgradeGlyph(id:Int,at:Offset,r:Float,color:Color,utility:Boolean=false){
    val width=(r*.17f).coerceAtLeast(.75f)
    fun p(x:Float,y:Float)=at+Offset(x*r,y*r)
    fun l(x:Float,y:Float,a:Float,b:Float)=drawLine(color,p(x,y),p(a,b),width,StrokeCap.Round)
    fun path(vararg coords:Float,close:Boolean=false){
        val q=Path();val first=p(coords[0],coords[1]);q.moveTo(first.x,first.y)
        var i=2;while(i<coords.size){val n=p(coords[i],coords[i+1]);q.lineTo(n.x,n.y);i+=2}
        if(close)q.close();drawPath(q,color,style=Stroke(width,cap=StrokeCap.Round))
    }
    if (utility && id == Upgrades.UPGRADE_LUCK) {
        skillGlyph(SkillBonus.LUCK, at, r, color)
        return
    }
    if (utility && id == Upgrades.FREE_REROLL) {
        drawArc(color, 15f, 275f, false, p(-.84f, -.84f), Size(1.68f * r, 1.68f * r), style = Stroke(width))
        path(.14f,-.89f,.83f,-.5f,.13f,-.28f)
        return
    }
    when(Upgrades.of(id).stat){
        UpgradeStat.DAMAGE,UpgradeStat.DAMAGE_BONUS->skillGlyph(SkillBonus.DAMAGE,at,r,color)
        UpgradeStat.FIRE_RATE,UpgradeStat.VELOCITY,UpgradeStat.VOLLEY->skillGlyph(SkillBonus.FIRE_RATE,at,r,color)
        UpgradeStat.RANGE->skillGlyph(SkillBonus.RANGE,at,r,color)
        UpgradeStat.SPEED,UpgradeStat.SPEED_BONUS->skillGlyph(SkillBonus.SPEED,at,r,color)
        UpgradeStat.MAX_HP,UpgradeStat.SHIELD_RECHARGE->skillGlyph(SkillBonus.HEALTH,at,r,color)
        UpgradeStat.MAGNET->skillGlyph(SkillBonus.PICKUP,at,r,color)
        UpgradeStat.HEAL->skillGlyph(SkillBonus.HEAL_POWER,at,r,color)
        UpgradeStat.CRIT_CHANCE,UpgradeStat.CRIT_POWER->skillGlyph(SkillBonus.LUCK,at,r,color)
        UpgradeStat.PIERCE->{l(-.9f,0f,.9f,0f);path(.4f,-.5f,.95f,0f,.4f,.5f);l(-.35f,-.65f,-.35f,.65f)}
        UpgradeStat.CALIBER->{drawCircle(color,r*.82f,at,style=Stroke(width));drawCircle(color,r*.28f,at)}
        UpgradeStat.WEALTH->{drawCircle(color,r*.87f,at,style=Stroke(width));l(0f,-.48f,0f,.48f)}
        UpgradeStat.RAM->path(-.8f,-.65f,.2f,-.65f,.9f,0f,.2f,.65f,-.8f,.65f,close=true)
        UpgradeStat.DRONE_POWER->{path(0f,-.95f,.95f,.75f,-.95f,.75f,close=true);drawCircle(color,r*.13f,at)}
        UpgradeStat.DAMAGE_RESISTANCE->path(-.79f,-.8f,.79f,-.8f,.74f,.25f,0f,.88f,-.74f,.25f,close=true)
        UpgradeStat.PICKUP_EFFICIENCY->{drawCircle(color,r*.69f,at,style=Stroke(width));l(-.32f,0f,.32f,0f);l(0f,-.32f,0f,.32f)}
        UpgradeStat.DRONE_SPEED->{path(.94f,0f,-.55f,-.72f,-.45f,.72f,close=true);l(-.95f,-.23f,-.57f,-.23f);l(-.95f,.23f,-.57f,.23f)}
        UpgradeStat.REGEN->{drawArc(color,35f,265f,false,p(-.9f,-.9f),Size(1.8f*r,1.8f*r),style=Stroke(width));path(.32f,-.96f,.86f,-.45f,.25f,-.30f);l(-.35f,0f,.35f,0f);l(0f,-.35f,0f,.35f)}
    }
}
