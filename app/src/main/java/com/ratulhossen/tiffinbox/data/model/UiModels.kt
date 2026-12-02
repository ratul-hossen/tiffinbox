package com.ratulhossen.tiffinbox.data.model

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.ratulhossen.tiffinbox.R

data class ChefUi(
    val id: String,
    val kitchenName: String,
    val ownerName: String,
    val emoji: String,
    val specialty: List<String>,
    val bio: String,
    val distanceKm: Double,
    val overallRating: Double,
    val taste: Double,
    val hygiene: Double,
    val packaging: Double,
    val onTime: Double,
    val totalOrders: Int,
    val isVerified: Boolean,
    val isAvailableToday: Boolean,
    val bkashNumber: String = "",
    val nagadNumber: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    /** "self" = the chef delivers their own orders; "tiffinbox" = TiffinBox's own delivery system handles it. */
    /** Effective mode: "tiffinbox" only while the delivery agreement ([deliveryUntil]) is still running. */
    val deliveryMode: String = "self",
    /** End of the TiffinBox Delivery agreement (epoch ms), set by admin-web on approval; 0 = none. */
    val deliveryUntil: Long = 0L,
    /** Compressed kitchen photo, base64 (see ImageCompressor.kt); blank falls back to [emoji]. */
    val photoBase64: String = "",
    /** Each entry: {url, caption, postedAt} - an external link (YouTube/Facebook/Drive), not an uploaded file. */
    val videos: List<ChefVideoUi> = emptyList(),
    /** e.g. "Home Kitchen" / "Cloud Kitchen" / "Restaurant"; blank for chefs who signed up before this field existed. */
    val kitchenType: String = "",
    val yearsOfExperience: Int = 0,
    /** True only for chefs created by admin-web's "Seed demo chefs" button; shown as a "Demo" badge so customers aren't misled. */
    val isDemo: Boolean = false,
    /** "pending" / "approved" / "rejected", set by admin-web's Chef Approvals page; blank on older docs. */
    val approvalStatus: String = "",
    /** The chef's own longer "our story" text for the profile page. */
    val story: String = "",
    /** Set by the admin after checking the chef's NID / kitchen photo (admin-only fields). */
    val nidVerified: Boolean = false,
    val kitchenVerified: Boolean = false,
    /**
     * The chef's own delivery rates, used only while [deliveryMode] is
     * "self". -1 means "not set" - the app's own rates apply instead, so a
     * chef who never touches this charges exactly what TiffinBox would.
     */
    val selfDeliveryBaseFee: Int = -1,
    val selfDeliveryPerKmFee: Int = -1,
    val selfDeliveryIncludedKm: Double = -1.0,
    /**
     * Ceiling the admin fixed on this kitchen's own delivery fee (admin-only
     * field, see chefLockedFields in firestore.rules). 0 = fall back to the
     * global cap in App Settings.
     */
    val maxDeliveryFee: Int = 0,
    /**
     * Chef-set meal plan template fields. Customers see these on the Subscribe
     * screen when choosing a plan from that kitchen.
     * [mealPlanDescription] — chef's own "what you get" blurb (e.g. "Fresh
     *   home-cooked lunch + dinner, delivered daily at 12:30 and 8:00").
     * [mealPlanPricePerMealMin]/[mealPlanPricePerMealMax] — the per-meal price
     *   range the chef offers. Customer picks any value in [min, max] (they
     *   can choose a higher tier for premium portions). 0 = not set, fall back
     *   to the menu's average meal price.
     */
    val mealPlanEnabled: Boolean = true,
    val mealPlanDescription: String = "",
    val mealPlanPricePerMealMin: Int = 0,
    val mealPlanPricePerMealMax: Int = 0,
    val mealPlanPackages: List<String> = listOf("WEEKLY", "DAYS_10", "DAYS_15", "MONTHLY"),
    val mealPlanMealTypes: List<String> = listOf(MealType.BREAKFAST, MealType.LUNCH, MealType.DINNER),
    val mealPlanBaseBreakfastPrice: Int = 0,
    val mealPlanBaseLunchPrice: Int = 0,
    val mealPlanBaseDinnerPrice: Int = 0,
    val mealPlanDayPrices: Map<String, Map<String, Int>> = emptyMap()
) {
    /** Both checks done: shows the "Verified" badge. */
    val isFullyVerified: Boolean get() = nidVerified && kitchenVerified

    /** True once the chef has set any of their own delivery rates. */
    val hasOwnDeliveryRates: Boolean
        get() = selfDeliveryBaseFee >= 0 || selfDeliveryPerKmFee >= 0 || selfDeliveryIncludedKm >= 0
}

