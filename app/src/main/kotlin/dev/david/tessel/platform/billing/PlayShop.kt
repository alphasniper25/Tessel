package dev.david.tessel.platform.billing

import android.app.Activity
import com.android.billingclient.api.*
import dev.david.tessel.BuildConfig
import dev.david.tessel.core.content.DepotCatalog
import dev.david.tessel.core.content.DepotCurrency
import dev.david.tessel.platform.store.LedgerStore
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject
import java.net.URL
import java.security.MessageDigest
import java.util.UUID
import javax.net.ssl.HttpsURLConnection

internal val currencyPacks=DepotCatalog.packs
internal data class PayShelf(val prices:Map<String,String> = emptyMap(),val message:String="Real-money purchases are unavailable in this beta.",val busy:Boolean=false)

/** One billing connection for this activity, with outstanding orders recovered on every resume. */
internal class PlayShop(private val activity:Activity,private val store:LedgerStore) {
    val state=MutableStateFlow(PayShelf())
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private val origin=BuildConfig.BILLING_ORIGIN.trimEnd('/')
    private var client:BillingClient?=null
    private var connecting=false
    private var wallet:UUID?=null
    private val verifying=mutableSetOf<String>()
    private var details=emptyMap<String,ProductDetails>()
    private fun note(text:String){state.update{it.copy(message=text)}}
    private fun result(result:BillingResult)=result.responseCode==BillingClient.BillingResponseCode.OK
    fun resume(){
        if(!origin.startsWith("https://"))return
        val billing=client?:BillingClient.newBuilder(activity)
            .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
            .enableAutoServiceReconnection()
            .setListener{r,orders->scope.launch{
                state.update{it.copy(busy=false)}
                when(r.responseCode){
                    BillingClient.BillingResponseCode.OK->orders.orEmpty().forEach(::recover)
                    BillingClient.BillingResponseCode.USER_CANCELED->note("Purchase canceled.")
                    else->note("Google Play could not complete checkout.")
                }
            }}.build().also{client=it}
        if(billing.isReady){refresh(billing);return}
        if(connecting)return
        connecting=true
        billing.startConnection(object:BillingClientStateListener{
            override fun onBillingServiceDisconnected(){scope.launch{connecting=false;state.value=PayShelf(message="Google Play disconnected. Reopen the shop to retry.")}}
            override fun onBillingSetupFinished(r:BillingResult){scope.launch{
                connecting=false
                if(result(r))refresh(billing) else state.value=PayShelf(message="Google Play checkout is unavailable.")
            }}
        })
    }

    private fun refresh(billing:BillingClient){
        val items=currencyPacks.map{QueryProductDetailsParams.Product.newBuilder().setProductId(it.productId).setProductType(BillingClient.ProductType.INAPP).build()}
        scope.launch{
            val id=withContext(Dispatchers.IO){store.purchaseWallet()} ?: return@launch
            wallet=id
            billing.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()){r,orders->
                if(result(r))scope.launch{orders.forEach(::recover)}
            }
            if(!sync(id,null)){state.value=PayShelf(message="Purchase verification is unavailable. Reopen the shop to retry.");return@launch}
            billing.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(items).build()){r,found->scope.launch{
                details=if(result(r))found.productDetailsList.associateBy{it.productId} else emptyMap()
                val prices=details.mapNotNull{(id,d)->d.oneTimePurchaseOfferDetailsList?.firstOrNull()?.let{id to it.formattedPrice}}.toMap()
                state.update{it.copy(prices=prices,message=if(prices.isEmpty())"Currency packs are unavailable on Google Play." else "Pay securely with Google Play.")}
            }}
        }
    }

    fun buy(product:String){
        val id=wallet?:return
        val billing=client?:return
        val item=details[product]?:return
        val offer=item.oneTimePurchaseOfferDetailsList?.firstOrNull()?:return
        if(state.value.busy || product !in state.value.prices || !billing.isReady)return
        val account=MessageDigest.getInstance("SHA-256").digest(id.toString().toByteArray()).joinToString(""){"%02x".format(it)}
        val line=BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(item).apply{offer.offerToken?.let{setOfferToken(it)}}.build()
        state.update{it.copy(busy=true)}
        val r=billing.launchBillingFlow(activity,BillingFlowParams.newBuilder().setObfuscatedAccountId(account).setProductDetailsParamsList(listOf(line)).build())
        if(!result(r))state.update{it.copy(busy=false,message="Google Play could not open checkout.")}
    }

    private fun recover(order:Purchase){
        if(order.purchaseState==Purchase.PurchaseState.PENDING){note("Payment pending in Google Play.");return}
        if(order.purchaseState!=Purchase.PurchaseState.PURCHASED || order.products.none{sku->sku in DepotCatalog.legacyProducts || currencyPacks.any{it.productId==sku}})return
        val id=wallet?:return
        val token=order.purchaseToken
        if(!verifying.add(token))return
        scope.launch{
            if(!sync(id,token)){
                verifying.remove(token);note("Payment received. Delivery will retry when you reopen the shop.");return@launch
            }
            client?.consumeAsync(ConsumeParams.newBuilder().setPurchaseToken(token).build()){r,_->scope.launch{
                verifying.remove(token)
                note(if(result(r))"Currency added to your wallet." else "Currency saved. Google Play confirmation will retry.")
            }}
        }
    }

    private suspend fun sync(id:UUID,token:String?):Boolean=withContext(Dispatchers.IO){
        try{
            val connection=URL("$origin/v1/purchase").openConnection() as HttpsURLConnection
            try{
                connection.instanceFollowRedirects=false
                connection.requestMethod="POST";connection.doOutput=true
                connection.connectTimeout=6000;connection.readTimeout=10000
                connection.setRequestProperty("Content-Type","application/json")
                val payload=JSONObject().put("wallet",id.toString())
                if(token!=null)payload.put("token",token)
                connection.outputStream.use{it.write(payload.toString().toByteArray())}
                if(connection.responseCode!=200)return@withContext false
                val body=JSONObject(connection.inputStream.bufferedReader().use{it.readText()})
                store.applyPurchaseTotals(id,body.getLong("coins"),body.getLong("gems"))
            }finally{connection.disconnect()}
        }catch(e:CancellationException){throw e}
        catch(_:Exception){false}
    }

    fun close(){scope.cancel();client?.endConnection();client=null}
}
