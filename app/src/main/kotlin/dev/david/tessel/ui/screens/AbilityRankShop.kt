package dev.david.tessel.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.*
import dev.david.tessel.core.sim.*
import dev.david.tessel.platform.game.ShopView
import dev.david.tessel.platform.game.ShopOffer
import dev.david.tessel.ui.components.*
import dev.david.tessel.ui.theme.*
import java.util.Locale
import kotlin.math.abs

private fun rarityColor(r:CardRarity,dark:Boolean)=Color(
    if(dark)listOf(0xFFB6C1C9,0xFF76CF8A,0xFF8EB5FF,0xFFCBA1FA,0xFFF2C14E)[r.ordinal]
    else listOf(0xFF687B87,0xFF24764A,0xFF3B5EB2,0xFF764AA2,0xFF93630B)[r.ordinal])
private fun familyColor(f:CardFamily,dark:Boolean)=Color(
    if(dark)listOf(0xFF80BFFF,0xFF81CBA1,0xFFF0A187,0xFFC1A1F4,0xFFEAC46C)[f.ordinal]
    else listOf(0xFF326AA4,0xFF267C50,0xFFA14D34,0xFF7750A5,0xFF92610B)[f.ordinal])
private fun category(f:CardFamily)=when(f){CardFamily.GUN->"Weapon systems";CardFamily.HEALTH->"Hull & repair";CardFamily.RAM->"Impact & defense";CardFamily.MOBILITY->"Mobility";CardFamily.ECONOMY->"Economy"}
private fun format(k:TankMetric,v:Float):String{
    if(!v.isFinite())return "—"
    val n=String.format(Locale.US,"%.2f",v).trimEnd('0').trimEnd('.')
    return if(k.unit.isEmpty())n else "$n ${k.unit}"
}
private fun better(k:TankMetric,a:Float,b:Float)=if(k in listOf(TankMetric.RELOAD,TankMetric.DRONE_REPLACE,TankMetric.SHIELD,TankMetric.REGEN))b<a else b>a

@Composable
fun TankShopStats(shop:ShopView,modifier:Modifier=Modifier){
    val c=Theme.colors;val data=shop.ability
    if(data==null){Text("Live tank stats unavailable for this snapshot.",Type.footnote,c.ink2);return}
    Column(modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(4.dp)){
        Row(verticalAlignment=Alignment.CenterVertically){
            TankPreview(shop.character,shop.look,Modifier.size(48.dp),shop.frame,projectileRadius=data.metrics[TankMetric.SIZE.ordinal].takeIf{it.isFinite()}?.div(2f)?:TankWeaponGeometry.baseRadius(shop.frame))
            Column{Text(shop.frame.label,Type.headline,c.ink);Text("Actual run stats",Type.caption,c.ink2)}
        }
        val visible=TankMetric.entries.filter{data.metrics[it.ordinal].isFinite()}
        for(row in visible.chunked(2)){
            Row(horizontalArrangement=Arrangement.spacedBy(5.dp)){
                for(k in row){
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(c.raised).padding(6.dp)){
                        Text(k.label,Type.caption,c.ink2)
                        Text(format(k,data.metrics[k.ordinal]),Type.subhead.merge(Type.numbers),c.ink)
                    }
                }
                if(row.size==1)Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun RankTrack(shop:ShopView,id:Int,selected:Boolean,onSelect:()->Unit){
    val c=Theme.colors;val data=shop.ability?:return
    val current=data.ranks[id];val cap=Upgrades.runCap(id).coerceAtLeast(current)
    val effective=data.caps[id]
    val offer=shop.offers.firstOrNull{!it.empty&&it.upgradeId==id}
    val family=familyColor(Upgrades.of(id).family,c.dark)
    val rarity=offer?.let{rarityColor(it.rarity,c.dark)}?:family
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(if(selected)c.raised else c.surface)
        .border(1.dp,if(selected)rarity else c.line,RoundedCornerShape(8.dp)).clickable(onClick=onSelect)
        .testTag("ability-$id").padding(7.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
        Row(verticalAlignment=Alignment.CenterVertically){
            Text(Upgrades.cardName(id,shop.frame),Type.subhead,c.ink,Modifier.weight(1f),maxLines=2)
            Text("$current/$cap",Type.caption,family)
        }
        for(start in 0 until cap step 10){
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(3.dp)){
                for(i in start until minOf(start+10,cap)){
                    val rank=i+1
                    val offered=offer!=null&&rank>current&&rank<=current+offer.levels&&!offer.maxed
                    val fill=when{rank<=current->family;offered->rarity.copy(alpha=if(offer!!.affordable).78f else .25f);rank>effective->c.track.copy(alpha=.28f);else->c.track}
                    Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(2.dp)).background(fill)
                        .then(if(offered)Modifier.border(1.dp,rarity,RoundedCornerShape(2.dp)) else Modifier))
                }
                repeat((10-minOf(10,cap-start)).coerceAtLeast(0)){Spacer(Modifier.weight(1f))}
            }
        }
        if(offer!=null&&!offer.maxed)Text("+${offer.levels} ranks · ${offer.rarity.label}${if(offer.locked)" · Locked" else ""}",Type.caption,rarity)
        else if(current>=effective)Text("At effective cap",Type.caption,c.ink3)
    }
}