data class ChefVideoUi(
    val url: String,
    val caption: String,
    val postedAt: Long
)

data class NotificationUi(
    val id: String,
    val title: String,
    val body: String,
    val createdAt: Long
)

data class MealUi(
    val id: String,
    val chefId: String,
    val name: String,
    val emoji: String,
    val description: String,
    val price: Int,
    val category: String,
    val isVeg: Boolean,
    val allergens: List<String>,
    val dietaryTags: List<String>,
    val availableQuantity: Int,
    val portionSize: String,
    /** Compressed food photo, base64 (see ImageCompressor.kt); blank falls back to [emoji]. */
    val photoBase64: String = "",
    /** Chef's on/off switch in Menu Manager; switched-off meals are hidden from customers. */
    val isAvailable: Boolean = true,
    /** "yyyy-MM-dd" the chef marked this as Today's Special (blank = not special). */
    val specialDate: String = ""
) {
    /** True only on the day the chef marked it - it resets by itself the next day. */
    val isTodaySpecial: Boolean get() = specialDate.isNotBlank() && specialDate == todayKey()

    companion object {
        fun todayKey(): String =
            java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
    }
}

data class CartItemUi(
    val meal: MealUi,
    val quantity: Int
)

enum class OrderStage {
    PLACED,
    ACCEPTED,
    COOKING,
    OUT_FOR_DELIVERY,
    DELIVERED,
    CANCELLED
}

/** Maps the plain status string stored on orders/{orderId} to an [OrderStage], or null if unrecognized. */
fun String.toOrderStage(): OrderStage? = when (this) {
    "Placed" -> OrderStage.PLACED
    "Accepted" -> OrderStage.ACCEPTED
    "Cooking" -> OrderStage.COOKING
    "OutForDelivery" -> OrderStage.OUT_FOR_DELIVERY
    "Delivered" -> OrderStage.DELIVERED
    "Cancelled" -> OrderStage.CANCELLED
    else -> null
}

@Composable
fun OrderStage.label(): String = when (this) {
    OrderStage.PLACED -> stringResource(R.string.order_stage_placed)
    OrderStage.ACCEPTED -> stringResource(R.string.order_stage_accepted)
    OrderStage.COOKING -> stringResource(R.string.order_stage_cooking)
    OrderStage.OUT_FOR_DELIVERY -> stringResource(R.string.order_stage_out_for_delivery)
    OrderStage.DELIVERED -> stringResource(R.string.order_stage_delivered)
    OrderStage.CANCELLED -> stringResource(R.string.order_stage_cancelled)
}

