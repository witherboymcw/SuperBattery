package com.witherboymcw.superbattery.cards

import org.junit.Assert.assertEquals
import org.junit.Test

class SimpleStringCardTest {
    @Test
    fun secretFieldsAlwaysDisplayExactlySixAsterisksWhenFilled() {
        val field = StringField(1, "Secret", "initial-value", isSecret = true)

        assertEquals("******", field.displayValue(field.initialValue))
        assertEquals("******", field.displayValue("a"))
        assertEquals("******", field.displayValue("a much longer replacement value"))
        assertEquals("******", field.displayValue(" "))
        assertEquals("", field.displayValue(""))
    }

    @Test
    fun nonSecretFieldsDisplayUnmodifiedValues() {
        val field = StringField(2, "User ID", "123456789")

        assertEquals("123456789", field.displayValue(field.initialValue))
        assertEquals("new-value", field.displayValue("new-value"))
        assertEquals("", field.displayValue(""))
    }
}
