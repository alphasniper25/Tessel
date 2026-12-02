package dev.david.tessel.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.testTag
import dev.david.tessel.core.sim.ArsenalFrameStats
import dev.david.tessel.core.sim.ArsenalStat
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.*
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.ui.components.*
import dev.david.tessel.ui.theme.*
import java.util.Locale

@Composable
private fun FilterBar(options:List<String>,selected:Int,choose:(Int)->Unit) {
    val c=Theme.colors
    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
        options.forEachIndexed { index,label ->
            val shape=RoundedCornerShape(9.dp)
            Box(Modifier.background(if(index==selected)c.pill else c.surface,shape).border(1.dp,if(index==selected)c.accent else c.line,shape)
                .clickable { choose(index) }.padding(horizontal=12.dp,vertical=9.dp)){
                Text(label,Type.subhead,if(index==selected)c.ink else c.ink2)
            }
        }
    }
}
private val logbookSpecs = TankEvolution.entries.map { frame -> lazy { ArsenalFrameStats.forFrame(frame) } }

private fun f(v:Float)=String.format(Locale.US,"%.2f",v).trimEnd('0').trimEnd('.')

@Composable
fun LogbookScreen(ledger:Ledger,onBack:()->Unit,onTap:()->Unit={}) {
    AdaptiveMenu{LandscapeLogbook(ledger,onBack,onTap)}
}

