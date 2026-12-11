package dev.david.tessel.ui.screens
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.*

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.*
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.ui.theme.Theme

@Composable
internal fun TechniquePanel(ledger:Ledger,sector:Int,onBuy:(String)->Unit,onBack:()->Unit){
    val c=Theme.colors
    val frame=PassiveExpansion.sectors.getOrNull(sector)?.frame
    if(frame==null){
        Column(Modifier.fillMaxSize().background(c.ground).padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            SmallButton("Back",onBack)
            FitText("Drone orders",20f,c.ink,Modifier.fillMaxWidth(),true)
            FitText("Attack sends the fleet after the nearest enemy in range. Focus keeps half the fleet with you. Guard recalls all drones. Tap Guard again, then aim to steer the leader. Release aim to regroup.",15f,c.ink2,Modifier.fillMaxWidth(),maxLines=6)
            FitText("Move each order button in Settings · Battle layout.",13f,c.accent,Modifier.fillMaxWidth())
        }
        return
    }
    val def=Techniques.of(frame)
    val owned=ledger.expansions
    val ids=Techniques.visibleRanks(frame,owned).map{Techniques.rankId(frame,it)}
    Column(Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.displayCutout).padding(8.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
            SmallButton("Back",onBack,Modifier.width(64.dp))
            AbilityIcon(def, c.accent, Modifier.size(24.dp))
            Column(Modifier.weight(1f)){
                FitText(def.name,19f,c.ink,Modifier.fillMaxWidth(),true)
                FitText(frame.label,12f,c.ink2,Modifier.fillMaxWidth())
            }
            FitText("◇ ${ledger.walletBalanceLabel(DepotCurrency.GEMS)} gems",18f,c.coin,bold=true)
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()){
            val content:@Composable (String,Int,Modifier)->Unit={id,i,mod->
                val n=Techniques.purchase(id)!!
                val have=id in owned
                val buy=Techniques.canBuy(id,owned,ledger.gems,ledger.researchSkills!=0L)
                Column(mod.clip(RoundedCornerShape(12.dp)).background(c.surface).border(1.dp,if(have)c.accent else c.line,RoundedCornerShape(12.dp)).padding(8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                    FitText(n.title,16f,c.ink,Modifier.fillMaxWidth(),true,maxLines=2)
                    FitText(if(have)"Owned" else "${n.price} gems",15f,if(have)c.accent else c.coin,Modifier.fillMaxWidth(),true)
                    FitText(def.description(Techniques.rankOf(frame,id)),13f,c.ink2,Modifier.weight(1f).fillMaxWidth(),maxLines=5)
                    FitText(if(n.parent !in owned)"Unlock the connected sector or previous rank first." else if(!have&&ledger.gems<n.price)"Win campaigns to earn gems." else if(have)"Available in future runs." else "Permanent unlock",11f,c.ink3,Modifier.fillMaxWidth(),maxLines=2)
                    SmallButton(if(have)"Unlocked" else "Unlock · ${n.price}",{onBuy(id)},Modifier.fillMaxWidth(),enabled=buy,active=buy)
                }
            }
            if(maxWidth>=maxHeight*1.35f)Row(Modifier.fillMaxSize(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                for((i,id)in ids.withIndex())content(id,i,Modifier.weight(1f).fillMaxHeight())
            }else Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(5.dp)){
                for((i,id)in ids.withIndex())content(id,i,Modifier.weight(1f).fillMaxWidth())
            }
        }
        FitText("Earn Gems from bosses and campaign victories. Each frame has independent skill ranks.",12f,c.ink2,Modifier.fillMaxWidth())
    }
}

@Composable
internal fun TechniqueControl(frame:TankEvolution,active:Int,cooldown:Int,choice:Int=0,modifier:Modifier=Modifier,shape:androidx.compose.ui.graphics.Shape=androidx.compose.foundation.shape.CircleShape,blocked:String?=null,activate:()->Unit){
    val c=Theme.colors
    val technique=Techniques.of(frame,choice)
    val seconds=if(active>0)active else cooldown
    val label=when{
        active>0->"ON ${seconds}s"
        seconds>0->"${seconds}s"
        blocked!=null->blocked
        choice==1->"Repair"
        choice==2->"Drive"
        technique.kind==TechniqueKind.BARREL_CYCLE->"Boost"
        technique.kind==TechniqueKind.STREAMLINE || technique.kind==TechniqueKind.OVERCHARGE->"Boost"
        technique.kind==TechniqueKind.AUTO_AIM->"Aim"
        else->"Ability"
    }
    Box(modifier.size(48.dp).clip(shape).background(c.ground.copy(alpha=.20f))
        .border(if(active>0)2.dp else 1.dp,if(active>0)c.coin else c.accent.copy(alpha=.65f),shape)
        .clickable(enabled=seconds==0 && blocked==null,onClick=activate)
        .semantics{contentDescription=when {
            active>0 -> "${technique.name} active for $active seconds"
            cooldown>0 -> "${technique.name} ready in $cooldown seconds"
            blocked!=null -> "${technique.name}: $blocked"
            else -> technique.name
        }},
        contentAlignment=Alignment.Center){
        val tint = if (active > 0) c.coin else c.ink
        val glyph: (@Composable (Modifier) -> Unit)? = if (seconds == 0 && blocked == null) {
            { modifier -> AbilityIcon(technique, tint, modifier) }
        } else null
        BattleActionLabel(label, if (seconds > 0) "${seconds}s" else blocked ?: label, shape, tint, glyph)
    }
}
