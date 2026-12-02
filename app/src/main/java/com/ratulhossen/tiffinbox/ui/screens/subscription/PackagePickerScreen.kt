package com.ratulhossen.tiffinbox.ui.screens.subscription

import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ratulhossen.tiffinbox.R
import com.ratulhossen.tiffinbox.data.firebase.FirebaseAuthRepository
import com.ratulhossen.tiffinbox.data.firebase.FirestoreCatalogRepository
import com.ratulhossen.tiffinbox.data.firebase.FirestoreMealPackageRepository
import com.ratulhossen.tiffinbox.data.firebase.FirestoreSubscriptionRepository
import com.ratulhossen.tiffinbox.data.firebase.FirestoreUserRepository
import com.ratulhossen.tiffinbox.data.model.ChefUi
import com.ratulhossen.tiffinbox.data.model.MealPackageUi
import com.ratulhossen.tiffinbox.data.model.SubscriptionUi
import com.ratulhossen.tiffinbox.domain.MealPackages
import com.ratulhossen.tiffinbox.ui.components.TiffinButton
import com.ratulhossen.tiffinbox.ui.components.cardEdge
import com.ratulhossen.tiffinbox.ui.screens.chefside.PackagePriceRow
import com.ratulhossen.tiffinbox.ui.screens.chefside.packageSummaryLine
import kotlinx.coroutines.launch

private val TRX_PATTERN = Regex("^[A-Z0-9]{8,12}$")
private const val DAY_MS = 24L * 60 * 60 * 1000

