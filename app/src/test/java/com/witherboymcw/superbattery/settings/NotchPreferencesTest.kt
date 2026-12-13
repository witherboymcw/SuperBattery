package com.witherboymcw.superbattery.settings

import android.content.Context
import android.content.SharedPreferences
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

class NotchPreferencesTest {
    @Test
    fun previewCommitsAllFiveValuesInOneEdit() {
        val context = mock<Context>()
        val prefs = mock<SharedPreferences>()
        val editor = mock<SharedPreferences.Editor>()
        whenever(context.getSharedPreferences(AppPreferences.PREFS_NAME, Context.MODE_PRIVATE)).thenReturn(prefs)
        whenever(prefs.edit()).thenReturn(editor)

        AppPreferences.setNotchGeometry(context, centered = false, x = 200f, y = 40f, radius = 12f, pillWidth = 24f)

        verify(prefs).edit()
        verify(editor).putBoolean(AppPreferences.KEY_NOTCH_IS_CENTER, false)
        verify(editor).putFloat(AppPreferences.KEY_NOTCH_X, 200f)
        verify(editor).putFloat(AppPreferences.KEY_NOTCH_Y, 40f)
        verify(editor).putFloat(AppPreferences.KEY_NOTCH_RADIUS, 12f)
        verify(editor).putFloat(AppPreferences.KEY_NOTCH_PILL_WIDTH, 24f)
        verify(editor).apply()
    }
}
