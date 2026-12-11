package com.witherboymcw.superbattery.ui

import com.witherboymcw.superbattery.cards.OptionCardHeader
import org.junit.Assert.assertEquals
import org.junit.Test

class OptionCardHeaderTest {
    @Test
    fun prependsEmojiIfMissingWithoutDuplicatingExistingPrefix() {
        assertEquals("🔋 Battery Type", OptionCardHeader("🔋", "Battery Type", "Choose nominal voltage").displayTitle)
        assertEquals("🔋 Battery Type", OptionCardHeader("🔋", "🔋 Battery Type", "Choose nominal voltage").displayTitle)
    }

    @Test(expected = IllegalArgumentException::class)
    fun requiresEmoji() {
        OptionCardHeader("", "Battery Type", "Choose nominal voltage")
    }

    @Test(expected = IllegalArgumentException::class)
    fun requiresSubtitle() {
        OptionCardHeader("🔋", "Battery Type", " ")
    }
}