/**
 * Customer side: pick one of the kitchen's own packages, choose a start day,
 * pay the kitchen's bKash/Nagad and give the TrxID. The chef checks the money
 * in their own app and accepts; the plan then runs until its last meal day.
 * Kitchens can still take a custom plan request (the older day-by-day builder).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PackagePickerScreen(
    chefId: String,
    preselectedPackageId: String,
    onBack: () -> Unit,
    onCustomPlan: () -> Unit,
    onDone: () -> Unit,
    onOpenChat: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var chef by remember { mutableStateOf<ChefUi?>(null) }
    var packages by remember { mutableStateOf<List<MealPackageUi>?>(null) }
    var existing by remember { mutableStateOf<SubscriptionUi?>(null) }
    var selectedId by rememberSaveable { mutableStateOf(preselectedPackageId) }
    var startOffset by rememberSaveable { mutableIntStateOf(1) }
    var address by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var method by rememberSaveable { mutableStateOf("BKASH") }
    var trx by rememberSaveable { mutableStateOf("") }
    var last4 by rememberSaveable { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }

    LaunchedEffect(chefId) {
        chef = FirestoreCatalogRepository.getChef(chefId)
        packages = FirestoreMealPackageRepository.getForChef(chefId, activeOnly = true)
        val uid = FirebaseAuthRepository.currentUser?.uid
        if (uid != null) {
            existing = FirestoreSubscriptionRepository.getCustomerActiveSubscriptionForChef(uid, chefId)
            FirestoreUserRepository.getProfile(uid)?.let {
                if (address.isBlank()) address = it.address
                if (phone.isBlank()) phone = it.phoneNumber
            }
        }
        chef?.let { if (it.bkashNumber.isBlank() && it.nagadNumber.isNotBlank()) method = "NAGAD" }
        if (selectedId.isBlank()) selectedId = packages?.firstOrNull()?.id.orEmpty()
    }

    val selected = packages?.firstOrNull { it.id == selectedId }
    val startMillis = System.currentTimeMillis() + startOffset * DAY_MS
    val dates = selected?.let { MealPackages.deliveryDates(startMillis, it.durationDays, it.daysOfWeek) }.orEmpty()
    val payTo = if (method == "NAGAD") chef?.nagadNumber.orEmpty() else chef?.bkashNumber.orEmpty()
    val hasNumbers = chef?.bkashNumber?.isNotBlank() == true || chef?.nagadNumber?.isNotBlank() == true
    val trxOk = TRX_PATTERN.matches(trx.trim().uppercase())
    val last4Ok = last4.length == 4 && last4.all(Char::isDigit)
    val canSubmit = selected != null && dates.isNotEmpty() && address.isNotBlank() && hasNumbers &&
        payTo.isNotBlank() && trxOk && last4Ok && existing == null && !submitting

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = { Text(stringResource(R.string.subscribe_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.content_description_back))
                    }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(
                stringResource(R.string.subscribe_header, chef?.kitchenName.orEmpty()),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            if (chef?.mealPlanDescription?.isNotBlank() == true) {
                Text(chef!!.mealPlanDescription, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            val list = packages
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.pkg_pick_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            when {
                list == null -> CircularProgressIndicator()
                list.isEmpty() -> Text(stringResource(R.string.pkg_pick_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> list.forEach { pkg ->
                    val isSel = pkg.id == selectedId
                    Surface(
                        onClick = { selectedId = pkg.id },
                        shape = MaterialTheme.shapes.large,
                        color = if (isSel) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface,
                        border = if (isSel) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else cardEdge(),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                    ) {
                        Row(Modifier.padding(14.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(pkg.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    packageSummaryLine(pkg.durationDays, pkg.slots, pkg.daysOfWeek),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (pkg.description.isNotBlank()) Text(pkg.description, style = MaterialTheme.typography.bodySmall)
                                Spacer(Modifier.height(6.dp))
                                PackagePriceRow(pkg.basePrice, pkg.discountPercent, pkg.price, pkg.pricePerMeal, pkg.mealsTotal)
                            }
                            if (isSel) Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            if (chef?.mealPlanEnabled != false) {
                TextButton(onClick = onCustomPlan) { Text(stringResource(R.string.pkg_custom_plan_link)) }
            }

            existing?.let { sub ->
                Spacer(Modifier.height(8.dp))
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f))) {
                    Column(Modifier.padding(14.dp)) {
                        Text(stringResource(R.string.pkg_existing_title), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                        Text(stringResource(R.string.pkg_existing_body, sub.packageName.ifBlank { sub.plan.name }, sub.status))
                        TextButton(onClick = { onOpenChat(chefId) }) { Text(stringResource(R.string.pkg_open_chat)) }
                    }
                }
            }

            if (selected != null && existing == null) {
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.pkg_start_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..7).forEach { off ->
                        val ms = System.currentTimeMillis() + off * DAY_MS
                        val cal = MealPackages.dayStart(ms)
                        FilterChip(
                            selected = startOffset == off,
                            onClick = { startOffset = off },
                            label = { Text("${MealPackages.weekdayCode(cal)} ${MealPackages.dateKey(cal).substring(5)}") }
                        )
                    }
                }
                if (dates.isNotEmpty()) {
                    Text(
                        stringResource(R.string.pkg_dates_line, dates.first(), dates.last()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = address, onValueChange = { address = it },
                    label = { Text(stringResource(R.string.pkg_address)) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = phone, onValueChange = { phone = it },
                    label = { Text(stringResource(R.string.pkg_phone)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.pkg_pay_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (!hasNumbers) {
                    Text(stringResource(R.string.pkg_pay_no_number), color = MaterialTheme.colorScheme.error)
                } else {
                    Text(
                        stringResource(R.string.pkg_pay_steps, selected.price),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (chef?.bkashNumber?.isNotBlank() == true) {
                            FilterChip(selected = method == "BKASH", onClick = { method = "BKASH" }, label = { Text("bKash") })
                        }
                        if (chef?.nagadNumber?.isNotBlank() == true) {
                            FilterChip(selected = method == "NAGAD", onClick = { method = "NAGAD" }, label = { Text("Nagad") })
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            (if (method == "NAGAD") "Nagad " else "bKash ") + payTo,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium
                        )
                        IconButton(onClick = { clipboard.setText(AnnotatedString(payTo)) }) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = stringResource(R.string.chef_agent_check_copy))
                        }
                    }
                    OutlinedTextField(
                        value = trx,
                        onValueChange = { trx = it.uppercase().filter(Char::isLetterOrDigit).take(12) },
                        label = { Text(stringResource(R.string.pkg_trx)) },
                        isError = trx.isNotBlank() && !trxOk,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = last4,
                        onValueChange = { last4 = it.filter(Char::isDigit).take(4) },
                        label = { Text(stringResource(R.string.pkg_last4)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(Modifier.height(16.dp))
                TiffinButton(
                    enabled = canSubmit,
                    onClick = {
                        submitting = true
                        scope.launch {
                            val id = FirestoreSubscriptionRepository.subscribeToPackage(
                                pkg = selected,
                                chefName = chef?.kitchenName.orEmpty(),
                                startMillis = startMillis,
                                deliveryAddress = address.trim(),
                                customerPhone = phone.trim(),
                                paymentMethod = method,
                                payTo = payTo,
                                transactionId = trx,
                                senderLast4 = last4
                            )
                            submitting = false
                            if (id != null) done = true
                            else Toast.makeText(context, context.getString(R.string.pkg_action_failed), Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                ) {
                    Text(if (submitting) "…" else stringResource(R.string.pkg_submit, selected.price))
                }
                Text(
                    stringResource(R.string.pkg_submit_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp, bottom = 24.dp)
                )
            }
        }
    }

    if (done) {
        AlertDialog(
            onDismissRequest = { done = false; onDone() },
            title = { Text(stringResource(R.string.pkg_done_title)) },
            text = { Text(stringResource(R.string.pkg_done_body)) },
            confirmButton = { Button(onClick = { done = false; onDone() }) { Text(stringResource(R.string.pkg_done_button)) } }
        )
    }
}
