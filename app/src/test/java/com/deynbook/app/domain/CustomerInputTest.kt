package com.deynbook.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CustomerInputTest {

    @Test
    fun `name is required`() {
        assertEquals(CustomerInputError.NAME_REQUIRED, CustomerInput.validate("   ", "612345678"))
    }

    @Test
    fun `phone is optional`() {
        assertNull(CustomerInput.validate("Test Customer", ""))
    }

    @Test
    fun `phone allows spaces dashes and a country code`() {
        assertNull(CustomerInput.validate("Test Customer", "+252 61-234-5678"))
        assertEquals("+252612345678", CustomerInput.cleanPhone("+252 61-234-5678"))
    }

    @Test
    fun `rejects a phone that is too short or has letters`() {
        listOf("12345", "61abc4567", "1234567890123456").forEach {
            assertEquals(CustomerInputError.PHONE_INVALID, CustomerInput.validate("Test", it))
        }
    }

    @Test
    fun `extra spaces in a name are removed`() {
        assertEquals("Test Customer", CustomerInput.cleanName("  Test   Customer "))
    }
}
