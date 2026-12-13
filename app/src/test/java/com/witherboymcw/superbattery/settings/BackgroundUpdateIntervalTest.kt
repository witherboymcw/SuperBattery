package com.witherboymcw.superbattery.settings

import android.content.Context
import android.content.SharedPreferences
import org.junit.Assert.*
import org.junit.Test
import org.mockito.Mockito.*

class BackgroundUpdateIntervalTest {
    @Test
    fun formatsSecondsAsHoursMinutesAndSeconds() {
        assertEquals("0:00:00", BackgroundUpdateInterval.format(0))
        assertEquals("0:00:01", BackgroundUpdateInterval.format(1))
        assertEquals("0:01:00", BackgroundUpdateInterval.format(60))
        assertEquals("0:05:07", BackgroundUpdateInterval.format(307))
        assertEquals("0:59:59", BackgroundUpdateInterval.format(3599))
        assertEquals("1:00:00", BackgroundUpdateInterval.format(3600))
    }

    @Test
    fun intervalDefaultsToDisabledAndPersistsWithinBounds() {
        val context = mock(Context::class.java)
        val preferences = mock(SharedPreferences::class.java)
        val editor = mock(SharedPreferences.Editor::class.java)
        val key = AppPreferences.KEY_BACKGROUND_UPDATE_INTERVAL_SECONDS
        var stored = 0

        `when`(context.getSharedPreferences(AppPreferences.PREFS_NAME, Context.MODE_PRIVATE)).thenReturn(preferences)
        `when`(preferences.getBoolean(eq(AppPreferences.KEY_USE_SUPER_BATTERY_COUNTER), anyBoolean())).thenReturn(true)
        `when`(preferences.getInt(key, 0)).thenAnswer { stored }
        `when`(preferences.edit()).thenReturn(editor)
        `when`(editor.putInt(eq(key), anyInt())).thenAnswer {
            stored = it.getArgument(1)
            editor
        }

        assertEquals(0, AppPreferences.getBackgroundUpdateIntervalSeconds(context))
        AppPreferences.setBackgroundUpdateIntervalSeconds(context, 61)
        assertEquals(61, AppPreferences.getBackgroundUpdateIntervalSeconds(context))
        AppPreferences.setBackgroundUpdateIntervalSeconds(context, 4000)
        assertEquals(3600, AppPreferences.getBackgroundUpdateIntervalSeconds(context))
        AppPreferences.setBackgroundUpdateIntervalSeconds(context, -1)
        assertEquals(0, AppPreferences.getBackgroundUpdateIntervalSeconds(context))
    }

    @Test
    fun intervalIsZeroAndResetsWhenSuperBatteryCounterIsOff() {
        val context = mock(Context::class.java)
        val preferences = mock(SharedPreferences::class.java)
        val editor = mock(SharedPreferences.Editor::class.java)

        `when`(context.getSharedPreferences(AppPreferences.PREFS_NAME, Context.MODE_PRIVATE)).thenReturn(preferences)
        `when`(preferences.getBoolean(eq(AppPreferences.KEY_USE_SUPER_BATTERY_COUNTER), anyBoolean())).thenReturn(false)
        `when`(preferences.getInt(eq(AppPreferences.KEY_BACKGROUND_UPDATE_INTERVAL_SECONDS), anyInt())).thenReturn(300)
        `when`(preferences.edit()).thenReturn(editor)
        `when`(editor.putBoolean(anyString(), anyBoolean())).thenReturn(editor)
        `when`(editor.putInt(anyString(), anyInt())).thenReturn(editor)

        assertEquals(0, AppPreferences.getBackgroundUpdateIntervalSeconds(context))

        AppPreferences.setUseSuperBatteryCounter(context, useSuper = false)
        verify(editor).putBoolean(AppPreferences.KEY_USE_SUPER_BATTERY_COUNTER, false)
        verify(editor).putInt(AppPreferences.KEY_BACKGROUND_UPDATE_INTERVAL_SECONDS, 0)
        verify(editor, times(1)).apply()
    }
}
