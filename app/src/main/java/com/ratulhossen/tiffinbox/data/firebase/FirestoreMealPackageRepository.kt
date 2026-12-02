package com.ratulhossen.tiffinbox.data.firebase

import android.util.Log
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.ratulhossen.tiffinbox.data.model.MealPackageUi
import com.ratulhossen.tiffinbox.domain.MealPackages
import kotlinx.coroutines.tasks.await

/**
 * meal_packages/{id}: the packages each chef makes for their own kitchen
 * (name, meal days, weekdays, slots, price per slot, discount). Customers
 * pick one in SubscribeScreen; admin-web shows every kitchen's packages; the
 * MCP server searches them (`search_meal_plans`).
 *
 * The chef's app computes basePrice / price / mealsTotal / pricePerMeal with
 * [MealPackages]; firestore.rules (`mealPackageOk()`) checks they add up.
 */
object FirestoreMealPackageRepository {

    private val db: FirebaseFirestore
        get() = FirebaseFirestore.getInstance()

    private const val COLLECTION = "meal_packages"

    /** A chef's packages (all of them, active first, then by sortOrder). */
    suspend fun getForChef(chefId: String, activeOnly: Boolean = false): List<MealPackageUi> = try {
        db.collection(COLLECTION).whereEqualTo("chefId", chefId).get().await()
            .documents.mapNotNull { it.toMealPackageUi() }
            .filter { !activeOnly || it.isActive }
            .sortedWith(compareByDescending<MealPackageUi> { it.isActive }.thenBy { it.sortOrder }.thenBy { it.durationDays })
    } catch (e: Exception) {
        Log.w("MealPackages", "getForChef failed", e)
        emptyList()
    }

    /** Every active package from every kitchen (for the Meal Plans screen). */
    suspend fun getAllActive(): List<MealPackageUi> = try {
        db.collection(COLLECTION).whereEqualTo("isActive", true).get().await()
            .documents.mapNotNull { it.toMealPackageUi() }
    } catch (e: Exception) {
        Log.w("MealPackages", "getAllActive failed", e)
        emptyList()
    }

    suspend fun get(id: String): MealPackageUi? = try {
        db.collection(COLLECTION).document(id).get().await().toMealPackageUi()
    } catch (e: Exception) {
        null
    }

    /**
     * Creates or updates a package. Prices are recomputed here from the slot
     * prices and discount, so what is saved always adds up. Returns the id.
     */
    suspend fun save(pkg: MealPackageUi): String? = try {
        val slots = pkg.slots.distinct()
        val weekdays = MealPackages.WEEKDAYS.filter { it in pkg.daysOfWeek }
        val days = pkg.durationDays.coerceIn(MealPackages.MIN_DAYS, MealPackages.MAX_DAYS)
        val discount = pkg.discountPercent.coerceIn(0, MealPackages.MAX_DISCOUNT_PERCENT)
        val slotPrices = slots.associateWith { (pkg.slotPrices[it] ?: 0).coerceAtLeast(0) }
        val base = MealPackages.basePrice(days, slots, slotPrices)
        val price = MealPackages.finalPrice(base, discount)
        val meals = MealPackages.mealsTotal(days, slots)
        val now = System.currentTimeMillis()
        val data = hashMapOf<String, Any>(
            "chefId" to pkg.chefId,
            "kitchenName" to pkg.kitchenName,
            "name" to pkg.name.trim().take(60),
            "description" to pkg.description.trim().take(300),
            "durationDays" to days,
            "daysOfWeek" to weekdays,
            "slots" to slots,
            "slotPrices" to slotPrices,
            "discountPercent" to discount,
            "basePrice" to base,
            "price" to price,
            "mealsTotal" to meals,
            "pricePerMeal" to MealPackages.pricePerMeal(price, meals),
            "isActive" to pkg.isActive,
            "sortOrder" to pkg.sortOrder,
            "updatedAt" to now
        )
        if (pkg.id.isBlank()) {
            data["createdAt"] = now
            db.collection(COLLECTION).add(data).await().id
        } else {
            db.collection(COLLECTION).document(pkg.id).update(data as Map<String, Any>).await()
            pkg.id
        }
    } catch (e: Exception) {
        Log.e("MealPackages", "save failed", e)
        null
    }

    suspend fun setActive(id: String, active: Boolean): Boolean = try {
        db.collection(COLLECTION).document(id)
            .update(mapOf("isActive" to active, "updatedAt" to System.currentTimeMillis())).await()
        true
    } catch (e: Exception) {
        false
    }

    suspend fun delete(id: String): Boolean = try {
        db.collection(COLLECTION).document(id).delete().await()
        true
    } catch (e: Exception) {
        false
    }

    fun DocumentSnapshot.toMealPackageUi(): MealPackageUi? {
        if (!exists()) return null
        val chefId = getString("chefId") ?: return null
        @Suppress("UNCHECKED_CAST")
        val prices = (get("slotPrices") as? Map<String, Any?>).orEmpty()
            .mapValues { (it.value as? Number)?.toInt() ?: 0 }
        @Suppress("UNCHECKED_CAST")
        fun strings(field: String) = (get(field) as? List<Any?>).orEmpty().filterIsInstance<String>()
        return MealPackageUi(
            id = id,
            chefId = chefId,
            kitchenName = getString("kitchenName").orEmpty(),
            name = getString("name").orEmpty(),
            description = getString("description").orEmpty(),
            durationDays = (getLong("durationDays") ?: 0L).toInt(),
            daysOfWeek = strings("daysOfWeek"),
            slots = strings("slots"),
            slotPrices = prices,
            discountPercent = (getLong("discountPercent") ?: 0L).toInt(),
            basePrice = (getLong("basePrice") ?: 0L).toInt(),
            price = (getLong("price") ?: 0L).toInt(),
            mealsTotal = (getLong("mealsTotal") ?: 0L).toInt(),
            pricePerMeal = (getLong("pricePerMeal") ?: 0L).toInt(),
            isActive = getBoolean("isActive") ?: true,
            sortOrder = (getLong("sortOrder") ?: 0L).toInt(),
            createdAt = getLong("createdAt") ?: 0L,
            updatedAt = getLong("updatedAt") ?: 0L
        )
    }
}
