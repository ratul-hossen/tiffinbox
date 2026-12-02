package com.ratulhossen.tiffinbox.ui.screens.orders

import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ratulhossen.tiffinbox.R
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.Icons
import com.ratulhossen.tiffinbox.data.firebase.FirestoreCatalogRepository
import com.ratulhossen.tiffinbox.data.CartStore
import com.ratulhossen.tiffinbox.data.firebase.AgentOrderUi
import com.ratulhossen.tiffinbox.data.firebase.FirestoreAppConfigRepository
import com.ratulhossen.tiffinbox.data.firebase.FirestoreOrderRepository
import com.ratulhossen.tiffinbox.data.model.OrderStage
import com.ratulhossen.tiffinbox.data.model.PastOrderUi
import com.ratulhossen.tiffinbox.data.model.label
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import com.ratulhossen.tiffinbox.ui.components.CountPill
import com.ratulhossen.tiffinbox.ui.components.FlatCard
import com.ratulhossen.tiffinbox.ui.components.IconBadge
import com.ratulhossen.tiffinbox.ui.components.PillChip
import com.ratulhossen.tiffinbox.ui.components.SectionHeader
import com.ratulhossen.tiffinbox.ui.components.PhotoEmptyState

/** Orders list filter pills (UI only, nothing persisted). */
private enum class OrdersFilter { ALL, ACTIVE, DELIVERED, CANCELLED }

private fun PastOrderUi.matches(filter: OrdersFilter): Boolean = when (filter) {
    OrdersFilter.ALL -> true
    OrdersFilter.ACTIVE -> status != OrderStage.DELIVERED && status != OrderStage.CANCELLED
    OrdersFilter.DELIVERED -> status == OrderStage.DELIVERED
    OrdersFilter.CANCELLED -> status == OrderStage.CANCELLED
}

private val MINI_TRACKED_STAGES = listOf(
    OrderStage.PLACED,
    OrderStage.ACCEPTED,
    OrderStage.COOKING,
    OrderStage.OUT_FOR_DELIVERY,
    OrderStage.DELIVERED
)