@Composable
private fun LandscapeLogbook(ledger:Ledger,onBack:()->Unit,onTap:()->Unit){
    val c=Theme.colors
    val totals=ledger.totals
    val xp=AccountProgress.xp(totals)
    val level=AccountProgress.level(xp)
    var tab by rememberSaveable{mutableIntStateOf(0)}
    var build by rememberSaveable{mutableIntStateOf(0)}
    var tier by rememberSaveable{mutableIntStateOf(0)}
    var frameId by rememberSaveable{mutableIntStateOf(-1)}
    var enemyId by rememberSaveable{mutableIntStateOf(-1)}
    val tankScroll=rememberLazyListState()
    var upgradeId by rememberSaveable{mutableIntStateOf(-1)}
    val detail=frameId>=0 || enemyId>=0 || upgradeId>=0
    val back={onTap();if(detail){frameId=-1;enemyId=-1;upgradeId=-1}else onBack()}
    BackHandler(onBack=back)
    BoxWithConstraints(Modifier.fillMaxSize().background(c.ground).then(if(detail)Modifier else Modifier.slideTabs(tab,4){tab=it}).testTag("landscape-logbook")){
        val wide=maxWidth>=700.dp
        val columns=if(maxWidth>=900.dp)3 else if(maxWidth>=550.dp)2 else 1
        val tabs=listOf("Tanks","Enemies","Perks","Upgrades")
        Column(Modifier.fillMaxSize().padding(horizontal=8.dp,vertical=5.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
        Row(Modifier.fillMaxWidth().height(46.dp).depotPanel().padding(horizontal=5.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
            BackButton(if(detail)"Logbook" else "Home",back)
            if(wide&&!detail){
                FitText("LOGBOOK · LV $level",13f,c.ink2,Modifier.width(130.dp),true)
                Segmented(tabs,tab,{tab=it;onTap()},Modifier.weight(1f))
            }else{
                Spacer(Modifier.weight(1f))
                Text("LOGBOOK · LV $level",Type.caption,c.ink2)
            }
        }
        if(frameId>=0&&ledger.knowsTank(TankEvolution.fromId(frameId))){
            val frame=TankEvolution.fromId(frameId)
            TankDetails(frame,Modifier.weight(1f))
        }else if(upgradeId>=0 && ledger.knowsCard(upgradeId)){
            UpgradeDetails(upgradeId,Modifier.weight(1f))
        }else if(enemyId>=0&&ledger.seen.getOrElse(enemyId){false}){
            EnemyDetails(enemyId,ledger,Modifier.weight(1f))
        }else{
            if(!wide)Segmented(tabs,tab,{tab=it;onTap()})
            if(tab==0){
                val known=remember(ledger){TankEvolution.entries.filter(ledger::knowsTank)}
                val filters=BuildFilter.entries.filter{filter->known.any{filter.matches(it)&&(tier==0||tier==it.tier+1)}}
                val picked=BuildFilter.entries.getOrNull(build)?.takeIf{it in filters}?:BuildFilter.ALL
                val tiers=listOf(0)+known.filter(picked::matches).map{it.tier+1}.distinct().sorted()
                val activeTier=tier.takeIf{it in tiers}?:0
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(9.dp)){
                    if(filters.size>1)FilterBar(filters.map{it.label},filters.indexOf(picked)){build=filters[it].ordinal}
                    if(tiers.size>2)FilterBar(tiers.map{when(it){0->"All tiers";1->"Basic";else->"Tier ${it-1}"}},tiers.indexOf(activeTier)){tier=tiers[it]}
                }
                val filtered=TankEvolution.entries.filter{if(it !in known)picked==BuildFilter.ALL&&activeTier==0 else picked.matches(it)&&(activeTier==0||it.tier==activeTier-1)}.chunked(columns)
                Text("${TankEvolution.entries.count{ledger.knowsTank(it)}} / ${TankEvolution.entries.size} tanks discovered · Play as a tank to reveal its entry",Type.footnote,c.ink2,Modifier.padding(vertical=4.dp))
                LazyColumn(Modifier.weight(1f).fillMaxWidth(),state=tankScroll,verticalArrangement=Arrangement.spacedBy(6.dp)){
                    items(filtered,key={it.first().ordinal}){row->
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            for(frame in row){
                                val known=ledger.knowsTank(frame)
                                Row(Modifier.weight(1f).heightIn(min=72.dp).background(c.surface,RoundedCornerShape(8.dp)).testTag("logbook-tank-"+frame.ordinal).clickable(enabled=known){onTap();frameId=frame.ordinal}.padding(horizontal=10.dp,vertical=5.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                    if(known)TankPreview(CharacterDef.BALANCED,TankLook(),Modifier.size(60.dp).graphicsLayer(),frame) else MysteryMark(Modifier.size(60.dp))
                                    Column(Modifier.weight(1f)){
                                        Text(if(known)frame.label else "???",Type.headline,if(known)c.ink else c.ink3,maxLines=2)
                                        Text(if(!known)"Not yet piloted" else if(frame.secret)"Secret · ${CodexCatalog.role(frame)}" else "Tier ${frame.tier} · ${CodexCatalog.role(frame)}",Type.caption,if(known&&frame.secret)c.coin else c.ink2,maxLines=2)
                                    }
                                }
                            }
                            if(row.size<columns)Spacer(Modifier.weight(1f))
                        }
                    }
                    if(filtered.isEmpty())item{Text("No tanks match these filters.",Type.body,c.ink2)}
                    item{Spacer(Modifier.height(12.dp))}
                }
            }else if(tab==1){
                EnemyLogbook(ledger,{enemyId=it;onTap()},Modifier.weight(1f),columns)
            }else if(tab==2){
                PerkLogbook(ledger,Modifier.weight(1f))
            }else{
                LazyColumn(Modifier.weight(1f).fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(5.dp)){
                    items(Upgrades.count){id->
                        val known=ledger.knowsCard(id)
                        Row(Modifier.fillMaxWidth().depotPanel().clickable(enabled=known){upgradeId=id;onTap()}.padding(10.dp)){
                            Text(if(known)Upgrades.of(id).name else "???",Type.headline,if(known)c.ink else c.ink3)
                        }
                    }
                }
            }
        }
        }
    }
}

/** Side-by-side information and live preview on landscape screens, with
 * independent scrolling so a long specification never squeezes the preview. */
@Composable
private fun LogbookDetails(modifier:Modifier,information:@Composable ColumnScope.()->Unit,demonstration:@Composable ColumnScope.()->Unit){
    val c=Theme.colors
    BoxWithConstraints(modifier.fillMaxWidth()){
        if(maxWidth>=550.dp){
            Row(Modifier.fillMaxSize().testTag("logbook-detail-layout"),horizontalArrangement=Arrangement.spacedBy(7.dp)){
                Column(Modifier.weight(1.02f).fillMaxHeight().depotPanel().verticalScroll(rememberScrollState()).padding(9.dp),
                    verticalArrangement=Arrangement.spacedBy(7.dp),content=information)
                Column(Modifier.weight(.98f).fillMaxHeight().depotPanel().verticalScroll(rememberScrollState()).padding(9.dp),
                    verticalArrangement=Arrangement.spacedBy(7.dp),content=demonstration)
            }
        }else{
            Column(Modifier.fillMaxSize().testTag("logbook-detail-layout").verticalScroll(rememberScrollState()).padding(6.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
                information();demonstration()
            }
        }
    }
}

@Composable
private fun TankDetails(frame:TankEvolution,modifier:Modifier) {
    val c=Theme.colors
    val spec=logbookSpecs[frame.ordinal].value
    LogbookDetails(modifier.testTag("tank-details"),information={
        Text(frame.label,Type.largeTitle,c.ink)
        Text(CodexCatalog.role(frame),Type.subhead,c.accent)
        Text(frame.detail,Type.body,c.ink2)
        TankDiagram(frame,spec.primary)
        Text("Base values before difficulty, character passives and purchased upgrades.",Type.caption,c.ink3)
    },demonstration={
        CodexCombatPreview(frame)
        Text("Specifications",Type.headline,c.ink)
        for(stat in spec.secondary){DetailStat(stat.label,stat.value);Divider()}
        DetailStat("Limitation",spec.limitation)
    })
}

/** A common schematic template; values and labels are selected by actual frame type. */
@Composable
private fun TankDiagram(frame:TankEvolution,stats:List<ArsenalStat>){
    val c=Theme.colors
    BoxWithConstraints(Modifier.fillMaxWidth().height(176.dp).background(c.surface,RoundedCornerShape(10.dp)).graphicsLayer().testTag("tank-diagram")){
        val spriteSize=minOf(150.dp,maxWidth*.38f)
        Canvas(Modifier.fillMaxSize()){
            val w=size.width;val h=size.height
            val grid=22.dp.toPx()
            var x=grid
            while(x<w){drawLine(c.ink.copy(alpha=.035f),Offset(x,0f),Offset(x,h));x+=grid}
            var y=grid
            while(y<h){drawLine(c.ink.copy(alpha=.035f),Offset(0f,y),Offset(w,y));y+=grid}
            for(row in 0..1){
                val sy=h*(if(row==0).27f else .73f)
                val ey=h*(if(row==0).42f else .58f)
                for(left in listOf(true,false)){
                    val start=Offset(w*(if(left).275f else .725f),sy)
                    val elbow=Offset(w*(if(left).335f else .665f),sy)
                    val end=Offset(w*(if(left).43f else .57f),ey)
                    drawLine(c.ink2.copy(alpha=.65f),start,elbow,1.dp.toPx(),StrokeCap.Round)
                    drawLine(c.ink2.copy(alpha=.65f),elbow,end,1.dp.toPx(),StrokeCap.Round)
                    drawCircle(c.accent,2.dp.toPx(),end)
                }
            }
        }
        Row(Modifier.fillMaxSize().padding(horizontal=7.dp,vertical=9.dp),verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(.31f).fillMaxHeight(),verticalArrangement=Arrangement.SpaceAround){
                DiagramValue(stats[0],TextAlign.Start)
                DiagramValue(stats[1],TextAlign.Start)
            }
            Box(Modifier.weight(.38f).fillMaxHeight(),contentAlignment=Alignment.Center){
                TankPreview(CharacterDef.BALANCED,TankLook(),Modifier.size(spriteSize),frame)
            }
            Column(Modifier.weight(.31f).fillMaxHeight(),verticalArrangement=Arrangement.SpaceAround){
                DiagramValue(stats[2],TextAlign.End)
                DiagramValue(stats[3],TextAlign.End)
            }
        }
    }
}
@Composable
private fun DiagramValue(stat:ArsenalStat,align:TextAlign){
    val c=Theme.colors
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(1.dp)){
        Text(stat.label,Type.caption,c.ink2,Modifier.fillMaxWidth(),align=align,maxLines=2)
        Text(stat.value,Type.headline.merge(Type.numbers),c.ink,Modifier.fillMaxWidth(),align=align,maxLines=2)
    }
}

