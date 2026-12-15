package com.witherboymcw.superbattery

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.witherboymcw.superbattery.core.LocaleManager
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.Assert.assertEquals

@RunWith(AndroidJUnit4::class)
class ExampleInstrumentedTest {
    @Test
    fun useAppContext() {
        // Context of the app under test.
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("com.witherboymcw.superbattery", appContext.packageName)
    }

    @Test
    fun localizedContextUsesAppLocale() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val localized = LocaleManager.getLocalizedContext(context)
        assertEquals(LocaleManager.getAppLocale(context), localized.resources.configuration.locales[0])
    }
}