@Composable
fun OrdersScreen(onOrderAgain: () -> Unit = {}) {
    var orders by remember { mutableStateOf<List<PastOrderUi>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var reloadKey by remember { mutableStateOf(0) }
    var confirmCancel by remember { mutableStateOf<PastOrderUi?>(null) }
    var cancelFailed by remember { mutableStateOf(false) }
    var reorderUnavailable by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(OrdersFilter.ALL) }
    val scope = rememberCoroutineScope()
    var agentOrders by remember { mutableStateOf<List<AgentOrderUi>>(emptyList()) }
    var paymentNumber by remember { mutableStateOf(FirestoreAppConfigRepository.DEFAULT_AGENT_PAYMENT_NUMBER) }

    // Orders the customer's AI agent prepared: live, so Confirm / payment show up at once.
    DisposableEffect(Unit) {
        var known = -1
        val registration = FirestoreOrderRepository.listenMyAgentOrders { list ->
            // One left the list (verified or cancelled): refresh the history below.
            if (known >= 0 && list.size < known) reloadKey++
            known = list.size
            agentOrders = list
        }
        onDispose { registration?.remove() }
    }
    LaunchedEffect(Unit) { paymentNumber = FirestoreAppConfigRepository.config().agentPaymentNumber }

    LaunchedEffect(reloadKey) {
        val firestoreOrders = FirestoreOrderRepository.getMyOrders()
        orders = firestoreOrders
        isLoading = false
    }
    // Ticks once a second while any order is still inside its 5-minute
    // cancel window, so the countdown (and the button disappearing) is live.
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(orders) {
        while (orders.any { it.cancelMillisLeft() > 0 }) {
            delay(1000)
            now = System.currentTimeMillis()
        }
    }

    confirmCancel?.let { order ->
        AlertDialog(
            onDismissRequest = { confirmCancel = null },
            title = { Text(stringResource(R.string.orders_cancel_confirm_title)) },
            text = { Text(stringResource(R.string.orders_cancel_confirm_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmCancel = null
                    scope.launch {
                        cancelFailed = !FirestoreOrderRepository.cancelOrderByCustomer(order.id)
                        reloadKey++
                    }
                }) {
                    Text(stringResource(R.string.orders_cancel_button), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmCancel = null }) {
                    Text(stringResource(R.string.orders_cancel_keep_button))
                }
            }
        )
    }

    if (!isLoading && orders.isEmpty() && agentOrders.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            PhotoEmptyState(resId = R.drawable.empty_orders, title = stringResource(R.string.orders_empty_message))
        }
        return
    }

    val shownOrders = orders.filter { it.matches(filter) }
    LazyColumn(
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (agentOrders.isNotEmpty()) {
            item(key = "agent_orders") {
                AgentOrdersSection(agentOrders, paymentNumber)
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
        item {
            // Summary: two flat stat cells with tinted icon badges.
            FlatCard {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    OrdersStat(
                        icon = Icons.AutoMirrored.Filled.ReceiptLong,
                        label = stringResource(R.string.orders_stat_total_orders),
                        value = "${orders.size}",
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(40.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    OrdersStat(
                        icon = Icons.Filled.Payments,
                        label = stringResource(R.string.orders_stat_total_spent),
                        value = stringResource(R.string.price_tag, orders.filter { it.status != OrderStage.CANCELLED }.sumOf { it.total }),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            if (reorderUnavailable) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    stringResource(R.string.orders_reorder_unavailable),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (cancelFailed) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    stringResource(R.string.orders_cancel_failed),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            SectionHeader(
                title = stringResource(R.string.orders_history_title),
                trailing = { CountPill("${shownOrders.size}") }
            )
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(OrdersFilter.entries.toList()) { f ->
                    PillChip(
                        label = stringResource(
                            when (f) {
                                OrdersFilter.ALL -> R.string.orders_filter_all
                                OrdersFilter.ACTIVE -> R.string.orders_filter_active
                                OrdersFilter.DELIVERED -> R.string.orders_filter_delivered
                                OrdersFilter.CANCELLED -> R.string.orders_filter_cancelled
                            }
                        ),
                        selected = filter == f,
                        onClick = { filter = f }
                    )
                }
            }
        }
        if (shownOrders.isEmpty() && orders.isNotEmpty()) {
            item(key = "filter_empty") {
                Text(
                    stringResource(R.string.orders_filter_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
        items(shownOrders, key = { it.id }) { order ->
            OrderRow(
                order,
                now = now,
                onCancel = { confirmCancel = order },
                onOrderAgain = {
                    // Refill the cart with the same dishes (whatever is still on
                    // the menu) and go straight to it - one tap.
                    scope.launch {
                        val menu = FirestoreCatalogRepository.getMealsForChef(order.chefId).associateBy { it.id }
                        val again = order.mealQuantities.mapNotNull { (id, qty) -> menu[id]?.let { it to qty } }
                        if (again.isEmpty()) {
                            reorderUnavailable = true
                        } else {
                            CartStore.clear()
                            again.forEach { (meal, qty) ->
                                CartStore.add(meal, if (meal.availableQuantity > 0) qty.coerceAtMost(meal.availableQuantity) else qty)
                            }
                            onOrderAgain()
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun OrderRow(order: PastOrderUi, now: Long, onCancel: () -> Unit, onOrderAgain: () -> Unit) {
    FlatCard {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(order.chefEmoji, fontSize = 24.sp)
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        order.chefName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Text(
                        order.placedOn,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                StatusChip(order.status)
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                order.itemsSummary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.orders_total_label),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    stringResource(R.string.price_tag, order.total),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            if (order.status == OrderStage.DELIVERED || order.status == OrderStage.CANCELLED) {
                if (order.status == OrderStage.CANCELLED && order.cancelReason.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        cancelReasonText(order),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (order.pointsEarned > 0) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.orders_points_earned, order.pointsEarned),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                if (order.mealQuantities.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onOrderAgain,
                        modifier = Modifier.fillMaxWidth(),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(Icons.Filled.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.orders_order_again))
                    }
                }
            } else {
                MiniProgressTimeline(order.status)
                if (order.estimatedDeliveryAt > 0) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        if (order.scheduledFor > 0) stringResource(
                            R.string.checkout_preorder_for,
                            java.text.SimpleDateFormat("EEE d MMM, h:mm a", java.util.Locale.getDefault())
                                .format(java.util.Date(order.scheduledFor))
                        ) else stringResource(
                            R.string.orders_eta,
                            java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault())
                                .format(java.util.Date(order.estimatedDeliveryAt))
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            // Money owed back: a cancelled paid agent order, or an overpayment.
            refundLineText(order)?.let { refundText ->
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    refundText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (order.refundStatus == "refunded") MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.tertiary
                )
            }
            val cancelLeft = order.cancelMillisLeft(now)
            if (cancelLeft > 0) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.orders_cancel_window_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onCancel) {
                        val secs = (cancelLeft / 1000).toInt()
                        Text(
                            stringResource(R.string.orders_cancel_with_timer, secs / 60, secs % 60),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            } else if (order.status == OrderStage.PLACED) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    stringResource(R.string.orders_waiting_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Why an order was cancelled. Agent orders have their own cases
 * (docs/AGENT_PAYMENTS.md): never confirmed / paid in time, payment rejected
 * by TiffinBox, or - once paid - the kitchen rejecting it or not accepting it
 * within 12 h (both of which mean a refund).
 */
@Composable
private fun cancelReasonText(order: PastOrderUi): String {
    val paidAgent = order.viaAgent && order.paid
    return when (order.cancelReason) {
        "payment_rejected" ->
            if (order.rejectReason.isNotBlank()) stringResource(R.string.orders_cancel_reason_payment_rejected_with, order.rejectReason)
            else stringResource(R.string.orders_cancel_reason_payment_rejected)
        "chef_timeout" -> stringResource(R.string.orders_cancel_reason_chef_timeout_paid)
        "auto_expired" -> stringResource(
            when {
                paidAgent -> R.string.orders_cancel_reason_chef_timeout_paid
                order.viaAgent -> R.string.orders_cancel_reason_agent_unpaid
                else -> R.string.orders_cancel_reason_expired
            }
        )
        "chef" -> stringResource(if (paidAgent) R.string.orders_cancel_reason_chef_paid else R.string.orders_cancel_reason_other)
        "customer" -> stringResource(R.string.orders_cancel_reason_customer)
        else -> stringResource(R.string.orders_cancel_reason_other)
    }
}

/** "৳X refund due" / "৳X refunded (TrxID …)", or null when no money is owed back. */
@Composable
private fun refundLineText(order: PastOrderUi): String? {
    if (order.refundAmount <= 0) return null
    return when (order.refundStatus) {
        "due" -> stringResource(R.string.orders_refund_due, order.refundAmount)
        "refunded" ->
            if (order.refundTrxId.isNotBlank()) stringResource(R.string.orders_refunded, order.refundAmount, order.refundTrxId)
            else stringResource(R.string.orders_refunded_no_trx, order.refundAmount)
        else -> null
    }
}

@Composable
private fun MiniProgressTimeline(status: OrderStage) {
    val currentIndex = MINI_TRACKED_STAGES.indexOf(status).coerceAtLeast(0)
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MINI_TRACKED_STAGES.forEachIndexed { index, _ ->
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(
                            if (index <= currentIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            CircleShape
                        )
                )
                if (index != MINI_TRACKED_STAGES.lastIndex) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(2.dp)
                            .background(if (index < currentIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusChip(status: OrderStage) {
    val scheme = MaterialTheme.colorScheme
    val (containerColor, contentColor) = when (status) {
        OrderStage.DELIVERED -> com.ratulhossen.tiffinbox.ui.theme.SuccessGreen.copy(alpha = 0.14f) to com.ratulhossen.tiffinbox.ui.theme.SuccessGreen
        OrderStage.CANCELLED -> scheme.errorContainer to scheme.onErrorContainer
        else -> scheme.primaryContainer to scheme.onPrimaryContainer
    }
    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = CircleShape
    ) {
        Text(
            status.label(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun OrdersStat(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        IconBadge(icon)
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Text(
                value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
