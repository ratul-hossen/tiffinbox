package com.ratulhossen.tiffinbox.domain

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

/**
 * Pure maths for chef-made meal packages (`meal_packages/{id}`), shared by the
 * chef's package editor, the customer's package picker and the tests.
 *
 * A package is "N meal days": N days on which the kitchen delivers, on the
 * weekdays the chef picked, each day with the same slots (Breakfast / Lunch /
 * Dinner). The chef sets a price per meal for each slot and an optional
 * discount; the price never depends on the start date.
 *
 * The same formulas run in the MCP server (`mcp-server/src/mealPlans.ts`) and
 * are bounded by firestore.rules (`mealPackageOk()`); change them together.
 */
object MealPackages {
    /** Weekday codes stored on packages, in the Bangladeshi week order. */
    val WEEKDAYS = listOf("Sat", "Sun", "Mon", "Tue", "Wed", "Thu", "Fri")

    const val MIN_DAYS = 1
    const val MAX_DAYS = 60
    const val MAX_DISCOUNT_PERCENT = 50
    const val MAX_PACKAGES_PER_KITCHEN = 12

    /** Dhaka time: delivery dates are calendar days in Bangladesh. */
    val ZONE: TimeZone = TimeZone.getTimeZone("Asia/Dhaka")

    fun mealsTotal(days: Int, slots: Collection<String>): Int = days * slots.size

    /** Price of one delivery day: the sum of the chosen slots' per-meal prices. */
    fun dayPrice(slots: Collection<String>, slotPrices: Map<String, Int>): Int =
        slots.sumOf { (slotPrices[it] ?: 0).coerceAtLeast(0) }

    fun basePrice(days: Int, slots: Collection<String>, slotPrices: Map<String, Int>): Int =
        days * dayPrice(slots, slotPrices)

    /** Base price minus the chef's discount, rounded to whole taka. */
    fun finalPrice(base: Int, discountPercent: Int): Int {
        val d = discountPercent.coerceIn(0, MAX_DISCOUNT_PERCENT)
        return (base * (100 - d) / 100.0).roundToInt()
    }

    fun pricePerMeal(finalPrice: Int, mealsTotal: Int): Int =
        if (mealsTotal <= 0) 0 else (finalPrice.toDouble() / mealsTotal).roundToInt()

    /** Calendar day code ("Sat".."Fri") of a [Calendar]. */
    fun weekdayCode(cal: Calendar): String = when (cal.get(Calendar.DAY_OF_WEEK)) {
        Calendar.SATURDAY -> "Sat"
        Calendar.SUNDAY -> "Sun"
        Calendar.MONDAY -> "Mon"
        Calendar.TUESDAY -> "Tue"
        Calendar.WEDNESDAY -> "Wed"
        Calendar.THURSDAY -> "Thu"
        else -> "Fri"
    }

    fun dateKey(cal: Calendar): String = String.format(
        Locale.US, "%04d-%02d-%02d",
        cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH)
    )

    /** Midnight (Dhaka) of the day [millis] falls on. */
    fun dayStart(millis: Long): Calendar = Calendar.getInstance(ZONE, Locale.US).apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }

    fun todayKey(now: Long = System.currentTimeMillis()): String = dateKey(dayStart(now))

    /**
     * The [days] delivery dates ("yyyy-MM-dd") starting at [startMillis]'s day,
     * skipping weekdays not in [weekdays]. Empty when no weekday is chosen.
     */
    fun deliveryDates(startMillis: Long, days: Int, weekdays: Collection<String>): List<String> {
        if (days <= 0 || weekdays.none { it in WEEKDAYS }) return emptyList()
        val cal = dayStart(startMillis)
        val out = ArrayList<String>(days)
        var guard = 0
        while (out.size < days && guard < 400) {
            if (weekdayCode(cal) in weekdays) out += dateKey(cal)
            cal.add(Calendar.DAY_OF_MONTH, 1)
            guard++
        }
        return out
    }

    /** End of the given "yyyy-MM-dd" day (23:59:59.999 Dhaka), or 0 if unparsable. */
    fun endOfDayMillis(dateKey: String): Long {
        val parts = dateKey.split("-").mapNotNull { it.toIntOrNull() }
        if (parts.size != 3) return 0L
        val cal = Calendar.getInstance(ZONE, Locale.US).apply {
            clear()
            set(parts[0], parts[1] - 1, parts[2], 23, 59, 59)
            set(Calendar.MILLISECOND, 999)
        }
        return cal.timeInMillis
    }

    /** Key of one delivered meal in a subscription's `deliveredSlots`: "2026-12-05|Lunch". */
    fun slotKey(date: String, slot: String) = "$date|$slot"

    /** Weekday list as short text in week order, e.g. "Sat-Thu" or "Sat, Mon, Wed". */
    fun weekdaysSummary(weekdays: Collection<String>): String {
        val idx = WEEKDAYS.indices.filter { WEEKDAYS[it] in weekdays }
        if (idx.isEmpty()) return ""
        if (idx.size == 7) return "Every day"
        val contiguous = idx.zipWithNext().all { (a, b) -> b == a + 1 }
        return if (contiguous && idx.size >= 3) "${WEEKDAYS[idx.first()]}-${WEEKDAYS[idx.last()]}"
        else idx.joinToString(", ") { WEEKDAYS[it] }
    }
}
