package com.sremote.tv

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.util.Base64
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONObject
import java.net.*
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.*

class TvClient private constructor(context: Context) {
 companion object {
  @Volatile private var instance: TvClient? = null
  fun get(c: Context): TvClient = instance ?: synchronized(this) { instance ?: TvClient(c.applicationContext).also { instance=it } }
 }
 private val ctx=context.applicationContext
 val prefs=ctx.getSharedPreferences("remote",Context.MODE_PRIVATE)
 val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
 val state=MutableStateFlow("Disconnected")
 val message=MutableStateFlow("")
 val activeInput=MutableStateFlow<Int?>(null)
 private fun displayName(raw:String):String = prefs.getString("alias","")?.trim()?.takeIf{it.isNotBlank()} ?: android.text.Html.fromHtml(raw,android.text.Html.FROM_HTML_MODE_LEGACY).toString().trim().ifBlank{"Samsung TV"}
 val deviceName=MutableStateFlow(displayName(prefs.getString("name","Samsung TV") ?: "Samsung TV"))
 fun setAlias(value:String){prefs.edit().putString("alias",value).apply();deviceName.value=displayName(prefs.getString("name","Samsung TV") ?: "Samsung TV")}
 val ip get()=prefs.getString("ip","") ?: ""
 val mac get()=prefs.getString("mac","") ?: ""
 fun input(which:String)=prefs.getInt(which,if(which=="ps")1 else 2)
 private val gate=Mutex()
 @Volatile private var ws:WebSocket?=null
 @Volatile private var generation=0L
 @Volatile private var authorized=false
 private var client:OkHttpClient?=null
 private fun wifi():Network? {
  val cm=ctx.getSystemService(ConnectivityManager::class.java)
  return cm.allNetworks.firstOrNull { cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)==true }
 }
 private fun basic(net:Network)=OkHttpClient.Builder().socketFactory(net.socketFactory).proxy(Proxy.NO_PROXY).followRedirects(false).followSslRedirects(false).connectTimeout(3,TimeUnit.SECONDS).readTimeout(4,TimeUnit.SECONDS)
 private fun secure(net:Network,address:String):OkHttpClient.Builder {
  val trust=object:X509TrustManager {
   override fun getAcceptedIssuers():Array<X509Certificate> = emptyArray()
   override fun checkClientTrusted(chain:Array<X509Certificate>,authType:String) { throw CertificateException("Client certificate unsupported") }
   override fun checkServerTrusted(chain:Array<X509Certificate>,authType:String) {
    val cert=chain.firstOrNull() ?: throw CertificateException("Missing certificate")
    val digest=MessageDigest.getInstance("SHA-256").digest(cert.encoded).joinToString("") { "%02x".format(it.toInt() and 255) }
    val saved=prefs.getString("cert_"+address,null)
    if(saved!=null && saved!=digest) throw CertificateException("Certificate changed; reset pairing")
    if(saved==null) prefs.edit().putString("cert_"+address,digest).apply()
   }
  }
  val ssl=SSLContext.getInstance("TLS").apply { init(null,arrayOf(trust),SecureRandom()) }
  return basic(net).sslSocketFactory(ssl.socketFactory,trust).hostnameVerifier { host,_ -> host==address }
 }
 private fun close() { generation++; authorized=false; ws?.cancel(); ws=null; client?.connectionPool?.evictAll(); client=null; state.value="Disconnected"; activeInput.value=null }
 suspend fun configure(address:String, newMac:String, plain:Boolean, reset:Boolean)=gate.withLock {
  require(Protocol.localIp(address)); if(newMac.isNotBlank()) Protocol.magic(newMac)
  close()
  val e=prefs.edit().putString("ip",address).putString("mac",newMac).putBoolean("plain",plain)
  if(reset) e.remove("token_"+address).remove("cert_"+address).remove("paired_"+address)
  e.apply()
 }
 private suspend fun connectLocked(interactive:Boolean):Boolean {
  if(authorized && ws!=null) return true
  val address=ip; val net=wifi()
  if(net==null || !Protocol.localIp(address)) { message.value="Enter TV IP in Preferences and connect to its Wi-Fi."; return false }
  if(!interactive && !prefs.getBoolean("paired_"+address,false)) { message.value="Open remote to pair first."; return false }
  close(); state.value="Connecting"
  val id=++generation; val result=CompletableDeferred<Boolean>()
  val plain=prefs.getBoolean("plain",false)
  val http=(if(plain)basic(net) else secure(net,address)).readTimeout(0,TimeUnit.MILLISECONDS).pingInterval(20,TimeUnit.SECONDS).build()
  client=http
  val url=((if(plain)"http" else "https")+"://"+address+":"+(if(plain)8001 else 8002)+"/api/v2/channels/samsung.remote.control").toHttpUrl().newBuilder()
   .addQueryParameter("name",Base64.encodeToString("S Remote".toByteArray(),Base64.NO_WRAP))
  prefs.getString("token_"+address,null)?.takeIf { it.isNotBlank() }?.let { url.addQueryParameter("token",it) }
  ws=http.newWebSocket(Request.Builder().url(url.build()).build(),object:WebSocketListener(){
   override fun onOpen(socket:WebSocket,response:Response) { if(generation==id) state.value="Pairing — allow on TV" }
   override fun onMessage(socket:WebSocket,text:String) {
    if(generation!=id) return
    val j=runCatching { JSONObject(text) }.getOrNull() ?: return
    when(j.optString("event")){
     "ms.channel.connect" -> {
      val t=j.optJSONObject("data")?.optString("token","") ?: ""
      val e=prefs.edit().putBoolean("paired_"+address,true); if(t.isNotBlank())e.putString("token_"+address,t); e.apply()
      authorized=true;state.value="Connected";message.value="";result.complete(true)
     }
     "ms.channel.unauthorized" -> { message.value="Pairing denied. Reset pairing in Preferences.";result.complete(false);socket.cancel() }
    }
   }
   override fun onFailure(socket:WebSocket,t:Throwable,response:Response?) { if(generation==id){authorized=false;state.value="Disconnected";activeInput.value=null;result.complete(false)} }
   override fun onClosed(socket:WebSocket,code:Int,reason:String) { if(generation==id){authorized=false;state.value="Disconnected";activeInput.value=null;result.complete(false)} }
  })
  val ok=try { withTimeoutOrNull(if(interactive)25000L else 3500L){result.await()}==true } catch(e:CancellationException){close();throw e}
  if(!ok){close();message.value="Connection failed. Check TV, pairing and port in Preferences."}
  else scope.launch { info(address,net)?.let { d -> if(ip==address){deviceName.value=displayName(d.name);val e=prefs.edit().putString("name",d.name);if(runCatching{Protocol.magic(d.mac)}.isSuccess && d.mac.replace(":","").any{it!='0'})e.putString("mac",d.mac);e.apply()} } }
  return ok
 }
 suspend fun connect(interactive:Boolean=true)=gate.withLock { connectLocked(interactive) }
 suspend fun send(code:String,interactive:Boolean=true):Boolean=gate.withLock {
  if(!connectLocked(interactive))return@withLock false
  val ok=ws?.send(Protocol.key(code))==true
  if(!ok){close();message.value="Command not sent"}
  else if(code=="KEY_SOURCE"||code=="KEY_HOME"||code=="KEY_TV")activeInput.value=null
  ok
 }
 fun sourceMacro(port:Int)=prefs.getString("source_macro_"+port,"") ?: ""
 fun saveSourceMacros(one:String,two:String){require(Protocol.sourceSteps(one)!=null&&Protocol.sourceSteps(two)!=null);prefs.edit().putString("source_macro_1",one.trim()).putString("source_macro_2",two.trim()).apply();activeInput.value=null}
 suspend fun sourceMenu(port:Int,steps:List<String>,interactive:Boolean=true):Boolean=gate.withLock {
  if(!connectLocked(interactive))return@withLock false
  activeInput.value=null
  if(ws?.send(Protocol.key("KEY_SOURCE"))!=true){close();message.value="Source command not sent";return@withLock false}
  if(steps.isEmpty()){message.value="Select HDMI "+port+" on the TV using the arrows. Hold a shortcut to set up one-tap switching.";return@withLock true}
  delay(1000)
  for(key in steps){
   if(!authorized||ws?.send(Protocol.key(key))!=true){close();message.value="Input sequence interrupted";return@withLock false}
   delay(180)
  }
  message.value="HDMI "+port+" sequence sent — check TV"
  true
 }
 suspend fun switch(which:String,interactive:Boolean=true):Boolean {
  val p=input(which)
  val steps=Protocol.sourceSteps(sourceMacro(p)) ?: emptyList()
  return sourceMenu(p,steps,interactive)
 }
 suspend fun power():Boolean=gate.withLock {
  if(authorized || (prefs.getBoolean("paired_"+ip,false)&&connectLocked(false))) {
   val ok=ws?.send(Protocol.key("KEY_POWER"))==true
   if(ok){delay(250);close();message.value="Power command sent"}
   return@withLock ok
  }
  val net=wifi()
  if(net==null || mac.isBlank()){message.value="Wake requires Wi-Fi MAC in Preferences";return@withLock false}
  val ok=runCatching {
   val bytes=Protocol.magic(mac)
   DatagramSocket().use { s ->
    net.bindSocket(s);s.broadcast=true
    val cm=ctx.getSystemService(ConnectivityManager::class.java)
    val link=cm.getLinkProperties(net)?.linkAddresses?.firstOrNull { it.address is Inet4Address }
    val targets=mutableSetOf("255.255.255.255")
    if(link!=null && link.prefixLength in 1..30){
     val n=link.address.address.fold(0L){v,b->(v shl 8) or (b.toLong() and 255)}
     val b=n or ((1L shl (32-link.prefixLength))-1)
     targets.add((3 downTo 0).joinToString("."){((b shr (it*8)) and 255).toString()})
    }
    repeat(3){targets.forEach{s.send(DatagramPacket(bytes,bytes.size,InetAddress.getByName(it),9))};delay(150)}
   }
  }.isSuccess
  message.value=if(ok)"Wake signal sent; reconnect when TV starts" else "Wake failed"
  ok
 }
 data class TvInfo(val ip:String,val name:String,val model:String,val mac:String)
 private fun info(address:String,net:Network):TvInfo?=runCatching{
  if(!Protocol.localIp(address))return@runCatching null
  basic(net).build().newCall(Request.Builder().url("http://"+address+":8001/api/v2/").build()).execute().use{r->
   if(!r.isSuccessful)return@runCatching null
   val j=JSONObject(r.body?.string()?:return@runCatching null); val d=j.optJSONObject("device")?:return@runCatching null
   val model=d.optString("modelName",d.optString("model"))
   if(model.isBlank() || !(d.optString("OS").contains("Tizen",true)||j.optString("type").contains("Samsung",true)||d.optString("remote_available")=="true"))return@runCatching null
   TvInfo(address,d.optString("name",j.optString("name","Samsung TV")),model,d.optString("wifiMac"))
  }
 }.getOrNull()
 suspend fun discover():List<TvInfo> = withContext(Dispatchers.IO){
  val net=wifi()?:return@withContext emptyList()
  val addresses=linkedSetOf(ip)
  val lock=ctx.getSystemService(WifiManager::class.java).createMulticastLock("SRemote")
  try{
   lock.acquire()
   DatagramSocket().use{s->
    net.bindSocket(s);s.soTimeout=300
    val q="M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\nST: ssdp:all\r\n\r\n".toByteArray()
    s.send(DatagramPacket(q,q.size,InetAddress.getByName("239.255.255.250"),1900))
    val end=System.nanoTime()+2500000000L
    while(System.nanoTime()<end && addresses.size<32){
     val p=DatagramPacket(ByteArray(4096),4096)
     try{s.receive(p);p.address.hostAddress?.takeIf{Protocol.localIp(it)}?.let{addresses.add(it)}}catch(_:SocketTimeoutException){}
    }
   }
  }catch(_:Exception){}finally{if(lock.isHeld)lock.release()}
  coroutineScope{addresses.map{async{info(it,net)}}.awaitAll().filterNotNull()}
 }
}
