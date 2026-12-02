package com.ratulhossen.tiffinbox.ui.screens.chefside

import com.ratulhossen.tiffinbox.ui.components.TiffinLottie
import com.ratulhossen.tiffinbox.data.model.MealUi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.RestaurantMenu
import com.ratulhossen.tiffinbox.data.model.MealType
import androidx.compose.foundation.horizontalScroll
import com.ratulhossen.tiffinbox.data.model.SubscriptionPlan
import com.ratulhossen.tiffinbox.data.model.label
import com.ratulhossen.tiffinbox.ui.components.TiffinButton
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Edit
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.ratulhossen.tiffinbox.R
import com.ratulhossen.tiffinbox.data.firebase.FirestoreCatalogRepository
import com.ratulhossen.tiffinbox.data.firebase.FirestoreChefRepository
import com.ratulhossen.tiffinbox.data.firebase.FirestoreDeliveryApplicationRepository
import com.ratulhossen.tiffinbox.data.firebase.FirestoreOrderRepository
import com.ratulhossen.tiffinbox.data.firebase.FirestoreSubscriptionRepository
import com.ratulhossen.tiffinbox.data.model.ChefOrderUi
import com.ratulhossen.tiffinbox.data.model.ChefVideoUi
import com.ratulhossen.tiffinbox.data.model.SubscriptionUi
import com.ratulhossen.tiffinbox.data.model.SubscriptionStatus
import com.ratulhossen.tiffinbox.data.model.EarningsSummary
import com.ratulhossen.tiffinbox.domain.DemandForecastEngine
import com.ratulhossen.tiffinbox.ui.components.Base64Thumbnail
import com.ratulhossen.tiffinbox.ui.components.EarningsChart
import com.ratulhossen.tiffinbox.ui.components.StatTile
import com.ratulhossen.tiffinbox.ui.components.formatDistanceKm
import com.ratulhossen.tiffinbox.util.haversineKm
import com.ratulhossen.tiffinbox.util.ImageCompressor
import kotlinx.coroutines.launch
import com.ratulhossen.tiffinbox.ui.components.TiffinButton
import com.ratulhossen.tiffinbox.ui.components.FullBleedPhoto
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

