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
    val def=frame?.let(Techniques::of)
    val owned=ledger.expansions
    val ids=if(frame==null)listOf(Techniques.modeId(1),Techniques.modeId(2))else Techniques.visibleRanks(frame,owned).map{Techniques.rankId(frame,it)}
    Column(Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.displayCutout).padding(8.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
            SmallButton("Back",onBack,Modifier.width(64.dp))
            Column(Modifier.weight(1f)){
                FitText(def?.name?:"DRONE COMMAND MODES",19f,c.ink,Modifier.fillMaxWidth(),true)
                FitText(frame?.label?:"Assault is always available. Unlock Focus and Guard permanently.",12f,c.ink2,Modifier.fillMaxWidth())
            }
            FitText("◇ ${ledger.gems} gems",18f,c.coin,bold=true)
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()){
            val content:@Composable (String,Int,Modifier)->Unit={id,i,mod->
                val n=Techniques.purchase(id)!!
                val have=id in owned
                val buy=Techniques.canBuy(id,owned,ledger.gems,ledger.researchSkills!=0L)
                Column(mod.clip(RoundedCornerShape(12.dp)).background(c.surface).border(1.dp,if(have)c.accent else c.line,RoundedCornerShape(12.dp)).padding(8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                    FitText(n.title,16f,c.ink,Modifier.fillMaxWidth(),true,maxLines=2)
                    FitText(if(have)"Owned" else "${n.price} gems",15f,if(have)c.accent else c.coin,Modifier.fillMaxWidth(),true)
                    FitText(def?.description(Techniques.rankOf(frame!!,id))?:if(i==0)"Attack in the aiming direction; otherwise follow the command point." else "Stay close and intercept incoming shots while the rest of the wing attacks.",13f,c.ink2,Modifier.weight(1f).fillMaxWidth(),maxLines=5)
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
        FitText("Gems come from campaign victories. Each frame has independent skill ranks.",12f,c.ink2,Modifier.fillMaxWidth())
    }
}

@Composable
internal fun TechniqueControl(frame:TankEvolution,active:Int,cooldown:Int,activate:()->Unit){
    val c=Theme.colors
    val technique=Techniques.of(frame)
    val seconds=maxOf(active,cooldown)
    val label=when{
        seconds>0->"${seconds}s"
        technique.kind==TechniqueKind.BARREL_CYCLE->"Boost"
        technique.kind==TechniqueKind.STREAMLINE || technique.kind==TechniqueKind.OVERCHARGE->"Boost"
        technique.kind==TechniqueKind.AUTO_AIM->"Aim"
        else->"Ability"
    }
    val shape=androidx.compose.foundation.shape.CircleShape
    Box(Modifier.size(48.dp).clip(shape).background(c.ground.copy(alpha=.20f))
        .border(1.dp,c.accent.copy(alpha=.46f),shape)
        .clickable(enabled=seconds==0,onClick=activate)
        .semantics{contentDescription=if(seconds==0)technique.name else "${technique.name} · $seconds seconds"},
        contentAlignment=Alignment.Center){
        dev.david.tessel.ui.components.Text(label,dev.david.tessel.ui.theme.Type.footnote,c.ink.copy(alpha=.78f))
    }
}

@Composable
internal fun TankModeControl(title:String,alternate:Boolean,switch:()->Unit){
    val c=Theme.colors
    val shape=androidx.compose.foundation.shape.CircleShape
    Box(Modifier.size(44.dp).clip(shape).background(c.ground.copy(alpha=.20f))
        .border(1.dp,if(alternate)c.accent else c.line,shape).clickable(onClick=switch)
        .semantics{contentDescription="$title ${if(alternate)"on" else "off"}. Switch tank mode"},
        contentAlignment=Alignment.Center){
        dev.david.tessel.ui.components.Text(if(alternate)"Alt" else "Mode",dev.david.tessel.ui.theme.Type.footnote,c.ink)
    }
}
