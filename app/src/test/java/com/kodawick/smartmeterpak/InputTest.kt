package com.kodawick.smartmeterpak

import com.kodawick.smartmeterpak.ui.StartRoute
import com.kodawick.smartmeterpak.ui.asciiDigits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Input cleaning and start-screen rules (24 Nov 2026 audit). */
class InputTest {
    @Test
    fun urduDigitsBecomeAscii() {
        assertEquals("0412345", "۰۴۱۲۳۴۵".asciiDigits())
        assertEquals("12.5", "١٢.٥".asciiDigits("."))
        assertEquals("1234", "12';alert(34)".asciiDigits())
        assertEquals("-3.5", "-3.5x".asciiDigits(".-"))
    }

    @Test
    fun startRoutes() {
        assertTrue(StartRoute.allowed("home"))
        assertTrue(StartRoute.allowed("savedbill/12?pay=true"))
        assertTrue(StartRoute.allowed("bills?meter=-1"))
        assertFalse(StartRoute.allowed("fetch/LESCO/refno/04111112222222?ru=&meter=-1"))
        assertFalse(StartRoute.allowed("savedbill/12?pay=true&x=1"))
        assertFalse(StartRoute.allowed("billnew?meter=1&edit=-1"))
        assertNull(StartRoute.accept("home", "a", "b"))
        assertEquals("meters", StartRoute.accept("meters", "same", "same"))
    }
}
