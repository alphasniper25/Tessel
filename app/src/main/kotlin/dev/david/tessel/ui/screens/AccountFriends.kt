package dev.david.tessel.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.david.tessel.platform.account.AccountClient
import dev.david.tessel.ui.theme.Theme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject

private tailrec fun Context.activity():Activity?=when(this){is Activity->this;is ContextWrapper->baseContext.activity();else->null}

@Composable internal fun AccountFriends(shareRoom:(()->Unit)?=null,onSessionChanged:(()->Unit)?=null){
    val context=LocalContext.current
    val client=remember{AccountClient(context)}
    val scope=rememberCoroutineScope()
    var signed by remember{mutableStateOf(false)}
    var info by remember{mutableStateOf(JSONObject())}
    var busy by remember{mutableStateOf(false)}
    var note by remember{mutableStateOf("")}
    var page by rememberSaveable{mutableIntStateOf(0)}
    var code by rememberSaveable{mutableStateOf("")}
    var deleting by remember{mutableStateOf(false)}
    val c=Theme.colors
    fun perform(action:suspend ()->Unit){
        if(busy)return
        busy=true
        scope.launch{
            val wasSigned=signed
            try{action();signed=client.signedIn();info=if(signed)client.request("list") else JSONObject()}
            catch(e:CancellationException){throw e}
            catch(e:Exception){note=e.message?.take(100)?:"Account unavailable";signed=client.signedIn()}
            finally{busy=false;if(wasSigned!=signed)onSessionChanged?.invoke()}
        }
    }
    fun command(action:String,body:JSONObject=JSONObject()){perform{client.request(action,body);note=""}}
    LaunchedEffect(client){if(client.configured&&client.signedIn())perform{}}
    Column(Modifier.fillMaxWidth().depotPanel().padding(8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
        FitText(if(signed)"Friend code · ${info.optString("code")}" else "Account friends",17f,c.ink,Modifier.fillMaxWidth(),true)
        if(!client.configured){
            FitText("Google sign-in needs the staging server and OAuth client ID. Local play and saved runs stay available.",13f,c.ink2,Modifier.fillMaxWidth(),maxLines=2)
        }else if(!signed){
            DepotAction("Sign in with Google",{perform{client.signIn(context.activity()?:error("Open from TESSEL"));note=""}},Modifier.fillMaxWidth().height(38.dp),enabled=!busy)
        }else{
            Row(horizontalArrangement=Arrangement.spacedBy(3.dp)){
                dev.david.tessel.ui.components.Segmented(listOf("Friends","Requests","Add","Account"),page,{page=it;note="";deleting=false})
            }
            if(page<2){
                val list=info.optJSONArray("contacts")
                val rows=(0 until (list?.length()?:0)).map{list!!.getJSONObject(it)}.filter{(it.getString("state")=="friend")== (page==0)}
                if(rows.isEmpty())FitText(if(page==0)"No account friends yet" else "No pending requests",13f,c.ink2,Modifier.fillMaxWidth())
                for(row in rows){
                    val target=row.getString("code");val state=row.getString("state")
                    FitText(target+if(row.optBoolean("online"))" · online" else if(state=="friend")"" else " · $state",14f,c.ink,Modifier.fillMaxWidth())
                    Row(horizontalArrangement=Arrangement.spacedBy(3.dp)){
                        val actions=when(state){"friend"->listOf("remove","block");"incoming"->listOf("accept","decline","block");else->listOf("cancel","block")}
                        for(action in actions)SmallButton(action.replaceFirstChar{it.uppercase()},{command(action,JSONObject().put("code",target))},Modifier.weight(1f),enabled=!busy)
                    }
                }
                SmallButton("Refresh",{perform{}},Modifier.fillMaxWidth(),enabled=!busy)
                if(page==0&&shareRoom!=null)SmallButton("Share active room code",shareRoom,Modifier.fillMaxWidth())
            }else if(page==2){
                CrewField("Friend code",code){code=it.take(20)}
                Row{
                    SmallButton("Find",{perform{val found=client.request("lookup",JSONObject().put("code",code));note="Found "+found.getString("code")}},Modifier.weight(1f),enabled=!busy)
                    SmallButton("Send request",{command("request",JSONObject().put("code",code))},Modifier.weight(1f),enabled=!busy)
                }
            }else{
                CrewField("My friend code",code){code=it.take(20)}
                SmallButton("Change public code",{command("code",JSONObject().put("code",code))},Modifier.fillMaxWidth(),enabled=!busy)
                val visible=info.optBoolean("visible")
                SmallButton(if(visible)"Hide online presence" else "Show presence to friends",{command("presence",JSONObject().put("visible",!visible))},Modifier.fillMaxWidth(),enabled=!busy)
                SmallButton("Sign out",{command("logout")},Modifier.fillMaxWidth(),enabled=!busy)
                SmallButton(if(deleting)"Confirm account deletion" else "Delete social account",{if(deleting)command("delete",JSONObject().put("confirm","DELETE")) else deleting=true},Modifier.fillMaxWidth(),enabled=!busy)
            }
        }
        if(note.isNotBlank())FitText(note,13f,c.ink2,Modifier.fillMaxWidth(),maxLines=2)
    }
}
