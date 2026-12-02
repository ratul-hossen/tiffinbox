package com.ratulhossen.tiffinbox.ui.screens.chefside

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.unit.dp
import com.ratulhossen.tiffinbox.R
import com.ratulhossen.tiffinbox.data.firebase.FirestoreSubscriptionRepository
import com.ratulhossen.tiffinbox.data.model.SubscriptionStatus
import com.ratulhossen.tiffinbox.data.model.SubscriptionUi
import com.ratulhossen.tiffinbox.domain.MealPackages
import com.ratulhossen.tiffinbox.ui.components.cardEdge
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Chef side: customers on this kitchen's packages.
 *  - Payment to check: the customer sent the money to the chef's own
 *    bKash/Nagad; the chef looks for it in their app and accepts or rejects.
 *  - Today: every meal due today, ticked off as it is delivered.
 *  - Running / Finished: each plan with its day-by-day delivery log.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChefPackageSubscribersScreen(
    chefId: String,
    onBack: () -> Unit,
    onOpenChat: (customerId: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var subs by remember { mutableStateOf<List<SubscriptionUi>?>(null) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var rejecting by remember { mutableStateOf<SubscriptionUi?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }

    suspend fun reload() {
        subs = FirestoreSubscriptionRepository.getChefSubscriptions(chefId).filter { it.isPackage }
    }
    LaunchedEffect(chefId) { reload() }

    val today = MealPackages.todayKey()
    val all = subs.orEmpty()
    val toCheck = all.filter { it.status == SubscriptionStatus.PAYMENT_SUBMITTED }
    val running = all.filter { it.status == SubscriptionStatus.ACTIVE }
    val dueToday = running.filter { today in it.deliveryDates }
    val finished = all.filter { it.status == SubscriptionStatus.COMPLETED }

    fun update(sub: SubscriptionUi, op: suspend () -> Boolean) {
        busy = sub.id
        scope.launch {
            val ok = op()
            busy = null
            if (ok) reload()
            else Toast.makeText(context, context.getString(R.string.pkg_action_failed), Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = { Text(stringResource(R.string.pkg_subs_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.content_description_back))
                    }
                }
            )
        }
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            ScrollableTabRow(selectedTabIndex = tab, edgePadding = 12.dp, containerColor = Color.Transparent) {
                listOf(
                    stringResource(R.string.pkg_subs_tab_check, toCheck.size),
                    stringResource(R.string.pkg_subs_tab_today, dueToday.size),
                    stringResource(R.string.pkg_subs_tab_running, running.size),
                    stringResource(R.string.pkg_subs_tab_finished, finished.size)
                ).forEachIndexed { i, label ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text(label) })
                }
            }
            if (subs == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                return@Column
            }
            val list = when (tab) {
                0 -> toCheck
                1 -> dueToday
                2 -> running
                else -> finished
            }
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (list.isEmpty()) {
                    item {
                        Text(
                            stringResource(R.string.pkg_subs_empty),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 24.dp)
                        )
                    }
                }
                items(list, key = { it.id }) { sub ->
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        border = cardEdge(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Text(sub.customerName.ifBlank { stringResource(R.string.pkg_customer) }, fontWeight = FontWeight.Bold)
                            Text(
                                "${sub.packageName} · ${packageSummaryLine(sub.durationDays, sub.slots, sub.daysOfWeek)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                stringResource(R.string.pkg_dates_line, sub.startDate, sub.deliveryDates.lastOrNull().orEmpty()),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (sub.deliveryAddress.isNotBlank()) {
                                Text("📍 ${sub.deliveryAddress}", style = MaterialTheme.typography.labelSmall)
                            }
                            if (sub.customerPhone.isNotBlank()) {
                                Text("📞 ${sub.customerPhone}", style = MaterialTheme.typography.labelSmall)
                            }
                            Spacer(Modifier.height(8.dp))
                            when (tab) {
                                0 -> PaymentCheckBlock(
                                    sub = sub,
                                    busy = busy == sub.id,
                                    onAccept = { update(sub) { FirestoreSubscriptionRepository.acceptPackagePayment(sub) } },
                                    onReject = { rejecting = sub }
                                )
                                1 -> TodayBlock(sub, today, busy == sub.id) { slot, done ->
                                    update(sub) { FirestoreSubscriptionRepository.setDelivered(sub, today, slot, done) }
                                }
                                else -> DeliveryLog(sub, editable = tab == 2, busy = busy == sub.id) { date, slot, done ->
                                    update(sub) { FirestoreSubscriptionRepository.setDelivered(sub, date, slot, done) }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            TextButton(onClick = { onOpenChat(sub.customerId) }) {
                                Text(stringResource(R.string.pkg_open_chat))
                            }
                        }
                    }
                }
            }
        }
    }

    rejecting?.let { sub ->
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { rejecting = null },
            title = { Text(stringResource(R.string.chef_agent_reject_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.chef_agent_reject_body, sub.paymentTransactionId))
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it.take(200) },
                        label = { Text(stringResource(R.string.chef_agent_reject_note)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            rejecting = null
                            update(sub) { FirestoreSubscriptionRepository.rejectPackage(sub, noPayment = true, note = note) }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.chef_agent_reject_no_payment)) }
                    OutlinedButton(
                        onClick = {
                            rejecting = null
                            update(sub) { FirestoreSubscriptionRepository.rejectPackage(sub, noPayment = false, note = note) }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.chef_agent_reject_cant_make)) }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { rejecting = null }) { Text(stringResource(R.string.chef_agent_reject_back)) } }
        )
    }
}

