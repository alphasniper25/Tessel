package dev.david.tessel.ui.screens

import androidx.compose.foundation.lazy.grid.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.*
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.platform.game.TankArt
import dev.david.tessel.platform.store.Settings
import dev.david.tessel.ui.components.*
import dev.david.tessel.ui.theme.*

@Composable
fun TankPreview(character: CharacterDef, look: TankLook, modifier: Modifier = Modifier, evolution: TankEvolution = TankEvolution.BASIC, projectileRadius:Float=TankWeaponGeometry.baseRadius(evolution),paintOverride:Int?=null,overlaySkin:Boolean=false) {
    val colors = Theme.colors
    val art = remember { TankArt() }
    val radiusFactor=remember(evolution,projectileRadius){minOf(if(evolution==TankEvolution.BASIC) .30f else .20f, .42f/(TankWeaponGeometry.mounts(evolution,projectileRadius=projectileRadius).maxOfOrNull{kotlin.math.hypot(it.tipX,it.tipY)+it.tipWidth*.5f}?:1f).coerceAtLeast(1f))}
    Canvas(modifier) {
        art.draw(drawContext.canvas.nativeCanvas, size.width * .46f, size.height * .5f,
            minOf(size.width,size.height)*radiusFactor, .8f, -.6f, character, look,
            if (colors.dark) dev.david.tessel.design.mix(colors.ink.toArgb(), colors.ground.toArgb(), .16f) else colors.ink.toArgb(),
            if (colors.dark) colors.ink.toArgb() else dev.david.tessel.design.mix(colors.ink.toArgb(), colors.ground.toArgb(), .32f), colors.ground.toArgb(), evolution=evolution,projectileRadius=projectileRadius,paintOverride=paintOverride,overlaySkin=overlaySkin)
    }
}

@Composable
fun CharacterPreview(character: CharacterDef, look: TankLook, difficulty: Difficulty, modifier: Modifier = Modifier, compact: Boolean = false) {
    val c = Theme.colors
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TankPreview(character, look, Modifier.size(if (compact) 48.dp else 66.dp))
        Column(Modifier.weight(1f)) {
            Text(character.label, Type.headline, c.ink)
            Text("HP ${(Balance.PLAYER_HP + difficulty.bonusHp + character.extraHp).coerceAtLeast(1)}  ·  Damage ${(character.damageScale*100).toInt()}%", Type.footnote, c.ink)
            Text("Speed ${(character.speedScale*100).toInt()}%  ·  Fire ${(character.fireScale*100).toInt()}%", Type.footnote, c.ink)
            if (!compact) Text(character.description, Type.footnote, c.ink2)
        }
    }
}