data class PastOrderUi(
    val id: String,
    val chefName: String,
    val chefEmoji: String,
    val itemsSummary: String,
    val total: Int,
    val status: OrderStage,
    val placedOn: String,
    val chefId: String = "",
    /** "customer" / "auto_expired" / "chef" / "admin" when [status] is CANCELLED; blank otherwise. */
    val cancelReason: String = "",
    val placedAtMillis: Long = 0L,
    /** Estimated minutes from placing to delivery (0 = older order without an estimate). */
    val estimatedDeliveryMinutes: Int = 0,
    /** TiffinBox Points this order earned (only once Delivered). */
    val pointsEarned: Int = 0,
    /** Pre-order slot (epoch millis); 0 = "as soon as possible". */
    val scheduledFor: Long = 0L,
    /** mealId -> quantity, for "Order again". */
    val mealQuantities: Map<String, Int> = emptyMap(),
    /** Placed by the customer's AI agent and prepaid: cancelling needs TiffinBox support (refund). */
    val viaAgent: Boolean = false,
    /** An agent order whose advance payment TiffinBox verified (paymentVerifiedAt > 0). */
    val paid: Boolean = false,
    /** Admin's reason when they rejected the payment (cancelReason "payment_rejected"). */
    val rejectReason: String = "",
    /** "due" / "refunded" / blank (docs/AGENT_PAYMENTS.md). */
    val refundStatus: String = "",
    val refundAmount: Int = 0,
    val refundTrxId: String = ""
) {
    /** Milliseconds left in the customer's cancel window (0 = can't cancel any more). */
    fun cancelMillisLeft(now: Long = System.currentTimeMillis()): Long =
        if (status != OrderStage.PLACED || placedAtMillis <= 0 || viaAgent) 0L
        else (placedAtMillis + CUSTOMER_CANCEL_WINDOW_MS - now).coerceAtLeast(0L)

    /** A customer may cancel only within 5 minutes of placing, and only before the chef accepts. */
    val canCancel: Boolean get() = cancelMillisLeft() > 0

    /** Estimated delivery time as epoch millis, or 0 when unknown. */
    val estimatedDeliveryAt: Long
        get() = when {
            scheduledFor > 0 -> scheduledFor
            estimatedDeliveryMinutes > 0 && placedAtMillis > 0 -> placedAtMillis + estimatedDeliveryMinutes * 60_000L
            else -> 0L
        }
}

/** Customers can cancel an order for this long after placing it. */
const val CUSTOMER_CANCEL_WINDOW_MS = 5L * 60 * 1000

/** [days] is the package's total duration, matching the "Package Type: 7/10/15/30 Days" reference screen. */
enum class SubscriptionPlan(val days: Int) {
    WEEKLY(7),
    DAYS_10(10),
    DAYS_15(15),
    MONTHLY(30),
    /** A chef-made package (`meal_packages`); its length is SubscriptionUi.durationDays. */
    PACKAGE(0)
}

@Composable
fun SubscriptionPlan.label(): String = when (this) {
    SubscriptionPlan.WEEKLY -> stringResource(R.string.subscription_plan_weekly)
    SubscriptionPlan.DAYS_10 -> stringResource(R.string.subscription_plan_days_10)
    SubscriptionPlan.DAYS_15 -> stringResource(R.string.subscription_plan_days_15)
    SubscriptionPlan.MONTHLY -> stringResource(R.string.subscription_plan_monthly)
    SubscriptionPlan.PACKAGE -> stringResource(R.string.subscription_plan_package)
}

/**
 * meal_packages/{id} - a package a chef made: [durationDays] meal days on
 * [daysOfWeek], each with [slots], at [slotPrices] per meal minus
 * [discountPercent]. Prices come from domain/MealPackages.kt.
 */
