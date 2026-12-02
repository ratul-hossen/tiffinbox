package com.ratulhossen.tiffinbox.ui.screens.chefside

import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ratulhossen.tiffinbox.R
import com.ratulhossen.tiffinbox.data.firebase.FirestoreCatalogRepository
import com.ratulhossen.tiffinbox.data.firebase.FirestoreMealPackageRepository
import com.ratulhossen.tiffinbox.data.model.ChefUi
import com.ratulhossen.tiffinbox.data.model.MealPackageUi
import com.ratulhossen.tiffinbox.data.model.MealType
import com.ratulhossen.tiffinbox.domain.MealPackages
import com.ratulhossen.tiffinbox.ui.components.TiffinButton
import com.ratulhossen.tiffinbox.ui.components.cardEdge
import kotlinx.coroutines.launch

/**
 * Chef side: the kitchen's own meal packages. The chef decides which packages
 * exist (meal days, weekdays, Breakfast/Lunch/Dinner, price per meal) and how
 * much discount a bigger package gets. Customers pick one of these in
 * SubscribeScreen; admin-web shows them on Subscriptions -> Packages.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChefMealPackagesScreen(chefId: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var chef by remember { mutableStateOf<ChefUi?>(null) }
    var packages by remember { mutableStateOf<List<MealPackageUi>?>(null) }
    var editing by remember { mutableStateOf<MealPackageUi?>(null) }
    var deleting by remember { mutableStateOf<MealPackageUi?>(null) }
    var savingPkg by remember { mutableStateOf(false) }

    suspend fun reload() {
        packages = FirestoreMealPackageRepository.getForChef(chefId)
    }

    LaunchedEffect(chefId) {
        chef = FirestoreCatalogRepository.getChef(chefId)
        reload()
    }

    val defaultPrices = remember(chef) {
        mapOf(
            MealType.BREAKFAST to (chef?.mealPlanBaseBreakfastPrice?.takeIf { it > 0 } ?: 60),
            MealType.LUNCH to (chef?.mealPlanBaseLunchPrice?.takeIf { it > 0 } ?: 120),
            MealType.DINNER to (chef?.mealPlanBaseDinnerPrice?.takeIf { it > 0 } ?: 110)
        )
    }

    fun blank(name: String = "", days: Int = 7, slots: List<String> = listOf(MealType.LUNCH), weekdays: List<String> = MealPackages.WEEKDAYS - "Fri", discount: Int = 0) =
        MealPackageUi(
            chefId = chefId,
            kitchenName = chef?.kitchenName.orEmpty(),
            name = name,
            durationDays = days,
            daysOfWeek = weekdays,
            slots = slots,
            slotPrices = defaultPrices,
            discountPercent = discount,
            sortOrder = packages?.size ?: 0
        )

    val atLimit = (packages?.size ?: 0) >= MealPackages.MAX_PACKAGES_PER_KITCHEN

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = { Text(stringResource(R.string.pkg_chef_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.content_description_back))
                    }
                }
            )
        },
        floatingActionButton = {
            if (!atLimit) {
                ExtendedFloatingActionButton(
                    onClick = { editing = blank() },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.pkg_chef_new)) }
                )
            }
        }
    ) { padding ->
        val list = packages
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    stringResource(R.string.pkg_chef_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (list == null) {
                item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            } else {
                if (list.isEmpty() || list.size < 3) {
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))) {
                            Column(Modifier.padding(14.dp)) {
                                Text(stringResource(R.string.pkg_chef_templates_title), fontWeight = FontWeight.Bold)
                                Text(
                                    stringResource(R.string.pkg_chef_templates_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(8.dp))
                                val weekdaysNoFri = MealPackages.WEEKDAYS - "Fri"
                                val templates = listOf(
                                    blank(stringResource(R.string.pkg_tpl_lunch_week), 6, listOf(MealType.LUNCH), weekdaysNoFri, 0),
                                    blank(stringResource(R.string.pkg_tpl_two_weeks), 12, listOf(MealType.LUNCH, MealType.DINNER), weekdaysNoFri, 5),
                                    blank(stringResource(R.string.pkg_tpl_month), 26, listOf(MealType.LUNCH, MealType.DINNER), weekdaysNoFri, 10),
                                    blank(stringResource(R.string.pkg_tpl_full_day), 30, listOf(MealType.BREAKFAST, MealType.LUNCH, MealType.DINNER), MealPackages.WEEKDAYS, 15)
                                )
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    templates.forEach { t ->
                                        AssistChip(
                                            onClick = { if (!atLimit) editing = t },
                                            label = { Text(t.name) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (list.isEmpty()) {
                    item {
                        Text(
                            stringResource(R.string.pkg_chef_empty),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    }
                }
                items(list, key = { it.id }) { pkg ->
                    PackageCard(
                        pkg = pkg,
                        onToggleActive = { active ->
                            scope.launch {
                                if (FirestoreMealPackageRepository.setActive(pkg.id, active)) reload()
                            }
                        },
                        onEdit = { editing = pkg },
                        onDelete = { deleting = pkg }
                    )
                }
            }
        }
    }

    editing?.let { start ->
        PackageEditorDialog(
            initial = start,
            saving = savingPkg,
            onDismiss = { editing = null },
            onSave = { pkg ->
                savingPkg = true
                scope.launch {
                    val id = FirestoreMealPackageRepository.save(pkg.copy(kitchenName = chef?.kitchenName.orEmpty()))
                    savingPkg = false
                    if (id != null) {
                        editing = null
                        reload()
                        Toast.makeText(context, context.getString(R.string.pkg_chef_saved), Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, context.getString(R.string.pkg_chef_save_failed), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    deleting?.let { pkg ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.pkg_chef_delete_title)) },
            text = { Text(stringResource(R.string.pkg_chef_delete_body, pkg.name)) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    scope.launch { if (FirestoreMealPackageRepository.delete(pkg.id)) reload() }
                }) { Text(stringResource(R.string.pkg_chef_delete_confirm), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.chef_agent_reject_back)) } }
        )
    }
}

/** "Lunch", "Dinner" ... in the user's language. */
@Composable
fun slotLabel(slot: String): String = when (slot) {
    MealType.BREAKFAST -> stringResource(R.string.subscribe_meal_type_breakfast)
    MealType.LUNCH -> stringResource(R.string.subscribe_meal_type_lunch)
    MealType.DINNER -> stringResource(R.string.subscribe_meal_type_dinner)
    else -> slot
}

