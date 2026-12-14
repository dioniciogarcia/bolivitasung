package com.sremote.tv

import android.Manifest
import android.os.Bundle
import android.os.Build
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import kotlinx.coroutines.*
import kotlin.math.abs

class MainActivity:ComponentActivity(){
 private lateinit var tv:TvClient
 private var foreground=false
 private var lastVolume=0L
 private val permission=registerForActivityResult(ActivityResultContracts.RequestPermission()){ granted ->
  tv.prefs.edit().putBoolean("notification",granted).apply();QuickControls.show(this)
 }
 override fun onCreate(savedInstanceState:Bundle?){
  super.onCreate(savedInstanceState);tv=TvClient.get(this);WindowCompat.setDecorFitsSystemWindows(window,false)
  setContent{RemoteScreen()};QuickControls.show(this)
 }
 override fun onResume(){super.onResume();foreground=true;awake(tv.prefs.getBoolean("awake",false));if(tv.ip.isNotBlank())tv.scope.launch{tv.connect()}}
 override fun onPause(){foreground=false;super.onPause()}
 private fun awake(on:Boolean){if(on)window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)}
 override fun dispatchKeyEvent(event:KeyEvent):Boolean{
  if(foreground && tv.prefs.getBoolean("hardware",true) && tv.state.value=="Connected" && event.keyCode in listOf(KeyEvent.KEYCODE_VOLUME_UP,KeyEvent.KEYCODE_VOLUME_DOWN)){
   if(event.action==KeyEvent.ACTION_DOWN){val now=android.os.SystemClock.elapsedRealtime();if(event.repeatCount==0||now-lastVolume>=100){lastVolume=now;command(if(event.keyCode==KeyEvent.KEYCODE_VOLUME_UP)"KEY_VOLUP" else "KEY_VOLDOWN")}}
   return true
  }
  return super.dispatchKeyEvent(event)
 }
 private fun command(key:String){if(tv.state.value!="Connected"){tv.message.value="Connect to TV first";return};tv.scope.launch{tv.send(key,false)}}
 @Composable private fun RemoteScreen(){
  val state by tv.state.collectAsState();val message by tv.message.collectAsState();val name by tv.deviceName.collectAsState();val active by tv.activeInput.collectAsState()
  var settings by remember{mutableStateOf(tv.ip.isBlank())};var numbers by remember{mutableStateOf(false)};var menu by remember{mutableStateOf(false)}
  var dark by remember{mutableStateOf(tv.prefs.getBoolean("dark",true))};var spanish by remember{mutableStateOf(tv.prefs.getBoolean("spanish",false))}
  var hardware by remember{mutableStateOf(tv.prefs.getBoolean("hardware",true))};var haptic by remember{mutableStateOf(tv.prefs.getBoolean("haptic",true))}
  var stay by remember{mutableStateOf(tv.prefs.getBoolean("awake",false))};var notify by remember{mutableStateOf(tv.prefs.getBoolean("notification",false))}
  var ps by remember{mutableIntStateOf(tv.input("ps"))};var google by remember{mutableIntStateOf(tv.input("google"))}
  val pager=rememberPagerState{2};val ui=rememberCoroutineScope();val feedback=LocalHapticFeedback.current
  val tr:(String,String)->String={en,es->if(spanish)es else en}
  val colors=if(dark)darkColorScheme(background=Color(0xFF090909),surface=Color(0xFF202020),surfaceVariant=Color(0xFF303030),primary=Color(0xFFA6C4E6),onSurface=Color(0xFFECECEC),onBackground=Color(0xFFECECEC)) else lightColorScheme(background=Color(0xFFF7F7F7),surface=Color.White,surfaceVariant=Color(0xFFEAEAEA),primary=Color(0xFF315E8E))
  val press:(String)->Unit={key->if(haptic)feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove);command(key)}
  val select:(String)->Unit={which->if(haptic)feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove);tv.scope.launch{tv.switch(which,false)}}
  SideEffect{WindowCompat.getInsetsController(window,window.decorView).apply{isAppearanceLightStatusBars=!dark;isAppearanceLightNavigationBars=!dark}}
  LaunchedEffect(name){QuickControls.show(this@MainActivity)}
  LaunchedEffect(Unit){while(true){delay(9000);if(foreground && tv.state.value=="Disconnected" && tv.prefs.getBoolean("paired_"+tv.ip,false)&&!tv.message.value.contains("Power command"))tv.scope.launch{tv.connect(false)}}}
  MaterialTheme(colorScheme=colors){
   Surface(Modifier.fillMaxSize(),color=colors.background){
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal=16.dp)){
     Row(Modifier.fillMaxWidth().padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
      IconButton(onClick={tv.scope.launch{tv.power()}}){Icon(Icons.Default.PowerSettingsNew,"Power",tint=Color(0xFFEB5962),modifier=Modifier.size(31.dp))}
      Column(Modifier.weight(1f)){Text(name,style=MaterialTheme.typography.titleMedium,maxLines=1,fontWeight=FontWeight.SemiBold);Text(if(state=="Connected")tr("● Connected","● Conectado") else state,style=MaterialTheme.typography.labelSmall,color=if(state=="Connected")Color(0xFF77AF89) else colors.onSurface.copy(alpha=.65f))}
      IconButton(onClick={tv.scope.launch{tv.connect()}}){Icon(Icons.Default.Refresh,"Reconnect")}
      Box{IconButton(onClick={menu=true}){Icon(Icons.Default.MoreVert,"Menu")};DropdownMenu(expanded=menu,onDismissRequest={menu=false}){
       DropdownMenuItem(text={Text(tr("Preferences","Preferencias"))},onClick={menu=false;settings=true})
       DropdownMenuItem(text={Text(tr("TV settings","Ajustes TV"))},onClick={menu=false;press("KEY_MENU")})
      }}
     }
     HorizontalPager(state=pager,modifier=Modifier.weight(1f).fillMaxWidth()){page->
      Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){
       Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
        InputCard("PS5",ps,R.drawable.ic_ps,active==ps,Modifier.weight(1f)){select("ps")}
        InputCard("Google TV",google,R.drawable.ic_streamer,active==google,Modifier.weight(1f)){select("google")}
       }
       HorizontalDivider(color=colors.onSurface.copy(alpha=.12f))
       if(page==0){
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
         Rocker("VOL",Icons.Default.Add,Icons.Default.Remove,Icons.Default.VolumeOff,"KEY_VOLUP","KEY_VOLDOWN","KEY_MUTE",Modifier.weight(1f),press)
         Rocker("CH",Icons.Default.KeyboardArrowUp,Icons.Default.KeyboardArrowDown,Icons.Default.Input,"KEY_CHUP","KEY_CHDOWN","KEY_SOURCE",Modifier.weight(1f),press)
        }
        Card(shape=RoundedCornerShape(26.dp),colors=CardDefaults.cardColors(containerColor=colors.surface)){
         Column(Modifier.fillMaxWidth().padding(12.dp),horizontalAlignment=Alignment.CenterHorizontally){
          Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){SmallKey(Icons.Default.TouchApp,"Touchpad"){ui.launch{pager.animateScrollToPage(1)}};Spacer(Modifier.weight(1f));TextButton(onClick={numbers=true}){Text("123",color=colors.onSurface)}}
          Dpad(press)
          Row(Modifier.fillMaxWidth().padding(top=12.dp),horizontalArrangement=Arrangement.SpaceAround){SmallKey(Icons.Default.Reply,"Back"){press("KEY_RETURN")};SmallKey(Icons.Default.Home,"Home"){press("KEY_HOME")};SmallKey(Icons.Default.Settings,"TV settings"){press("KEY_MENU")}}
         }
        }
       }else{
        val latestPress by rememberUpdatedState(press)
        Box(Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(26.dp)).background(colors.surface)
         .pointerInput(Unit){detectTapGestures(onTap={latestPress("KEY_ENTER")})}
         .pointerInput(Unit){var x=0f;var y=0f;detectDragGestures(onDragStart={x=0f;y=0f},onDragEnd={if(abs(x)>abs(y)){if(abs(x)>20)latestPress(if(x>0)"KEY_RIGHT" else "KEY_LEFT")}else if(abs(y)>20)latestPress(if(y>0)"KEY_DOWN" else "KEY_UP")}){change,amount->change.consume();x+=amount.x;y+=amount.y}},contentAlignment=Alignment.Center){
         Column(horizontalAlignment=Alignment.CenterHorizontally){Icon(Icons.Default.TouchApp,null,modifier=Modifier.size(48.dp));Spacer(Modifier.height(12.dp));Text(tr("Swipe to navigate","Desliza para navegar"));Text(tr("Tap to select","Toca para seleccionar"),style=MaterialTheme.typography.bodySmall)}
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceAround){SmallKey(Icons.Default.Reply,"Back"){press("KEY_RETURN")};SmallKey(Icons.Default.Home,"Home"){press("KEY_HOME")};SmallKey(Icons.Default.VolumeOff,"Mute"){press("KEY_MUTE")};SmallKey(Icons.Default.Settings,"TV settings"){press("KEY_MENU")}}
       }
       Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){SmallKey(Icons.Default.FastRewind,"Rewind"){press("KEY_REWIND")};SmallKey(Icons.Default.PlayArrow,"Play"){press("KEY_PLAY")};SmallKey(Icons.Default.Pause,"Pause"){press("KEY_PAUSE")};SmallKey(Icons.Default.FastForward,"Forward"){press("KEY_FF")}}
       if(message.isNotBlank())Text(message,style=MaterialTheme.typography.bodySmall,color=colors.onSurface.copy(alpha=.7f),modifier=Modifier.padding(4.dp))
      }
     }
     Row(Modifier.fillMaxWidth().padding(vertical=12.dp),horizontalArrangement=Arrangement.Center){repeat(2){i->Box(Modifier.padding(horizontal=4.dp).size(7.dp).clip(CircleShape).background(colors.onSurface.copy(alpha=if(pager.currentPage==i).9f else .3f)).clickable{ui.launch{pager.animateScrollToPage(i)}})}}
    }
   }
   if(numbers)AlertDialog(onDismissRequest={numbers=false},title={Text("123")},text={Column{listOf(listOf("1","2","3"),listOf("4","5","6"),listOf("7","8","9"),listOf("0","Enter","Back")).forEach{row->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){row.forEach{n->TextButton(onClick={press(when(n){"Enter"->"KEY_ENTER";"Back"->"KEY_RETURN";else->"KEY_"+n})}){Text(n)}}}}}},confirmButton={TextButton(onClick={numbers=false}){Text(tr("Close","Cerrar"))}})
   if(settings)SettingsDialog(tr,ps,google,hardware,stay,haptic,dark,spanish,notify,{settings=false},{p,g->ps=p;google=g;tv.prefs.edit().putInt("ps",p).putInt("google",g).apply();QuickControls.show(this@MainActivity)}){key,v->
    when(key){
     "hardware"->hardware=v;"awake"->{stay=v;awake(v)};"haptic"->haptic=v;"dark"->dark=v;"spanish"->spanish=v
     "notification"->{notify=v;if(v&&Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)permission.launch(Manifest.permission.POST_NOTIFICATIONS)}
    }
    tv.prefs.edit().putBoolean(key,v).apply();QuickControls.show(this@MainActivity)
   }
  }
 }
 @Composable private fun InputCard(title:String,port:Int,icon:Int,active:Boolean,modifier:Modifier,click:()->Unit){
  val c=MaterialTheme.colorScheme
  Card(onClick=click,modifier=modifier.height(86.dp),shape=RoundedCornerShape(20.dp),colors=CardDefaults.cardColors(containerColor=if(active)c.primary.copy(alpha=.15f) else c.surface)){
   Row(Modifier.fillMaxSize().padding(12.dp),verticalAlignment=Alignment.CenterVertically){Icon(painterResource(icon),title,tint=Color.Unspecified,modifier=Modifier.size(36.dp));Spacer(Modifier.width(9.dp));Column{Text(title,fontWeight=FontWeight.SemiBold,maxLines=1);Text("HDMI "+port,style=MaterialTheme.typography.bodySmall,color=c.onSurface.copy(alpha=.65f))}}
  }
 }
 @Composable private fun SmallKey(icon:ImageVector,desc:String,click:()->Unit){IconButton(onClick=click,modifier=Modifier.size(48.dp)){Icon(icon,desc,modifier=Modifier.size(25.dp))}}
 @Composable private fun RoundKey(icon:ImageVector,desc:String,click:()->Unit){val c=MaterialTheme.colorScheme;Box(Modifier.size(54.dp).clip(CircleShape).background(c.surfaceVariant).clickable(onClick=click),contentAlignment=Alignment.Center){Icon(icon,desc,modifier=Modifier.size(28.dp))}}
 @Composable private fun Rocker(label:String,plus:ImageVector,minus:ImageVector,extra:ImageVector,k1:String,k2:String,k3:String,modifier:Modifier,press:(String)->Unit){
  val c=MaterialTheme.colorScheme
  Card(modifier=modifier,shape=RoundedCornerShape(23.dp),colors=CardDefaults.cardColors(containerColor=c.surface)){Column(Modifier.fillMaxWidth().padding(10.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
   Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(label,Modifier.weight(1f).padding(start=8.dp),style=MaterialTheme.typography.titleMedium,color=c.onSurface.copy(alpha=.65f));RoundKey(plus,label+" up"){press(k1)}}
   Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){RoundKey(extra,if(label=="VOL")"Mute" else "Source"){press(k3)};RoundKey(minus,label+" down"){press(k2)}}
  }}
 }
 @Composable private fun Dpad(press:(String)->Unit){
  val c=MaterialTheme.colorScheme
  BoxWithConstraints(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center){
   val side=minOf(maxWidth,252.dp)
   Box(Modifier.size(side).clip(CircleShape).background(c.surfaceVariant).border(1.dp,c.onSurface.copy(alpha=.12f),CircleShape)){
    IconButton(onClick={press("KEY_UP")},modifier=Modifier.align(Alignment.TopCenter).padding(top=5.dp).size(side*.28f)){Icon(Icons.Default.KeyboardArrowUp,"Up",modifier=Modifier.size(31.dp))}
    IconButton(onClick={press("KEY_DOWN")},modifier=Modifier.align(Alignment.BottomCenter).padding(bottom=5.dp).size(side*.28f)){Icon(Icons.Default.KeyboardArrowDown,"Down",modifier=Modifier.size(31.dp))}
    IconButton(onClick={press("KEY_LEFT")},modifier=Modifier.align(Alignment.CenterStart).padding(start=5.dp).size(side*.28f)){Icon(Icons.Default.KeyboardArrowLeft,"Left",modifier=Modifier.size(31.dp))}
    IconButton(onClick={press("KEY_RIGHT")},modifier=Modifier.align(Alignment.CenterEnd).padding(end=5.dp).size(side*.28f)){Icon(Icons.Default.KeyboardArrowRight,"Right",modifier=Modifier.size(31.dp))}
    Box(Modifier.align(Alignment.Center).size(side*.42f).clip(CircleShape).background(c.surface).clickable{press("KEY_ENTER")},contentAlignment=Alignment.Center){Text("OK")}
   }
  }
 }
 @Composable private fun PrefRow(label:String,value:Boolean,change:(Boolean)->Unit){Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(label,Modifier.weight(1f));Switch(value,change)}}
 @Composable private fun SettingsDialog(tr:(String,String)->String,ps:Int,google:Int,hardware:Boolean,stay:Boolean,haptic:Boolean,dark:Boolean,spanish:Boolean,notify:Boolean,close:()->Unit,ports:(Int,Int)->Unit,pref:(String,Boolean)->Unit){
  var ip by remember{mutableStateOf(tv.ip)};var mac by remember{mutableStateOf(tv.mac)};var plain by remember{mutableStateOf(tv.prefs.getBoolean("plain",false))};var error by remember{mutableStateOf("")}
  var scanning by remember{mutableStateOf(false)};var devices by remember{mutableStateOf(emptyList<TvClient.TvInfo>())};val ui=rememberCoroutineScope()
  fun save(reset:Boolean){if(!Protocol.localIp(ip.trim())){error="Enter a private IPv4 address";return};if(mac.isNotBlank()&&!runCatching{Protocol.magic(mac.trim())}.isSuccess){error="Invalid MAC";return};tv.scope.launch{tv.configure(ip.trim(),mac.trim(),plain,reset);tv.connect()};close()}
  AlertDialog(onDismissRequest=close,title={Text(tr("Preferences","Preferencias"))},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
   OutlinedTextField(ip,{ip=it},label={Text("TV IP")},singleLine=true,placeholder={Text("192.168.1.100")})
   OutlinedTextField(mac,{mac=it},label={Text("Wi-Fi MAC (optional)")},singleLine=true)
   PrefRow(tr("Use port 8001 (unencrypted)","Puerto 8001 (sin cifrar)"),plain){plain=it}
   OutlinedButton(enabled=!scanning,onClick={scanning=true;ui.launch{devices=tv.discover();scanning=false;if(devices.isEmpty())error="No TVs found; enter IP manually."}}){Text(if(scanning)"Searching…" else tr("Discover TVs","Buscar TV"))}
   devices.forEach{d->TextButton(onClick={ip=d.ip;mac=d.mac;error=""}){Text(d.name+" · "+d.ip)}}
   TextButton(onClick={save(true)}){Text(tr("Reset pairing","Reiniciar conexión"))}
   HorizontalDivider();Text("HDMI shortcuts",fontWeight=FontWeight.SemiBold)
   Text("PS5: HDMI "+ps+" / Google TV: HDMI "+google)
   OutlinedButton(onClick={ports(google,ps)}){Text(tr("Swap HDMI ports","Intercambiar puertos"))}
   PrefRow(tr("Phone volume buttons","Botones de volumen"),hardware){pref("hardware",it)}
   PrefRow(tr("Keep screen awake","Pantalla activa"),stay){pref("awake",it)}
   PrefRow(tr("Haptic feedback","Vibración"),haptic){pref("haptic",it)}
   PrefRow(tr("Quick notification","Notificación rápida"),notify){pref("notification",it)}
   PrefRow(tr("Dark mode","Modo oscuro"),dark){pref("dark",it)}
   PrefRow("Español",spanish){pref("spanish",it)}
   if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error)
  }},confirmButton={TextButton(onClick={save(false)}){Text(tr("Save & connect","Guardar y conectar"))}},dismissButton={TextButton(onClick=close){Text(tr("Close","Cerrar"))}})
 }
}