@Composable
private fun OfferChip(offer:ShopOffer,selected:Boolean,enabled:Boolean,onClick:()->Unit,modifier:Modifier=Modifier){
    val c=Theme.colors;val tint=rarityColor(offer.rarity,c.dark)
    Column(modifier.clip(RoundedCornerShape(8.dp)).background(c.raised).border(if(selected)2.dp else 1.dp,if(offer.empty)c.line else tint,RoundedCornerShape(8.dp))
        .clickable(enabled=enabled&&!offer.empty,onClick=onClick).padding(7.dp),verticalArrangement=Arrangement.spacedBy(2.dp)){
        Text(if(offer.empty)"Sold / empty" else offer.rarity.label.uppercase(),Type.caption,if(offer.empty)c.ink3 else tint,maxLines=1)
        Text(if(offer.empty)"—" else offer.name,Type.subhead,c.ink,maxLines=2)
        if(!offer.empty)Text("+${offer.levels} · ${offer.price} coins${if(offer.locked)" · Locked" else ""}",Type.caption,if(offer.affordable)c.accent else c.ink2,maxLines=2)
    }
}

@Composable
private fun InspectAbility(shop:ShopView,id:Int,onBuy:(Int)->Unit,onLock:(Int,Boolean)->Unit){
    val c=Theme.colors;val data=shop.ability?:return
    if(id !in 0 until Upgrades.count){Text("Select a rank track or an offer.",Type.footnote,c.ink2);return}
    val offer=shop.offers.firstOrNull{!it.empty&&it.upgradeId==id}
    val rank=data.ranks[id]
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(5.dp)){
        Text(Upgrades.cardName(id,shop.frame),Type.headline,c.ink)
        Text("Rank $rank / ${Upgrades.runCap(id)}",Type.caption,c.ink2)
        Text(Upgrades.cardBlurb(id,offer?.levels?.coerceAtLeast(1)?:1,shop.frame),Type.footnote,c.ink2)
        if(offer==null){Text("Not offered in this roll. Refresh to find this upgrade.",Type.footnote,c.ink3);return}
        val tint=rarityColor(offer.rarity,c.dark)
        Text("${offer.rarity.label} · +${offer.levels} ranks",Type.subhead,tint)
        Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
            PrimaryButton("Buy ${offer.price}",{onBuy(offer.slot)},Modifier.weight(1f),enabled=offer.affordable&&!shop.selfReady&&!offer.maxed)
            SecondaryButton(if(offer.locked)"Unlock" else "Lock",{onLock(offer.slot,!offer.locked)},Modifier.weight(1f),enabled=!shop.selfReady&&!offer.maxed)
        }
        Text("Stat preview",Type.caption,c.ink2)
        val after=data.forecasts[offer.slot]
        for(k in TankMetric.entries){
            val a=data.metrics[k.ordinal];val b=after[k.ordinal]
            if(!b.isFinite()||(a.isFinite()&&abs(a-b)<.0001f))continue
            Row(verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f)){
                    Text(k.label,Type.caption,c.ink2)
                    Text("${format(k,a)} → ${format(k,b)}",Type.footnote,if(!a.isFinite()||better(k,a,b))c.accent else c.ink)
                }
            }
        }
        Text(if(offer.affordable)"Ready to buy" else "Not enough coins / unavailable",Type.caption,if(offer.affordable)c.accent else c.ink3)
    }
}

/** Parallel rank tracks are presentation, not an alternative economy. */
@Composable
fun AbilityRankShop(shop:ShopView,onBuy:(Int)->Unit,onLock:(Int,Boolean)->Unit){
    val c=Theme.colors;val data=shop.ability?:return
    var selected by rememberSaveable{mutableIntStateOf(-1)}
    val available=(0 until Upgrades.count).filter{data.caps[it]>=0}
    LaunchedEffect(shop.frame,available){
        if(selected !in available)selected=shop.offers.firstOrNull{!it.empty&&it.upgradeId in available}?.upgradeId?:available.firstOrNull()?:-1
    }
    Column(Modifier.fillMaxSize().testTag("ability-rank-shop"),verticalArrangement=Arrangement.spacedBy(4.dp)){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Text("ABILITY RANKS",Type.headline,c.ink,Modifier.weight(1f))
            Text("Filled = owned · outlined = offered",Type.caption,c.ink2)
        }
        Row(horizontalArrangement=Arrangement.spacedBy(5.dp)){
            for(offer in shop.offers)OfferChip(offer,selected==offer.upgradeId,true,{selected=offer.upgradeId},Modifier.weight(1f))
        }
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)){
            if(maxWidth>=620.dp){
                Row(Modifier.fillMaxSize(),horizontalArrangement=Arrangement.spacedBy(7.dp)){
                    Column(Modifier.weight(.28f).verticalScroll(rememberScrollState())){TankShopStats(shop)}
                    Column(Modifier.weight(.40f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(5.dp)){
                        for(f in CardFamily.entries){
                            val ids=available.filter{Upgrades.of(it).family==f}
                            if(ids.isNotEmpty()){
                                Text(category(f),Type.subhead,familyColor(f,c.dark))
                                for(id in ids)RankTrack(shop,id,selected==id){selected=id}
                            }
                        }
                    }
                    Column(Modifier.weight(.32f).clip(RoundedCornerShape(8.dp)).background(c.raised).padding(7.dp).verticalScroll(rememberScrollState())){
                        InspectAbility(shop,selected,onBuy,onLock)
                    }
                }
            }else{
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
                    InspectAbility(shop,selected,onBuy,onLock)
                    for(f in CardFamily.entries){
                        val ids=available.filter{Upgrades.of(it).family==f}
                        if(ids.isNotEmpty()){
                            Text(category(f),Type.subhead,familyColor(f,c.dark))
                            for(id in ids)RankTrack(shop,id,selected==id){selected=id}
                        }
                    }
                }
            }
        }
    }
}
