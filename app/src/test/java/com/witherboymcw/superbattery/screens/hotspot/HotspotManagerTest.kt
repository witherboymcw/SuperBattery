package com.witherboymcw.superbattery.screens.hotspot

import android.content.Context
import android.content.SharedPreferences
import com.witherboymcw.superbattery.monitors.HotspotRootMonitor
import com.witherboymcw.superbattery.screens.hotspot.HotspotNotificationListener.Companion.HotspotState
import com.witherboymcw.superbattery.settings.AppPreferences
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.mockito.ArgumentMatchers.nullable
import org.mockito.Mockito.*

class HotspotManagerTest {

    private lateinit var context: Context
    private lateinit var prefs: SharedPreferences
    private lateinit var editor: SharedPreferences.Editor

    @Before
    fun setup() {
        context = mock(Context::class.java)
        val appContext = mock(Context::class.java)
        prefs = mock(SharedPreferences::class.java)
        editor = mock(SharedPreferences.Editor::class.java)
        
        `when`(context.applicationContext).thenReturn(appContext)
        `when`(appContext.applicationContext).thenReturn(appContext)
        
        // Mock AppPreferences
        `when`(appContext.getSharedPreferences(AppPreferences.PREFS_NAME, Context.MODE_PRIVATE)).thenReturn(prefs)
        
        // Mock HotspotManager prefs
        `when`(appContext.getSharedPreferences("hotspot_manager_prefs", Context.MODE_PRIVATE)).thenReturn(prefs)
        
        `when`(prefs.edit()).thenReturn(editor)
        `when`(editor.putString(anyString(), any())).thenReturn(editor)
        `when`(editor.putBoolean(anyString(), anyBoolean())).thenReturn(editor)
        `when`(editor.apply()).then {}
        `when`(prefs.getString(anyString(), nullable(String::class.java))).thenReturn(null)
        `when`(prefs.getBoolean(AppPreferences.KEY_ROOT_HOTSPOT_MONITOR, false)).thenReturn(true)
        
        // Clear static state for isolation
        val field = HotspotManager::class.java.getDeclaredField("clientMap")
        field.isAccessible = true
        (field[HotspotManager] as MutableMap<*, *>).clear()
    }

    @Test
    fun shutdownClearsClientAndWidgetStateWithoutLosingHistory() {
        val mac = "aa:bb:cc:11:22:33"
        val clients = mapOf(mac to ("192.168.43.10" to "Phone"))
        assertEquals(HotspotState.OnConnected(1), HotspotRootMonitor.syncStatus(context, clients))
        assertTrue(HotspotManager.clientsState.value.single().isCurrentlyOnline)
        assertEquals(HotspotState.OFF, HotspotRootMonitor.syncStatus(context, null))
        assertEquals(0, HotspotManager.getActiveClientCount())
        val saved = HotspotManager.clientsState.value.single()
        assertFalse(saved.isCurrentlyOnline)
        assertEquals("Phone", saved.deviceName)
        assertEquals(HotspotState.OnEmpty, HotspotRootMonitor.syncStatus(context, emptyMap()))
    }

    @Test
    fun previousSessionCannotRestoreOnlineFlag() {
        val client = HotspotClient("aa:bb:cc:11:22:33", "Phone", "Alias", "192.168.43.10", isCurrentlyOnline = true)
        val legacy = mock(JSONObject::class.java)
        `when`(legacy.optString("mac")).thenReturn(client.mac)
        `when`(legacy.optString("deviceName", "Unknown Device")).thenReturn(client.deviceName)
        `when`(legacy.optString("customAlias")).thenReturn(client.customAlias)
        `when`(legacy.optString("ipAddress", "\u2014")).thenReturn(client.ipAddress)
        `when`(legacy.optBoolean("isCurrentlyOnline", false)).thenReturn(true)
        assertEquals(client.copy(isCurrentlyOnline = false), HotspotClient.fromJson(legacy))
    }

    @Test
    fun testStateMergingPreservesAliasAndDenied() {
        try {
            val mac = "AA:BB:CC:11:22:33"
            HotspotManager.onClientConnected(context, mac, "192.168.43.100", "My Device")
            
            var clients = HotspotManager.clientsState.value
            assertEquals(1, clients.size)
            assertEquals("My Device", clients[0].deviceName)
            
            HotspotManager.updateClientAlias(context, mac, "Custom Alias")
            
            clients = HotspotManager.clientsState.value
            assertEquals("Custom Alias", clients[0].customAlias)
            
            // Re-connect
            HotspotManager.onClientConnected(context, mac, "192.168.43.101", "New Hostname")
            clients = HotspotManager.clientsState.value
            
            assertEquals(1, clients.size)
            assertEquals("192.168.43.101", clients[0].ipAddress)
            assertEquals("Custom Alias", clients[0].customAlias)
        } catch(e: Exception) {
            e.printStackTrace()
            throw e
        }
    }
}
