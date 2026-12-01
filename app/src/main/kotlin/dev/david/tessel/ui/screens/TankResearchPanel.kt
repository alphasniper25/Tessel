package dev.david.tessel.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.*
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.ui.components.*
import dev.david.tessel.ui.theme.*
import java.util.Locale

/** Per-frame gem research: shared family and exact frame, no general Gold gate. */
@Composable
internal fun TankResearchPanel(frame:TankEvolution,ledger:Ledger,onBuy:(String)->Unit,modifier:Modifier,
    bridges:List<OrganicResearch.Bridge>,onBridge:(String)->Boolean){
    val c=Theme.colors;val owned=ledger.expansions
    val family=PassiveExpansion.familyId(frame);val exact=PassiveExpansion.frameId(frame)
    var sector by rememberSaveable(frame.ordinal){mutableIntStateOf(exact)}
    var focus by rememberSaveable(frame.ordinal){mutableStateOf<String?>(null)}
    var selected by rememberSaveable(frame.ordinal){mutableStateOf<String?>(null)}
    val root=PassiveExpansion.root(sector)
    val ids=remember(sector,focus,owned){
        buildList{
            val p=focus?:root
            add(p)
            if(p in owned)addAll(PassiveExpansion.children(p).filter{it.depth<=dev.david.tessel.core.balance.GameBalance.Organic.legacyPurchaseDepth}.map{it.id})
        }.distinct()
    }
    val current=selected?.takeIf{it in ids}?:ids.first()
    val node=PassiveExpansion.node(current)!!
    val have=current in owned;val can=ledger.canBuyTankResearch(frame,current)
    val price=ledger.tankResearchPrice(current)?:0
    Column(modifier.fillMaxWidth().testTag("tank-research"),verticalArrangement=Arrangement.spacedBy(8.dp)){
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
            TankPreview(CharacterDef.BALANCED,TankLook(),Modifier.size(64.dp),frame)
            Column(Modifier.weight(1f)){
                FitText(frame.label+" RESEARCH",19f,c.ink,Modifier.fillMaxWidth(),true)
                FitText("Permanent · Gem purchases only",12f,c.ink2,Modifier.fillMaxWidth())
            }
            DepotWallet(DepotCurrency.GEMS,ledger.gems,Modifier.width(75.dp))
        }
        Segmented(listOf("Tank","Shared family"),if(sector==exact)0 else 1,{sector=if(it==0)exact else family;focus=null;selected=null})
        if(sector==exact&&PassiveExpansion.root(family) !in owned)
            Text("Unlock the shared family gateway first.",Type.footnote,c.ink2)
        if(focus!=null)SecondaryButton("Parent branch",{focus=PassiveExpansion.node(focus!!)?.let(PassiveExpansion::parent)?.takeIf{it.startsWith("$sector:")&&it!=root};selected=null},Modifier.fillMaxWidth())
        LazyColumn(Modifier.weight(1f).fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(5.dp)){
            items(ids,key={it}){id->
                val n=PassiveExpansion.node(id)!!
                val bought=id in owned
                val available=ledger.canBuyTankResearch(frame,id)
                Row(Modifier.fillMaxWidth().depotPanel(if(id==current)c.raised else c.surface).clickable{selected=id}.padding(9.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    Glyph(DepotGlyph.GEM,if(bought)c.accent else depotTint(DepotCurrency.GEMS),Modifier.size(24.dp))
                    Column(Modifier.weight(1f)){
                        Text(n.name,Type.subhead,c.ink)
                        Text(if(bought)"Owned" else "${ledger.tankResearchPrice(id)} gems",Type.caption,if(available)c.accent else c.ink2)
                    }
                    if(bought && n.depth in 1 until dev.david.tessel.core.balance.GameBalance.Organic.legacyPurchaseDepth)
                        SecondaryButton("Branch",{focus=id;selected=id})
                }
            }
            if(sector==exact && focus==null)items(bridges,key={it.id}){bridge->
                val title="${bridge.a.label} + ${bridge.b.label} · ${bridge.effect.title}"
                val ownedLink=ledger.ownsBridge(bridge)
                DepotAction(if(ownedLink)"$title · Owned" else "$title · ${bridge.gems} Gems",
                    {onBridge(bridge.id)},Modifier.fillMaxWidth().height(40.dp),enabled=ledger.canBuyBridge(bridge),
                    currency=DepotCurrency.GEMS)
            }
        }
        Column(Modifier.fillMaxWidth().depotPanel().padding(8.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
            FitText(node.name,16f,c.ink,Modifier.fillMaxWidth(),true)
            val count=ledger.expansionProfile.count(node.sector,node.effect)
            val before=PassiveExpansion.percent(count,node.sector,node.effect)
            val after=PassiveExpansion.percent(count+if(have)0 else 1,node.sector,node.effect)
            val text=node.effect.title+" · "+String.format(Locale.US,"%.2f%% → %.2f%%",before*100,after*100)
            FitText(text,12f,c.ink2,Modifier.fillMaxWidth(),maxLines=3)
            DepotAction(if(have)"Owned" else "Unlock · $price Gems",{onBuy(current)},Modifier.fillMaxWidth().height(40.dp),enabled=can,primary=can,currency=DepotCurrency.GEMS)
        }
    }
}
