package com.sremote.tv
import org.junit.Test
import org.junit.Assert.*
import org.json.JSONObject
class ProtocolTest {
 @Test fun sourceSequence() { assertEquals(listOf("KEY_LEFT","KEY_RIGHT","KEY_ENTER"),Protocol.sourceSteps("left, right enter")); assertEquals(emptyList<String>(),Protocol.sourceSteps("")); assertNull(Protocol.sourceSteps("POWER ENTER")); assertNull(Protocol.sourceSteps("LEFT")); assertNull(Protocol.sourceSteps("ENTER RIGHT ENTER")) }
 @Test fun volume() { assertEquals("KEY_VOLUP",JSONObject(Protocol.key("KEY_VOLUP")).getJSONObject("params").getString("DataOfCmd")) }
 @Test fun hdmi() { assertEquals("KEY_HDMI1",Protocol.hdmi(1)); assertEquals("KEY_HDMI2",Protocol.hdmi(2)) }
 @Test fun addresses() { assertTrue(Protocol.localIp("192.168.1.100")); assertFalse(Protocol.localIp("8.8.8.8")) }
 @Test fun wake() { assertEquals(102,Protocol.magic("01:02:03:04:05:06").size) }
}
