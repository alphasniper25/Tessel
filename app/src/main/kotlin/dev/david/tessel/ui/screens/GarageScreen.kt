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
fun TankPreview(character: CharacterDef, look: TankLook, modifier: Modifier = Modifier, evolution: TankEvolution = TankEvolution.BASIC, projectileRadius:Float=TankWeaponGeometry.baseRadius(evolution),paintOverride:Int?=null,overlaySkin:Boolean=false, finishes:IntArray?=null) {
    val colors = Theme.colors
    val art = remember { TankArt() }
    val finishArt = remember { dev.david.tessel.platform.game.FinishArt() }
    val bounds = remember(evolution,projectileRadius) { EvolutionPreviewGeometry.bounds(evolution,projectileRadius) }
    Canvas(modifier.clipToBounds()) {
        val pose = bounds.fit(size.width,size.height)
        if (pose.radius <= 0f) return@Canvas
        val radius = if ((finishes?.get(FinishSlot.CHARM.ordinal) ?: -1)>=0) pose.radius*.80f else pose.radius
        art.draw(drawContext.canvas.nativeCanvas, pose.x, pose.y, radius, pose.aimX, pose.aimY, character, look,
            if (colors.dark) dev.david.tessel.design.mix(colors.ink.toArgb(), colors.ground.toArgb(), .16f) else colors.ink.toArgb(),
            if (colors.dark) colors.ink.toArgb() else dev.david.tessel.design.mix(colors.ink.toArgb(), colors.ground.toArgb(), .32f), colors.ground.toArgb(), evolution=evolution,projectileRadius=projectileRadius,paintOverride=paintOverride,overlaySkin=overlaySkin)
        if (finishes!=null) finishArt.body(drawContext.canvas.nativeCanvas,finishes,pose.x,pose.y,radius,-90f)
    }
}

@Composable
fun CharacterPreview(character:CharacterDef,look:TankLook,difficulty:Difficulty,modifier:Modifier=Modifier,
                     compact:Boolean=false,ledger:Ledger?=null,loadouts:Map<TankEvolution,TankLoadout> = emptyMap()) {
    val c=Theme.colors
    val profile=remember(ledger,loadouts){ledger?.equippedProfile(loadouts) ?: ExpansionProfile.EMPTY}
    val stats=remember(character,difficulty,ledger?.researchSkills,profile) {
        dev.david.tessel.core.sim.StartingTankStats.forClass(character,difficulty,ledger?.researchSkills ?: 0L,profile)
    }
    val finishes=remember(ledger){ledger?.campaign?.let{book->IntArray(FinishSlot.entries.size){book.selected(it)}}}
    fun number(value:Float)=String.format(java.util.Locale.US,"%.2f",value).trimEnd('0').trimEnd('.')
    Row(modifier.fillMaxWidth().testTag("starting-tank-card").depotPanel().padding(6.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
        TankPreview(character,look,Modifier.size(if(compact) 58.dp else 72.dp)
            .semantics{contentDescription="${character.label} starting tank"},
            projectileRadius=stats.bulletRadius,paintOverride=finishes?.let{Workshop.paint(it[FinishSlot.PAINT.ordinal])},
            overlaySkin=(finishes?.get(FinishSlot.SKIN.ordinal) ?: -1)>=0,finishes=finishes)
        Column(Modifier.weight(1f)){
            Text(character.label,Type.headline,c.ink)
            Text("HP ${stats.hp}  ·  Damage ${number(stats.damage)}",Type.footnote.merge(Type.numbers),c.ink)
            Text("Speed ${number(stats.speed)} u/s  ·  ${number(stats.fireRate)} shots/s",Type.footnote.merge(Type.numbers),c.ink2)
        }
    }
}

@Composable
internal fun WorkshopPreview(settings:Settings,ledger:Ledger,id:Int?,modifier:Modifier,animated:Boolean=true){
    val legacy=id?.let{GarageCatalog.items.getOrNull(it)}
    val look=if(legacy!=null)settings.tankLook.equip(legacy.id,ledger.cosmeticOwned or (1 shl legacy.id)) else settings.tankLook
    val portrait = remember { WorkshopPortrait() }
    val colors = Theme.colors
    val body = if (colors.dark) dev.david.tessel.design.mix(colors.ink.toArgb(),colors.ground.toArgb(),.16f) else colors.ink.toArgb()
    val facet = if (colors.dark) colors.ink.toArgb() else dev.david.tessel.design.mix(colors.ink.toArgb(),colors.ground.toArgb(),.32f)
    val ground = colors.ground.toArgb()
    val finishes = remember(id,ledger) {
        IntArray(FinishSlot.entries.size) { slot ->
            if (id == null) ledger.campaign.selected(slot)
            else Workshop.item(id)?.takeIf { it.slot.ordinal == slot }?.let { it.id-Workshop.FIRST } ?: -1
        }
    }
    val canAnimate = animated && settings.effectsQuality != dev.david.tessel.platform.store.EffectsQuality.LOW &&
        (FinishSlot.TRAIL.ordinal..FinishSlot.DRONE.ordinal).any { finishes[it] >= 0 }
    val phase = remember(finishes,canAnimate) { mutableFloatStateOf(WorkshopPortrait.samplePhase(finishes)) }
    LaunchedEffect(finishes,canAnimate) {
        if (canAnimate) {
            val start = withFrameMillis { it }
            while (true) {
                withFrameMillis { phase.floatValue = ((it-start) % 1600L) / 1600f }
                kotlinx.coroutines.delay(32)
            }
        }
    }
    Canvas(modifier.clipToBounds()) {
        portrait.draw(drawContext.canvas.nativeCanvas,size.width,size.height,settings.tankClass,look,
            finishes,body,facet,ground,phase.floatValue)
    }
}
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
