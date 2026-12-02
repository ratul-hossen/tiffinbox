package com.ratulhossen.tiffinbox.ui.screens.subscription

import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ratulhossen.tiffinbox.R
import com.ratulhossen.tiffinbox.data.firebase.FirestoreSubscriptionRepository
import com.ratulhossen.tiffinbox.data.model.SubscriptionStatus
import com.ratulhossen.tiffinbox.data.model.SubscriptionUi
import com.ratulhossen.tiffinbox.data.model.label
import com.ratulhossen.tiffinbox.domain.MealPackages
import com.ratulhossen.tiffinbox.ui.components.cardEdge
import com.ratulhossen.tiffinbox.ui.screens.chefside.DeliveryLog
import com.ratulhossen.tiffinbox.ui.screens.chefside.packageSummaryLine
import com.ratulhossen.tiffinbox.ui.screens.chefside.slotLabel
import kotlinx.coroutines.launch

private enum class SubFilter { RUNNING, WAITING, ENDED, ALL }

/**
 * The customer's meal plans: running ones first, with a search box (kitchen,
 * package, TrxID, status) and filters Running / Waiting / Ended / All. A
 * package plan shows its dates, today's meals and the delivery log.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MySubscriptionsScreen(onBack: () -> Unit, onFindPlans: () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var subscriptions by remember { mutableStateOf<List<SubscriptionUi>?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(SubFilter.RUNNING) }
    var cancelling by remember { mutableStateOf<SubscriptionUi?>(null) }

    suspend fun reload() { subscriptions = FirestoreSubscriptionRepository.getMySubscriptions() }
    LaunchedEffect(Unit) { reload() }

    val all = subscriptions.orEmpty()
    fun isWaiting(s: SubscriptionUi) = s.status == SubscriptionStatus.PAYMENT_SUBMITTED || s.status == SubscriptionStatus.PENDING_APPROVAL
    fun isEnded(s: SubscriptionUi) = s.status == SubscriptionStatus.COMPLETED || s.status == SubscriptionStatus.CANCELLED
    val counts = mapOf(
        SubFilter.RUNNING to all.count { it.status == SubscriptionStatus.ACTIVE },
        SubFilter.WAITING to all.count(::isWaiting),
        SubFilter.ENDED to all.count(::isEnded),
        SubFilter.ALL to all.size
    )
    val q = query.trim().lowercase()
    val shown = all.filter {
        when (filter) {
            SubFilter.RUNNING -> it.status == SubscriptionStatus.ACTIVE
            SubFilter.WAITING -> isWaiting(it)
            SubFilter.ENDED -> isEnded(it)
            SubFilter.ALL -> true
        }
    }.filter {
        q.isEmpty() || listOf(it.chefName, it.packageName, it.paymentTransactionId, it.status, it.mealType, it.scheduleSummary, it.startDate)
            .any { f -> f.lowercase().contains(q) }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = { Text(stringResource(R.string.my_subscriptions_title)) },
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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    placeholder = { Text(stringResource(R.string.my_subs_search)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SubFilter.entries.forEach { f ->
                        val label = when (f) {
                            SubFilter.RUNNING -> R.string.my_subs_filter_running
                            SubFilter.WAITING -> R.string.my_subs_filter_waiting
                            SubFilter.ENDED -> R.string.my_subs_filter_ended
                            SubFilter.ALL -> R.string.my_subs_filter_all
                        }
                        FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(stringResource(label, counts[f] ?: 0)) })
                    }
                }
            }
            if (subscriptions == null) {
                item { Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            } else if (shown.isEmpty()) {
                item {
                    Column(Modifier.fillMaxWidth().padding(top = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.my_subscriptions_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = onFindPlans) { Text(stringResource(R.string.my_subs_find_plans)) }
                    }
                }
            }
            items(shown, key = { it.id }) { sub ->
                SubscriptionCard(sub, onCancel = { cancelling = sub })
            }
        }
    }

    cancelling?.let { sub ->
        AlertDialog(
            onDismissRequest = { cancelling = null },
            title = { Text(stringResource(R.string.my_subscriptions_cancel_button)) },
            text = { Text(stringResource(R.string.my_subs_cancel_body)) },
            confirmButton = {
                TextButton(onClick = {
                    cancelling = null
                    scope.launch {
                        if (FirestoreSubscriptionRepository.cancelPendingByCustomer(sub)) reload()
                        else Toast.makeText(context, context.getString(R.string.pkg_action_failed), Toast.LENGTH_SHORT).show()
                    }
                }) { Text(stringResource(R.string.my_subscriptions_cancel_button), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { cancelling = null }) { Text(stringResource(R.string.chef_agent_reject_back)) } }
        )
    }
}

@Composable
private fun SubscriptionCard(sub: SubscriptionUi, onCancel: () -> Unit) {
    val (statusText, statusColor) = when (sub.status) {
        SubscriptionStatus.ACTIVE -> stringResource(R.string.my_subs_status_active) to MaterialTheme.colorScheme.primary
        SubscriptionStatus.PAYMENT_SUBMITTED -> stringResource(R.string.my_subs_status_payment) to MaterialTheme.colorScheme.tertiary
        SubscriptionStatus.PENDING_APPROVAL -> stringResource(R.string.my_subs_status_pending) to MaterialTheme.colorScheme.tertiary
        SubscriptionStatus.COMPLETED -> stringResource(R.string.my_subs_status_completed) to MaterialTheme.colorScheme.onSurfaceVariant
        else -> stringResource(R.string.my_subs_status_cancelled) to MaterialTheme.colorScheme.error
    }
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = cardEdge(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(sub.chefName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Surface(shape = MaterialTheme.shapes.small, color = statusColor.copy(alpha = 0.14f)) {
                    Text(statusText, color = statusColor, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                }
            }
            if (sub.isPackage) {
                Text(sub.packageName, fontWeight = FontWeight.SemiBold)
                Text(
                    packageSummaryLine(sub.durationDays, sub.slots, sub.daysOfWeek),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    stringResource(R.string.pkg_dates_line, sub.startDate, sub.deliveryDates.lastOrNull().orEmpty()),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    stringResource(R.string.my_subscriptions_plan_summary, sub.plan.label(), sub.mealsPerWeek),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (sub.scheduleSummary.isNotBlank()) {
                    Text("🗓️ " + sub.scheduleSummary, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.price_tag, sub.totalPrice) +
                    if (sub.paymentTransactionId.isNotBlank()) " · TrxID ${sub.paymentTransactionId}" else "",
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )

            when (sub.status) {
                SubscriptionStatus.PAYMENT_SUBMITTED -> Text(
                    stringResource(R.string.my_subs_waiting_chef),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.tertiary
                )
                SubscriptionStatus.CANCELLED -> if (sub.cancelReason == SubscriptionStatus.PAYMENT_NOT_RECEIVED) {
                    Text(
                        stringResource(R.string.my_subs_payment_not_found) + if (sub.chefCancelNote.isNotBlank()) " \"${sub.chefCancelNote}\"" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            if (sub.isPackage && (sub.status == SubscriptionStatus.ACTIVE || sub.status == SubscriptionStatus.COMPLETED)) {
                val today = MealPackages.todayKey()
                if (sub.status == SubscriptionStatus.ACTIVE && today in sub.deliveryDates) {
                    val labels = sub.slots.associateWith { slotLabel(it) }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.my_subs_today) + " " + sub.slots.joinToString(" · ") { slot ->
                            (if (MealPackages.slotKey(today, slot) in sub.deliveredSlots) "✓ " else "⏳ ") + labels[slot].orEmpty()
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                } else if (sub.status == SubscriptionStatus.ACTIVE) {
                    sub.deliveryDates.firstOrNull { it > today }?.let { next ->
                        Text(stringResource(R.string.my_subs_next, next), style = MaterialTheme.typography.bodySmall)
                    }
                }
                Spacer(Modifier.height(6.dp))
                DeliveryLog(sub, editable = false, busy = false) { _, _, _ -> }
            }

            if (sub.status == SubscriptionStatus.PAYMENT_SUBMITTED || sub.status == SubscriptionStatus.PENDING_APPROVAL) {
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.my_subscriptions_cancel_button))
                }
            }
        }
    }
}
