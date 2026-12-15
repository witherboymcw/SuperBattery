package com.witherboymcw.superbattery.screens.dashboard

import android.os.Bundle
import android.widget.ScrollView
import com.witherboymcw.superbattery.MainActivity
import com.witherboymcw.superbattery.R
import com.witherboymcw.superbattery.screens.settings.SettingsViewController
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever

class DashboardLayoutCoordinatorTest {
    @Test
    fun savesScrollOffsetsOnlyOnceSettingsViewsAreAvailable() {
        val activity = mock<MainActivity>()
        val layout = DashboardLayoutCoordinator(activity, mock(), mock(), mock())
        val state = mock<Bundle>()

        layout.saveInstanceState(state)
        verifyNoInteractions(state)

        val left = mock<ScrollView>()
        val right = mock<ScrollView>()
        whenever(activity.findViewById<ScrollView>(R.id.settings_scroll_left)).thenReturn(left)
        whenever(activity.findViewById<ScrollView>(R.id.settings_scroll_right)).thenReturn(right)
        whenever(left.scrollY).thenReturn(42)
        whenever(right.scrollY).thenReturn(65)

        layout.saveInstanceState(state)
        verify(state).putInt(SettingsViewController.KEY_SETTINGS_SCROLL_Y, 42)
        verify(state).putInt(SettingsViewController.KEY_SETTINGS_SCROLL_RIGHT_Y, 65)
    }
}
