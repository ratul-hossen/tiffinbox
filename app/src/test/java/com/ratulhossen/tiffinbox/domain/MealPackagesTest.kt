package com.ratulhossen.tiffinbox.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.Locale

class MealPackagesTest {

    private fun dhaka(y: Int, m: Int, d: Int, h: Int = 10): Long =
        Calendar.getInstance(MealPackages.ZONE, Locale.US).apply {
            clear(); set(y, m - 1, d, h, 0, 0)
        }.timeInMillis

    @Test
    fun pricing() {
        val prices = mapOf("Lunch" to 120, "Dinner" to 100)
        val slots = listOf("Lunch", "Dinner")
        assertEquals(30, MealPackages.mealsTotal(15, slots))
        assertEquals(3300, MealPackages.basePrice(15, slots, prices))
        assertEquals(2970, MealPackages.finalPrice(3300, 10))
        assertEquals(99, MealPackages.pricePerMeal(2970, 30))
        // Discount is capped at 50 %.
        assertEquals(1650, MealPackages.finalPrice(3300, 80))
        assertEquals(3300, MealPackages.finalPrice(3300, -5))
    }

    @Test
    fun deliveryDatesSkipFriday() {
        // 2026-12-04 is a Friday.
        val start = dhaka(2026, 12, 3) // Thursday
        val dates = MealPackages.deliveryDates(start, 3, listOf("Sat", "Sun", "Mon", "Tue", "Wed", "Thu"))
        assertEquals(listOf("2026-12-03", "2026-12-05", "2026-12-06"), dates)
    }

    @Test
    fun deliveryDatesUseDhakaDay() {
        // 20:00 UTC on Dec 3 is already Dec 4 02:00 in Dhaka.
        val utc = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"), Locale.US).apply {
            clear(); set(2026, 11, 3, 20, 0, 0)
        }.timeInMillis
        assertEquals(listOf("2026-12-04"), MealPackages.deliveryDates(utc, 1, MealPackages.WEEKDAYS))
    }

    @Test
    fun noWeekdaysNoDates() {
        assertTrue(MealPackages.deliveryDates(dhaka(2026, 12, 3), 5, emptyList()).isEmpty())
    }

    @Test
    fun endOfDay() {
        val end = MealPackages.endOfDayMillis("2026-12-06")
        assertEquals("2026-12-06", MealPackages.todayKey(end))
        assertEquals("2026-12-07", MealPackages.todayKey(end + 1))
    }

    @Test
    fun weekdaySummary() {
        assertEquals("Sat-Thu", MealPackages.weekdaysSummary(listOf("Thu", "Sat", "Sun", "Mon", "Tue", "Wed")))
        assertEquals("Every day", MealPackages.weekdaysSummary(MealPackages.WEEKDAYS))
        assertEquals("Sat, Mon", MealPackages.weekdaysSummary(listOf("Mon", "Sat")))
    }
}
