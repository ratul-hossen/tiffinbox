package com.ratulhossen.tiffinbox.ui.screens.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ratulhossen.tiffinbox.R
import com.ratulhossen.tiffinbox.data.DeliveryContext
import com.ratulhossen.tiffinbox.data.DeliveryQuoter
import com.ratulhossen.tiffinbox.data.SampleData
import com.ratulhossen.tiffinbox.data.firebase.FirebaseAuthRepository
import com.ratulhossen.tiffinbox.data.firebase.FirestoreCatalogRepository
import com.ratulhossen.tiffinbox.data.firebase.FirestoreUserRepository
import com.ratulhossen.tiffinbox.data.location.UserLocationCache
import com.ratulhossen.tiffinbox.data.model.ChefUi
import com.ratulhossen.tiffinbox.data.model.MealUi
import com.ratulhossen.tiffinbox.domain.ml.MlSearchIntentModel
import com.ratulhossen.tiffinbox.domain.ml.MlSearchMatcher
import com.ratulhossen.tiffinbox.ui.components.ChefCard
import com.ratulhossen.tiffinbox.ui.components.CountPill
import com.ratulhossen.tiffinbox.ui.components.FlatCard
import com.ratulhossen.tiffinbox.ui.components.PillChip
import com.ratulhossen.tiffinbox.ui.components.PillSegmentedControl
import com.ratulhossen.tiffinbox.ui.components.SectionHeader
import com.ratulhossen.tiffinbox.ui.components.TiffinButton
import com.ratulhossen.tiffinbox.ui.components.MealCard
import com.ratulhossen.tiffinbox.ui.components.PhotoEmptyState
import com.ratulhossen.tiffinbox.util.RECOMMEND_RADIUS_KM
import com.ratulhossen.tiffinbox.util.withRealDistances

private enum class SearchMode { FOOD, KITCHENS }

enum class FoodSortOption(val label: String) {
    RELEVANCE("প্রাসঙ্গিক (Relevance)"),
    PRICE_LOW("দাম: কম থেকে বেশি"),
    PRICE_HIGH("দাম: বেশি থেকে কম"),
    RATING("টপ রেটেড (৪.০+ ★)"),
    DISTANCE("নিকটবর্তী কিচেন")
}

enum class PriceFilterOption(val label: String) {
    ALL("সব দাম"),
    UNDER_100("Under ৳১০০"),
    BETWEEN_100_200("৳১০০ - ৳২০০"),
    ABOVE_200("৳২০০+")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    onMealClick: (String) -> Unit,
    onChefClick: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val uid = FirebaseAuthRepository.currentUser?.uid
    val cachedLocation = remember(uid) { UserLocationCache.read(context, uid) }

    var query by remember { mutableStateOf("") }
    var searchMode by remember { mutableStateOf(SearchMode.FOOD) }

    // Filter states
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var vegOnly by remember { mutableStateOf(false) }
    var inStockOnly by remember { mutableStateOf(false) }
    var todaySpecialOnly by remember { mutableStateOf(false) }
    var lessOilOnly by remember { mutableStateOf(false) }
    var topRatedOnly by remember { mutableStateOf(false) }
    var sortBy by remember { mutableStateOf(FoodSortOption.RELEVANCE) }
    var priceFilter by remember { mutableStateOf(PriceFilterOption.ALL) }
    var showFilterSheet by remember { mutableStateOf(false) }

    // Kitchen mode filter. Starts on "All": the map/location features aren't
    // complete yet, so a kitchen search covers every kitchen by default and
    // "Nearby" is an opt-in narrowing.
    var nearbyOnly by remember { mutableStateOf(false) }

    var allMeals by remember { mutableStateOf(FirestoreCatalogRepository.getCachedMeals()) }
    var allChefs by remember {
        mutableStateOf(
            FirestoreCatalogRepository.getCachedChefs().let { list ->
                if (cachedLocation != null) list.withRealDistances(cachedLocation) else list
            }
        )
    }
    var hasRealDistances by remember { mutableStateOf(cachedLocation != null) }
    var deliveryContext by remember { mutableStateOf<DeliveryContext?>(null) }

