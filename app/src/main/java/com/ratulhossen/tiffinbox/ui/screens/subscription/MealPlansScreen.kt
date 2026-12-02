package com.ratulhossen.tiffinbox.ui.screens.subscription

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ratulhossen.tiffinbox.R
import com.ratulhossen.tiffinbox.data.firebase.FirebaseAuthRepository
import com.ratulhossen.tiffinbox.data.firebase.FirestoreAppConfigRepository
import com.ratulhossen.tiffinbox.data.firebase.FirestoreCatalogRepository
import com.ratulhossen.tiffinbox.data.firebase.FirestoreMealPackageRepository
import com.ratulhossen.tiffinbox.data.firebase.FirestoreUserRepository
import com.ratulhossen.tiffinbox.data.model.ChefUi
import com.ratulhossen.tiffinbox.data.model.MealPackageUi
import com.ratulhossen.tiffinbox.data.model.MealType
import com.ratulhossen.tiffinbox.domain.RecommendationContext
import com.ratulhossen.tiffinbox.domain.RecommendationEngine
import com.ratulhossen.tiffinbox.ui.components.Base64Thumbnail
import com.ratulhossen.tiffinbox.ui.components.MealPlanPromoCard
import com.ratulhossen.tiffinbox.ui.components.PhotoEmptyState
import com.ratulhossen.tiffinbox.ui.components.cardEdge
import com.ratulhossen.tiffinbox.ui.components.formatDistanceKm
import com.ratulhossen.tiffinbox.ui.screens.chefside.PackagePriceRow
import com.ratulhossen.tiffinbox.ui.screens.chefside.packageSummaryLine
import com.ratulhossen.tiffinbox.ui.screens.chefside.slotLabel
import com.ratulhossen.tiffinbox.util.recommendable
import com.ratulhossen.tiffinbox.util.withRealDistances

private data class PlanOffer(val chef: ChefUi, val pkg: MealPackageUi, val rank: Int)

private enum class PlanSort { BEST, CHEAPEST_MEAL, CHEAPEST_TOTAL, NEAREST }