data class MealPackageUi(
    val id: String = "",
    val chefId: String = "",
    val kitchenName: String = "",
    val name: String = "",
    val description: String = "",
    val durationDays: Int = 7,
    val daysOfWeek: List<String> = emptyList(),
    val slots: List<String> = emptyList(),
    val slotPrices: Map<String, Int> = emptyMap(),
    val discountPercent: Int = 0,
    val basePrice: Int = 0,
    val price: Int = 0,
    val mealsTotal: Int = 0,
    val pricePerMeal: Int = 0,
    val isActive: Boolean = true,
    val sortOrder: Int = 0,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

/** "Breakfast", "Lunch", "Dinner", or "Both" (Lunch+Dinner). */
object MealType {
    const val BREAKFAST = "Breakfast"
    const val LUNCH = "Lunch"
    const val DINNER = "Dinner"
    const val BOTH = "Both"

    /** All options shown in the subscribe screen, in display order. */
    val all = listOf(BREAKFAST, LUNCH, DINNER, BOTH)
}

data class SubscriptionUi(
    val id: String,
    val chefId: String,
    val chefName: String,
    val customerId: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val deliveryAddress: String = "",
    val plan: SubscriptionPlan,
    val mealsPerWeek: Int,
    val mealType: String = MealType.BOTH,
    val pricePerMeal: Int,
    val totalPrice: Int,
    val startedAt: Long,
    val paymentMethod: String = "Cash on Delivery",
    val paymentTransactionId: String = "",
    val isActive: Boolean = true,
    val scheduleSummary: String = "",
    val isApprovedByChef: Boolean = true,
    val isCustomSchedule: Boolean = false,
    val status: String = "Active",
    // Chef-made package subscriptions (blank / empty for older custom plans).
    val packageId: String = "",
    val packageName: String = "",
    val durationDays: Int = 0,
    val slots: List<String> = emptyList(),
    val daysOfWeek: List<String> = emptyList(),
    val discountPercent: Int = 0,
    val basePrice: Int = 0,
    val mealsTotal: Int = 0,
    val startDate: String = "",
    val deliveryDates: List<String> = emptyList(),
    /** End of the last delivery day; after it the plan is Completed. 0 = no end recorded. */
    val endsAt: Long = 0L,
    /** "yyyy-MM-dd|Slot" for every meal the chef marked delivered. */
    val deliveredSlots: List<String> = emptyList(),
    val paymentSenderLast4: String = "",
    val paymentSubmittedAt: Long = 0L,
    val payTo: String = "",
    val paymentConfirmedByChefAt: Long = 0L,
    val cancelReason: String = "",
    val chefCancelNote: String = ""
) {
    val isPackage: Boolean get() = packageId.isNotBlank()
    val deliveredCount: Int get() = deliveredSlots.size
    val totalMealsInPlan: Int get() = if (mealsTotal > 0) mealsTotal else 0
}

/** Subscription statuses. Older docs also use "Pending Chef Approval". */
object SubscriptionStatus {
    const val PAYMENT_SUBMITTED = "Payment Submitted"
    const val PENDING_APPROVAL = "Pending Chef Approval"
    const val ACTIVE = "Active"
    const val COMPLETED = "Completed"
    const val CANCELLED = "Cancelled"
    const val PAYMENT_NOT_RECEIVED = "payment_not_received"
}

data class ChefOrderUi(
    val id: String,
    val customerId: String,
    val itemsSummary: String,
    val totalPrice: Int,
    val status: String,
    val placedAt: Long,
    val paymentMethod: String = "",
    /** A manual mobile-banking proof (bKash or Nagad - same free-tier pattern for both). */
    val paymentTransactionId: String = "",
    val paymentScreenshotBase64: String = "",
    /** Pre-order slot (epoch millis); 0 = "as soon as possible". */
    val scheduledFor: Long = 0L,
    /** mealName -> quantity, for the pre-order demand summary. */
    val itemQuantities: Map<String, Int> = emptyMap(),
    /**
     * Who and where to deliver to - copied onto the order when it's placed so
     * the chef can see it without reading the customer's profile (which the
     * rules don't let them do). Blank on orders placed before these existed.
     */
    val customerName: String = "",
    val customerPhone: String = "",
    val deliveryAddress: String = "",
    /** The delivery point, for the kitchen -> customer distance. 0 = unknown. */
    val deliveryLatitude: Double = 0.0,
    val deliveryLongitude: Double = 0.0,
    /** "agent" for an order the customer's AI agent prepared; blank for app orders. */
    val source: String = "",
    /** When an agent order's advance payment was submitted / accepted as paid (0 = not a paid agent order). */
    val paymentVerifiedAt: Long = 0L,
    /** Last 4 digits of the number the customer paid from (agent orders), for the chef's bKash/Nagad check. */
    val paymentSenderLast4: String = "",
    /** When the customer submitted the payment details (agent orders). */
    val paymentSubmittedAt: Long = 0L
) {
    /** Prepaid to TiffinBox: the chef must not collect money for it. */
    val isPaidAgentOrder: Boolean get() = source == "agent" && paymentVerifiedAt > 0
}

data class EarningsSummary(
    val todayTotal: Int,
    val weekTotal: Int,
    val recentOrderCount: Int,
    val dailyTotals: List<Pair<String, Int>>
)