@Composable
private fun PaymentCheckBlock(sub: SubscriptionUi, busy: Boolean, onAccept: () -> Unit, onReject: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    val method = if (sub.paymentMethod == "NAGAD") "Nagad" else "bKash"
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f))) {
        Column(Modifier.padding(12.dp).fillMaxWidth()) {
            Text(stringResource(R.string.chef_agent_check_title, method), fontWeight = FontWeight.SemiBold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.chef_agent_check_trx, sub.paymentTransactionId),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { clipboard.setText(AnnotatedString(sub.paymentTransactionId)) }) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = stringResource(R.string.chef_agent_check_copy))
                }
            }
            if (sub.paymentSenderLast4.isNotBlank()) Text(stringResource(R.string.chef_agent_check_from, sub.paymentSenderLast4))
            Text(stringResource(R.string.chef_agent_check_amount, sub.totalPrice), fontWeight = FontWeight.Bold)
            if (sub.paymentSubmittedAt > 0) {
                Text(
                    stringResource(
                        R.string.chef_agent_check_time,
                        SimpleDateFormat("d MMM, h:mm a", Locale.getDefault()).format(Date(sub.paymentSubmittedAt))
                    ),
                    style = MaterialTheme.typography.labelSmall
                )
            }
            Text(
                stringResource(R.string.chef_agent_check_hint, method),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onAccept, enabled = !busy, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.chef_agent_accept_paid))
        }
        OutlinedButton(onClick = onReject, enabled = !busy, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.pkg_reject))
        }
    }
}

@Composable
private fun TodayBlock(sub: SubscriptionUi, today: String, busy: Boolean, onToggle: (String, Boolean) -> Unit) {
    Text(
        stringResource(R.string.pkg_progress_line, sub.deliveredCount, sub.totalMealsInPlan),
        style = MaterialTheme.typography.labelMedium
    )
    LinearProgressIndicator(
        progress = { if (sub.totalMealsInPlan > 0) sub.deliveredCount.toFloat() / sub.totalMealsInPlan else 0f },
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
    )
    sub.slots.forEach { slot ->
        val done = MealPackages.slotKey(today, slot) in sub.deliveredSlots
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = done, enabled = !busy, onCheckedChange = { onToggle(slot, it) })
            Text(
                if (done) stringResource(R.string.pkg_slot_delivered, slotLabel(slot)) else stringResource(R.string.pkg_slot_mark, slotLabel(slot))
            )
        }
    }
}

/** Every delivery date of a plan with a tick per slot (editable while it runs). */
@Composable
fun DeliveryLog(
    sub: SubscriptionUi,
    editable: Boolean,
    busy: Boolean,
    onToggle: (date: String, slot: String, done: Boolean) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val today = MealPackages.todayKey()
    Text(
        stringResource(R.string.pkg_progress_line, sub.deliveredCount, sub.totalMealsInPlan),
        style = MaterialTheme.typography.labelMedium
    )
    LinearProgressIndicator(
        progress = { if (sub.totalMealsInPlan > 0) sub.deliveredCount.toFloat() / sub.totalMealsInPlan else 0f },
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
    )
    TextButton(onClick = { expanded = !expanded }, contentPadding = PaddingValues(0.dp)) {
        Text(stringResource(if (expanded) R.string.pkg_log_hide else R.string.pkg_log_show))
    }
    if (expanded) {
        sub.deliveryDates.forEach { date ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    date + if (date == today) " ←" else "",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (date == today) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.width(104.dp)
                )
                sub.slots.forEach { slot ->
                    val done = MealPackages.slotKey(date, slot) in sub.deliveredSlots
                    val canEdit = editable && !busy && date <= today
                    FilterChip(
                        selected = done,
                        enabled = canEdit || done,
                        onClick = { if (canEdit) onToggle(date, slot, !done) },
                        label = { Text((if (done) "✓ " else "") + slotLabel(slot), style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.padding(end = 4.dp)
                    )
                }
            }
        }
    }
}
