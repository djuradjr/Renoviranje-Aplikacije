package com.example.stayfree.domain.onboarding

import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneYearTest {

    @Test
    fun `days a year for every estimate`() {
        val days = PhoneHoursEstimate.entries.map { PhoneYear.daysPerYear(it.hours) }
        assertEquals(listOf(23, 46, 76, 106, 137), days)
    }

    @Test
    fun `every nth day for every estimate`() {
        val nth = PhoneHoursEstimate.entries.map { PhoneYear.everyNthDay(it.hours) }
        assertEquals(listOf(16, 8, 5, 3, 3), nth)
    }

    @Test
    fun `minutes give the same days as hours`() {
        assertEquals(PhoneYear.daysPerYear(4.0 + 52 / 60.0), PhoneYear.daysPerYear(292))
        assertEquals(74, PhoneYear.daysPerYear(292))
    }

    @Test
    fun `bounds`() {
        assertEquals(0, PhoneYear.daysPerYear(0.0))
        assertEquals(365, PhoneYear.daysPerYear(30.0))
        assertEquals(0, PhoneYear.everyNthDay(0.0))
        assertEquals(1, PhoneYear.everyNthDay(24.0))
    }
}