@Composable
internal fun WorkshopPreview(settings:Settings,ledger:Ledger,id:Int?,modifier:Modifier,animated:Boolean=true){
    val legacy=id?.let{GarageCatalog.items.getOrNull(it)}
    val look=if(legacy!=null)settings.tankLook.equip(legacy.id,ledger.cosmeticOwned or (1 shl legacy.id)) else settings.tankLook
    val art=remember{dev.david.tessel.platform.game.FinishArt()}
    val finishes=remember(id,ledger){
        IntArray(FinishSlot.entries.size){slot->
            if(id==null)ledger.campaign.selected(slot) else Workshop.item(id)?.takeIf{it.slot.ordinal==slot}?.let{it.id-Workshop.FIRST}?:-1
        }
    }
    val bodyScale=remember{minOf(.30f,.42f/(TankWeaponGeometry.mounts(TankEvolution.BASIC).maxOfOrNull{kotlin.math.hypot(it.tipX,it.tipY)+it.tipWidth*.5f}?:1f).coerceAtLeast(1f))}
    val phase=remember(id){mutableFloatStateOf(.04f)}
    LaunchedEffect(finishes,animated,settings.effectsQuality){
        if(animated && settings.effectsQuality!=dev.david.tessel.platform.store.EffectsQuality.LOW && (3..7).any{finishes[it]>=0})
            while(true){kotlinx.coroutines.delay(60);phase.floatValue=(phase.floatValue+.055f)%1f}
    }
    Box(modifier,contentAlignment=Alignment.Center){
        Canvas(Modifier.fillMaxSize()){
            val trail=finishes[FinishSlot.TRAIL.ordinal]
            if(trail>=0){
                val r=size.minDimension*.20f
                for(i in 5 downTo 0){val d=(i+phase.floatValue)*r*.58f
                    art.mark(drawContext.canvas.nativeCanvas,trail,size.width*.46f-d*.8f,center.y+d*.6f,r,-36.87f,165-i*24)}
            }
        }
        TankPreview(settings.tankClass,look,Modifier.fillMaxSize(),paintOverride=Workshop.paint(finishes[FinishSlot.PAINT.ordinal]),overlaySkin=finishes[FinishSlot.SKIN.ordinal]>=0)
        Canvas(Modifier.fillMaxSize()){
            val scale=bodyScale
            val r=size.minDimension*scale
            val x=size.width*.46f;val y=center.y
            val canvas=drawContext.canvas.nativeCanvas
            for(slot in FinishSlot.entries){
                val index=finishes[slot.ordinal]
                if(index<0)continue
                when(slot){
                    FinishSlot.TRAIL,FinishSlot.PAINT->Unit
                    FinishSlot.CHARM->art.mount(canvas,index,x,y,r,-36.87f)
                    FinishSlot.TRIM,FinishSlot.SKIN->art.draw(canvas,index,x,y,r)
                    FinishSlot.MUZZLE->{
                        val t=if(animated)(phase.floatValue*2f)%1f else .08f
                        if(t<.40f){
                            for(m in TankWeaponGeometry.projectileMounts(TankEvolution.BASIC)){
                                val px=x+r*m.muzzleX(.8f,-.6f);val py=y+r*m.muzzleY(.8f,-.6f)
                                canvas.save();canvas.rotate(-36.87f+Math.toDegrees(m.angle.toDouble()).toFloat(),px,py)
                                art.draw(canvas,index,px,py,r*m.tipWidth*2.7f,t/.40f,250-(160*t/.40f).toInt());canvas.restore()
                            }
                        }
                    }
                    else->{
                        val t=phase.floatValue
                        val d=2.05f
                        val px=x+r*d*.8f;val py=y-r*d*.6f
                        canvas.save();canvas.rotate(-36.87f,px,py)
                        art.draw(canvas,index,px,py,r*(.31f+.46f*t),t,235-(95*t).toInt());canvas.restore()
                    }
                }
            }
        }
    }
}
@Composable
internal fun CosmeticTile(settings:Settings, ledger:Ledger, id:Int, modifier:Modifier, action:@Composable ()->Unit){
    val label = Workshop.item(id)?.title ?: GarageCatalog.items[id].label
    Column(modifier.depotPanel().padding(6.dp), horizontalAlignment=Alignment.CenterHorizontally){
        WorkshopPreview(settings,ledger,id,Modifier.fillMaxWidth().weight(1f).semantics { contentDescription=label })
        action()
    }
}

@Composable
fun GarageScreen(settings: Settings, ledger: Ledger, onChange: ((Settings) -> Settings) -> Unit, onBack: () -> Unit,
    equipFinish:(Int)->Unit={},resetFinishes:()->Unit={}) {
    val c=Theme.colors
    var category by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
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
                else key(category){LazyVerticalGrid(GridCells.Adaptive(112.dp),Modifier.weight(.65f).fillMaxHeight().testTag("garage-grid"),
                    verticalArrangement=Arrangement.spacedBy(5.dp),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                    for((section,group) in ids.groupBy(Workshop::section)){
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

/** Open geometric turntable below the Home tank. Faint facets preserve the silhouette at small sizes. */
@Composable internal fun HangarPlate(modifier:Modifier){
    val c=Theme.colors
    Canvas(modifier){
        val width=size.minDimension*.82f
        val height=width*.60f
        drawOval(c.line,androidx.compose.ui.geometry.Offset(center.x-width/2,center.y-height/2),
            androidx.compose.ui.geometry.Size(width,height),style=androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
    }
}