@Composable
fun ChefDashboardScreen(
    chefId: String,
    onLogout: () -> Unit,
    onManageMenu: () -> Unit,
    onOpenMessages: () -> Unit,
    onOpenNotifications: () -> Unit = {},
    onEditProfile: () -> Unit = {},
    onOpenCoupons: () -> Unit = {},
    onOpenDeliveryOption: () -> Unit = {},
    onOpenVerification: () -> Unit = {},
    /** Opens the existing chef<->customer chat thread for an order's customer. */
    onOpenChat: (String) -> Unit = {},
    onOpenMealPackages: () -> Unit = {},
    onOpenPackageSubscribers: () -> Unit = {}
) {
    var available by remember { mutableStateOf(true) }
    var orders by remember { mutableStateOf<List<ChefOrderUi>>(emptyList()) }
    var preOrders by remember { mutableStateOf<List<ChefOrderUi>>(emptyList()) }
    var activeOrders by remember { mutableStateOf<List<ChefOrderUi>>(emptyList()) }
    // The AI agent order whose Reject dialog is open (payment not found vs. can't make it).
    var rejectingAgentOrder by remember { mutableStateOf<ChefOrderUi?>(null) }
    var earnings by remember { mutableStateOf<EarningsSummary?>(null) }
    var forecastPlates by remember { mutableStateOf<Int?>(null) }
    var subscribers by remember { mutableStateOf<List<SubscriptionUi>>(emptyList()) }
    // Package plans (meal_packages): payments to check / running, shown on the Meal packages card.
    var packageToCheck by remember { mutableStateOf(0) }
    var packageRunning by remember { mutableStateOf(0) }
    var kitchenName by remember { mutableStateOf<String?>(null) }
    var isApproved by remember { mutableStateOf<Boolean?>(null) }
    var isRejected by remember { mutableStateOf(false) }
    var deliveryMode by remember { mutableStateOf("self") }
    var deliveryUntil by remember { mutableStateOf(0L) }
    var kitchenPhotoBase64 by remember { mutableStateOf("") }
    // The kitchen's own point, so each order can show how far it has to go.
    var kitchenLat by remember { mutableStateOf(0.0) }
    var kitchenLng by remember { mutableStateOf(0.0) }
    // The chef's own full menu (incl. switched-off meals) - feeds the
    // "complete your kitchen" suggestions below.
    var myMeals by remember { mutableStateOf<List<MealUi>?>(null) }
    var isUploadingPhoto by remember { mutableStateOf(false) }
    var videos by remember { mutableStateOf<List<ChefVideoUi>>(emptyList()) }
    var videoUrl by remember { mutableStateOf("") }
    var videoCaption by remember { mutableStateOf("") }
    var mealPlanEnabled by remember { mutableStateOf(true) }
    var mealPlanDescription by remember { mutableStateOf("") }
    var mealPlanPriceMin by remember { mutableStateOf("") }
    var mealPlanPriceMax by remember { mutableStateOf("") }
    var mealPlanPackages by remember { mutableStateOf(listOf("WEEKLY", "DAYS_10", "DAYS_15", "MONTHLY")) }
    var mealPlanMealTypes by remember { mutableStateOf(listOf(MealType.BREAKFAST, MealType.LUNCH, MealType.DINNER)) }
    var mealPlanBaseBreakfastPrice by remember { mutableStateOf("") }
    var mealPlanBaseLunchPrice by remember { mutableStateOf("") }
    var mealPlanBaseDinnerPrice by remember { mutableStateOf("") }
    var mealPlanDayPrices by remember { mutableStateOf<Map<String, Map<String, Int>>>(emptyMap()) }
    var chefBkashNumber by remember { mutableStateOf("") }
    var isSavingMealPlan by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val pickKitchenPhotoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            isUploadingPhoto = true
            scope.launch {
                // 16:9 cover crop, EXIF rotation fixed - same frame customers see.
                val base64 = ImageCompressor.compressKitchenPhoto(context, uri)
                val ok = base64 != null && FirestoreChefRepository.updatePhoto(chefId, base64)
                if (ok) kitchenPhotoBase64 = base64!!
                Toast.makeText(
                    context,
                    context.getString(if (ok) R.string.menu_photo_saved else R.string.menu_photo_failed),
                    Toast.LENGTH_SHORT
                ).show()
                isUploadingPhoto = false
            }
        }
    }

    LaunchedEffect(chefId) {
        val chef = FirestoreCatalogRepository.getChef(chefId)
        kitchenName = chef?.kitchenName
        mealPlanEnabled = chef?.mealPlanEnabled ?: true
        mealPlanDescription = chef?.mealPlanDescription.orEmpty()
        mealPlanPriceMin = if ((chef?.mealPlanPricePerMealMin ?: 0) > 0) chef!!.mealPlanPricePerMealMin.toString() else ""
        mealPlanPriceMax = if ((chef?.mealPlanPricePerMealMax ?: 0) > 0) chef!!.mealPlanPricePerMealMax.toString() else ""
        mealPlanPackages = chef?.mealPlanPackages?.takeIf { it.isNotEmpty() } ?: listOf("WEEKLY", "DAYS_10", "DAYS_15", "MONTHLY")
        mealPlanMealTypes = chef?.mealPlanMealTypes?.takeIf { it.isNotEmpty() } ?: listOf(MealType.BREAKFAST, MealType.LUNCH, MealType.DINNER)
        mealPlanBaseBreakfastPrice = if ((chef?.mealPlanBaseBreakfastPrice ?: 0) > 0) chef!!.mealPlanBaseBreakfastPrice.toString() else ""
        mealPlanBaseLunchPrice = if ((chef?.mealPlanBaseLunchPrice ?: 0) > 0) chef!!.mealPlanBaseLunchPrice.toString() else ""
        mealPlanBaseDinnerPrice = if ((chef?.mealPlanBaseDinnerPrice ?: 0) > 0) chef!!.mealPlanBaseDinnerPrice.toString() else ""
        mealPlanDayPrices = chef?.mealPlanDayPrices ?: emptyMap()
        chefBkashNumber = chef?.bkashNumber.orEmpty()
        // Ends an expired delivery agreement first, so the summary below is current.
        FirestoreDeliveryApplicationRepository.syncExpiry(chefId)
        val freshChef = FirestoreCatalogRepository.getChef(chefId)
        deliveryMode = freshChef?.deliveryMode ?: "self"
        deliveryUntil = freshChef?.deliveryUntil ?: 0L
        kitchenPhotoBase64 = chef?.photoBase64 ?: ""
        kitchenLat = chef?.latitude ?: 0.0
        kitchenLng = chef?.longitude ?: 0.0
        available = chef?.isAvailableToday ?: true
        myMeals = FirestoreCatalogRepository.getMealsForChef(chefId, includeUnavailable = true)
        videos = chef?.videos ?: emptyList()
        isApproved = chef?.isVerified ?: false
        isRejected = chef?.approvalStatus == "rejected"
        if (isApproved == true) {
            val dailyCounts = FirestoreOrderRepository.getDailyOrderCountsForChef(chefId)
            forecastPlates = DemandForecastEngine.forecastNextDayPlates(dailyCounts)
            orders = FirestoreOrderRepository.getIncomingOrders(chefId)
            activeOrders = FirestoreOrderRepository.getActiveOrders(chefId)
            preOrders = FirestoreOrderRepository.getUpcomingPreOrders(chefId)
            earnings = FirestoreOrderRepository.getEarningsSummary(chefId)
            val allSubs = FirestoreSubscriptionRepository.getChefSubscriptions(chefId)
            subscribers = allSubs.filter { !it.isPackage }
            packageToCheck = allSubs.count { it.isPackage && it.status == SubscriptionStatus.PAYMENT_SUBMITTED }
            packageRunning = allSubs.count { it.isPackage && it.status == SubscriptionStatus.ACTIVE }
        }
    }

    // Live order lists: a new order (an AI agent order the moment its payment
    // is submitted, too) shows up without reopening the dashboard.
    DisposableEffect(chefId, isApproved) {
        val registration = if (isApproved == true) {
            FirestoreOrderRepository.listenChefOrders(chefId) { all ->
                orders = FirestoreOrderRepository.incomingFrom(all)
                activeOrders = FirestoreOrderRepository.activeFrom(all)
                preOrders = FirestoreOrderRepository.upcomingPreOrdersFrom(all)
            }
        } else null
        onDispose { registration?.remove() }
    }

    fun respondToOrder(orderId: String, newStatus: String) {
        val order = orders.find { it.id == orderId }
        FirestoreOrderRepository.updateOrderStatus(orderId, newStatus, order?.customerId)
        orders = orders.filterNot { it.id == orderId }
        // An accepted order moves to "Active orders" so the chef can take it to Delivered.
        if (order != null && newStatus == "Accepted") {
            activeOrders = listOf(order.copy(status = "Accepted")) + activeOrders
        }
    }

    /** Moves an accepted order one step on: Accepted -> Cooking -> OutForDelivery -> Delivered. */
    fun advanceOrder(order: ChefOrderUi) {
        val next = nextOrderStatus(order.status) ?: return
        FirestoreOrderRepository.updateOrderStatus(order.id, next, order.customerId)
        activeOrders = if (next == "Delivered") {
            activeOrders.filterNot { it.id == order.id }
        } else {
            activeOrders.map { if (it.id == order.id) it.copy(status = next) else it }
        }
    }

    var viewingScreenshotBase64 by remember { mutableStateOf<String?>(null) }

    if (isApproved == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    if (isApproved == false) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (isRejected) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .shadow(10.dp, MaterialTheme.shapes.large)
                        .clip(MaterialTheme.shapes.large)
                ) {
                    FullBleedPhoto(resId = R.drawable.chef_pending, modifier = Modifier.fillMaxSize(), animated = false)
                }
            } else {
                // Waiting for approval: the hourglass keeps turning - something
                // really is in progress here.
                TiffinLottie(res = R.raw.lottie_hourglass, modifier = Modifier.size(180.dp))
            }
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                stringResource(if (isRejected) R.string.chef_dashboard_rejected_title else R.string.chef_dashboard_pending_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                stringResource(if (isRejected) R.string.chef_dashboard_rejected_message else R.string.chef_dashboard_pending_message),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(24.dp))
            TextButton(onClick = onLogout) { Text(stringResource(R.string.action_logout)) }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            // Edge-to-edge: keep content clear of the system bars and the keyboard.
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(stringResource(R.string.chef_dashboard_title), style = MaterialTheme.typography.headlineSmall)
                Text(
                    kitchenName ?: stringResource(R.string.chef_dashboard_kitchen_name),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenCoupons) {
                    Icon(Icons.Filled.LocalOffer, contentDescription = stringResource(R.string.chef_coupons_title))
                }
                IconButton(onClick = onEditProfile) {
                    Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.edit_profile_title))
                }
                IconButton(onClick = onOpenNotifications) {
                    Icon(Icons.Filled.Notifications, contentDescription = stringResource(R.string.notifications_title))
                }
                IconButton(onClick = onLogout) {
                    Icon(
                        Icons.AutoMirrored.Filled.Logout,
                        contentDescription = stringResource(R.string.action_logout),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        // Photo banner (res/drawable-nodpi/chef_dashboard_banner.jpg) - the
        // photo's left side is dark by design, so the kitchen name sits there.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .shadow(10.dp, MaterialTheme.shapes.large)
                .clip(MaterialTheme.shapes.large)
        ) {
            if (kitchenPhotoBase64.isNotBlank()) {
                // The chef's own kitchen photo replaces the stock banner.
                Base64Thumbnail(
                    base64 = kitchenPhotoBase64,
                    emoji = "🍳",
                    modifier = Modifier.fillMaxSize(),
                    shape = MaterialTheme.shapes.large
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent)))
                )
            } else {
                FullBleedPhoto(
                    resId = R.drawable.chef_dashboard_banner,
                    modifier = Modifier.fillMaxSize(),
                    alignment = Alignment.CenterEnd,
                    scrim = Brush.horizontalGradient(
                        listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent)
                    )
                )
            }
            Text(
                kitchenName ?: stringResource(R.string.chef_dashboard_kitchen_name),
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(horizontal = 20.dp)
                    .fillMaxWidth(0.6f)
            )
        }
        val pickKitchenPhoto = {
            pickKitchenPhotoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        myMeals?.let { meals ->
            Spacer(modifier = Modifier.height(16.dp))
            KitchenSetupCard(
                hasKitchenPhoto = kitchenPhotoBase64.isNotBlank(),
                mealCount = meals.size,
                mealsWithPhoto = meals.count { it.photoBase64.isNotBlank() },
                hasVideo = videos.isNotEmpty(),
                hasTodaySpecial = meals.any { it.isTodaySpecial },
                onAddKitchenPhoto = pickKitchenPhoto,
                onOpenMenu = onManageMenu
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(stringResource(R.string.chef_dashboard_kitchen_photo_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.kitchen_photo_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                // Same 16:9 frame as the customer-facing kitchen cover.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(ImageCompressor.KITCHEN_ASPECT)
                        .clip(MaterialTheme.shapes.medium)
                        .clickable(enabled = !isUploadingPhoto) { pickKitchenPhoto() }
                ) {
                    Base64Thumbnail(
                        base64 = kitchenPhotoBase64,
                        emoji = "🍳",
                        modifier = Modifier.fillMaxSize(),
                        shape = MaterialTheme.shapes.medium,
                        emojiFontSize = 44.sp
                    )
                    if (isUploadingPhoto) {
                        Box(
                            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)),
                            contentAlignment = Alignment.Center
                        ) { CircularProgressIndicator(color = Color.White) }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    enabled = !isUploadingPhoto,
                    onClick = pickKitchenPhoto,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        stringResource(
                            if (kitchenPhotoBase64.isBlank()) R.string.chef_dashboard_kitchen_photo_button
                            else R.string.kitchen_photo_change
                        )
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.chef_dashboard_available_toggle), style = MaterialTheme.typography.titleMedium)
                Switch(checked = available, onCheckedChange = { on ->
                    available = on
                    scope.launch {
                        if (!FirestoreChefRepository.updateAvailableToday(chefId, on)) {
                            available = !on
                            Toast.makeText(context, context.getString(R.string.menu_save_failed), Toast.LENGTH_SHORT).show()
                        }
                    }
                })
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.chef_dashboard_delivery_mode_title), style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        if (deliveryMode == "tiffinbox") {
                            stringResource(R.string.delivery_option_service_title) + " · " +
                                stringResource(R.string.delivery_option_until, formatDeliveryDate(deliveryUntil))
                        } else {
                            stringResource(R.string.delivery_option_self_title)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onOpenDeliveryOption) {
                    Text(stringResource(R.string.delivery_option_change))
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        OutlinedButton(onClick = onManageMenu, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.chef_dashboard_manage_menu_button))
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(onClick = onOpenMessages, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.messages_label))
            // How many customer messages are waiting, like the customer side's chat button.
            val unreadChats = com.ratulhossen.tiffinbox.ui.components.rememberChefUnreadChatCount(chefId)
            if (unreadChats > 0) {
                Spacer(modifier = Modifier.width(8.dp))
                com.ratulhossen.tiffinbox.ui.components.UnreadCountBadge(count = unreadChats)
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        MealPackagesEntryCard(
            toCheck = packageToCheck,
            running = packageRunning,
            onOpenPackages = onOpenMealPackages,
            onOpenSubscribers = onOpenPackageSubscribers
        )

        Spacer(modifier = Modifier.height(14.dp))
        ChefMealPlanConfigCard(
            enabled = mealPlanEnabled,
            onEnabledChange = { mealPlanEnabled = it },
            description = mealPlanDescription,
            onDescriptionChange = { mealPlanDescription = it },
            priceMin = mealPlanPriceMin,
            onPriceMinChange = { mealPlanPriceMin = it },
            priceMax = mealPlanPriceMax,
            onPriceMaxChange = { mealPlanPriceMax = it },
            baseBreakfastPrice = mealPlanBaseBreakfastPrice,
            onBaseBreakfastPriceChange = { mealPlanBaseBreakfastPrice = it },
            baseLunchPrice = mealPlanBaseLunchPrice,
            onBaseLunchPriceChange = { mealPlanBaseLunchPrice = it },
            baseDinnerPrice = mealPlanBaseDinnerPrice,
            onBaseDinnerPriceChange = { mealPlanBaseDinnerPrice = it },
            dayPrices = mealPlanDayPrices,
            onUpdateDayPrice = { day, slot, price ->
                val dayMap = mealPlanDayPrices[day]?.toMutableMap() ?: mutableMapOf()
                if (price > 0) {
                    dayMap[slot] = price
                } else {
                    dayMap.remove(slot)
                }
                mealPlanDayPrices = mealPlanDayPrices + (day to dayMap)
            },
            selectedPackages = mealPlanPackages,
            onTogglePackage = { pkg ->
                mealPlanPackages = if (mealPlanPackages.contains(pkg)) {
                    if (mealPlanPackages.size > 1) mealPlanPackages - pkg else mealPlanPackages
                } else {
                    mealPlanPackages + pkg
                }
            },
            selectedMealTypes = mealPlanMealTypes,
            onToggleMealType = { type ->
                mealPlanMealTypes = if (mealPlanMealTypes.contains(type)) {
                    if (mealPlanMealTypes.size > 1) mealPlanMealTypes - type else mealPlanMealTypes
                } else {
                    mealPlanMealTypes + type
                }
            },
            bkashNumber = chefBkashNumber,
            onBkashNumberChange = { chefBkashNumber = it },
            isSaving = isSavingMealPlan,
            onSave = {
                isSavingMealPlan = true
                scope.launch {
                    val ok = FirestoreChefRepository.updateMealPlanSettings(
                        uid = chefId,
                        enabled = mealPlanEnabled,
                        description = mealPlanDescription.trim(),
                        priceMin = mealPlanPriceMin.toIntOrNull() ?: 0,
                        priceMax = mealPlanPriceMax.toIntOrNull() ?: 0,
                        packages = mealPlanPackages,
                        mealTypes = mealPlanMealTypes,
                        bkashNumber = chefBkashNumber.trim(),
                        baseBreakfastPrice = mealPlanBaseBreakfastPrice.toIntOrNull() ?: 0,
                        baseLunchPrice = mealPlanBaseLunchPrice.toIntOrNull() ?: 0,
                        baseDinnerPrice = mealPlanBaseDinnerPrice.toIntOrNull() ?: 0,
                        dayPrices = mealPlanDayPrices
                    )
                    isSavingMealPlan = false
                    Toast.makeText(
                        context,
                        context.getString(if (ok) R.string.chef_meal_plan_saved else R.string.chef_meal_plan_save_failed),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        )

        Spacer(modifier = Modifier.height(12.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(stringResource(R.string.chef_dashboard_videos_title), style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = videoUrl,
                    onValueChange = { videoUrl = it },
                    label = { Text(stringResource(R.string.chef_dashboard_video_url_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = videoCaption,
                    onValueChange = { videoCaption = it },
                    label = { Text(stringResource(R.string.chef_dashboard_video_caption_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                TiffinButton(
                    onClick = {
                        if (videoUrl.isNotBlank()) {
                            FirestoreChefRepository.addVideo(chefId, videoUrl, videoCaption)
                            videos = videos + ChefVideoUi(videoUrl, videoCaption, System.currentTimeMillis())
                            videoUrl = ""
                            videoCaption = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.chef_dashboard_post_video_button))
                }

                if (videos.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    videos.sortedByDescending { it.postedAt }.forEach { video ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.PlayCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    video.caption.ifBlank { stringResource(R.string.chef_dashboard_video_untitled) },
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    video.url,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        val earningsSnapshot = earnings
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile(stringResource(R.string.chef_dashboard_earning_today), stringResource(R.string.price_tag, earningsSnapshot?.todayTotal ?: 0), Modifier.weight(1f))
            StatTile(stringResource(R.string.chef_dashboard_earning_week), stringResource(R.string.price_tag, earningsSnapshot?.weekTotal ?: 0), Modifier.weight(1f))
            StatTile(stringResource(R.string.chef_dashboard_earning_recent_orders), "${earningsSnapshot?.recentOrderCount ?: 0}", Modifier.weight(1f))
        }

        Spacer(modifier = Modifier.height(16.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(stringResource(R.string.chef_dashboard_chart_title), style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(10.dp))
                val dailyTotals = earningsSnapshot?.dailyTotals.orEmpty()
                if (dailyTotals.size >= 2) {
                    EarningsChart(dailyTotals = dailyTotals)
                } else {
                    Text(
                        stringResource(R.string.chef_dashboard_chart_empty),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(stringResource(R.string.chef_dashboard_forecast_title), style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                val plates = forecastPlates
                if (plates != null) {
                    Text(
                        stringResource(R.string.chef_dashboard_forecast_result, plates),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Text(
                        stringResource(R.string.chef_dashboard_forecast_empty),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (preOrders.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp))
            PreOrderDemandCard(preOrders)
        }

        if (subscribers.isNotEmpty()) {
            Spacer(modifier = Modifier.height(20.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Meal Plan Subscribers (${subscribers.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        val pendingCount = subscribers.count { !it.isApprovedByChef }
                        Surface(
                            shape = androidx.compose.foundation.shape.CircleShape,
                            color = if (pendingCount > 0) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                if (pendingCount > 0) "$pendingCount Pending" else "Active",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (pendingCount > 0) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    subscribers.forEach { sub ->
                        Card(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        sub.customerName.ifBlank { "Customer" },
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                    if (!sub.isApprovedByChef) {
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = MaterialTheme.colorScheme.errorContainer
                                        ) {
                                            Text(
                                                "Pending Approval",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    "${sub.plan.name} Plan (${sub.plan.days} Days) · ${sub.mealType} · ${sub.mealsPerWeek} meals/week",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (sub.scheduleSummary.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        "🗓️ ${sub.scheduleSummary}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    "৳${sub.totalPrice} (৳${sub.pricePerMeal}/meal) · ${sub.paymentMethod}${if (sub.paymentTransactionId.isNotBlank()) " [Trx: ${sub.paymentTransactionId}]" else ""}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (sub.deliveryAddress.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.Place, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(sub.deliveryAddress, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (sub.customerPhone.isNotBlank()) {
                                        OutlinedButton(
                                            onClick = {
                                                val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${sub.customerPhone}"))
                                                context.startActivity(intent)
                                            },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                            modifier = Modifier.height(34.dp)
                                        ) {
                                            Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Call", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                    if (sub.customerId.isNotBlank()) {
                                        Button(
                                            onClick = { onOpenChat(sub.customerId) },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                            modifier = Modifier.height(34.dp),
                                            colors = if (!sub.isApprovedByChef) ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error) else ButtonDefaults.buttonColors()
                                        ) {
                                            Icon(Icons.Filled.Chat, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(if (!sub.isApprovedByChef) "Chat & Request Payment" else "Chat", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
        Text(stringResource(R.string.chef_dashboard_new_orders_title), style = MaterialTheme.typography.titleLarge)
        Spacer(modifier = Modifier.height(10.dp))

        if (orders.isEmpty()) {
            Text(
                stringResource(R.string.chef_dashboard_no_new_orders),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        orders.forEach { order ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    if (order.isPaidAgentOrder) {
                        AgentPrepaidBadge()
                        Spacer(modifier = Modifier.height(6.dp))
                        AgentPaymentCheck(order)
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                    if (order.scheduledFor > 0) {
                        Text(
                            stringResource(R.string.chef_preorder_badge, formatPreOrderSlot(order.scheduledFor)),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(order.itemsSummary, style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.chef_dashboard_order_number, order.id.take(6)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.price_tag, order.totalPrice),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    CustomerDeliveryCard(
                        order = order,
                        kitchenLat = kitchenLat,
                        kitchenLng = kitchenLng,
                        onCall = { phone ->
                            context.startActivity(
                                Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))
                            )
                        },
                        onChat = { onOpenChat(order.customerId) }
                    )
                    // A paid agent order's TrxID is the customer's payment to TiffinBox, not to this kitchen.
                    if (order.paymentTransactionId.isNotBlank() && !order.isPaidAgentOrder) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            stringResource(R.string.chef_dashboard_payment_transaction_label, order.paymentMethod, order.paymentTransactionId),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (order.paymentScreenshotBase64.isNotBlank()) {
                            TextButton(
                                onClick = { viewingScreenshotBase64 = order.paymentScreenshotBase64 },
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.chef_dashboard_view_screenshot_button), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    if (order.isPaidAgentOrder) {
                        // Agent orders: the chef checks the money in their own bKash/Nagad first.
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TiffinButton(onClick = {
                                FirestoreOrderRepository.acceptAgentOrder(order.id, order.customerId)
                                orders = orders.filterNot { it.id == order.id }
                                activeOrders = listOf(order.copy(status = "Accepted")) + activeOrders
                            }) {
                                Text(stringResource(R.string.chef_agent_accept_paid))
                            }
                            OutlinedButton(onClick = { rejectingAgentOrder = order }) {
                                Text(stringResource(R.string.chef_dashboard_reject_button))
                            }
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TiffinButton(onClick = { respondToOrder(order.id, "Accepted") }) {
                                Text(stringResource(R.string.chef_dashboard_accept_button))
                            }
                            OutlinedButton(onClick = { respondToOrder(order.id, "Cancelled") }) {
                                Text(stringResource(R.string.chef_dashboard_reject_button))
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
        Text(stringResource(R.string.chef_active_orders_title), style = MaterialTheme.typography.titleLarge)
        Text(
            stringResource(R.string.chef_active_orders_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))
        if (activeOrders.isEmpty()) {
            Text(
                stringResource(R.string.chef_active_orders_empty),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        activeOrders.forEach { order ->
            ActiveOrderCard(
                order = order,
                onAdvance = { advanceOrder(order) },
                onCall = { phone ->
                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")))
                },
                onChat = { onOpenChat(order.customerId) }
            )
        }
    }

    rejectingAgentOrder?.let { rejecting ->
        AgentRejectDialog(
            order = rejecting,
            onNoPayment = { note ->
                rejectingAgentOrder = null
                orders = orders.filterNot { it.id == rejecting.id }
                scope.launch {
                    val ok = FirestoreOrderRepository.rejectAgentOrderNoPayment(rejecting.id, note)
                    if (!ok) Toast.makeText(context, context.getString(R.string.chef_agent_reject_failed), Toast.LENGTH_SHORT).show()
                }
            },
            onCantMake = {
                rejectingAgentOrder = null
                respondToOrder(rejecting.id, "Cancelled")
            },
            onDismiss = { rejectingAgentOrder = null }
        )
    }

    val screenshotBase64 = viewingScreenshotBase64
    if (screenshotBase64 != null) {
        val bitmap = remember(screenshotBase64) {
            runCatching {
                val bytes = Base64.decode(screenshotBase64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
        }
        Dialog(onDismissRequest = { viewingScreenshotBase64 = null }) {
            Surface(shape = MaterialTheme.shapes.large) {
                Box(modifier = Modifier.padding(8.dp)) {
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = stringResource(R.string.chef_dashboard_view_screenshot_button),
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Text(
                            stringResource(R.string.chef_dashboard_screenshot_load_failed),
                            modifier = Modifier.padding(24.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * "Complete your kitchen" checklist. Photos and videos are optional, so
 * this only suggests - but kitchens with photos look far more trustworthy
 * to customers. Hidden once everything is done.
 */
@Composable
private fun KitchenSetupCard(
    hasKitchenPhoto: Boolean,
    mealCount: Int,
    mealsWithPhoto: Int,
    hasVideo: Boolean,
    hasTodaySpecial: Boolean,
    onAddKitchenPhoto: () -> Unit,
    onOpenMenu: () -> Unit
) {
    val steps = listOf(
        Triple(hasKitchenPhoto, stringResource(R.string.setup_step_kitchen_photo), onAddKitchenPhoto),
        Triple(mealCount > 0, stringResource(R.string.setup_step_menu), onOpenMenu),
        Triple(
            mealCount > 0 && mealsWithPhoto == mealCount,
            stringResource(R.string.setup_step_meal_photos, mealsWithPhoto, mealCount),
            onOpenMenu
        ),
        Triple(hasTodaySpecial, stringResource(R.string.setup_step_special), onOpenMenu),
        Triple(hasVideo, stringResource(R.string.setup_step_video), {})
    )
    val done = steps.count { it.first }
    if (done == steps.size) return
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(stringResource(R.string.setup_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                stringResource(R.string.setup_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { done / steps.size.toFloat() },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(MaterialTheme.shapes.small)
            )
            Spacer(modifier = Modifier.height(6.dp))
            steps.forEach { (isDone, label, action) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .clickable(enabled = !isDone, onClick = action)
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (isDone) "✅" else "⬜", fontSize = 16.sp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    if (!isDone) {
                        Text("→", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private fun formatPreOrderSlot(millis: Long): String =
    java.text.SimpleDateFormat("EEE d MMM, h:mm a", java.util.Locale.getDefault()).format(java.util.Date(millis))

/**
 * Upcoming pre-orders grouped by slot with total plates per dish, so the chef
 * knows exactly how much to cook (and buys only that) - less waste.
 */
@Composable
private fun PreOrderDemandCard(preOrders: List<ChefOrderUi>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                stringResource(R.string.chef_preorders_title, preOrders.size),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                stringResource(R.string.chef_preorders_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
            )
            preOrders.groupBy { it.scheduledFor }.entries.take(6).forEach { (slot, slotOrders) ->
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    formatPreOrderSlot(slot),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                val plates = slotOrders.flatMap { it.itemQuantities.entries }
                    .groupBy({ it.key }, { it.value })
                    .mapValues { (_, q) -> q.sum() }
                plates.forEach { (dish, count) ->
                    Text(
                        stringResource(R.string.chef_preorders_dish_line, count, dish),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
    }
}

/**
 * Who this order is for and where it has to go: the customer's name, the
 * delivery address, how far that is from the kitchen, and one tap each to
 * call them or open the chat thread the app already has.
 *
 * These come off the order document itself (written when the order was
 * placed) - firestore.rules deliberately doesn't let a chef read a
 * customer's profile, so this snapshot is the only thing they see.
 * Orders placed before these fields existed simply show less.
 */
@Composable
private fun CustomerDeliveryCard(
    order: ChefOrderUi,
    kitchenLat: Double,
    kitchenLng: Double,
    onCall: (String) -> Unit,
    onChat: () -> Unit
) {
    val hasAnything = order.customerName.isNotBlank() ||
        order.deliveryAddress.isNotBlank() ||
        order.customerPhone.isNotBlank()
    if (!hasAnything) return

    val distanceKm = remember(order.id, kitchenLat, kitchenLng) {
        if (kitchenLat == 0.0 && kitchenLng == 0.0) null
        else if (order.deliveryLatitude == 0.0 && order.deliveryLongitude == 0.0) null
        else haversineKm(kitchenLat, kitchenLng, order.deliveryLatitude, order.deliveryLongitude)
    }

    Spacer(modifier = Modifier.height(10.dp))
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            if (order.customerName.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Person,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        order.customerName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            if (order.deliveryAddress.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        Icons.Filled.Place,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        order.deliveryAddress,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (distanceKm != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    stringResource(R.string.chef_order_distance, formatDistanceKm(distanceKm)),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (order.customerPhone.isNotBlank()) {
                    TextButton(
                        onClick = { onCall(order.customerPhone) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(order.customerPhone, style = MaterialTheme.typography.labelMedium)
                    }
                }
                TextButton(
                    onClick = onChat,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Filled.Chat, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.chef_order_chat), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun ChefMealPlanConfigCard(
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    description: String,
    onDescriptionChange: (String) -> Unit,
    priceMin: String,
    onPriceMinChange: (String) -> Unit,
    priceMax: String,
    onPriceMaxChange: (String) -> Unit,
    baseBreakfastPrice: String,
    onBaseBreakfastPriceChange: (String) -> Unit,
    baseLunchPrice: String,
    onBaseLunchPriceChange: (String) -> Unit,
    baseDinnerPrice: String,
    onBaseDinnerPriceChange: (String) -> Unit,
    dayPrices: Map<String, Map<String, Int>>,
    onUpdateDayPrice: (day: String, slot: String, price: Int) -> Unit,
    selectedPackages: List<String>,
    onTogglePackage: (String) -> Unit,
    selectedMealTypes: List<String>,
    onToggleMealType: (String) -> Unit,
    bkashNumber: String,
    onBkashNumberChange: (String) -> Unit,
    isSaving: Boolean,
    onSave: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        Icons.Filled.RestaurantMenu,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            stringResource(R.string.chef_meal_plan_card_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            stringResource(R.string.chef_meal_plan_card_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onEnabledChange
                )
            }

            if (enabled) {
                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    stringResource(R.string.chef_meal_plan_desc_label),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedTextField(
                    value = description,
                    onValueChange = onDescriptionChange,
                    placeholder = { Text(stringResource(R.string.chef_meal_plan_desc_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 4
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Base Slot Prices (Breakfast, Lunch, Dinner)
                Text(
                    stringResource(R.string.chef_meal_plan_slot_prices_title),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    stringResource(R.string.chef_meal_plan_slot_prices_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = baseBreakfastPrice,
                        onValueChange = { if (it.all { c -> c.isDigit() }) onBaseBreakfastPriceChange(it) },
                        label = { Text("Breakfast (৳)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = baseLunchPrice,
                        onValueChange = { if (it.all { c -> c.isDigit() }) onBaseLunchPriceChange(it) },
                        label = { Text("Lunch (৳)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = baseDinnerPrice,
                        onValueChange = { if (it.all { c -> c.isDigit() }) onBaseDinnerPriceChange(it) },
                        label = { Text("Dinner (৳)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Day-by-Day Slot Prices
                Text(
                    stringResource(R.string.chef_meal_plan_day_prices_title),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    stringResource(R.string.chef_meal_plan_day_prices_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))

                val days = listOf(
                    "Saturday" to "শনি",
                    "Sunday" to "রবি",
                    "Monday" to "সোম",
                    "Tuesday" to "মঙ্গল",
                    "Wednesday" to "বুধ",
                    "Thursday" to "বৃহঃ",
                    "Friday" to "শুক্র"
                )
                var selectedDayIndex by remember { mutableIntStateOf(0) }
                val currentDayPair = days[selectedDayIndex]
                val currentDayKey = currentDayPair.first

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    days.forEachIndexed { idx, pair ->
                        val hasCustom = (dayPrices[pair.first]?.values?.any { it > 0 }) == true
                        FilterChip(
                            selected = selectedDayIndex == idx,
                            onClick = { selectedDayIndex = idx },
                            label = {
                                Text(
                                    text = "${pair.second}${if (hasCustom) " •" else ""}",
                                    fontWeight = if (hasCustom) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            "${currentDayPair.second}বার (${currentDayKey}) এর বিশেষ রেট:",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val dayBreakfast = dayPrices[currentDayKey]?.get("Breakfast")?.let { if (it > 0) it.toString() else "" } ?: ""
                            val dayLunch = dayPrices[currentDayKey]?.get("Lunch")?.let { if (it > 0) it.toString() else "" } ?: ""
                            val dayDinner = dayPrices[currentDayKey]?.get("Dinner")?.let { if (it > 0) it.toString() else "" } ?: ""

                            OutlinedTextField(
                                value = dayBreakfast,
                                onValueChange = { onUpdateDayPrice(currentDayKey, "Breakfast", it.toIntOrNull() ?: 0) },
                                label = { Text("Breakfast") },
                                placeholder = { Text(baseBreakfastPrice.ifBlank { "Base" }) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = dayLunch,
                                onValueChange = { onUpdateDayPrice(currentDayKey, "Lunch", it.toIntOrNull() ?: 0) },
                                label = { Text("Lunch") },
                                placeholder = { Text(baseLunchPrice.ifBlank { "Base" }) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = dayDinner,
                                onValueChange = { onUpdateDayPrice(currentDayKey, "Dinner", it.toIntOrNull() ?: 0) },
                                label = { Text("Dinner") },
                                placeholder = { Text(baseDinnerPrice.ifBlank { "Base" }) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                                singleLine = true
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    stringResource(R.string.chef_meal_plan_packages),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SubscriptionPlan.entries.filter { it != SubscriptionPlan.PACKAGE }.forEach { plan ->
                        val isSelected = selectedPackages.contains(plan.name)
                        FilterChip(
                            selected = isSelected,
                            onClick = { onTogglePackage(plan.name) },
                            label = { Text(plan.label()) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    stringResource(R.string.chef_meal_plan_meal_slots),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        MealType.BREAKFAST to stringResource(R.string.subscribe_meal_type_breakfast),
                        MealType.LUNCH to stringResource(R.string.subscribe_meal_type_lunch),
                        MealType.DINNER to stringResource(R.string.subscribe_meal_type_dinner)
                    ).forEach { (typeKey, label) ->
                        val isSelected = selectedMealTypes.contains(typeKey)
                        FilterChip(
                            selected = isSelected,
                            onClick = { onToggleMealType(typeKey) },
                            label = { Text(label) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    stringResource(R.string.chef_meal_plan_bkash_label),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedTextField(
                    value = bkashNumber,
                    onValueChange = onBkashNumberChange,
                    placeholder = { Text("01XXXXXXXXX") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    stringResource(R.string.chef_meal_plan_bkash_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )

                Spacer(modifier = Modifier.height(18.dp))

                TiffinButton(
                    enabled = !isSaving,
                    onClick = onSave,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (isSaving) "Saving…" else stringResource(R.string.chef_meal_plan_save))
                }
            }
        }
    }
}

/** Entry to the chef's own packages and the customers on them (payment checks first). */
@Composable
private fun MealPackagesEntryCard(
    toCheck: Int,
    running: Int,
    onOpenPackages: () -> Unit,
    onOpenSubscribers: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(stringResource(R.string.pkg_entry_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                stringResource(R.string.pkg_entry_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (toCheck > 0) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    stringResource(R.string.pkg_entry_to_check, toCheck),
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onOpenPackages, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.pkg_entry_packages))
                }
                Button(onClick = onOpenSubscribers, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.pkg_entry_subscribers, running + toCheck))
                }
            }
        }
    }
}

/** Orders store the method's enum name (CASH_ON_DELIVERY, BKASH, ...); show it readably. */
private fun paymentMethodLabel(method: String): String = when (method.uppercase()) {
    "CASH_ON_DELIVERY" -> "Cash on Delivery"
    "BKASH" -> "bKash"
    "NAGAD" -> "Nagad"
    "CARD" -> "Card"
    "" -> "-"
    else -> method
}

/** The next status a chef can move an accepted order to, or null once it's delivered. */
private fun nextOrderStatus(status: String): String? = when (status) {
    "Accepted" -> "Cooking"
    "Cooking" -> "OutForDelivery"
    "OutForDelivery" -> "Delivered"
    else -> null
}

@Composable
private fun ActiveOrderCard(
    order: ChefOrderUi,
    onAdvance: () -> Unit,
    onCall: (String) -> Unit,
    onChat: () -> Unit
) {
    val isCashOnDelivery = order.paymentMethod.contains("cash", ignoreCase = true) ||
        order.paymentMethod.contains("\u0995\u09cd\u09af\u09be\u09b6")
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            if (order.isPaidAgentOrder) {
                AgentPrepaidBadge()
                Spacer(modifier = Modifier.height(6.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    order.itemsSummary,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        activeOrderStatusLabel(order.status),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            Text(
                stringResource(R.string.chef_dashboard_order_number, order.id.take(6)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                stringResource(R.string.price_tag, order.totalPrice) + " \u00b7 " + paymentMethodLabel(order.paymentMethod),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            if (order.customerName.isNotBlank() || order.deliveryAddress.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    listOf(order.customerName, order.deliveryAddress).filter { it.isNotBlank() }.joinToString(" \u00b7 "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (isCashOnDelivery && order.status == "OutForDelivery") {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    stringResource(R.string.chef_active_order_collect_cash, order.totalPrice),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TiffinButton(onClick = onAdvance) {
                    Text(
                        stringResource(
                            when (order.status) {
                                "Accepted" -> R.string.chef_active_order_start_cooking
                                "Cooking" -> R.string.chef_active_order_out_for_delivery
                                else -> if (isCashOnDelivery) R.string.chef_active_order_delivered_cash
                                else R.string.chef_active_order_delivered
                            }
                        )
                    )
                }
                if (order.customerPhone.isNotBlank()) {
                    IconButton(onClick = { onCall(order.customerPhone) }) {
                        Icon(Icons.Filled.Call, contentDescription = null)
                    }
                }
                IconButton(onClick = onChat) {
                    Icon(Icons.Filled.Chat, contentDescription = null)
                }
            }
        }
    }
}

/**
 * What the customer says they paid on an AI agent order, so the chef can find
 * it in their own bKash/Nagad app before accepting.
 */
@Composable
private fun AgentPaymentCheck(order: ChefOrderUi) {
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val method = if (order.paymentMethod == "NAGAD") "Nagad" else "bKash"
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.chef_agent_check_title, method), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.chef_agent_check_trx, order.paymentTransactionId),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { clipboard.setText(androidx.compose.ui.text.AnnotatedString(order.paymentTransactionId)) }) {
                    Text(stringResource(R.string.chef_agent_check_copy))
                }
            }
            if (order.paymentSenderLast4.isNotBlank()) {
                Text(stringResource(R.string.chef_agent_check_from, order.paymentSenderLast4), style = MaterialTheme.typography.bodySmall)
            }
            Text(stringResource(R.string.chef_agent_check_amount, order.totalPrice), style = MaterialTheme.typography.bodySmall)
            if (order.paymentSubmittedAt > 0) {
                Text(
                    stringResource(
                        R.string.chef_agent_check_time,
                        java.text.SimpleDateFormat("d MMM, h:mm a", java.util.Locale.getDefault()).format(java.util.Date(order.paymentSubmittedAt))
                    ),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Text(
                stringResource(R.string.chef_agent_check_hint, method),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Reject an AI agent order: either the money never arrived (no refund; the
 * customer is told why) or the kitchen can't make it (the customer is owed a
 * refund from the kitchen).
 */
@Composable
private fun AgentRejectDialog(
    order: ChefOrderUi,
    onNoPayment: (note: String) -> Unit,
    onCantMake: () -> Unit,
    onDismiss: () -> Unit
) {
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.chef_agent_reject_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.chef_agent_reject_body, order.paymentTransactionId), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(300) },
                    label = { Text(stringResource(R.string.chef_agent_reject_note)) },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(onClick = { onNoPayment(note) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.chef_agent_reject_no_payment), color = MaterialTheme.colorScheme.error)
                }
                OutlinedButton(onClick = onCantMake, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.chef_agent_reject_cant_make))
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.chef_agent_reject_back)) } }
    )
}

/** On a paid AI-agent order: the customer already paid the kitchen's own number, so the chef must not collect cash. */
@Composable
private fun AgentPrepaidBadge() {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.tertiaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            stringResource(R.string.chef_agent_prepaid_badge),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun activeOrderStatusLabel(status: String): String = stringResource(
    when (status) {
        "Accepted" -> R.string.order_stage_accepted
        "Cooking" -> R.string.order_stage_cooking
        "OutForDelivery" -> R.string.order_stage_out_for_delivery
        else -> R.string.order_stage_delivered
    }
)
