package com.witherboymcw.superbattery.settings

import android.content.Context
import android.content.SharedPreferences
import org.junit.Assert.*
import org.junit.Test
import org.mockito.ArgumentMatchers.anyBoolean
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.*

class BatteryTypePreferencesTest {
    /** In-memory preferences let us exercise the real AppPreferences setters and getters. */
    private class Fixture {
        val context: Context = mock(Context::class.java)
        val values = mutableMapOf<String, Any>()
        private val prefs = mock(SharedPreferences::class.java)
        private val editor = mock(SharedPreferences.Editor::class.java)
        private val pending = mutableMapOf<String, Any>()

        init {
            `when`(context.getSharedPreferences(AppPreferences.PREFS_NAME, Context.MODE_PRIVATE)).thenReturn(prefs)
            `when`(prefs.getString(anyString(), anyString())).thenAnswer {
                values[it.getArgument<String>(0)] ?: it.getArgument<String>(1)
            }
            `when`(prefs.getBoolean(anyString(), anyBoolean())).thenAnswer {
                values[it.getArgument<String>(0)] ?: it.getArgument<Boolean>(1)
            }
            `when`(prefs.edit()).thenReturn(editor)
            `when`(editor.putString(anyString(), anyString())).thenAnswer {
                pending[it.getArgument<String>(0)] = it.getArgument<String>(1)
                editor
            }
            `when`(editor.putBoolean(anyString(), anyBoolean())).thenAnswer {
                pending[it.getArgument<String>(0)] = it.getArgument<Boolean>(1)
                editor
            }
            doAnswer {
                values.putAll(pending)
                pending.clear()
                null
            }.`when`(editor).apply()
        }

        fun select(type: String) = AppPreferences.setBatteryType(context, type)
        fun enable(enabled: Boolean = true) =
            AppPreferences.setDiscordNotifyOvervoltagedBatteryEnabled(context, enabled)
        fun enabled() = AppPreferences.isDiscordNotifyOvervoltagedBatteryEnabled(context)
    }

    @Test
    fun knownBatteryTypesCanEnableWarnings() {
        val fixture = Fixture()
        for (type in listOf(AppPreferences.BATTERY_TYPE_32V, AppPreferences.BATTERY_TYPE_37V, AppPreferences.BATTERY_TYPE_385V)) {
            fixture.select(type)
            fixture.enable()
            assertTrue(fixture.enabled())
            assertEquals(type, AppPreferences.getBatteryType(fixture.context))
            fixture.enable(enabled = false)
            assertFalse(fixture.enabled())
        }
    }

    @Test
    fun unknownTypeRejectsEnableAndChangingToKnownDoesNotEnableAutomatically() {
        val fixture = Fixture()
        assertEquals(AppPreferences.DEFAULT_BATTERY_TYPE, AppPreferences.getBatteryType(fixture.context))
        fixture.enable()
        assertFalse(fixture.enabled())
        fixture.select(AppPreferences.BATTERY_TYPE_37V)
        assertFalse(fixture.enabled())
        fixture.enable()
        assertTrue(fixture.enabled())
    }

    @Test
    fun selectingOtherDisablesPreviouslyEnabledWarning() {
        val fixture = Fixture()
        fixture.select(AppPreferences.BATTERY_TYPE_385V)
        fixture.enable()
        fixture.select(AppPreferences.DEFAULT_BATTERY_TYPE)
        assertFalse(fixture.enabled())
        assertEquals(false, fixture.values[AppPreferences.KEY_DISCORD_NOTIFY_OVERVOLTAGED_BATTERY])
        fixture.select(AppPreferences.BATTERY_TYPE_32V)
        assertFalse(fixture.enabled())
    }

    @Test
    fun inconsistentLegacySettingCannotBecomeEnabledByChoosingKnownType() {
        val fixture = Fixture()
        fixture.values[AppPreferences.KEY_DISCORD_NOTIFY_OVERVOLTAGED_BATTERY] = true
        assertFalse(fixture.enabled())
        fixture.select(AppPreferences.BATTERY_TYPE_37V)
        assertFalse(fixture.enabled())
    }

    @Test
    fun switchingBetweenKnownTypesRetainsEnabledWarning() {
        val fixture = Fixture()
        fixture.select(AppPreferences.BATTERY_TYPE_37V)
        fixture.enable()
        fixture.select(AppPreferences.BATTERY_TYPE_385V)
        assertTrue(fixture.enabled())
    }

    @Test
    fun unsupportedStoredTypeIsTreatedAsUnknown() {
        val fixture = Fixture()
        fixture.values[AppPreferences.KEY_BATTERY_TYPE] = "invalid"
        fixture.enable()
        assertEquals(AppPreferences.DEFAULT_BATTERY_TYPE, AppPreferences.getBatteryType(fixture.context))
        assertFalse(fixture.enabled())
    }
}