/**
 * Meal plans from kitchens within reach: every chef-made package, searchable
 * (kitchen / package name), filterable by meal slot and length, sorted by
 * best match (the kitchen ranking), cheapest per meal, cheapest total or
 * nearest. Tapping a package opens it in PackagePickerScreen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MealPlansScreen(onBack: () -> Unit, onPackageClick: (chefId: String, packageId: String) -> Unit) {
    var offers by remember { mutableStateOf<List<PlanOffer>?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var slotFilter by rememberSaveable { mutableStateOf("") }
    var lengthFilter by rememberSaveable { mutableIntStateOf(0) } // 0 all, 1 <=10 days, 2 11-20, 3 >20
    var sort by rememberSaveable { mutableStateOf(PlanSort.BEST) }

    LaunchedEffect(Unit) {
        val chefs = FirestoreCatalogRepository.getChefs()
        val me = FirebaseAuthRepository.currentUser?.uid?.let { FirestoreUserRepository.getLocation(it) }
        val withKm = if (me != null) chefs.withRealDistances(me) else chefs
        val radius = FirestoreAppConfigRepository.recommendRadiusKm()
        val ranked = RecommendationEngine.recommend(
            withKm.recommendable(me != null, radius),
            RecommendationContext(hasRealDistances = me != null, radiusKm = radius)
        )
        val rankOf = ranked.withIndex().associate { (i, c) -> c.id to (i to c) }
        offers = FirestoreMealPackageRepository.getAllActive().mapNotNull { pkg ->
            val (rank, chef) = rankOf[pkg.chefId] ?: return@mapNotNull null
            if (!chef.mealPlanEnabled) return@mapNotNull null
            PlanOffer(chef, pkg, rank)
        }
    }

    val q = query.trim().lowercase()
    val shown = offers.orEmpty()
        .filter { q.isEmpty() || it.chef.kitchenName.lowercase().contains(q) || it.pkg.name.lowercase().contains(q) || it.pkg.description.lowercase().contains(q) }
        .filter { slotFilter.isEmpty() || slotFilter in it.pkg.slots }
        .filter {
            when (lengthFilter) {
                1 -> it.pkg.durationDays <= 10
                2 -> it.pkg.durationDays in 11..20
                3 -> it.pkg.durationDays > 20
                else -> true
            }
        }
        .let { list ->
            when (sort) {
                PlanSort.BEST -> list.sortedWith(compareBy<PlanOffer> { it.rank }.thenBy { it.pkg.pricePerMeal })
                PlanSort.CHEAPEST_MEAL -> list.sortedBy { it.pkg.pricePerMeal }
                PlanSort.CHEAPEST_TOTAL -> list.sortedBy { it.pkg.price }
                PlanSort.NEAREST -> list.sortedBy { it.chef.distanceKm }
            }
        }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = { Text(stringResource(R.string.meal_plans_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.content_description_back))
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                MealPlanPromoCard(onClick = null)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    placeholder = { Text(stringResource(R.string.meal_plans_search)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = slotFilter.isEmpty(), onClick = { slotFilter = "" }, label = { Text(stringResource(R.string.meal_plans_all_meals)) })
                    listOf(MealType.BREAKFAST, MealType.LUNCH, MealType.DINNER).forEach { s ->
                        FilterChip(selected = slotFilter == s, onClick = { slotFilter = if (slotFilter == s) "" else s }, label = { Text(slotLabel(s)) })
                    }
                    listOf(
                        1 to stringResource(R.string.meal_plans_len_short),
                        2 to stringResource(R.string.meal_plans_len_mid),
                        3 to stringResource(R.string.meal_plans_len_long)
                    ).forEach { (v, label) ->
                        FilterChip(selected = lengthFilter == v, onClick = { lengthFilter = if (lengthFilter == v) 0 else v }, label = { Text(label) })
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        PlanSort.BEST to stringResource(R.string.meal_plans_sort_best),
                        PlanSort.CHEAPEST_MEAL to stringResource(R.string.meal_plans_sort_per_meal),
                        PlanSort.CHEAPEST_TOTAL to stringResource(R.string.meal_plans_sort_total),
                        PlanSort.NEAREST to stringResource(R.string.meal_plans_sort_nearest)
                    ).forEach { (v, label) ->
                        AssistChip(
                            onClick = { sort = v },
                            label = { Text(label, fontWeight = if (sort == v) FontWeight.Bold else FontWeight.Normal) }
                        )
                    }
                }
            }
            when {
                offers == null -> item { Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
                shown.isEmpty() -> item {
                    PhotoEmptyState(
                        resId = R.drawable.empty_orders,
                        title = stringResource(R.string.meal_plans_empty),
                        subtitle = stringResource(R.string.meal_plans_how)
                    )
                }
            }
            items(shown, key = { it.pkg.id }) { offer ->
                Surface(
                    onClick = { onPackageClick(offer.chef.id, offer.pkg.id) },
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = cardEdge(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                        Base64Thumbnail(
                            base64 = offer.chef.photoBase64,
                            emoji = offer.chef.emoji,
                            modifier = Modifier.size(52.dp),
                            shape = CircleShape,
                            emojiFontSize = 24.sp
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(offer.pkg.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                offer.chef.kitchenName + " · " + stringResource(R.string.chef_distance_away, formatDistanceKm(offer.chef.distanceKm)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                packageSummaryLine(offer.pkg.durationDays, offer.pkg.slots, offer.pkg.daysOfWeek),
                                style = MaterialTheme.typography.bodySmall
                            )
                            Spacer(Modifier.height(4.dp))
                            PackagePriceRow(offer.pkg.basePrice, offer.pkg.discountPercent, offer.pkg.price, offer.pkg.pricePerMeal, offer.pkg.mealsTotal)
                        }
                    }
                }
            }
        }
    }
}