@Composable
private fun DetailStat(label:String,value:String){
    val c=Theme.colors
    Row(Modifier.fillMaxWidth().padding(horizontal=5.dp,vertical=8.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)){
        Text(label,Type.footnote,c.ink2,Modifier.weight(.85f))
        Text(value,Type.subhead,c.ink,Modifier.weight(1.15f))
    }
}

@Composable
private fun MysteryMark(modifier:Modifier){
    val c=Theme.colors
    Box(modifier.background(c.raised,RoundedCornerShape(10.dp)),contentAlignment=Alignment.Center){Text("?",Type.largeTitle,c.ink3)}
}
@Composable
private fun EnemyLogbook(ledger:Ledger,onSelect:(Int)->Unit,modifier:Modifier,columns:Int){
    val c=Theme.colors
    val rows=remember(ledger,columns){listOf(false,true).associateWith{boss->(0 until Bestiary.size).filter{Bestiary.of(it).boss==boss}.sortedByDescending{ledger.seen[it]}.chunked(columns)}}
    LazyColumn(modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(6.dp)){
        item{Text("${ledger.seen.count{it}} / ${Bestiary.size} enemies discovered",Type.footnote,c.ink2)}
        for(boss in listOf(false,true)){
            item{Text(if(boss)"BOSSES" else "ENEMIES",Type.caption,c.accent)}
            items(rows.getValue(boss),key={row->"enemy-${row.first()}"}){row->
                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    for(id in row){
                        val known=ledger.seen[id]
                        Row(Modifier.weight(1f).background(c.surface,RoundedCornerShape(8.dp)).testTag("logbook-enemy-"+id).clickable(enabled=known){onSelect(id)}.padding(9.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            if(known)EnemyMark(id,size=42.dp) else MysteryMark(Modifier.size(42.dp))
                            Column(Modifier.weight(1f)){
                                Text(if(known)Bestiary.of(id).name else "???",Type.headline,if(known)c.ink else c.ink3)
                                Text(if(known)"Defeated ${ledger.defeated[id]}" else "Encounter to discover",Type.caption,c.ink2)
                            }
                        }
                    }
                    repeat(columns-row.size){Spacer(Modifier.weight(1f))}
                }
            }
        }
    }
}
@Composable
private fun EnemyDetails(id:Int,ledger:Ledger,modifier:Modifier){
    val c=Theme.colors;val def=Bestiary.of(id)
    LogbookDetails(modifier,information={
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
            EnemyMark(id,size=56.dp)
            Column{Text(def.name,Type.largeTitle,c.ink);Text(def.blurb,Type.body,c.ink2)}
        }
        DetailStat("First encountered",if(ledger.firstStage[id]>0)"Stage ${ledger.firstStage[id]}" else "Discovered in developer settings")
        DetailStat("Defeated",ledger.defeated[id].toString())
        DetailStat("Killed you",ledger.killedYou[id].toString())
        DetailStat("Movement",def.move.name.lowercase().replace('_',' '))
        DetailStat("Attack",if(def.boss)"Unique boss pattern" else def.attack.name.lowercase().replace('_',' '))
        DetailStat("Contact damage","${def.contactDamage} HP")
        if(def.attack!=Attack.NONE || def.boss)DetailStat("Projectile damage","${def.projectileDamage} HP")
        DetailStat("Base HP",f(def.hp))
    },demonstration={
        CodexCombatPreview(TankEvolution.BASIC,enemyType=id)
        Text("Isolated attack demonstration · no rewards or progress",Type.caption,c.ink2)
    })
}

