package dev.david.tessel.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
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
fun TankPreview(character: CharacterDef, look: TankLook, modifier: Modifier = Modifier, evolution: TankEvolution = TankEvolution.BASIC, projectileRadius:Float=TankWeaponGeometry.baseRadius(evolution)) {
    val colors = Theme.colors
    val art = remember { TankArt() }
    val radiusFactor=remember(evolution,projectileRadius){minOf(if(evolution==TankEvolution.BASIC) .30f else .20f, .42f/(TankWeaponGeometry.mounts(evolution,projectileRadius=projectileRadius).maxOfOrNull{kotlin.math.hypot(it.tipX,it.tipY)+it.tipWidth*.5f}?:1f).coerceAtLeast(1f))}
    Canvas(modifier) {
        art.draw(drawContext.canvas.nativeCanvas, size.width * .46f, size.height * .5f,
            minOf(size.width,size.height)*radiusFactor, .8f, -.6f, character, look,
            if (colors.dark) dev.david.tessel.design.mix(colors.ink.toArgb(), colors.ground.toArgb(), .16f) else colors.ink.toArgb(),
            if (colors.dark) colors.ink.toArgb() else dev.david.tessel.design.mix(colors.ink.toArgb(), colors.ground.toArgb(), .32f), colors.ground.toArgb(), evolution=evolution,projectileRadius=projectileRadius)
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
internal fun WorkshopPreview(settings:Settings,ledger:Ledger,id:Int?,modifier:Modifier){
    val legacy=id?.let{GarageCatalog.items.getOrNull(it)}
    val look=if(legacy!=null)settings.tankLook.equip(legacy.id,ledger.cosmeticOwned or (1 shl legacy.id)) else settings.tankLook
    val art=remember{dev.david.tessel.platform.game.FinishArt()}
    val phase=remember { mutableFloatStateOf(0f) }
    LaunchedEffect(id,settings.effectsQuality){
        if(settings.effectsQuality!=dev.david.tessel.platform.store.EffectsQuality.LOW && (id?.let(Workshop::item)!=null || FinishSlot.entries.any{ledger.campaign.selected(it.ordinal)>=0}))
            while(true){kotlinx.coroutines.delay(65);phase.floatValue=(phase.floatValue+.07f)%1f}
    }
    Box(modifier,contentAlignment=Alignment.Center){
        TankPreview(settings.tankClass,look,Modifier.fillMaxSize())
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()){
            val r=size.minDimension*.29f
            for(slot in FinishSlot.entries){
                val chosen=id?.let(Workshop::item)?.takeIf{it.slot==slot}
                val index=chosen?.id?.minus(Workshop.FIRST)?:ledger.campaign.selected(slot.ordinal)
                if(index<0)continue
                val x=when(slot){FinishSlot.CHARM->center.x+r*.65f;FinishSlot.TRAIL->center.x-r;FinishSlot.MUZZLE,FinishSlot.HIT,FinishSlot.BREAK,FinishSlot.DRONE->center.x+r*1.35f;else->center.x}
                art.draw(drawContext.canvas.nativeCanvas,index,x,center.y,if(slot.ordinal<2)r else r*(.39f+phase.floatValue*.17f),phase.floatValue)
            }
        }
    }
}
@Composable
internal fun WorkshopPages(page:Int,count:Int,set:(Int)->Unit){
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
        SmallButton("‹",{set(page-1)},Modifier.width(44.dp),enabled=page>0)
        FitText("${page+1} / ${maxOf(1,count)}",13f,Theme.colors.ink2,Modifier.width(54.dp))
        SmallButton("›",{set(page+1)},Modifier.width(44.dp),enabled=page+1<count)
    }
}
@Composable
fun GarageScreen(settings: Settings, ledger: Ledger, onChange: ((Settings) -> Settings) -> Unit, onBack: () -> Unit, onShop: () -> Unit = onBack,
    equipFinish:(Int)->Unit={},resetFinishes:()->Unit={},locate:((Int)->Unit)?=null) {
    val c=Theme.colors
    var tab by androidx.compose.runtime.saveable.rememberSaveable{mutableIntStateOf(0)}
    var page by androidx.compose.runtime.saveable.rememberSaveable(tab){mutableIntStateOf(0)}
    var picked by androidx.compose.runtime.saveable.rememberSaveable(tab){mutableIntStateOf(-1)}
    val groups=listOf("Body","Turret","Paint","Skin","Finishes","Effects")
    val ids=when(tab){in 0..3->GarageCatalog.items.filter{it.slot.ordinal==tab}.map{it.id}
        4->Workshop.items.filter{it.slot.ordinal<3}.map{it.id};else->Workshop.items.filter{it.slot.ordinal>=3}.map{it.id}}
    AdaptiveMenu{
        Column(Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.displayCutout).padding(8.dp)){
            AccountHeader("Tank Garage",ledger,onBack)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                groups.forEachIndexed{i,v->DepotAction(v,{tab=i},Modifier.weight(1f).height(34.dp),primary=i==tab)}
            }
            Row(Modifier.fillMaxWidth().weight(1f),horizontalArrangement=Arrangement.spacedBy(12.dp)){
                Column(Modifier.weight(.42f).fillMaxHeight()){
                    WorkshopPreview(settings,ledger,picked.takeIf{it>=0},Modifier.fillMaxWidth().weight(1f))
                    Segmented(CharacterDef.entries.map{it.label},settings.tankClass.ordinal,{i->onChange{it.copy(tankClass=CharacterDef.fromId(i))}})
                    FitText("HP ${Balance.PLAYER_HP+settings.difficulty.bonusHp+settings.tankClass.extraHp} · Speed ${(settings.tankClass.speedScale*100).toInt()}%",12f,c.ink2,Modifier.fillMaxWidth())
                }
                Column(Modifier.weight(.58f).fillMaxHeight(),verticalArrangement=Arrangement.SpaceEvenly){
                    for(row in ids.drop(page*4).take(4).chunked(2)){
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                            for(id in row){
                                val f=Workshop.item(id);val old=GarageCatalog.items.getOrNull(id)
                                val owned=Workshop.owned(ledger,id)
                                val equipped=if(f!=null)ledger.campaign.selected(f.slot.ordinal)==id-Workshop.FIRST else settings.tankLook.get(old!!.slot)==id
                                val state=if(equipped)"Equipped" else if(owned)"Owned" else "Locked"
                                DepotAction("${f?.title?:old!!.label} · $state",{
                                    picked=id
                                    if(owned){if(f!=null)equipFinish(id) else onChange{it.copy(tankLook=it.tankLook.equip(id,ledger.cosmeticOwned))}}
                                },Modifier.weight(1f).height(43.dp),primary=equipped)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                        WorkshopPages(page,(ids.size+3)/4){page=it}
                        if(picked>=0&&!Workshop.owned(ledger,picked))SmallButton("View in shop",{locate?.invoke(picked)?:onShop()},Modifier.width(90.dp))
                        else SmallButton("Default look",{onChange{it.copy(tankLook=TankLook())};resetFinishes();picked=-1},Modifier.width(90.dp))
                    }
                }
            }
        }
    }
}

/** Open geometric turntable below the Home tank. Faint facets preserve the silhouette at small sizes. */
@Composable internal fun HangarPlate(modifier:Modifier){
    val c=Theme.colors
    Canvas(modifier){
        val r=size.minDimension*.43f
        val path=androidx.compose.ui.graphics.Path()
        fun ring(scale:Float){
            path.reset()
            for(i in 0..5){
                val angle=(Math.PI/3*i)
                val x=center.x+kotlin.math.cos(angle).toFloat()*r*scale
                val y=center.y+kotlin.math.sin(angle).toFloat()*r*scale*.82f
                if(i==0)path.moveTo(x,y)else path.lineTo(x,y)
            }
            path.close()
        }
        ring(1f);drawPath(path,c.accent.copy(alpha=.045f));drawPath(path,c.accent.copy(alpha=.24f),style=androidx.compose.ui.graphics.drawscope.Stroke(1.6f))
        ring(.88f);drawPath(path,c.ink2.copy(alpha=.13f),style=androidx.compose.ui.graphics.drawscope.Stroke(1f))
    }
}
