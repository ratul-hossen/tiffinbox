package com.ratulhossen.tiffinbox.data.firebase

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.ratulhossen.tiffinbox.data.model.MealPackageUi
import com.ratulhossen.tiffinbox.data.model.MealType
import com.ratulhossen.tiffinbox.data.model.SubscriptionStatus
import com.ratulhossen.tiffinbox.domain.MealPackages
import com.ratulhossen.tiffinbox.data.model.SubscriptionPlan
import com.ratulhossen.tiffinbox.data.model.SubscriptionUi
import android.util.Log
import kotlin.math.roundToInt
import kotlinx.coroutines.tasks.await

object FirestoreSubscriptionRepository {

    private val db: FirebaseFirestore
        get() = FirebaseFirestore.getInstance()

    suspend fun subscribe(
        chefId: String,
        chefName: String,
        plan: SubscriptionPlan,
        mealsPerWeek: Int,
        mealType: String,
        pricePerMeal: Int,
        deliveryAddress: String = "",
        customerPhone: String = "",
        paymentMethod: String = "Cash on Delivery",
        paymentTransactionId: String = "",
        scheduleSummary: String = "",
        isCustomSchedule: Boolean = false,
        customTotalPrice: Int? = null
    ): String? {
        return try {
            val customerId = FirebaseAuthRepository.currentUser?.uid ?: return null
            val profile = FirestoreUserRepository.getProfile(customerId)
            val finalAddress = deliveryAddress.ifBlank { profile?.address.orEmpty() }
            val finalPhone = customerPhone.ifBlank { profile?.phoneNumber.orEmpty() }
            val customerName = profile?.name.orEmpty()

            val totalMeals = (mealsPerWeek * plan.days / 7.0).roundToInt()
            val totalPrice = customTotalPrice ?: (pricePerMeal * totalMeals)
            val isApproved = !isCustomSchedule
            val isActive = !isCustomSchedule
            val status = if (isCustomSchedule) "Pending Chef Approval" else "Active"

            val data = hashMapOf(
                "customerId" to customerId,
                "customerName" to customerName,
                "customerPhone" to finalPhone,
                "deliveryAddress" to finalAddress,
                "chefId" to chefId,
                "chefName" to chefName,
                "plan" to plan.name,
                "mealsPerWeek" to mealsPerWeek,
                "mealType" to mealType,
                "pricePerMeal" to pricePerMeal,
                "totalPrice" to totalPrice,
                "paymentMethod" to paymentMethod,
                "paymentTransactionId" to paymentTransactionId,
                "scheduleSummary" to scheduleSummary,
                "startedAt" to System.currentTimeMillis(),
                "isActive" to isActive,
                "isApprovedByChef" to isApproved,
                "isCustomSchedule" to isCustomSchedule,
                "status" to status
            )
            val subRef = db.collection("subscriptions").add(data).await()

            // Place order so it's tracked in orders collection.
            val deliveryPoint = FirestoreUserRepository.getLocation(customerId)
            val chef = FirestoreCatalogRepository.getChef(chefId)
            val initialOrderStatus = "Placed"
            val initialPaymentStatus = if (paymentTransactionId.isNotBlank()) "Paid" else "Pending"
            val orderData = hashMapOf(
                "customerId" to customerId,
                "chefId" to chefId,
                "items" to listOf(
                    mapOf(
                        "mealId" to "sub_${subRef.id}",
                        "mealName" to "${plan.name.lowercase().replaceFirstChar { it.uppercase() }} Meal Plan ($mealType · $mealsPerWeek meals/wk${if (scheduleSummary.isNotBlank()) " · $scheduleSummary" else ""})",
                        "quantity" to 1,
                        "unitPrice" to totalPrice
                    )
                ),
                "subtotal" to totalPrice,
                "deliveryFee" to 0,
                "platformFee" to 0,
                "couponCode" to "",
                "discount" to 0,
                "pointsRedeemed" to 0,
                "rankDiscount" to 0,
                "estimatedDeliveryMinutes" to 45,
                "totalPrice" to totalPrice,
                "deliveryAddress" to finalAddress,
                "customerName" to customerName,
                "customerPhone" to finalPhone,
                "deliveryLatitude" to (deliveryPoint?.latitude ?: 0.0),
                "deliveryLongitude" to (deliveryPoint?.longitude ?: 0.0),
                "paymentMethod" to paymentMethod,
                "paymentTransactionId" to paymentTransactionId,
                "paymentStatus" to initialPaymentStatus,
                "paymentScreenshotBase64" to "",
                "deliveryHandledBy" to (chef?.deliveryMode ?: "self"),
                "deliveryPartnerId" to "",
                "status" to initialOrderStatus,
                "placedAt" to System.currentTimeMillis(),
                "mealIds" to listOf("sub_${subRef.id}"),
                "mealQuantities" to mapOf("sub_${subRef.id}" to 1L),
                "platesReserved" to false,
                "platesRestored" to false,
                "isPreOrder" to false,
                "scheduledFor" to 0L,
                "isSubscription" to true,
                "subscriptionId" to subRef.id
            )
            db.collection("orders").add(orderData).await()

            FirestoreChatRepository.sendSubscriptionRequestedMessage(
                customerId = customerId,
                chefId = chefId,
                chefName = chefName,
                planName = plan.name,
                mealsPerWeek = mealsPerWeek,
                mealType = mealType,
                totalPrice = totalPrice,
                scheduleSummary = scheduleSummary,
                isCustomSchedule = isCustomSchedule
            )

            subRef.id
        } catch (e: Exception) {
            Log.e("SubscriptionRepo", "Failed to subscribe", e)
            null
        }
    }

