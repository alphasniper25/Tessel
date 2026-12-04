package dev.david.tessel.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.balance.GameBalance.Playtest.Rooms
import dev.david.tessel.core.sim.Checkpoint
import dev.david.tessel.platform.store.CoopSave
import dev.david.tessel.platform.store.LocalPlayers
import dev.david.tessel.ui.theme.*

@Composable internal fun CrewField(label:String,value:String,change:(String)->Unit){
    val c=Theme.colors
    Row(Modifier.fillMaxWidth().height(38.dp).depotPanel().padding(6.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
        FitText(label,13f,c.ink2,Modifier.weight(.42f))
        BasicTextField(value,{change(it.take(56))},Modifier.weight(.58f),singleLine=true,textStyle=Type.body.copy(color=c.ink))
    }
}
@Composable internal fun CrewLibrary(store:CoopSave,contacts:LocalPlayers,roomName:String,rename:(String)->Unit,
    online:Boolean,ready:Boolean,continueRun:(Checkpoint)->Unit,back:()->Unit,shareRoom:(()->Unit)?=null){
    val c=Theme.colors
    val runs by store.runs.collectAsState(); val people by contacts.people.collectAsState()
    var tab by rememberSaveable{mutableIntStateOf(0)}
    var query by rememberSaveable{mutableStateOf("")}
    var name by rememberSaveable{mutableStateOf(roomName)}
    var editing by rememberSaveable{mutableStateOf("")}
    var entry by rememberSaveable{mutableStateOf("")}
    var deleting by rememberSaveable{mutableStateOf("")}
    var note by rememberSaveable{mutableStateOf("")}
    BackHandler(onBack=back)
    Column(Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.displayCutout).padding(8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
        Row(Modifier.fillMaxWidth().height(38.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            DepotAction("Lobby",back,Modifier.width(75.dp).fillMaxHeight())
            dev.david.tessel.ui.components.Segmented(listOf("Saved runs","Friends","Recent"),tab,{tab=it;query="";editing="";note=""},Modifier.weight(1f))
        }
        if(tab==0)CrewField("Next room name",name){name=it;rename(it)}
        CrewField(if(tab==0)"Find run or player" else "Find player",query){query=it}
        if(note.isNotEmpty())FitText(note,13f,c.accent,Modifier.fillMaxWidth())
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
            if(tab==0){
                FitText("Hosted on this phone · ${runs.size} / ${Rooms.slots} slots",14f,c.ink2,Modifier.fillMaxWidth())
                val shown=runs.filter { r->r.name.contains(query,true)||r.checkpoint.names.any{it.isNotBlank()&&it.contains(query,true)} }
                if(shown.isEmpty())FitText(if(runs.isEmpty())"Co-op runs saved by this host appear here" else "No matching saved runs",18f,c.ink,Modifier.fillMaxWidth())
                for(r in shown){
                    val id=r.id.toString();val cp=r.checkpoint
                    Column(Modifier.fillMaxWidth().depotPanel().padding(8.dp)){
                        FitText(r.name,18f,c.ink,Modifier.fillMaxWidth(),true)
                        val checkpoint=if(cp.inShop)"Shop before stage ${cp.nextStage}" else "Restart at stage 1"
                        FitText("$checkpoint · ${cp.difficulty.label} · ${r.transport} · "+cp.names.filter{it.isNotBlank()}.joinToString(),13f,c.ink2,Modifier.fillMaxWidth())
                        if(editing==id)CrewField("Run name",entry){entry=it}
                        Row(horizontalArrangement=Arrangement.spacedBy(5.dp)){
                            DepotAction("Continue · "+if(online)"Online" else "Local",{continueRun(cp)},Modifier.weight(1f).height(40.dp),enabled=ready,primary=true)
                            DepotAction(if(editing==id)"Save name" else "Rename",{
                                if(editing==id){if(!store.rename(r.id,entry))note="Could not save name";editing=""}else{entry=r.name;editing=id}
                            },Modifier.weight(1f).height(32.dp))
                            DepotAction(if(deleting==id)"Confirm delete" else "Delete",{
                                if(deleting==id){if(!store.remove(r.id))note="Could not delete run";deleting=""}else deleting=id
                            },Modifier.weight(1f).height(32.dp))
                            if(deleting==id)DepotAction("Cancel",{deleting=""},Modifier.weight(1f).height(32.dp))
                        }
                    }
                }
            }else{
                if(tab==1)AccountFriends(shareRoom)
                FitText("On this phone · from matches you played",13f,c.ink2,Modifier.fillMaxWidth())
                val shown=people.filter{!it.blocked&&(tab==2||it.saved)&&(it.label.contains(query,true)||it.alias.contains(query,true))}
                if(shown.isEmpty())FitText(if(tab==1)"Save a player from Recent after a match." else "No matching recent players.",16f,c.ink,Modifier.fillMaxWidth())
                for(p in shown){
                    Column(Modifier.fillMaxWidth().depotPanel().padding(8.dp)){
                        FitText(p.alias.ifBlank{p.label},17f,c.ink,Modifier.fillMaxWidth(),true)
                        val shared=runs.filter{r->(1 until r.checkpoint.players).any{i->r.checkpoint.ids[i]!=0L&&contacts.key(r.checkpoint.ids[i],"",i)==p.key}}
                        if(shared.isNotEmpty())FitText(shared.joinToString{it.name},13f,c.ink2,Modifier.fillMaxWidth())
                        if(editing==p.key)CrewField("Local alias",entry){entry=it}
                        Row(horizontalArrangement=Arrangement.spacedBy(5.dp)){
                            DepotAction(if(editing==p.key)"Save alias" else if(p.saved)"Edit alias" else "Save friend",{
                                if(editing==p.key){if(!contacts.save(p.key,entry))note="Friend list is full";editing=""}
                                else {editing=p.key;entry=p.alias.ifBlank{p.label}}
                            },Modifier.weight(1f).height(34.dp))
                            DepotAction("Remove",{contacts.remove(p.key)},Modifier.weight(1f).height(34.dp))
                            DepotAction("Block suggestions",{contacts.block(p.key)},Modifier.weight(1f).height(34.dp))
                        }
                    }
                }
            }
        }
    }
}