/** One line describing a package: "15 meal days · Lunch + Dinner · Sat-Thu". */
@Composable
fun packageSummaryLine(days: Int, slots: List<String>, weekdays: List<String>): String =
    stringResource(
        R.string.pkg_summary_line,
        days,
        slots.map { slotLabel(it) }.joinToString(" + "),
        MealPackages.weekdaysSummary(weekdays)
    )

@Composable
private fun PackageCard(
    pkg: MealPackageUi,
    onToggleActive: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = cardEdge(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(pkg.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        packageSummaryLine(pkg.durationDays, pkg.slots, pkg.daysOfWeek),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = pkg.isActive, onCheckedChange = onToggleActive)
            }
            if (pkg.description.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(pkg.description, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(8.dp))
            PackagePriceRow(pkg.basePrice, pkg.discountPercent, pkg.price, pkg.pricePerMeal, pkg.mealsTotal)
            if (!pkg.isActive) {
                Text(
                    stringResource(R.string.pkg_chef_hidden),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onEdit) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.pkg_chef_edit))
                }
                TextButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.pkg_chef_delete_confirm), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

/** ~~৳3300~~ ৳2970 · 10% off · ৳99/meal · 30 meals */
@Composable
fun PackagePriceRow(base: Int, discount: Int, price: Int, perMeal: Int, meals: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (discount > 0 && base > price) {
            Text(
                stringResource(R.string.price_tag, base),
                style = MaterialTheme.typography.bodySmall,
                textDecoration = TextDecoration.LineThrough,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            stringResource(R.string.price_tag, price),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        if (discount > 0) {
            Spacer(Modifier.width(6.dp))
            Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.tertiaryContainer) {
                Text(
                    stringResource(R.string.pkg_discount_badge, discount),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
    Text(
        stringResource(R.string.pkg_per_meal_line, perMeal, meals),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PackageEditorDialog(
    initial: MealPackageUi,
    saving: Boolean,
    onDismiss: () -> Unit,
    onSave: (MealPackageUi) -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var description by remember { mutableStateOf(initial.description) }
    var daysText by remember { mutableStateOf(initial.durationDays.toString()) }
    var weekdays by remember { mutableStateOf(initial.daysOfWeek.toSet()) }
    var slots by remember { mutableStateOf(initial.slots.toSet()) }
    var priceText by remember {
        mutableStateOf(
            listOf(MealType.BREAKFAST, MealType.LUNCH, MealType.DINNER).associateWith { (initial.slotPrices[it] ?: 0).takeIf { p -> p > 0 }?.toString().orEmpty() }
        )
    }
    var discountText by remember { mutableStateOf(if (initial.discountPercent > 0) initial.discountPercent.toString() else "") }
    var active by remember { mutableStateOf(initial.isActive) }

    val days = daysText.toIntOrNull() ?: 0
    val discount = discountText.toIntOrNull() ?: 0
    val orderedSlots = listOf(MealType.BREAKFAST, MealType.LUNCH, MealType.DINNER).filter { it in slots }
    val prices = orderedSlots.associateWith { priceText[it]?.toIntOrNull() ?: 0 }
    val base = MealPackages.basePrice(days, orderedSlots, prices)
    val finalPrice = MealPackages.finalPrice(base, discount)
    val meals = MealPackages.mealsTotal(days, orderedSlots)

    val daysOk = days in MealPackages.MIN_DAYS..MealPackages.MAX_DAYS
    val discountOk = discount in 0..MealPackages.MAX_DISCOUNT_PERCENT
    val pricesOk = orderedSlots.isNotEmpty() && prices.values.all { it in 1..2000 }
    val valid = name.isNotBlank() && daysOk && discountOk && pricesOk && weekdays.isNotEmpty()

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.92f)
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(18.dp)) {
                Text(
                    stringResource(if (initial.id.isBlank()) R.string.pkg_chef_new else R.string.pkg_chef_edit),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(60) },
                    label = { Text(stringResource(R.string.pkg_field_name)) },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = description, onValueChange = { description = it.take(300) },
                    label = { Text(stringResource(R.string.pkg_field_description)) },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(14.dp))
                Text(stringResource(R.string.pkg_field_days), fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.pkg_field_days_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(7, 10, 15, 26, 30).forEach { d ->
                        FilterChip(selected = days == d, onClick = { daysText = d.toString() }, label = { Text("$d") })
                    }
                    OutlinedTextField(
                        value = daysText,
                        onValueChange = { daysText = it.filter(Char::isDigit).take(2) },
                        singleLine = true,
                        isError = !daysOk,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.width(90.dp)
                    )
                }

                Spacer(Modifier.height(14.dp))
                Text(stringResource(R.string.pkg_field_weekdays), fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MealPackages.WEEKDAYS.forEach { wd ->
                        FilterChip(
                            selected = wd in weekdays,
                            onClick = { weekdays = if (wd in weekdays) weekdays - wd else weekdays + wd },
                            label = { Text(wd) }
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text(stringResource(R.string.pkg_field_slots), fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.pkg_field_slots_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                listOf(MealType.BREAKFAST, MealType.LUNCH, MealType.DINNER).forEach { slot ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                        FilterChip(
                            selected = slot in slots,
                            onClick = { slots = if (slot in slots) slots - slot else slots + slot },
                            label = { Text(slotLabel(slot)) },
                            modifier = Modifier.width(120.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        OutlinedTextField(
                            value = priceText[slot].orEmpty(),
                            onValueChange = { v -> priceText = priceText + (slot to v.filter(Char::isDigit).take(4)) },
                            enabled = slot in slots,
                            prefix = { Text("৳") },
                            suffix = { Text(stringResource(R.string.pkg_per_meal_suffix)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text(stringResource(R.string.pkg_field_discount), fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.pkg_field_discount_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0, 5, 10, 15, 20).forEach { d ->
                        FilterChip(selected = discount == d, onClick = { discountText = if (d == 0) "" else d.toString() }, label = { Text("$d%") })
                    }
                    OutlinedTextField(
                        value = discountText,
                        onValueChange = { discountText = it.filter(Char::isDigit).take(2) },
                        suffix = { Text("%") },
                        singleLine = true,
                        isError = !discountOk,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.width(90.dp)
                    )
                }

                Spacer(Modifier.height(14.dp))
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))) {
                    Column(Modifier.padding(12.dp).fillMaxWidth()) {
                        Text(stringResource(R.string.pkg_preview_title), fontWeight = FontWeight.SemiBold)
                        Text(
                            packageSummaryLine(days, orderedSlots, MealPackages.WEEKDAYS.filter { it in weekdays }),
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(Modifier.height(4.dp))
                        PackagePriceRow(base, discount, finalPrice, MealPackages.pricePerMeal(finalPrice, meals), meals)
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.pkg_field_active), modifier = Modifier.weight(1f))
                    Switch(checked = active, onCheckedChange = { active = it })
                }

                if (!valid) {
                    Text(
                        stringResource(R.string.pkg_invalid),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.chef_agent_reject_back))
                    }
                    TiffinButton(
                        enabled = valid && !saving,
                        onClick = {
                            onSave(
                                initial.copy(
                                    name = name.trim(),
                                    description = description.trim(),
                                    durationDays = days,
                                    daysOfWeek = MealPackages.WEEKDAYS.filter { it in weekdays },
                                    slots = orderedSlots,
                                    slotPrices = prices,
                                    discountPercent = discount,
                                    isActive = active
                                )
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.chef_meal_plan_save))
                    }
                }
            }
        }
    }
}