    suspend fun approveAndActivateSubscription(
        subscriptionId: String,
        transactionId: String = "",
        paymentMethod: String = "bKash"
    ): Boolean {
        return try {
            val subUpdates = hashMapOf<String, Any>(
                "isActive" to true,
                "isApprovedByChef" to true,
                "status" to "Active"
            )
            if (transactionId.isNotBlank()) {
                subUpdates["paymentTransactionId"] = transactionId
            }
            if (paymentMethod.isNotBlank()) {
                subUpdates["paymentMethod"] = paymentMethod
            }
            // Custom plans end too: the plan's length counted from today (Dhaka).
            val subRef = db.collection("subscriptions").document(subscriptionId)
            val planDays = subRef.get().await().getString("plan")
                ?.let { name -> SubscriptionPlan.entries.find { it.name == name }?.days } ?: 0
            if (planDays > 0) {
                val dates = MealPackages.deliveryDates(System.currentTimeMillis(), planDays, MealPackages.WEEKDAYS)
                subUpdates["startDate"] = dates.first()
                subUpdates["endsAt"] = MealPackages.endOfDayMillis(dates.last())
            }
            subRef.update(subUpdates).await()

            // Find linked order and update status to "Accepted" & "Paid" so it counts in revenue
            val orderSnap = db.collection("orders")
                .whereEqualTo("subscriptionId", subscriptionId)
                .get()
                .await()
            for (doc in orderSnap.documents) {
                val orderUpdates = hashMapOf<String, Any>(
                    "status" to "Accepted",
                    "paymentStatus" to "Paid"
                )
                if (transactionId.isNotBlank()) {
                    orderUpdates["paymentTransactionId"] = transactionId
                }
                if (paymentMethod.isNotBlank()) {
                    orderUpdates["paymentMethod"] = paymentMethod
                }
                doc.reference.update(orderUpdates).await()
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Subscribes the signed-in customer to a chef-made package. The customer
     * has already sent [MealPackageUi.price] by bKash/Nagad to the kitchen's
     * own number ([payTo]); the plan waits in "Payment Submitted" until the
     * chef finds the money in their own app and accepts it (same idea as agent
     * orders, docs/MEAL_PACKAGES.md). Returns the subscription id.
     */
    suspend fun subscribeToPackage(
        pkg: MealPackageUi,
        chefName: String,
        startMillis: Long,
        deliveryAddress: String,
        customerPhone: String,
        paymentMethod: String,
        payTo: String,
        transactionId: String,
        senderLast4: String
    ): String? {
        return try {
            val customerId = FirebaseAuthRepository.currentUser?.uid ?: return null
            val profile = FirestoreUserRepository.getProfile(customerId)
            val dates = MealPackages.deliveryDates(startMillis, pkg.durationDays, pkg.daysOfWeek)
            if (dates.isEmpty()) return null
            val now = System.currentTimeMillis()
            val slotsText = pkg.slots.joinToString("+")
            val trx = transactionId.trim().uppercase()
            val kitchen = chefName.ifBlank { pkg.kitchenName }
            val data = hashMapOf<String, Any>(
                "customerId" to customerId,
                "customerName" to profile?.name.orEmpty(),
                "customerPhone" to customerPhone.ifBlank { profile?.phoneNumber.orEmpty() },
                "deliveryAddress" to deliveryAddress.ifBlank { profile?.address.orEmpty() },
                "chefId" to pkg.chefId,
                "chefName" to kitchen,
                "plan" to SubscriptionPlan.PACKAGE.name,
                "packageId" to pkg.id,
                "packageName" to pkg.name,
                "durationDays" to pkg.durationDays,
                "slots" to pkg.slots,
                "daysOfWeek" to pkg.daysOfWeek,
                "mealsPerWeek" to pkg.slots.size * pkg.daysOfWeek.size,
                "mealType" to slotsText,
                "mealsTotal" to pkg.mealsTotal,
                "basePrice" to pkg.basePrice,
                "discountPercent" to pkg.discountPercent,
                "pricePerMeal" to pkg.pricePerMeal,
                "totalPrice" to pkg.price,
                "scheduleSummary" to "${MealPackages.weekdaysSummary(pkg.daysOfWeek)}: $slotsText",
                "startDate" to dates.first(),
                "deliveryDates" to dates,
                "endsAt" to MealPackages.endOfDayMillis(dates.last()),
                "deliveredSlots" to emptyList<String>(),
                "paymentMethod" to paymentMethod,
                "paymentTransactionId" to trx,
                "paymentSenderLast4" to senderLast4.trim(),
                "paymentSubmittedAt" to now,
                "payTo" to payTo,
                "startedAt" to now,
                "isActive" to false,
                "isApprovedByChef" to false,
                "isCustomSchedule" to false,
                "status" to SubscriptionStatus.PAYMENT_SUBMITTED
            )
            val ref = db.collection("subscriptions").add(data).await()
            val methodName = if (paymentMethod == "NAGAD") "Nagad" else "bKash"
            val who = profile?.name.orEmpty().ifBlank { "একজন কাস্টমার" }
            FirestoreNotificationRepository.addNotification(
                pkg.chefId,
                "নতুন মিল প্যাকেজ - পেমেন্ট মিলিয়ে নিন",
                "$who “${pkg.name}” নিয়েছেন (৳${pkg.price})। $methodName TrxID $trx, " +
                    "নম্বরের শেষ ৪ ডিজিট ${senderLast4.trim()}। আপনার $methodName অ্যাপে মিলিয়ে Accept করুন।"
            )
            FirestoreChatRepository.sendMessage(
                chatId = FirestoreChatRepository.chatId(customerId, pkg.chefId),
                customerId = customerId,
                chefId = pkg.chefId,
                chefName = kitchen,
                senderId = customerId,
                text = "📦 মিল প্যাকেজ নিয়েছি: ${pkg.name}\n" +
                    "${pkg.durationDays} দিন · $slotsText · ${MealPackages.weekdaysSummary(pkg.daysOfWeek)}\n" +
                    "শুরু ${dates.first()}, শেষ ${dates.last()}\n" +
                    "৳${pkg.price} পাঠিয়েছি ($methodName, TrxID $trx)"
            )
            ref.id
        } catch (e: Exception) {
            Log.e("SubscriptionRepo", "subscribeToPackage failed", e)
            null
        }
    }

    /** Chef found the package payment in their own bKash/Nagad: the plan starts. */
    suspend fun acceptPackagePayment(sub: SubscriptionUi): Boolean = try {
        db.collection("subscriptions").document(sub.id).update(
            mapOf(
                "status" to SubscriptionStatus.ACTIVE,
                "isActive" to true,
                "isApprovedByChef" to true,
                "paymentConfirmedByChefAt" to System.currentTimeMillis()
            )
        ).await()
        FirestoreNotificationRepository.addNotification(
            sub.customerId,
            "মিল প্যাকেজ চালু হয়েছে ✅",
            "${sub.chefName} আপনার পেমেন্ট পেয়েছেন। “${sub.packageName}” শুরু ${sub.startDate}, শেষ ${sub.deliveryDates.lastOrNull().orEmpty()}।"
        )
        true
    } catch (e: Exception) {
        Log.e("SubscriptionRepo", "acceptPackagePayment failed", e)
        false
    }

    /**
     * Chef cancels a package plan. [noPayment] = the money never arrived
     * (no refund); otherwise the kitchen owes the customer the money back.
     */
    suspend fun rejectPackage(sub: SubscriptionUi, noPayment: Boolean, note: String): Boolean = try {
        val reason = if (noPayment) SubscriptionStatus.PAYMENT_NOT_RECEIVED else "chef_cancelled"
        db.collection("subscriptions").document(sub.id).update(
            mapOf(
                "status" to SubscriptionStatus.CANCELLED,
                "isActive" to false,
                "cancelReason" to reason,
                "chefCancelNote" to note.trim().take(200),
                "cancelledAt" to System.currentTimeMillis()
            )
        ).await()
        val noteText = if (note.isNotBlank()) " শেফের নোট: ${note.trim()}" else ""
        val body = if (noPayment) {
            "${sub.chefName} আপনার পেমেন্ট (TrxID ${sub.paymentTransactionId}) খুঁজে পাননি, তাই “${sub.packageName}” বাতিল হয়েছে।$noteText ভুল মনে হলে চ্যাটে বা সাপোর্টে জানান।"
        } else {
            "${sub.chefName} “${sub.packageName}” বাতিল করেছেন। আপনার টাকা কিচেন ফেরত দেবে।$noteText"
        }
        FirestoreNotificationRepository.addNotification(sub.customerId, "মিল প্যাকেজ বাতিল", body)
        true
    } catch (e: Exception) {
        Log.e("SubscriptionRepo", "rejectPackage failed", e)
        false
    }

    /**
     * Chef ticks (or unticks) one meal of a package as delivered. When the
     * last meal is ticked the plan is Completed. The customer is notified.
     */
    suspend fun setDelivered(sub: SubscriptionUi, date: String, slot: String, delivered: Boolean): Boolean = try {
        val key = MealPackages.slotKey(date, slot)
        val ref = db.collection("subscriptions").document(sub.id)
        if (delivered) {
            val nowDelivered = (sub.deliveredSlots + key).distinct().size
            val updates = mutableMapOf<String, Any>(
                "deliveredSlots" to FieldValue.arrayUnion(key),
                "lastDeliveredAt" to System.currentTimeMillis()
            )
            val done = sub.totalMealsInPlan > 0 && nowDelivered >= sub.totalMealsInPlan
            if (done) {
                updates["status"] = SubscriptionStatus.COMPLETED
                updates["isActive"] = false
                updates["completedAt"] = System.currentTimeMillis()
            }
            ref.update(updates).await()
            FirestoreNotificationRepository.addNotification(
                sub.customerId,
                if (done) "মিল প্যাকেজ শেষ 🎉" else "খাবার পৌঁছে গেছে 🍱",
                "${sub.chefName}: $date-এর $slot ডেলিভারি হয়েছে ($nowDelivered/${sub.totalMealsInPlan})।"
            )
        } else {
            ref.update("deliveredSlots", FieldValue.arrayRemove(key)).await()
        }
        true
    } catch (e: Exception) {
        Log.e("SubscriptionRepo", "setDelivered failed", e)
        false
    }

    /** The customer withdraws a plan the chef hasn't accepted yet. */
    suspend fun cancelPendingByCustomer(sub: SubscriptionUi): Boolean = try {
        db.collection("subscriptions").document(sub.id).update(
            mapOf(
                "status" to SubscriptionStatus.CANCELLED,
                "isActive" to false,
                "cancelReason" to "customer",
                "cancelledAt" to System.currentTimeMillis()
            )
        ).await()
        FirestoreNotificationRepository.addNotification(
            sub.chefId,
            "মিল প্ল্যান বাতিল",
            "${sub.customerName.ifBlank { "কাস্টমার" }} “${sub.packageName.ifBlank { sub.plan.name }}” বাতিল করেছেন।"
        )
        true
    } catch (e: Exception) {
        false
    }

    /** Every plan of the signed-in customer, newest first (cancelled ones too, for history). */
    suspend fun getMySubscriptions(): List<SubscriptionUi> {
        return try {
            val customerId = FirebaseAuthRepository.currentUser?.uid ?: return emptyList()
            db.collection("subscriptions")
                .whereEqualTo("customerId", customerId)
                .get()
                .await()
                .documents
                .mapNotNull { it.toSubscriptionUi() }
                .sortedByDescending { it.startedAt }
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun getChefSubscriptions(chefId: String): List<SubscriptionUi> {
        return try {
            db.collection("subscriptions")
                .whereEqualTo("chefId", chefId)
                .get()
                .await()
                .documents
                .mapNotNull { it.toSubscriptionUi() }
                .filter { it.status != SubscriptionStatus.CANCELLED }
                .sortedByDescending { it.startedAt }
                .also { subs -> subs.forEach { recordCompletion(it) } }
        } catch (e: Exception) {
            emptyList()
        }
    }

    /**
     * No Cloud Functions: the first client that sees an Active plan past its
     * end date writes "Completed" (toSubscriptionUi already shows it as such).
     */
    private fun recordCompletion(sub: SubscriptionUi) {
        if (sub.status != SubscriptionStatus.COMPLETED || sub.endsAt <= 0L) return
        try {
            db.collection("subscriptions").document(sub.id).get().addOnSuccessListener { snap ->
                if (snap.getString("status") == SubscriptionStatus.ACTIVE) {
                    snap.reference.update(
                        mapOf(
                            "status" to SubscriptionStatus.COMPLETED,
                            "isActive" to false,
                            "completedAt" to System.currentTimeMillis()
                        )
                    )
                }
            }
        } catch (_: Exception) {
        }
    }

    suspend fun getPendingCustomSubscriptions(customerId: String, chefId: String): List<SubscriptionUi> {
        return try {
            db.collection("subscriptions")
                .whereEqualTo("customerId", customerId)
                .whereEqualTo("chefId", chefId)
                .get()
                .await()
                .documents
                .mapNotNull { it.toSubscriptionUi() }
                .filter { !it.isApprovedByChef && it.status != "Cancelled" }
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun getCustomerActiveSubscriptionForChef(customerId: String, chefId: String): SubscriptionUi? {
        return try {
            db.collection("subscriptions")
                .whereEqualTo("customerId", customerId)
                .whereEqualTo("chefId", chefId)
                .get()
                .await()
                .documents
                .mapNotNull { it.toSubscriptionUi() }
                .firstOrNull {
                    it.status == SubscriptionStatus.ACTIVE ||
                        it.status == SubscriptionStatus.PAYMENT_SUBMITTED ||
                        it.status == SubscriptionStatus.PENDING_APPROVAL
                }
        } catch (e: Exception) {
            null
        }
    }

    private fun com.google.firebase.firestore.DocumentSnapshot.toSubscriptionUi(): SubscriptionUi? {
        val chefId = getString("chefId") ?: return null
        val chefName = getString("chefName") ?: ""
        val planName = getString("plan") ?: return null
        val plan = SubscriptionPlan.entries.find { it.name == planName } ?: return null
        return SubscriptionUi(
            id = id,
            chefId = chefId,
            chefName = chefName,
            customerId = getString("customerId").orEmpty(),
            customerName = getString("customerName").orEmpty(),
            customerPhone = getString("customerPhone").orEmpty(),
            deliveryAddress = getString("deliveryAddress").orEmpty(),
            plan = plan,
            mealsPerWeek = (getLong("mealsPerWeek") ?: 0L).toInt(),
            mealType = getString("mealType") ?: MealType.BOTH,
            pricePerMeal = (getLong("pricePerMeal") ?: 0L).toInt(),
            totalPrice = (getLong("totalPrice") ?: 0L).toInt(),
            startedAt = getLong("startedAt") ?: 0L,
            paymentMethod = getString("paymentMethod") ?: "Cash on Delivery",
            paymentTransactionId = getString("paymentTransactionId").orEmpty(),
            isActive = getBoolean("isActive") ?: true,
            scheduleSummary = getString("scheduleSummary").orEmpty(),
            isApprovedByChef = getBoolean("isApprovedByChef") ?: true,
            isCustomSchedule = getBoolean("isCustomSchedule") ?: false,
            status = effectiveStatus(
                getString("status") ?: if (getBoolean("isActive") == false) "Cancelled" else "Active",
                getLong("endsAt") ?: 0L
            ),
            packageId = getString("packageId").orEmpty(),
            packageName = getString("packageName").orEmpty(),
            durationDays = (getLong("durationDays") ?: plan.days.toLong()).toInt(),
            slots = strings("slots"),
            daysOfWeek = strings("daysOfWeek"),
            discountPercent = (getLong("discountPercent") ?: 0L).toInt(),
            basePrice = (getLong("basePrice") ?: 0L).toInt(),
            mealsTotal = (getLong("mealsTotal") ?: 0L).toInt(),
            startDate = getString("startDate").orEmpty(),
            deliveryDates = strings("deliveryDates"),
            endsAt = getLong("endsAt") ?: 0L,
            deliveredSlots = strings("deliveredSlots"),
            paymentSenderLast4 = getString("paymentSenderLast4").orEmpty(),
            paymentSubmittedAt = getLong("paymentSubmittedAt") ?: 0L,
            payTo = getString("payTo").orEmpty(),
            paymentConfirmedByChefAt = getLong("paymentConfirmedByChefAt") ?: 0L,
            cancelReason = getString("cancelReason").orEmpty(),
            chefCancelNote = getString("chefCancelNote").orEmpty()
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun com.google.firebase.firestore.DocumentSnapshot.strings(field: String): List<String> =
        (get(field) as? List<Any?>).orEmpty().filterIsInstance<String>()

    /** An Active plan whose last delivery day is over counts as Completed. */
    fun effectiveStatus(stored: String, endsAt: Long, now: Long = System.currentTimeMillis()): String =
        if (stored == SubscriptionStatus.ACTIVE && endsAt > 0L && now > endsAt) SubscriptionStatus.COMPLETED else stored

    fun cancelSubscription(subscriptionId: String) {
        try {
            db.collection("subscriptions").document(subscriptionId).update(
                mapOf(
                    "isActive" to false,
                    "status" to "Cancelled"
                )
            )
        } catch (e: Exception) {
            // Firebase not configured yet, or offline — safe to ignore.
        }
    }
}