@Composable
private fun PerkLogbook(ledger:Ledger,modifier:Modifier){
    val c=Theme.colors
    LazyColumn(modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(6.dp)){
        item{Text("Discover perks by choosing them in a real run.",Type.footnote,c.ink2)}
        items(Perks.bossCards,key={it}){id->
            Column(Modifier.fillMaxWidth().background(c.surface,RoundedCornerShape(8.dp)).padding(10.dp)){
                val known=ledger.knowsPerk(id)
                Text(if(known)Perks.of(id).name else "???",Type.headline,if(known)c.ink else c.ink3)
                Text(if(known)Perks.of(id).blurb else "A reward waits after a boss encounter.",Type.footnote,c.ink2)
            }
        }
        item{Text("Some unexpected paths reward patience. Keep experimenting with your choices.",Type.footnote,c.ink2)}
    }
}


@Composable
private fun UpgradeDetails(id:Int,modifier:Modifier){
    val c=Theme.colors
    val frame=TankEvolution.entries.firstOrNull{Upgrades.offered(id,it)}?:TankEvolution.BASIC
    val changes=remember(id,frame){
        val world=dev.david.tessel.core.sim.World(721L)
        world.players.evolution[0]=frame
        fun metrics()=dev.david.tessel.core.sim.AbilityShopData.values(world.players,0)
        val before=metrics()
        val shots=world.players.volley(0)
        world.devSetUpgrade(id,1)
        val after=metrics()
        buildList{
            for(m in dev.david.tessel.core.sim.TankMetric.entries){
                val a=before[m.ordinal];val b=after[m.ordinal]
                if(a.isFinite()&&b.isFinite()&&a!=b)add(m.label to "${f(a)} → ${f(b)} ${m.unit}")
            }
            if(shots!=world.players.volley(0))add("Shots per volley" to "$shots → ${world.players.volley(0)}")
        }
    }
    LogbookDetails(modifier,information={
        Text(Upgrades.of(id).name,Type.largeTitle,c.ink)
        val ref=UpgradeOffers.referenceRarity(id)
        if(ref!=null)Text("${ref.label} example · strength varies by rarity",Type.footnote,c.ink2)
        Text(Upgrades.cardBlurb(id,1,frame),Type.body,c.ink2)
        DetailStat("Demo tank",frame.label)
        for((name,change) in changes)DetailStat(name,change)
    },demonstration={CodexCombatPreview(frame,upgrade=id)})
}
