package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ADMIN_EMAIL
import com.example.data.MERCHANT_UPI_ID
import com.example.data.PlanTier
import com.example.data.UserProfile
import com.example.ui.components.GlassCard
import com.example.ui.components.PlanBadge
import com.example.ui.theme.AmberCoin
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.IndigoGlow
import com.example.viewmodel.MainViewModel

@Composable
fun AdminScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    if (!viewModel.isAdminUser) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Rounded.Block, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(48.dp))
            Spacer(Modifier.height(12.dp))
            Text("Access Denied", style = MaterialTheme.typography.headlineSmall)
            Text("Admin panel is strictly locked to $ADMIN_EMAIL.", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(16.dp))
            Button(onClick = onBack) { Text("Back") }
        }
        return
    }

    val users by viewModel.adminUsers.collectAsStateWithLifecycle()
    val payments by viewModel.adminPayments.collectAsStateWithLifecycle()
    val gifts by viewModel.adminGifts.collectAsStateWithLifecycle()
    val coupons by viewModel.adminCoupons.collectAsStateWithLifecycle()
    val announcements by viewModel.announcements.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var giftTargetUser by remember { mutableStateOf<UserProfile?>(null) }

    val paidCount = users.count { it.plan != "FREE" && it.planStatus != "gifted" }
    val giftedCount = users.count { it.planStatus == "gifted" }
    val pendingPayCount = payments.count { it.status == "pending" }
    val totalRevenue = payments.filter { it.status == "approved" }.sumOf { it.amountInr }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to Hub")
            }
            Column {
                Text("Admin Control Panel", style = MaterialTheme.typography.titleLarge)
                Text("Owner: $ADMIN_EMAIL • UPI: $MERCHANT_UPI_ID", style = MaterialTheme.typography.labelSmall, color = CyanGlow)
                Text("Synced live with standalone /admin-panel web console", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        // Analytics KPI Strip
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { KpiTile("Users", "${users.size}", CyanGlow) }
            item { KpiTile("Paid", "$paidCount", IndigoGlow) }
            item { KpiTile("Gifted", "$giftedCount", EmeraldAccent) }
            item { KpiTile("Pending UPI", "$pendingPayCount", AmberCoin) }
            item { KpiTile("Revenue", "₹$totalRevenue", EmeraldAccent) }
        }

        PrimaryTabRow(selectedTabIndex = selectedTab) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Users") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Gifts") })
            Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("UPI ($pendingPayCount)") })
            Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("Coupons") })
            Tab(selected = selectedTab == 4, onClick = { selectedTab = 4 }, text = { Text("Alerts") })
        }

        when (selectedTab) {
            0 -> AdminUsersTab(
                users = users,
                onGiftClick = { giftTargetUser = it },
                onAddCoins = { u -> viewModel.adminAddCoins(u, 100L) },
                onSetPlan = { u, plan -> viewModel.adminSetPlan(u, plan) }
            )
            1 -> AdminGiftsTab(
                gifts = gifts,
                onGiftByEmail = { email, plan, days, note ->
                    viewModel.adminGiftByEmail(email, plan, days, note)
                },
                onRevoke = { viewModel.adminRevokeGift(it) }
            )
            2 -> AdminPaymentsTab(
                payments = payments,
                onApprove = { pay, note -> viewModel.adminReviewPayment(pay, true, note) },
                onReject = { pay, note -> viewModel.adminReviewPayment(pay, false, note) }
            )
            3 -> AdminCouponsTab(
                coupons = coupons,
                onCreate = { code, pct, max -> viewModel.adminCreateCoupon(code, pct, max) },
                onToggle = { code, active -> viewModel.adminToggleCoupon(code, active) },
                onDelete = { code -> viewModel.adminDeleteCoupon(code) }
            )
            4 -> AdminAnnouncementsTab(
                announcements = announcements,
                onPublish = { t, m -> viewModel.adminPublishAnnouncement(t, m) },
                onDelete = { viewModel.adminDeleteAnnouncement(it) }
            )
        }
    }

    giftTargetUser?.let { target ->
        GiftSubscriptionDialog(
            recipientLabel = "${target.displayName} (${target.email})",
            onDismiss = { giftTargetUser = null },
            onConfirm = { plan, days, note ->
                viewModel.adminGiftToUser(target, plan, days, note)
                giftTargetUser = null
            }
        )
    }
}

