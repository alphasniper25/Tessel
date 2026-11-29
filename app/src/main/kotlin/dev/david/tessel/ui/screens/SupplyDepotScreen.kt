package dev.david.tessel.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.david.tessel.BuildConfig
import dev.david.tessel.core.content.*
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.platform.store.Settings
import dev.david.tessel.ui.components.pressScale
import dev.david.tessel.ui.theme.Theme

internal enum class DepotGlyph { GIFT,SHOP,TANK,STATS,TREE,ARSENAL,GOLD,GEM,PLAY }
private enum class DepotTab(val title:String,val icon:DepotGlyph){
    FEATURED("Featured",DepotGlyph.GIFT),SKINS("Tank skins",DepotGlyph.TANK),PARTS("Tank parts",DepotGlyph.ARSENAL),
    EFFECTS("Effects",DepotGlyph.TREE),BUNDLES("Bundles",DepotGlyph.GIFT),GOLD("Gold",DepotGlyph.GOLD),
    GEMS("Gems",DepotGlyph.GEM),FREE("Free rewards",DepotGlyph.PLAY)
}
@Composable
internal fun Modifier.depotPanel(fill:Color=Theme.colors.surface):Modifier{
    val c=Theme.colors;val shape=RoundedCornerShape(10.dp)
    return clip(shape).background(fill).border(1.dp,c.line,shape)
}
@Composable
private fun depotTint(currency:DepotCurrency):Color{
    val c=Theme.colors
    return if(currency==DepotCurrency.GOLD)c.coin else Color(if(c.dark)0xFF80D6F5 else 0xFF1E759C)
}
@Composable
private fun Glyph(g:DepotGlyph,color:Color,modifier:Modifier=Modifier){
    Canvas(modifier){
        val w=size.minDimension;val sw=w*.075f
        val x=(size.width-w)/2;val y=(size.height-w)/2
        translate(x,y){
            fun line(x1:Float,y1:Float,x2:Float,y2:Float)=drawLine(color,Offset(x1*w,y1*w),Offset(x2*w,y2*w),sw)
            fun rect(x1:Float,y1:Float,x2:Float,y2:Float)=drawRect(color,Offset(x1*w,y1*w),Size((x2-x1)*w,(y2-y1)*w),style=Stroke(sw))
            fun circle(cx:Float,cy:Float,r:Float,fill:Boolean=false){
                if(fill)drawCircle(color,r*w,Offset(cx*w,cy*w))else drawCircle(color,r*w,Offset(cx*w,cy*w),style=Stroke(sw))
            }
            when(g){
                DepotGlyph.GIFT->{rect(.20f,.38f,.80f,.85f);rect(.13f,.23f,.87f,.38f);line(.50f,.23f,.50f,.85f);line(.50f,.23f,.29f,.08f);line(.50f,.23f,.71f,.08f)}
                DepotGlyph.SHOP->{rect(.19f,.32f,.81f,.86f);drawArc(color,180f,180f,false,Offset(.33f*w,.08f*w),Size(.34f*w,.43f*w),style=Stroke(sw))}
                DepotGlyph.TANK->{circle(.50f,.57f,.30f);circle(.50f,.57f,.12f);rect(.43f,.09f,.57f,.27f)}
                DepotGlyph.STATS->{drawRect(color,Offset(.17f*w,.55f*w),Size(.17f*w,.30f*w));drawRect(color,Offset(.42f*w,.34f*w),Size(.17f*w,.51f*w));drawRect(color,Offset(.67f*w,.13f*w),Size(.17f*w,.72f*w))}
                DepotGlyph.TREE->{line(.50f,.80f,.50f,.48f);line(.50f,.48f,.22f,.19f);line(.50f,.48f,.78f,.19f);circle(.50f,.80f,.10f,true);circle(.22f,.19f,.10f,true);circle(.78f,.19f,.10f,true);circle(.50f,.48f,.10f,true)}
                DepotGlyph.ARSENAL->{rect(.16f,.32f,.84f,.83f);rect(.37f,.15f,.63f,.32f);line(.16f,.51f,.84f,.51f)}
                DepotGlyph.GOLD->{circle(.50f,.50f,.38f,true);drawCircle(color.copy(alpha=.65f),w*.28f,Offset(w*.5f,w*.5f),style=Stroke(sw))}
                DepotGlyph.GEM->{val p=Path().apply{moveTo(w*.25f,w*.16f);lineTo(w*.75f,w*.16f);lineTo(w*.90f,w*.40f);lineTo(w*.50f,w*.90f);lineTo(w*.10f,w*.40f);close()};drawPath(p,color)}
                DepotGlyph.PLAY->{rect(.10f,.22f,.90f,.78f);val p=Path().apply{moveTo(w*.39f,w*.34f);lineTo(w*.69f,w*.50f);lineTo(w*.39f,w*.66f);close()};drawPath(p,color)}
            }
        }
    }
}
@Composable
internal fun DepotAction(label:String,onClick:()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true,primary:Boolean=false){
    val c=Theme.colors;val src=remember{MutableInteractionSource()}
    Box(modifier.pressScale(src,enabled,8.dp).clip(RoundedCornerShape(8.dp))
        .background(if(primary&&enabled)c.accent else c.track)
        .border(1.dp,if(primary&&enabled)c.accent else c.line,RoundedCornerShape(8.dp))
        .clickable(src,indication=null,enabled=enabled,role=Role.Button,onClick=onClick)
        .padding(horizontal=4.dp,vertical=3.dp),contentAlignment=Alignment.Center){
        FitText(label,14f,if(!enabled)c.ink3 else if(primary)c.ground else c.ink,bold=true,maxLines=2)
    }
}
@Composable
internal fun DepotNav(label:String,glyph:DepotGlyph,onClick:()->Unit,modifier:Modifier=Modifier,active:Boolean=false){
    val c=Theme.colors;val src=remember{MutableInteractionSource()}
    Row(modifier.pressScale(src,corner=8.dp).clip(RoundedCornerShape(8.dp))
        .background(if(active)c.accent.copy(alpha=.16f) else c.raised)
        .border(1.dp,if(active)c.accent else c.line,RoundedCornerShape(8.dp))
        .clickable(src,indication=null,role=Role.Button,onClick=onClick).padding(horizontal=5.dp),
        horizontalArrangement=Arrangement.spacedBy(5.dp),verticalAlignment=Alignment.CenterVertically){
        Glyph(glyph,if(active)c.accent else c.ink2,Modifier.size(20.dp))
        FitText(label,14f,if(active)c.accent else c.ink,Modifier.weight(1f),true,maxLines=2)
    }
}
@Composable
internal fun DepotWallet(currency:DepotCurrency,amount:Int,modifier:Modifier=Modifier,onClick:(()->Unit)?=null){
    val color=depotTint(currency);val c=Theme.colors
    Row(modifier.height(36.dp).depotPanel(c.raised).then(if(onClick!=null)Modifier.clickable(role=Role.Button){onClick()}else Modifier)
        .padding(horizontal=6.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){
        Glyph(if(currency==DepotCurrency.GOLD)DepotGlyph.GOLD else DepotGlyph.GEM,color,Modifier.size(16.dp))
        FitText(amount.toString(),15f,color,Modifier.weight(1f,fill=false),true)
    }
}
@Composable
private fun CurrencyArt(currency:DepotCurrency,modifier:Modifier){
    val color=depotTint(currency)
    Box(modifier,contentAlignment=Alignment.Center){
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy((-5).dp)){
            Glyph(if(currency==DepotCurrency.GOLD)DepotGlyph.GOLD else DepotGlyph.GEM,color.copy(alpha=.78f),Modifier.size(31.dp))
            Glyph(if(currency==DepotCurrency.GOLD)DepotGlyph.GOLD else DepotGlyph.GEM,color,Modifier.size(44.dp))
            Glyph(if(currency==DepotCurrency.GOLD)DepotGlyph.GOLD else DepotGlyph.GEM,color.copy(alpha=.83f),Modifier.size(31.dp))
        }
    }
}
@Composable
private fun PackCard(p:DepotPack,modifier:Modifier){
    val c=Theme.colors;val tint=depotTint(p.currency)
    Column(modifier.depotPanel().padding(6.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(3.dp)){
        FitText(if(p.currency==DepotCurrency.GOLD)"GOLD PACK" else "GEM PACK",11f,tint,Modifier.fillMaxWidth(),true)
        CurrencyArt(p.currency,Modifier.weight(1f).fillMaxWidth())
        FitText("${p.amount} ${p.currency.label}",20f,c.ink,Modifier.fillMaxWidth(),true)
        DepotAction("${p.samplePrice} · Preview",{},Modifier.fillMaxWidth().height(35.dp),enabled=false)
    }
}
@Composable
private fun AdCard(currency:DepotCurrency,modifier:Modifier){
    val c=Theme.colors;val tint=depotTint(currency);val gold=currency==DepotCurrency.GOLD
    val amount=if(gold)DepotCatalog.GOLD_AD_REWARD else DepotCatalog.GEM_AD_REWARD
    val limit=if(gold)DepotCatalog.GOLD_AD_LIMIT else DepotCatalog.GEM_AD_LIMIT
    Column(modifier.depotPanel().padding(5.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
        Row(Modifier.weight(1f).fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
            Glyph(if(gold)DepotGlyph.GOLD else DepotGlyph.GEM,tint,Modifier.size(27.dp))
            Column(Modifier.weight(1f)){
                FitText(if(gold)"FREE GOLD" else "FREE GEM",12f,tint,Modifier.fillMaxWidth(),true)
                FitText("+$amount ${currency.label} · $limit/day",12f,c.ink,Modifier.fillMaxWidth(),true,maxLines=2)
            }
        }
        DepotAction("Watch ad · Not connected",{},Modifier.fillMaxWidth().height(31.dp),enabled=false)
    }
}
@Composable
private fun CosmeticCard(offer:DepotCosmetic,settings:Settings,ledger:Ledger,onCosmetic:(Int)->Unit,modifier:Modifier){
    val c=Theme.colors;val item=GarageCatalog.items[offer.id]
    val owned=ledger.ownsCosmetic(offer.id)
    val equipped=settings.tankLook.get(item.slot)==offer.id
    val balance=if(offer.currency==DepotCurrency.GOLD)ledger.gold else ledger.gems
    val look=settings.tankLook.equip(offer.id,ledger.cosmeticOwned or (1 shl offer.id))
    Column(modifier.depotPanel().padding(5.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
        FitText(item.slot.name,10f,c.ink2,Modifier.fillMaxWidth())
        TankPreview(settings.tankClass,look,Modifier.weight(1f).fillMaxWidth())
        FitText(item.label,16f,c.ink,Modifier.fillMaxWidth(),true)
        DepotAction(when{equipped&&owned->"Equipped";owned->"Equip";else->"${offer.price} ${offer.currency.label}"},{onCosmetic(offer.id)},Modifier.fillMaxWidth().height(34.dp),
            enabled=ledger.garageMigrated&&!(equipped&&owned)&&(owned||balance>=offer.price))
    }
}
@Composable
private fun BundleCard(settings:Settings,modifier:Modifier){
    val c=Theme.colors
    Row(modifier.depotPanel(c.raised).padding(7.dp),horizontalArrangement=Arrangement.spacedBy(4.dp),verticalAlignment=Alignment.CenterVertically){
        Column(Modifier.weight(.60f).fillMaxHeight(),verticalArrangement=Arrangement.spacedBy(3.dp)){
            FitText("FEATURED BUNDLE",10f,c.accent,Modifier.fillMaxWidth(),true)
            FitText("FROSTLINE",22f,c.ink,Modifier.fillMaxWidth(),true)
            FitText("Ice paint · matching cosmetic parts",12f,c.ink2,Modifier.weight(1f).fillMaxWidth(),maxLines=3)
            DepotAction("€4.99 · Preview",{},Modifier.fillMaxWidth().height(34.dp),enabled=false)
        }
        TankPreview(settings.tankClass,TankLook(body=3,turret=17,paint=20,skin=14),Modifier.weight(.40f).fillMaxHeight())
    }
}
@Composable
private fun EffectPreview(label:String,modifier:Modifier){
    val c=Theme.colors
    Column(modifier.depotPanel().padding(8.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
        FitText(label,17f,c.ink,Modifier.fillMaxWidth(),true)
        Canvas(Modifier.weight(1f).fillMaxWidth()){
            val mid=Offset(size.width*.62f,size.height*.48f)
            for(i in 0..5){
                val k=(i+1)/6f
                drawCircle(c.accent.copy(alpha=.48f*(1-k)),size.minDimension*.42f*k,mid,style=Stroke(2.dp.toPx()))
                drawLine(c.accent.copy(alpha=.62f*(1-k)),Offset(size.width*.1f,size.height*(.2f+k*.6f)),mid,2.dp.toPx())
            }
        }
        DepotAction("Preview · Not available",{},Modifier.fillMaxWidth().height(36.dp),enabled=false)
    }
}
@Composable
fun SupplyDepotScreen(settings:Settings,ledger:Ledger,onBack:()->Unit,onCosmetic:(Int)->Unit){
    val c=Theme.colors
    var tabIndex by rememberSaveable{mutableIntStateOf(0)}
    var page by rememberSaveable{mutableIntStateOf(0)}
    val tab=DepotTab.entries.getOrElse(tabIndex){DepotTab.FEATURED}
    fun choose(t:DepotTab){tabIndex=t.ordinal;page=0}
    Column(Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.displayCutout).padding(7.dp).testTag("s13-supply-depot"),verticalArrangement=Arrangement.spacedBy(6.dp)){
        Row(Modifier.fillMaxWidth().height(47.dp).depotPanel().padding(horizontal=5.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
            DepotAction("‹ Home",onBack,Modifier.width(75.dp).height(39.dp))
            FitText("SUPPLY DEPOT",23f,c.ink,Modifier.weight(1f),true)
            DepotWallet(DepotCurrency.GOLD,ledger.gold,Modifier.width(100.dp),{choose(DepotTab.GOLD)})
            DepotWallet(DepotCurrency.GEMS,ledger.gems,Modifier.width(82.dp),{choose(DepotTab.GEMS)})
        }
        Row(Modifier.weight(1f).fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            Column(Modifier.weight(.22f).fillMaxHeight().depotPanel().padding(4.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
                DepotTab.entries.forEach{t->DepotNav(t.title,t.icon,{choose(t)},Modifier.weight(1f).fillMaxWidth().testTag("depot-tab-"+t.name),tab==t)}
            }
            Column(Modifier.weight(.78f).fillMaxHeight(),verticalArrangement=Arrangement.spacedBy(5.dp)){
                FitText(tab.title.uppercase(),15f,c.accent,Modifier.fillMaxWidth(),true)
                when(tab){
                    DepotTab.FEATURED->{
                        Row(Modifier.weight(1f).fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                            BundleCard(settings,Modifier.weight(1.6f).fillMaxHeight())
                            PackCard(DepotCatalog.packs(DepotCurrency.GEMS)[1],Modifier.weight(1f).fillMaxHeight())
                        }
                        Row(Modifier.weight(1f).fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                            CosmeticCard(DepotCatalog.cosmetic(20)!!,settings,ledger,onCosmetic,Modifier.weight(1f).fillMaxHeight())
                            CosmeticCard(DepotCatalog.cosmetic(17)!!,settings,ledger,onCosmetic,Modifier.weight(1f).fillMaxHeight())
                            Column(Modifier.weight(1.45f).fillMaxHeight(),verticalArrangement=Arrangement.spacedBy(4.dp)){
                                AdCard(DepotCurrency.GOLD,Modifier.weight(1f).fillMaxWidth())
                                AdCard(DepotCurrency.GEMS,Modifier.weight(1f).fillMaxWidth())
                            }
                        }
                    }
                    DepotTab.GOLD,DepotTab.GEMS->{
                        val currency=if(tab==DepotTab.GOLD)DepotCurrency.GOLD else DepotCurrency.GEMS
                        Row(Modifier.weight(.71f).fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                            DepotCatalog.packs(currency).forEach{PackCard(it,Modifier.weight(1f).fillMaxHeight())}
                        }
                        AdCard(currency,Modifier.weight(.29f).fillMaxWidth())
                    }
                    DepotTab.SKINS,DepotTab.PARTS->{
                        val offers=DepotCatalog.cosmetics.filter{val slot=GarageCatalog.items[it.id].slot;if(tab==DepotTab.SKINS)slot==CosmeticSlot.PAINT||slot==CosmeticSlot.SKIN else slot==CosmeticSlot.BODY||slot==CosmeticSlot.TURRET}
                        val pages=(offers.size+3)/4
                        Row(Modifier.weight(1f).fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                            offers.drop(page*4).take(4).forEach{CosmeticCard(it,settings,ledger,onCosmetic,Modifier.weight(1f).fillMaxHeight())}
                        }
                        Row(Modifier.fillMaxWidth().height(38.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
                            DepotAction("Previous",{page=(page-1).coerceAtLeast(0)},Modifier.weight(1f).fillMaxHeight(),enabled=page>0)
                            FitText("Page ${page+1} / $pages",13f,c.ink2,Modifier.weight(1f),true)
                            DepotAction("Next",{page=(page+1).coerceAtMost(pages-1)},Modifier.weight(1f).fillMaxHeight(),enabled=page+1<pages)
                        }
                    }
                    DepotTab.EFFECTS->Row(Modifier.weight(1f).fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                        listOf("Engine trails","Projectile effects","Spawn effects").forEach{EffectPreview(it,Modifier.weight(1f).fillMaxHeight())}
                    }
                    DepotTab.BUNDLES->BundleCard(settings,Modifier.weight(1f).fillMaxWidth())
                    DepotTab.FREE->Row(Modifier.weight(1f).fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                        AdCard(DepotCurrency.GOLD,Modifier.weight(1f).fillMaxHeight())
                        AdCard(DepotCurrency.GEMS,Modifier.weight(1f).fillMaxHeight())
                    }
                }
                FitText("Optional purchases and ads are not connected in this build. Prices and rewards are provisional.",10f,c.ink2,Modifier.fillMaxWidth(),maxLines=2)
            }
        }
    }
}

@Composable
fun DailySupplyScreen(ledger:Ledger,day:Long,onClaim:()->Unit,onBack:()->Unit){
    val c=Theme.colors;val canClaim=BuildConfig.DEBUG&&ledger.canClaimDaily(day)
    Column(Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.displayCutout).padding(10.dp).testTag("daily-supply"),verticalArrangement=Arrangement.spacedBy(8.dp)){
        Row(Modifier.fillMaxWidth().height(44.dp),verticalAlignment=Alignment.CenterVertically){
            DepotAction("‹ Home",onBack,Modifier.width(80.dp).fillMaxHeight())
            Spacer(Modifier.width(8.dp));FitText("DAILY SUPPLY DROP",23f,c.ink,Modifier.weight(1f),true)
        }
        FitText("Welcome back · Missed days do not reset your calendar.",14f,c.ink2,Modifier.fillMaxWidth())
        Row(Modifier.weight(1f).fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
            DepotCatalog.daily.forEachIndexed{i,r->
                val current=i==ledger.dailyIndex
                val currency=if(r.gems>0)DepotCurrency.GEMS else DepotCurrency.GOLD
                Column(Modifier.weight(1f).fillMaxHeight().depotPanel(if(current)c.raised else c.surface).padding(4.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(4.dp)){
                    FitText("DAY ${i+1}",12f,if(current)c.accent else c.ink2,Modifier.fillMaxWidth(),true)
                    Glyph(if(r.gems>0)DepotGlyph.GEM else DepotGlyph.GOLD,depotTint(currency),Modifier.weight(1f).widthIn(max=55.dp).fillMaxWidth())
                    FitText(if(r.gems>0)"+${r.gems} gems" else "+${r.gold} gold",15f,depotTint(currency),Modifier.fillMaxWidth(),true,maxLines=2)
                    FitText(if(i<ledger.dailyIndex)"Claimed" else if(current&&canClaim)"Today" else "Locked",10f,c.ink2,Modifier.fillMaxWidth())
                }
            }
        }
        FitText(if(!BuildConfig.DEBUG)"Rewards will require verified server time." else "Local test rewards · UTC device day · No ads required.",12f,c.ink2,Modifier.fillMaxWidth(),maxLines=2)
        DepotAction(if(canClaim)"CLAIM FREE REWARD" else if(BuildConfig.DEBUG)"NEXT REWARD TOMORROW" else "COMING SOON",onClaim,Modifier.fillMaxWidth().height(48.dp),enabled=canClaim,primary=canClaim)
    }
}
