package com.sremote.tv
import org.json.JSONObject
object Protocol {
 fun key(code: String) = JSONObject().put("method", "ms.remote.control").put("params", JSONObject().put("Cmd","Click").put("DataOfCmd",code).put("Option","false").put("TypeOfRemote","SendRemoteKey")).toString()
 fun hdmi(port: Int): String { require(port in 1..2); return "KEY_HDMI"+port }
 fun localIp(ip: String): Boolean {
  val a=ip.split('.').map { it.toIntOrNull() ?: return false }
  return a.size==4 && a.all { it in 0..255 } && (a[0]==10 || (a[0]==172 && a[1] in 16..31) || (a[0]==192 && a[1]==168))
 }
 fun magic(mac: String): ByteArray {
  val h=mac.replace(":","").replace("-",""); require(h.matches(Regex("[0-9a-fA-F]{12}")))
  val b=h.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
  return ByteArray(102) { if(it<6) 0xff.toByte() else b[(it-6)%6] }
 }
}