@Composable
private fun KpiTile(label: String, value: String, accent: androidx.compose.ui.graphics.Color) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text(value, style = MaterialTheme.typography.headlineSmall, color = accent, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AdminUsersTab(
    users: List<UserProfile>,
    onGiftClick: (UserProfile) -> Unit,
    onAddCoins: (UserProfile) -> Unit,
    onSetPlan: (UserProfile, PlanTier) -> Unit
) {
    var search by remember { mutableStateOf("") }
    val filtered = users.filter {
        search.isBlank() || it.email.contains(search, true) || it.displayName.contains(search, true)
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                placeholder = { Text("Search users by name or email…") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }
        items(filtered, key = { it.userId.ifBlank { it.id } }) { u ->
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(u.displayName, style = MaterialTheme.typography.titleMedium)
                        Text(u.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    PlanBadge(u.tier, isGifted = u.planStatus == "gifted")
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Images: ${u.imagesUsed}/${u.imageLimit} • Chats: ${u.chatsUsed}/${u.chatLimit} • Coins: ${u.coins}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (u.planStatus == "gifted" && !u.giftExpiresAt.isNullOrBlank()) {
                    Text("Gift active until ${u.giftExpiresAt}", style = MaterialTheme.typography.labelSmall, color = EmeraldAccent)
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onGiftClick(u) },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent, contentColor = MaterialTheme.colorScheme.background),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.CardGiftcard, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Gift Free")
                    }
                    OutlinedButton(onClick = { onAddCoins(u) }) {
                        Text("+100 Coins")
                    }
                    if (u.tier != PlanTier.FREE) {
                        OutlinedButton(onClick = { onSetPlan(u, PlanTier.FREE) }) {
                            Text("Free")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminGiftsTab(
    gifts: List<com.example.data.GiftGrant>,
    onGiftByEmail: (String, PlanTier, Long, String) -> Unit,
    onRevoke: (String) -> Unit
) {
    var email by remember { mutableStateOf("") }
    var selectedPlan by remember { mutableStateOf(PlanTier.PRO) }
    var durationDays by remember { mutableLongStateOf(30L) }
    var note by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = EmeraldAccent.copy(alpha = 0.5f)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.CardGiftcard, contentDescription = null, tint = EmeraldAccent)
                    Text("Gift Free AI Subscription", style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    "Enter anyone's Gmail. If they already have an account, it activates instantly; otherwise it activates when they sign in.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Recipient Gmail / Email") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("gift_email_input")
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(PlanTier.STARTER, PlanTier.PRO, PlanTier.ULTRA).forEach { p ->
                        FilterChip(selected = selectedPlan == p, onClick = { selectedPlan = p }, label = { Text(p.displayName) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(7L, 30L, 90L, 365L).forEach { d ->
                        FilterChip(selected = durationDays == d, onClick = { durationDays = d }, label = { Text("${d}d") })
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Personal note (optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        onGiftByEmail(email, selectedPlan, durationDays, note)
                        email = ""
                        note = ""
                    },
                    enabled = email.contains("@"),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent, contentColor = MaterialTheme.colorScheme.background),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("send_gift_button")
                ) {
                    Icon(Icons.Rounded.CardGiftcard, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Send Free ${selectedPlan.displayName} Gift", fontWeight = FontWeight.Bold)
                }
            }
        }

        item { Text("Gift History (${gifts.size})", style = MaterialTheme.typography.titleMedium) }
        items(gifts, key = { it.id }) { g ->
            val color = when (g.status) {
                "claimed" -> EmeraldAccent
                "revoked" -> MaterialTheme.colorScheme.error
                else -> AmberCoin
            }
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(g.recipientEmail, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${g.plan} • ${g.durationDays}d • Exp ${g.expiresAt}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(g.status.uppercase(), style = MaterialTheme.typography.labelSmall, color = color, fontWeight = FontWeight.Bold)
                }
                if (g.status == "pending") {
                    Spacer(Modifier.height(6.dp))
                    TextButton(onClick = { onRevoke(g.id) }) {
                        Text("Revoke", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminPaymentsTab(
    payments: List<com.example.data.PaymentRequest>,
    onApprove: (com.example.data.PaymentRequest, String) -> Unit,
    onReject: (com.example.data.PaymentRequest, String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (payments.isEmpty()) {
            item {
                Text("No UPI payment requests yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        items(payments, key = { it.id }) { pay ->
            val statusColor = when (pay.status) {
                "approved" -> EmeraldAccent
                "rejected" -> MaterialTheme.colorScheme.error
                else -> AmberCoin
            }
            GlassCard(modifier = Modifier.fillMaxWidth(), borderColor = statusColor.copy(alpha = 0.4f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${pay.userName} • ${pay.requestedPlan} (₹${pay.amountInr})", style = MaterialTheme.typography.titleSmall)
                        Text(pay.userEmail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("UTR: ${pay.utrNumber}", style = MaterialTheme.typography.labelSmall, color = CyanGlow)
                        if (!pay.couponCode.isNullOrBlank()) {
                            Text("Coupon: ${pay.couponCode} (MRP ₹${pay.originalAmountInr ?: pay.amountInr})", style = MaterialTheme.typography.labelSmall, color = EmeraldAccent)
                        }
                    }
                    Text(pay.status.uppercase(), style = MaterialTheme.typography.labelSmall, color = statusColor, fontWeight = FontWeight.Bold)
                }
                if (pay.status == "pending") {
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onApprove(pay, "UPI verified") },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent, contentColor = MaterialTheme.colorScheme.background),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Approve & Activate")
                        }
                        OutlinedButton(
                            onClick = { onReject(pay, "UTR not matched") },
                            modifier = Modifier.weight(0.7f)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Reject")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminCouponsTab(
    coupons: List<com.example.data.Coupon>,
    onCreate: (String, Long, Long) -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onDelete: (String) -> Unit
) {
    var code by remember { mutableStateOf("") }
    var discountPct by remember { mutableLongStateOf(20L) }
    var maxUsesText by remember { mutableStateOf("50") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = IndigoGlow.copy(alpha = 0.5f)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.LocalOffer, contentDescription = null, tint = IndigoGlow)
                    Text("Create Discount Coupon", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase() },
                    label = { Text("Coupon Code (e.g. WELCOME20)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("admin_coupon_code_input")
                )
                Spacer(Modifier.height(8.dp))
                Text("Discount %", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(10L, 20L, 30L, 50L).forEach { pct ->
                        FilterChip(
                            selected = discountPct == pct,
                            onClick = { discountPct = pct },
                            label = { Text("$pct%") }
                        )
                    }
                }
                OutlinedTextField(
                    value = maxUsesText,
                    onValueChange = { s -> maxUsesText = s.filter { it.isDigit() }.take(5) },
                    label = { Text("Max redemptions") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        val maxUses = maxUsesText.toLongOrNull()?.coerceIn(1L, 100000L) ?: 50L
                        onCreate(code, discountPct, maxUses)
                        code = ""
                    },
                    enabled = code.trim().length >= 3,
                    modifier = Modifier.fillMaxWidth().testTag("admin_create_coupon_button")
                ) {
                    Text("Create Coupon")
                }
            }
        }
        items(coupons, key = { it.code.ifBlank { it.id } }) { c ->
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${c.code} — ${c.discountPercent}% OFF", style = MaterialTheme.typography.titleSmall, color = if (c.active) CyanGlow else MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Used: ${c.usedCount} / ${c.maxUses} • ${if (c.active) "ACTIVE" else "PAUSED"}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row {
                        TextButton(onClick = { onToggle(c.code, !c.active) }) {
                            Text(if (c.active) "Pause" else "Resume")
                        }
                        IconButton(onClick = { onDelete(c.code) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete coupon", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminAnnouncementsTab(
    announcements: List<com.example.data.Announcement>,
    onPublish: (String, String) -> Unit,
    onDelete: (String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Campaign, contentDescription = null, tint = CyanGlow)
                    Text("Publish Announcement", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = msg, onValueChange = { msg = it }, label = { Text("Message") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { onPublish(title, msg); title = ""; msg = "" },
                    enabled = title.isNotBlank() && msg.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Publish to All Users") }
            }
        }
        items(announcements, key = { it.id }) { ann ->
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(ann.title, style = MaterialTheme.typography.titleSmall)
                        Text(ann.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { onDelete(ann.id) }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete announcement", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun GiftSubscriptionDialog(
    recipientLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (PlanTier, Long, String) -> Unit
) {
    var plan by remember { mutableStateOf(PlanTier.PRO) }
    var days by remember { mutableLongStateOf(30L) }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Gift Free Subscription") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Recipient: $recipientLabel", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(PlanTier.STARTER, PlanTier.PRO, PlanTier.ULTRA).forEach { p ->
                        FilterChip(selected = plan == p, onClick = { plan = p }, label = { Text(p.displayName) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(7L, 30L, 90L, 365L).forEach { d ->
                        FilterChip(selected = days == d, onClick = { days = d }, label = { Text("${d}d") })
                    }
                }
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Gift note (optional)") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(plan, days, note) },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent, contentColor = MaterialTheme.colorScheme.background)
            ) {
                Text("Gift Free ${plan.displayName}")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
