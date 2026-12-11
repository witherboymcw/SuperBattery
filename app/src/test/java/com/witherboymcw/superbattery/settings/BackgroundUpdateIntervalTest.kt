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
}
