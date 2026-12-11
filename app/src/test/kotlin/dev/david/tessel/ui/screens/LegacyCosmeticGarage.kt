package dev.david.tessel.ui.screens

import androidx.compose.foundation.lazy.grid.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.*
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.platform.game.WorkshopPortrait
import dev.david.tessel.platform.game.TankArt
import dev.david.tessel.platform.store.Settings
import dev.david.tessel.ui.components.*
import dev.david.tessel.ui.theme.*

@Composable
internal fun CosmeticTile(settings:Settings, ledger:Ledger, id:Int, modifier:Modifier, action:@Composable ()->Unit){
    val label = Workshop.item(id)?.title ?: GarageCatalog.items[id].label
    Column(modifier.depotPanel().padding(6.dp), horizontalAlignment=Alignment.CenterHorizontally){
        WorkshopPreview(settings,ledger,id,Modifier.fillMaxWidth().weight(1f).semantics { contentDescription=label },animated=false)
        action()
    }
}

@Composable
fun GarageScreen(settings: Settings, ledger: Ledger, onChange: ((Settings) -> Settings) -> Unit, onBack: () -> Unit,
    equipFinish:(Int)->Unit={},resetFinishes:()->Unit={},initialItem:Int?=null) {
    val c=Theme.colors
    var category by androidx.compose.runtime.saveable.rememberSaveable(initialItem) { mutableIntStateOf(initialItem?.let{Workshop.shelf(it).ordinal+1}?:0) }
    val owned=remember(ledger){GarageCatalog.items.map{it.id}.filter(ledger::ownsCosmetic)+Workshop.items.map{it.id}.filter{Workshop.owned(ledger,it)}}
    val ids=remember(category,owned){if(category==0)owned else owned.filter{Workshop.shelf(it).ordinal+1==category}}
    AdaptiveMenu{
        Column(Modifier.fillMaxSize().background(c.ground).padding(8.dp)){
            AccountHeader("Tank Garage",ledger,onBack)
            Segmented(listOf("All")+Workshop.Shelf.entries.map{it.title},category,{category=it})
            Row(Modifier.fillMaxSize(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Column(Modifier.weight(.35f).fillMaxHeight()){
                    WorkshopPreview(settings,ledger,null,Modifier.fillMaxWidth().weight(1f))
                    Segmented(CharacterDef.entries.map{it.label},settings.tankClass.ordinal,{i->onChange{it.copy(tankClass=CharacterDef.fromId(i))}})
                    SmallButton("Default look",{onChange{it.copy(tankLook=TankLook())};resetFinishes()},Modifier.fillMaxWidth())
                }
                if(ids.isEmpty())Box(Modifier.weight(.65f).fillMaxHeight(),contentAlignment=Alignment.Center){FitText("No owned items in this category",14f,c.ink2,Modifier.padding(8.dp))}
                else key(category){
                    val sections=remember(ids){ids.groupBy(Workshop::section)}
                    val initialIndex=remember(sections,initialItem){
                        var index=0
                        for(group in sections.values){
                            val offset=group.indexOf(initialItem)
                            if(offset>=0) return@remember index+offset+1
                            index+=group.size+1
                        }
                        0
                    }
                    val grid=rememberLazyGridState(initialFirstVisibleItemIndex=initialIndex)
                    LazyVerticalGrid(GridCells.Adaptive(112.dp),Modifier.weight(.65f).fillMaxHeight().testTag("garage-grid"),state=grid,
                    verticalArrangement=Arrangement.spacedBy(5.dp),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                    for((section,group) in sections){
                        item(key="section-$section",span={androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan)}){
                            FitText(section,14f,c.ink2,Modifier.fillMaxWidth().padding(top=5.dp),true)
                        }
                    items(group,key={it}){id->
                        val finish=Workshop.item(id)
                        val equipped=if(finish!=null)ledger.campaign.selected(finish.slot.ordinal)==id-Workshop.FIRST
                            else settings.tankLook.get(GarageCatalog.items[id].slot)==id && (GarageCatalog.items[id].slot!=CosmeticSlot.PAINT || ledger.campaign.selected(FinishSlot.PAINT.ordinal)<0) && (GarageCatalog.items[id].slot!=CosmeticSlot.SKIN || ledger.campaign.selected(FinishSlot.SKIN.ordinal)<0)
                        CosmeticTile(settings,ledger,id,Modifier.height(112.dp)){
                            val base=finish==null && GarageCatalog.items[id].cost==0
                            DepotAction(if(equipped && base)"Default" else if(equipped)"Unequip" else "Equip",{
                                if(finish!=null)equipFinish(id) else {
                                    val layer=when(GarageCatalog.items[id].slot){
                                        CosmeticSlot.PAINT->FinishSlot.PAINT;CosmeticSlot.SKIN->FinishSlot.SKIN;else->null
                                    }
                                    val overlay=layer?.let{ledger.campaign.selected(it.ordinal)} ?: -1
                                    if(overlay>=0)equipFinish(overlay+Workshop.FIRST)
                                    onChange{
                                    val slot=GarageCatalog.items[id].slot
                                    val next=if(overlay<0 && it.tankLook.get(slot)==id)TankLook().get(slot) else id
                                    it.copy(cosmeticOwned=ledger.cosmeticOwned,tankLook=it.tankLook.equip(next,ledger.cosmeticOwned))
                                }
                            }},Modifier.fillMaxWidth().height(35.dp).testTag("equip-"+id),enabled=!equipped || !base)
                        }
                    }
                }}}
            }
        }
    }
}