    LaunchedEffect(Unit) {
        val myLocation = uid?.let { FirestoreUserRepository.getLocation(it) } ?: cachedLocation
        if (uid != null && myLocation != null) {
            UserLocationCache.write(context, uid, myLocation)
        }
        val firestoreChefs = FirestoreCatalogRepository.getChefs()
        allChefs = if (myLocation != null) {
            hasRealDistances = true
            firestoreChefs.withRealDistances(myLocation)
        } else {
            firestoreChefs
        }
        allMeals = FirestoreCatalogRepository.getAllMeals()
        deliveryContext = DeliveryQuoter.context()
    }

    // Active filters count for Food mode
    val activeFilterCount = (if (sortBy != FoodSortOption.RELEVANCE) 1 else 0) +
        (if (priceFilter != PriceFilterOption.ALL) 1 else 0) +
        (if (vegOnly) 1 else 0) +
        (if (inStockOnly) 1 else 0) +
        (if (todaySpecialOnly) 1 else 0) +
        (if (lessOilOnly) 1 else 0) +
        (if (topRatedOnly) 1 else 0) +
        (if (selectedCategory != null) 1 else 0)

    // Natural-language intent for food re-ranking (veg + price-tier)
    val searchIntent = remember(query) { MlSearchIntentModel.predict(query) }

    val scoredMealResults = remember(query, selectedCategory, vegOnly, allMeals, searchIntent) {
        MlSearchMatcher.searchMeals(
            query = query,
            allMeals = allMeals,
            selectedCategory = selectedCategory,
            vegOnly = vegOnly,
            searchIntent = searchIntent
        )
    }

    // Apply advanced filters & sorting
    val filteredAndSortedMeals = remember(
        scoredMealResults,
        sortBy,
        priceFilter,
        inStockOnly,
        todaySpecialOnly,
        lessOilOnly,
        topRatedOnly,
        allChefs
    ) {
        val chefById = allChefs.associateBy { it.id }
        var list = scoredMealResults.map { it.item }

        if (priceFilter != PriceFilterOption.ALL) {
            list = list.filter { meal ->
                when (priceFilter) {
                    PriceFilterOption.UNDER_100 -> meal.price <= 100
                    PriceFilterOption.BETWEEN_100_200 -> meal.price in 101..200
                    PriceFilterOption.ABOVE_200 -> meal.price > 200
                    PriceFilterOption.ALL -> true
                }
            }
        }
        if (inStockOnly) {
            list = list.filter { it.availableQuantity > 0 }
        }
        if (todaySpecialOnly) {
            list = list.filter { it.isTodaySpecial }
        }
        if (lessOilOnly) {
            list = list.filter { meal ->
                meal.dietaryTags.any {
                    it.contains("oil", ignoreCase = true) || it.contains("health", ignoreCase = true) || it.contains("কম তেল", ignoreCase = true)
                } || meal.description.contains("less oil", ignoreCase = true) || meal.description.contains("কম তেল", ignoreCase = true)
            }
        }
        if (topRatedOnly) {
            list = list.filter { meal ->
                val chef = chefById[meal.chefId]
                (chef?.overallRating ?: 0.0) >= 4.0
            }
        }

        when (sortBy) {
            FoodSortOption.RELEVANCE -> list
            FoodSortOption.PRICE_LOW -> list.sortedBy { it.price }
            FoodSortOption.PRICE_HIGH -> list.sortedByDescending { it.price }
            FoodSortOption.RATING -> list.sortedByDescending { chefById[it.chefId]?.overallRating ?: 0.0 }
            FoodSortOption.DISTANCE -> list.sortedBy { chefById[it.chefId]?.distanceKm ?: Double.MAX_VALUE }
        }
    }

    val hasCloseMatchesOnly = remember(scoredMealResults, query) {
        query.isNotBlank() && scoredMealResults.isNotEmpty() && scoredMealResults.none { it.isExactOrPrefix }
    }

    val scoredChefResults = remember(query, nearbyOnly, hasRealDistances, allChefs) {
        MlSearchMatcher.searchChefs(
            query = query,
            allChefs = allChefs,
            nearbyOnly = nearbyOnly,
            hasRealDistances = hasRealDistances,
            recommendRadiusKm = RECOMMEND_RADIUS_KM
        )
    }

    val chefResults = remember(scoredChefResults) {
        scoredChefResults.map { it.item }
    }

