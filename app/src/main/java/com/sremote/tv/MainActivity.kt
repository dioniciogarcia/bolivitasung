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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import kotlinx.coroutines.*
import kotlin.math.abs

@OptIn(ExperimentalFoundationApi::class)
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
  DisposableEffect(Unit){
   val listener=android.content.SharedPreferences.OnSharedPreferenceChangeListener{_,key->if(key=="notification")notify=tv.prefs.getBoolean("notification",false)}
   tv.prefs.registerOnSharedPreferenceChangeListener(listener)
   onDispose{tv.prefs.unregisterOnSharedPreferenceChangeListener(listener)}
  }
  var ps by remember{mutableIntStateOf(tv.input("ps"))};var google by remember{mutableIntStateOf(tv.input("google"))}
  val pager=rememberPagerState{2};val ui=rememberCoroutineScope();val feedback=LocalHapticFeedback.current
  val tr:(String,String)->String={en,es->if(spanish)es else en}
  val colors=if(dark)darkColorScheme(background=Color(0xFF0B0B0C),surface=Color(0xFF1C1C1E),surfaceVariant=Color(0xFF2B2B2E),primary=Color(0xFF9CB9DB),onSurface=Color(0xFFECECEC),onBackground=Color(0xFFECECEC)) else lightColorScheme(background=Color(0xFFF7F7F7),surface=Color.White,surfaceVariant=Color(0xFFEAEAEA),primary=Color(0xFF315E8E))
  val press:(String)->Unit={key->if(haptic)feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove);command(key)}
  val select:(String)->Unit={which->if(haptic)feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove);tv.scope.launch{tv.switch(which,false)}}
  SideEffect{WindowCompat.getInsetsController(window,window.decorView).apply{isAppearanceLightStatusBars=!dark;isAppearanceLightNavigationBars=!dark}}
  LaunchedEffect(name){QuickControls.show(this@MainActivity)}
  LaunchedEffect(Unit){while(true){delay(9000);if(foreground && tv.state.value=="Disconnected" && tv.prefs.getBoolean("paired_"+tv.ip,false)&&!tv.message.value.contains("Power command"))tv.scope.launch{tv.connect(false)}}}
  MaterialTheme(colorScheme=colors){
   Surface(Modifier.fillMaxSize(),color=colors.background){
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal=16.dp)){
     Row(Modifier.fillMaxWidth().padding(top=4.dp,bottom=8.dp),verticalAlignment=Alignment.CenterVertically){
      IconButton(onClick={tv.scope.launch{tv.power()}}){Icon(Icons.Default.PowerSettingsNew,"Power",tint=Color(0xFFEB5962),modifier=Modifier.size(27.dp))}
      Column(Modifier.weight(1f).padding(start=3.dp),verticalArrangement=Arrangement.spacedBy(2.dp)){Text(name,style=MaterialTheme.typography.bodyLarge,maxLines=2,overflow=TextOverflow.Ellipsis,fontWeight=FontWeight.SemiBold);Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){Box(Modifier.size(6.dp).clip(CircleShape).background(if(state=="Connected")Color(0xFF78B991) else colors.onSurface.copy(alpha=.35f)));Text(if(state=="Connected")tr("Connected","Conectado") else state,style=MaterialTheme.typography.labelSmall,color=if(state=="Connected")Color(0xFF78B991) else colors.onSurface.copy(alpha=.65f),maxLines=1,overflow=TextOverflow.Ellipsis)}}
      IconButton(onClick={tv.scope.launch{tv.connect()}}){Icon(Icons.Default.Refresh,"Reconnect",modifier=Modifier.size(22.dp))}
      Box{IconButton(onClick={menu=true}){Icon(Icons.Default.MoreVert,"Menu",modifier=Modifier.size(22.dp))};DropdownMenu(expanded=menu,onDismissRequest={menu=false}){
       DropdownMenuItem(text={Text(tr("Preferences","Preferencias"))},onClick={menu=false;settings=true})
       DropdownMenuItem(text={Text(tr("TV settings","Ajustes TV"))},onClick={menu=false;press("KEY_MENU")})
      }}
     }
     HorizontalPager(state=pager,modifier=Modifier.weight(1f).fillMaxWidth()){page->
      BoxWithConstraints(Modifier.fillMaxSize()){
       val availableHeight=maxHeight
       val padSize=(availableHeight-330.dp).coerceIn(184.dp,228.dp)
       Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min=availableHeight),verticalArrangement=Arrangement.spacedBy(10.dp)){
       Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
        InputCard("PS5",ps,R.drawable.ic_ps,active==ps,Modifier.weight(1f),{settings=true}){select("ps")}
        InputCard("Google TV",google,R.drawable.ic_streamer,active==google,Modifier.weight(1f),{settings=true}){select("google")}
       }
       HorizontalDivider(color=colors.onSurface.copy(alpha=.08f),modifier=Modifier.padding(horizontal=3.dp))
       if(page==0){
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
         Rocker("VOL",Icons.Default.Add,Icons.Default.Remove,Icons.Default.VolumeOff,"KEY_VOLUP","KEY_VOLDOWN","KEY_MUTE",Modifier.weight(1f),press)
         Rocker("CH",Icons.Default.KeyboardArrowUp,Icons.Default.KeyboardArrowDown,Icons.Default.Input,"KEY_CHUP","KEY_CHDOWN","KEY_SOURCE",Modifier.weight(1f),press)
        }
        Card(shape=RoundedCornerShape(22.dp),colors=CardDefaults.cardColors(containerColor=colors.surface)){
         Column(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=8.dp),horizontalAlignment=Alignment.CenterHorizontally){
          Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){SmallKey(Icons.Default.TouchApp,"Touchpad"){ui.launch{pager.animateScrollToPage(1)}};Spacer(Modifier.weight(1f));TextButton(onClick={numbers=true}){Text("123",color=colors.onSurface)}}
          Dpad(press,padSize)
          Row(Modifier.fillMaxWidth().padding(top=8.dp),horizontalArrangement=Arrangement.SpaceAround){SmallKey(Icons.Default.Reply,"Back"){press("KEY_RETURN")};SmallKey(Icons.Default.Home,"Home"){press("KEY_HOME")};SmallKey(Icons.Default.Settings,"TV settings"){press("KEY_MENU")}}
         }
        }
       }else{
        val latestPress by rememberUpdatedState(press)
        Box(Modifier.fillMaxWidth().height((availableHeight-210.dp).coerceIn(240.dp,370.dp)).clip(RoundedCornerShape(22.dp)).background(colors.surface).border(1.dp,colors.onSurface.copy(alpha=.08f),RoundedCornerShape(22.dp))
         .pointerInput(Unit){detectTapGestures(onTap={latestPress("KEY_ENTER")})}
         .pointerInput(Unit){var x=0f;var y=0f;detectDragGestures(onDragStart={x=0f;y=0f},onDragEnd={if(abs(x)>abs(y)){if(abs(x)>20)latestPress(if(x>0)"KEY_RIGHT" else "KEY_LEFT")}else if(abs(y)>20)latestPress(if(y>0)"KEY_DOWN" else "KEY_UP")}){change,amount->change.consume();x+=amount.x;y+=amount.y}},contentAlignment=Alignment.Center){
         Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)){Box(Modifier.size(70.dp).clip(CircleShape).background(colors.surfaceVariant),contentAlignment=Alignment.Center){Icon(Icons.Default.TouchApp,null,modifier=Modifier.size(30.dp),tint=colors.onSurface.copy(alpha=.65f))};Text(tr("Swipe to navigate","Desliza para navegar"),style=MaterialTheme.typography.titleSmall);Text(tr("Tap to select","Toca para seleccionar"),style=MaterialTheme.typography.bodySmall,color=colors.onSurface.copy(alpha=.6f))}
        }
        Card(shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=colors.surface)){Row(Modifier.fillMaxWidth().padding(vertical=4.dp),horizontalArrangement=Arrangement.SpaceEvenly){SmallKey(Icons.Default.Reply,"Back"){press("KEY_RETURN")};SmallKey(Icons.Default.Home,"Home"){press("KEY_HOME")};SmallKey(Icons.Default.VolumeOff,"Mute"){press("KEY_MUTE")};SmallKey(Icons.Default.Settings,"TV settings"){press("KEY_MENU")};SmallKey(Icons.Default.Dialpad,"Directional remote"){ui.launch{pager.animateScrollToPage(0)}}}}
       }
       if(message.isNotBlank())Text(message,style=MaterialTheme.typography.bodySmall,color=colors.onSurface.copy(alpha=.7f),modifier=Modifier.padding(horizontal=4.dp))
       Spacer(Modifier.weight(1f))
       Card(shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=colors.surface)){
        Row(Modifier.fillMaxWidth().padding(vertical=3.dp),horizontalArrangement=Arrangement.SpaceEvenly){SmallKey(Icons.Default.FastRewind,"Rewind"){press("KEY_REWIND")};SmallKey(Icons.Default.PlayArrow,"Play"){press("KEY_PLAY")};SmallKey(Icons.Default.Pause,"Pause"){press("KEY_PAUSE")};SmallKey(Icons.Default.FastForward,"Forward"){press("KEY_FF")}}
       }
       }
      }
     }
     Row(Modifier.fillMaxWidth().padding(vertical=2.dp),horizontalArrangement=Arrangement.Center){repeat(2){i->Box(Modifier.size(width=42.dp,height=30.dp).clip(RoundedCornerShape(12.dp)).clickable{ui.launch{pager.animateScrollToPage(i)}},contentAlignment=Alignment.Center){Box(Modifier.size(width=if(pager.currentPage==i)17.dp else 6.dp,height=5.dp).clip(CircleShape).background(colors.onSurface.copy(alpha=if(pager.currentPage==i).85f else .25f)))}}}
    }
   }
   if(numbers)AlertDialog(onDismissRequest={numbers=false},title={Text("123")},text={Column{listOf(listOf("1","2","3"),listOf("4","5","6"),listOf("7","8","9"),listOf("0","Enter","Back")).forEach{row->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){row.forEach{n->TextButton(onClick={press(when(n){"Enter"->"KEY_ENTER";"Back"->"KEY_RETURN";else->"KEY_"+n})}){Text(n)}}}}}},confirmButton={TextButton(onClick={numbers=false}){Text(tr("Close","Cerrar"))}})
   if(settings)SettingsDialog(tr,ps,google,hardware,stay,haptic,dark,spanish,notify,{settings=false},{p,g->ps=p;google=g;tv.activeInput.value=null;tv.prefs.edit().putInt("ps",p).putInt("google",g).apply();QuickControls.show(this@MainActivity)}){key,v->
    when(key){
     "hardware"->hardware=v;"awake"->{stay=v;awake(v)};"haptic"->haptic=v;"dark"->dark=v;"spanish"->spanish=v
     "notification"->{notify=v;if(v&&Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)permission.launch(Manifest.permission.POST_NOTIFICATIONS)}
    }
    tv.prefs.edit().putBoolean(key,v).apply();QuickControls.show(this@MainActivity)
   }
  }
 }
 @Composable private fun InputCard(title:String,port:Int,icon:Int,active:Boolean,modifier:Modifier,edit:()->Unit,click:()->Unit){
  val c=MaterialTheme.colorScheme
  val fill by animateColorAsState(if(active)c.primary.copy(alpha=.09f) else c.surface,label="inputFill")
  val edge by animateColorAsState(if(active)c.primary.copy(alpha=.6f) else c.onSurface.copy(alpha=.05f),label="inputEdge")
  val shape=RoundedCornerShape(16.dp)
  Surface(modifier=modifier.height(66.dp).clip(shape).combinedClickable(onClick=click,onLongClick=edit,onLongClickLabel="Edit HDMI shortcuts"),shape=shape,border=BorderStroke(1.dp,edge),color=fill){
   Row(Modifier.fillMaxSize().padding(horizontal=10.dp),verticalAlignment=Alignment.CenterVertically){
    Icon(painterResource(icon),title,tint=if(icon==R.drawable.ic_ps)c.onSurface else Color.Unspecified,modifier=Modifier.size(34.dp))
    Spacer(Modifier.width(8.dp))
    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
     Text(title,style=MaterialTheme.typography.titleSmall,fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis)
     Text("HDMI "+port,style=MaterialTheme.typography.labelSmall,color=c.onSurface.copy(alpha=.6f))
    }
    if(active)Box(Modifier.size(5.dp).clip(CircleShape).background(c.primary))
   }
  }
 }
 @Composable private fun SmallKey(icon:ImageVector,desc:String,click:()->Unit){IconButton(onClick=click,modifier=Modifier.size(48.dp)){Icon(icon,desc,modifier=Modifier.size(22.dp))}}
 @Composable private fun RepeatKey(icon:ImageVector,desc:String,modifier:Modifier=Modifier,repeat:Boolean=false,click:()->Unit){
  val c=MaterialTheme.colorScheme
  val source=remember{MutableInteractionSource()}
  val held by source.collectIsPressedAsState()
  val latestClick by rememberUpdatedState(click)
  LaunchedEffect(held,repeat){
   if(held&&repeat){delay(650);while(true){latestClick();delay(145)}}
  }
  Box(modifier.clip(CircleShape).combinedClickable(interactionSource=source,indication=null,onClick=click,onLongClick=if(repeat)click else null),contentAlignment=Alignment.Center){
   Icon(icon,desc,modifier=Modifier.size(25.dp),tint=c.onSurface.copy(alpha=if(held).70f else 1f))
  }
 }
 @Composable private fun RoundKey(icon:ImageVector,desc:String,repeat:Boolean=false,click:()->Unit){
  val c=MaterialTheme.colorScheme
  RepeatKey(icon,desc,Modifier.size(48.dp).clip(CircleShape).background(Brush.verticalGradient(listOf(c.surfaceVariant,c.surfaceVariant.copy(alpha=.65f)))).border(1.dp,c.onSurface.copy(alpha=.055f),CircleShape),repeat,click)
 }
 @Composable private fun Rocker(label:String,plus:ImageVector,minus:ImageVector,extra:ImageVector,k1:String,k2:String,k3:String,modifier:Modifier,press:(String)->Unit){
  val c=MaterialTheme.colorScheme
  Card(modifier=modifier,shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=c.surface)){
   Column(Modifier.fillMaxWidth().padding(9.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
     Text(label,Modifier.weight(1f).padding(start=7.dp),style=MaterialTheme.typography.labelLarge,fontWeight=FontWeight.Medium,color=c.onSurface.copy(alpha=.6f))
     RoundKey(plus,label+" up",true){press(k1)}
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){RoundKey(extra,if(label=="VOL")"Mute" else "Source"){press(k3)};RoundKey(minus,label+" down",true){press(k2)}}
   }
  }
 }
 @Composable private fun Dpad(press:(String)->Unit,preferredSize:androidx.compose.ui.unit.Dp){
  val c=MaterialTheme.colorScheme
  BoxWithConstraints(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center){
   val side=minOf(maxWidth,preferredSize)
   Box(Modifier.size(side).clip(CircleShape).background(Brush.verticalGradient(listOf(c.surfaceVariant,c.surfaceVariant.copy(alpha=.72f)))).border(1.dp,c.onSurface.copy(alpha=.09f),CircleShape)){
    RepeatKey(Icons.Default.KeyboardArrowUp,"Up",Modifier.align(Alignment.TopCenter).padding(top=3.dp).size(side*.29f),true){press("KEY_UP")}
    RepeatKey(Icons.Default.KeyboardArrowDown,"Down",Modifier.align(Alignment.BottomCenter).padding(bottom=3.dp).size(side*.29f),true){press("KEY_DOWN")}
    RepeatKey(Icons.Default.KeyboardArrowLeft,"Left",Modifier.align(Alignment.CenterStart).padding(start=3.dp).size(side*.29f),true){press("KEY_LEFT")}
    RepeatKey(Icons.Default.KeyboardArrowRight,"Right",Modifier.align(Alignment.CenterEnd).padding(end=3.dp).size(side*.29f),true){press("KEY_RIGHT")}
    Box(Modifier.align(Alignment.Center).size(side*.45f).clip(CircleShape).background(c.surface).border(1.dp,c.onSurface.copy(alpha=.1f),CircleShape).clickable{press("KEY_ENTER")},contentAlignment=Alignment.Center){Text("OK",style=MaterialTheme.typography.titleSmall,fontWeight=FontWeight.Medium)}
   }
  }
 }
 @Composable private fun PrefRow(label:String,value:Boolean,change:(Boolean)->Unit){
  Row(Modifier.fillMaxWidth().heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically){Text(label,Modifier.weight(1f).padding(end=12.dp),style=MaterialTheme.typography.bodyMedium);Switch(value,change)}
 }
 @Composable private fun PrefSection(title:String){
  Text(title,style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary,fontWeight=FontWeight.SemiBold,modifier=Modifier.padding(top=8.dp,bottom=2.dp))
 }
 @Composable private fun SettingsDialog(tr:(String,String)->String,ps:Int,google:Int,hardware:Boolean,stay:Boolean,haptic:Boolean,dark:Boolean,spanish:Boolean,notify:Boolean,close:()->Unit,ports:(Int,Int)->Unit,pref:(String,Boolean)->Unit){
  var ip by remember{mutableStateOf(tv.ip)};var mac by remember{mutableStateOf(tv.mac)};var plain by remember{mutableStateOf(tv.prefs.getBoolean("plain",false))};var error by remember{mutableStateOf("")}
  var room by remember{mutableStateOf(tv.prefs.getString("room","") ?: "")}
  var alias by remember{mutableStateOf(tv.prefs.getString("alias","") ?: "")}
  var macro1 by remember{mutableStateOf(tv.sourceMacro(1))}
  var macro2 by remember{mutableStateOf(tv.sourceMacro(2))}
  var testing by remember{mutableStateOf(false)}
  val ui=rememberCoroutineScope()
  fun testSource(port:Int,raw:String){
   val steps=Protocol.sourceSteps(raw)
   if(steps==null){error="Use up to 12 LEFT, RIGHT, UP, DOWN commands ending with ENTER.";return}
   testing=true;error=""
   ui.launch {
    val ok=withContext(Dispatchers.IO){tv.sourceMenu(port,steps,false)}
    testing=false;error=if(ok) "Watch the TV to confirm the source." else "Source test failed. Connect to the TV first."
   }
  }
  var scanning by remember{mutableStateOf(false)};var devices by remember{mutableStateOf(emptyList<TvClient.TvInfo>())}
  fun save(reset:Boolean){if(Protocol.sourceSteps(macro1)==null||Protocol.sourceSteps(macro2)==null){error="Invalid HDMI sequence. End with ENTER, or leave blank.";return};if(!Protocol.localIp(ip.trim())){error="Enter a private IPv4 address";return};if(mac.isNotBlank()&&!runCatching{Protocol.magic(mac.trim())}.isSuccess){error="Invalid MAC";return};tv.saveSourceMacros(macro1,macro2);tv.prefs.edit().putString("room",room.trim()).apply();tv.setAlias(alias.trim());QuickControls.show(this@MainActivity);if(reset||ip.trim()!=tv.ip||mac.trim()!=tv.mac||plain!=tv.prefs.getBoolean("plain",false)){tv.scope.launch{tv.configure(ip.trim(),mac.trim(),plain,reset);tv.connect()}}else if(tv.state.value!="Connected"){tv.scope.launch{tv.connect()}};close()}
  AlertDialog(onDismissRequest=close,title={Text(tr("Preferences","Preferencias"))},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
   PrefSection(tr("Connection","Conexión"))
   OutlinedTextField(ip,{ip=it},label={Text("TV IP")},singleLine=true,placeholder={Text("192.168.1.100")})
   OutlinedTextField(mac,{mac=it},label={Text("Wi-Fi MAC (optional)")},singleLine=true)
   PrefRow(tr("Use port 8001 (unencrypted)","Puerto 8001 (sin cifrar)"),plain){plain=it}
   OutlinedButton(enabled=!scanning,onClick={scanning=true;ui.launch{devices=tv.discover();scanning=false;if(devices.isEmpty())error="No TVs found; enter IP manually."}}){Text(if(scanning)"Searching…" else tr("Discover TVs","Buscar TV"))}
   devices.forEach{d->TextButton(onClick={ip=d.ip;mac=d.mac;error=""}){Text(d.name+" · "+d.ip)}}
   TextButton(onClick={save(true)}){Text(tr("Reset pairing","Reiniciar conexión"))}
   OutlinedTextField(alias,{alias=it},label={Text(tr("TV display name (optional)","Nombre del TV (opcional)"))},singleLine=true)
   OutlinedTextField(room,{room=it},label={Text(tr("Room (optional)","Habitación (opcional)"))},singleLine=true)
   HorizontalDivider();PrefSection(tr("HDMI shortcuts","Entradas HDMI"))
   Text("PS5: HDMI "+ps+" / Google TV: HDMI "+google)
   Text(tr("Direct HDMI keys may be ignored by this TV. Shortcuts now open Source. Add a navigation sequence for each port to automate switching. Leave blank to choose manually.","Las entradas abren el menú Fuente. Configura una secuencia por puerto o déjala vacía para seleccionar manualmente."),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurface.copy(alpha=.75f))
   Text(tr("Use LEFT, RIGHT, UP, DOWN, ENTER. Example: LEFT LEFT RIGHT ENTER. Test from both current HDMI inputs before saving; menus can remember their position.","Usa LEFT, RIGHT, UP, DOWN, ENTER. Prueba desde ambas entradas antes de guardar."),style=MaterialTheme.typography.bodySmall)
   OutlinedTextField(macro1,{macro1=it},label={Text("HDMI 1 sequence")},placeholder={Text("LEFT RIGHT ENTER")},singleLine=false,maxLines=3)
   OutlinedButton(enabled=!testing,onClick={testSource(1,macro1)}){Text(tr("Test HDMI 1","Probar HDMI 1"))}
   OutlinedTextField(macro2,{macro2=it},label={Text("HDMI 2 sequence")},placeholder={Text("LEFT RIGHT RIGHT ENTER")},singleLine=false,maxLines=3)
   OutlinedButton(enabled=!testing,onClick={testSource(2,macro2)}){Text(tr("Test HDMI 2","Probar HDMI 2"))}
   TextButton(enabled=!testing,onClick={testSource(1,"")}){Text(tr("Open source menu only","Abrir menú de fuentes"))}
   OutlinedButton(onClick={ports(google,ps)}){Text(tr("Swap HDMI ports","Intercambiar puertos"))}
   HorizontalDivider();PrefSection(tr("Controls","Controles"))
   PrefRow(tr("Phone volume buttons","Botones de volumen"),hardware){pref("hardware",it)}
   PrefRow(tr("Keep screen awake","Pantalla activa"),stay){pref("awake",it)}
   PrefRow(tr("Haptic feedback","Vibración"),haptic){pref("haptic",it)}
   PrefRow(tr("Quick notification","Notificación rápida"),notify){pref("notification",it)}
   HorizontalDivider();PrefSection(tr("Appearance","Apariencia"))
   PrefRow(tr("Dark mode","Modo oscuro"),dark){pref("dark",it)}
   PrefRow("Español",spanish){pref("spanish",it)}
   if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error)
  }},confirmButton={TextButton(onClick={save(false)}){Text(tr("Save & connect","Guardar y conectar"))}},dismissButton={TextButton(onClick=close){Text(tr("Close","Cerrar"))}})
 }
}
