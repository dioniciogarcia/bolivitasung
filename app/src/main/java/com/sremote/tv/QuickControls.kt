package com.sremote.tv
import android.app.*
import android.graphics.drawable.Icon
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import android.service.quicksettings.TileService
import android.widget.RemoteViews
import android.widget.Toast
import kotlinx.coroutines.*

object QuickControls {
 private const val CHANNEL="remote_controls"
 private const val ID=103
 fun open(c:Context)=PendingIntent.getActivity(c,10,Intent(c,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
 private fun action(c:Context,cmd:String)=PendingIntent.getBroadcast(c,cmd.hashCode(),Intent(c,QuickReceiver::class.java).setAction("com.sremote.tv.ACTION").putExtra("command",cmd),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
 fun views(c:Context)=RemoteViews(c.packageName,R.layout.remote_widget).apply{
  setTextViewText(R.id.open,TvClient.get(c).deviceName.value)
  setOnClickPendingIntent(R.id.open,open(c))
  mapOf(R.id.ps to "ps",R.id.google to "google",R.id.power to "power",R.id.down to "KEY_VOLDOWN",R.id.up to "KEY_VOLUP").forEach{(id,cmd)->setOnClickPendingIntent(id,action(c,cmd))}
 }
 fun show(c:Context){
  val tv=TvClient.get(c);val mgr=c.getSystemService(NotificationManager::class.java)
  val widgets=AppWidgetManager.getInstance(c)
  widgets.getAppWidgetIds(ComponentName(c,RemoteWidget::class.java)).forEach{widgets.updateAppWidget(it,views(c))}
  if(!tv.prefs.getBoolean("notification",false)){mgr.cancel(ID);return}
  if(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return
  mgr.createNotificationChannel(NotificationChannel(CHANNEL,"TV quick controls",NotificationManager.IMPORTANCE_LOW).apply{setShowBadge(false)})
  val n=Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.ic_remote).setLargeIcon(android.graphics.BitmapFactory.decodeResource(c.resources,R.drawable.launcher_remote)).setContentTitle(tv.deviceName.value).setContentText(tv.prefs.getString("room","")?.takeIf{it.isNotBlank()} ?: "Tap to open remote").setContentIntent(open(c)).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false).setVisibility(Notification.VISIBILITY_PRIVATE)
   .addAction(Notification.Action.Builder(Icon.createWithResource(c,R.drawable.ic_ps),"PS5",action(c,"ps")).build())
   .addAction(Notification.Action.Builder(Icon.createWithResource(c,R.drawable.ic_streamer),"Google TV",action(c,"google")).build())
   .addAction(Notification.Action.Builder(Icon.createWithResource(c,R.drawable.ic_power),"Power",action(c,"power")).build())
   .setStyle(Notification.DecoratedCustomViewStyle()).setCustomBigContentView(views(c)).build()
  mgr.notify(ID,n)
 }
}
class QuickReceiver:BroadcastReceiver(){
 override fun onReceive(c:Context,intent:Intent){
  if(intent.action!="com.sremote.tv.ACTION")return
  val cmd=intent.getStringExtra("command")?:return;val tv=TvClient.get(c);val pending=goAsync()
  tv.scope.launch{try{val ok=withTimeoutOrNull(8000){when(cmd){"ps","google"->tv.switch(cmd,false);"power"->tv.power();"KEY_VOLUP","KEY_VOLDOWN"->tv.send(cmd,false);else->false}}==true;withContext(Dispatchers.Main){if(!ok)Toast.makeText(c,"Open S Remote to check connection",Toast.LENGTH_SHORT).show() else if(cmd in listOf("ps","google")&&tv.sourceMacro(tv.input(cmd)).isBlank())Toast.makeText(c,"Select the input on your TV",Toast.LENGTH_SHORT).show();QuickControls.show(c)}}finally{pending.finish()}}
 }
}
class RemoteWidget:AppWidgetProvider(){
 override fun onUpdate(c:Context,mgr:AppWidgetManager,ids:IntArray){ids.forEach{mgr.updateAppWidget(it,QuickControls.views(c))}}
}
class RemoteTile:TileService(){
 override fun onStartListening(){qsTile?.apply{label="S Remote";state=android.service.quicksettings.Tile.STATE_ACTIVE;updateTile()}}
 @Suppress("DEPRECATION") override fun onClick(){if(Build.VERSION.SDK_INT>=34)startActivityAndCollapse(QuickControls.open(this))else startActivityAndCollapse(Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))}
}