    val clearAllFilters = {
        sortBy = FoodSortOption.RELEVANCE
        priceFilter = PriceFilterOption.ALL
        vegOnly = false
        inStockOnly = false
        todaySpecialOnly = false
        lessOilOnly = false
        topRatedOnly = false
        selectedCategory = null
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(20.dp, 8.dp, 20.dp, 12.dp)) {
            // Filled pill search field, BiteDash-style: no outline, soft grey fill.
            TextField(
                value = query,
                onValueChange = { query = it },
                placeholder = {
                    Text(
                        stringResource(
                            if (searchMode == SearchMode.FOOD) R.string.search_placeholder
                            else R.string.search_kitchens_placeholder
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                leadingIcon = {
                    Icon(Icons.Filled.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.search_clear_query))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    cursorColor = MaterialTheme.colorScheme.primary
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))
            // Mode toggle: Food | Kitchens
            PillSegmentedControl(
                options = listOf(
                    stringResource(R.string.search_tab_food),
                    stringResource(R.string.search_tab_kitchens)
                ),
                selectedIndex = if (searchMode == SearchMode.FOOD) 0 else 1,
                onSelect = { searchMode = if (it == 0) SearchMode.FOOD else SearchMode.KITCHENS }
            )
        }

        // Quick filter chips: outlined pills that fill with the brand colour.
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (searchMode == SearchMode.FOOD) {
                item {
                    PillChip(
                        label = stringResource(R.string.search_filters),
                        selected = activeFilterCount > 0,
                        onClick = { showFilterSheet = true },
                        leadingIcon = Icons.Default.Tune,
                        badgeCount = activeFilterCount
                    )
                }
                if (activeFilterCount > 0) {
                    item {
                        PillChip(
                            label = stringResource(R.string.search_clear_all),
                            selected = false,
                            onClick = clearAllFilters,
                            leadingIcon = Icons.Default.Close
                        )
                    }
                }
                item {
                    PillChip(
                        label = stringResource(R.string.search_chip_under_100),
                        selected = priceFilter == PriceFilterOption.UNDER_100,
                        onClick = {
                            priceFilter = if (priceFilter == PriceFilterOption.UNDER_100) PriceFilterOption.ALL else PriceFilterOption.UNDER_100
                        }
                    )
                }
                item {
                    PillChip(
                        label = stringResource(R.string.search_chip_available_now),
                        selected = inStockOnly,
                        onClick = { inStockOnly = !inStockOnly },
                        leadingIcon = Icons.Filled.Bolt
                    )
                }
                item {
                    PillChip(
                        label = stringResource(R.string.search_chip_top_rated),
                        selected = topRatedOnly,
                        onClick = { topRatedOnly = !topRatedOnly },
                        leadingIcon = Icons.Filled.Star
                    )
                }
                item {
                    PillChip(
                        label = stringResource(R.string.search_veg_only_chip),
                        selected = vegOnly,
                        onClick = { vegOnly = !vegOnly },
                        leadingIcon = Icons.Filled.Eco
                    )
                }
                item {
                    PillChip(
                        label = stringResource(R.string.search_chip_today_special),
                        selected = todaySpecialOnly,
                        onClick = { todaySpecialOnly = !todaySpecialOnly },
                        leadingIcon = Icons.Filled.LocalFireDepartment
                    )
                }
                item {
                    PillChip(
                        label = stringResource(R.string.search_chip_less_oil),
                        selected = lessOilOnly,
                        onClick = { lessOilOnly = !lessOilOnly },
                        leadingIcon = Icons.Filled.WaterDrop
                    )
                }
                items(SampleData.categories) { category ->
                    PillChip(
                        label = category,
                        selected = selectedCategory == category,
                        onClick = { selectedCategory = if (selectedCategory == category) null else category }
                    )
                }
            } else {
                item {
                    PillChip(
                        label = stringResource(R.string.search_distance_all),
                        selected = !nearbyOnly,
                        onClick = { nearbyOnly = false }
                    )
                }
                item {
                    PillChip(
                        label = stringResource(R.string.search_distance_nearby),
                        selected = nearbyOnly,
                        onClick = { nearbyOnly = true },
                        leadingIcon = Icons.Filled.NearMe
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        val resultCount = if (searchMode == SearchMode.FOOD) filteredAndSortedMeals.size else chefResults.size
        SectionHeader(
            title = stringResource(R.string.search_results_title),
            modifier = Modifier.padding(horizontal = 20.dp),
            trailing = {
                CountPill(
                    stringResource(
                        if (searchMode == SearchMode.FOOD) R.string.search_results_food else R.string.search_results_kitchens,
                        resultCount
                    )
                )
            }
        )

        if (searchMode == SearchMode.FOOD) {
            if (hasCloseMatchesOnly) {
                Row(
                    modifier = Modifier
                        .padding(horizontal = 20.dp, vertical = 6.dp)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.search_close_matches),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (filteredAndSortedMeals.isEmpty()) {
                EmptySearchState()
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filteredAndSortedMeals, key = { it.id }) { meal: MealUi ->
                        MealCard(meal = meal, onClick = { onMealClick(meal.id) })
                    }
                }
            }
        } else {
            if (chefResults.isEmpty()) {
                EmptySearchState()
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(chefResults, key = { it.id }) { chef: ChefUi ->
                        ChefCard(
                            chef = chef,
                            delivery = deliveryContext?.takeIf { hasRealDistances }
                                ?.let { DeliveryQuoter.quote(chef, chef.distanceKm, it) },
                            onClick = { onChefClick(chef.id) }
                        )
                    }
                }
            }
        }
    }

    // Filter & Sort Bottom Sheet
    if (showFilterSheet) {
        ModalBottomSheet(
            onDismissRequest = { showFilterSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                SectionHeader(
                    title = stringResource(R.string.search_sheet_title),
                    trailing = {
                        if (activeFilterCount > 0) {
                            TextButton(onClick = clearAllFilters) {
                                Text(stringResource(R.string.search_reset_all), color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                )

                Spacer(modifier = Modifier.height(8.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {
                    SheetLabel(stringResource(R.string.search_sort_by))
                    FlatCard {
                        Column {
                            FoodSortOption.entries.forEachIndexed { index, option ->
                                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { sortBy = option }
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(option.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                    if (sortBy == option) {
                                        Icon(
                                            Icons.Filled.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    SheetLabel(stringResource(R.string.search_price_range))
                    ChipWrapRow {
                        PriceFilterOption.entries.forEach { opt ->
                            PillChip(label = opt.label, selected = priceFilter == opt, onClick = { priceFilter = opt })
                        }
                    }

                    SheetLabel(stringResource(R.string.search_dietary))
                    ChipWrapRow {
                        PillChip(
                            label = stringResource(R.string.search_chip_available_now),
                            selected = inStockOnly,
                            onClick = { inStockOnly = !inStockOnly },
                            leadingIcon = Icons.Filled.Bolt
                        )
                        PillChip(
                            label = stringResource(R.string.search_veg_only_chip),
                            selected = vegOnly,
                            onClick = { vegOnly = !vegOnly },
                            leadingIcon = Icons.Filled.Eco
                        )
                        PillChip(
                            label = stringResource(R.string.search_chip_top_rated),
                            selected = topRatedOnly,
                            onClick = { topRatedOnly = !topRatedOnly },
                            leadingIcon = Icons.Filled.Star
                        )
                        PillChip(
                            label = stringResource(R.string.search_chip_today_special),
                            selected = todaySpecialOnly,
                            onClick = { todaySpecialOnly = !todaySpecialOnly },
                            leadingIcon = Icons.Filled.LocalFireDepartment
                        )
                        PillChip(
                            label = stringResource(R.string.search_chip_less_oil),
                            selected = lessOilOnly,
                            onClick = { lessOilOnly = !lessOilOnly },
                            leadingIcon = Icons.Filled.WaterDrop
                        )
                    }

                    SheetLabel(stringResource(R.string.search_meal_category))
                    ChipWrapRow {
                        SampleData.categories.forEach { cat ->
                            PillChip(
                                label = cat,
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = if (selectedCategory == cat) null else cat }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))
                TiffinButton(
                    onClick = { showFilterSheet = false },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.search_apply_filters, filteredAndSortedMeals.size),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun SheetLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 18.dp, bottom = 10.dp)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipWrapRow(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) { content() }
}

@Composable
private fun EmptySearchState() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 32.dp),
        contentAlignment = Alignment.Center
    ) {
        PhotoEmptyState(
            resId = R.drawable.empty_search,
            title = stringResource(R.string.search_empty_state_message)
        )
    }
}
