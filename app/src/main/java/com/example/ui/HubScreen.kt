package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stars
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.MERCHANT_UPI_ID
import com.example.data.PaymentRequest
import com.example.data.PlanTier
import com.example.ui.components.AnnouncementBanner
import com.example.ui.components.GlassCard
import com.example.ui.components.PlanBadge
import com.example.ui.components.UsageMeter
import com.example.ui.components.copyToClipboard
import com.example.ui.theme.AmberCoin
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.IndigoGlow
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.util.FileHelper
import com.example.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HubScreen(
    viewModel: MainViewModel,
    isDarkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit,
    onOpenAdmin: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val profile by viewModel.userProfile.collectAsStateWithLifecycle()
    val creditLogs by viewModel.creditLogs.collectAsStateWithLifecycle()
    val myPayments by viewModel.myPaymentRequests.collectAsStateWithLifecycle()
    val pendingGifts by viewModel.pendingGifts.collectAsStateWithLifecycle()
    val announcements by viewModel.announcements.collectAsStateWithLifecycle()
    val appliedCoupon by viewModel.appliedCoupon.collectAsStateWithLifecycle()
    val couponStatus by viewModel.couponStatus.collectAsStateWithLifecycle()
    val isCheckingCoupon by viewModel.isCheckingCoupon.collectAsStateWithLifecycle()
    val isAdmin = viewModel.isAdminUser

    var paymentPlan by remember { mutableStateOf<PlanTier?>(null) }
    var receiptTarget by remember { mutableStateOf<PaymentRequest?>(null) }
    var showEditName by remember { mutableStateOf(false) }
    var nameDraft by remember { mutableStateOf("") }

    val todayStr = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Pending Free Gift Banner(s)!
        items(pendingGifts, key = { it.id }) { gift ->
            val giftTier = PlanTier.fromRaw(gift.plan)
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = EmeraldAccent.copy(alpha = 0.7f),
                containerColor = EmeraldAccent.copy(alpha = 0.1f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.CardGiftcard, contentDescription = null, tint = EmeraldAccent, modifier = Modifier.size(28.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Free ${giftTier.displayName} Plan Gift!",
                            style = MaterialTheme.typography.titleMedium,
                            color = EmeraldAccent
                        )
                        Text(
                            "From ${gift.giftedBy} • Valid ${gift.durationDays} days (until ${gift.expiresAt})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!gift.note.isNullOrBlank()) {
                            Text(
                                "\"${gift.note}\"",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { viewModel.claimGift(gift) },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent, contentColor = MaterialTheme.colorScheme.background),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("claim_gift_button")
                ) {
                    Text("Claim Free ${giftTier.displayName} Plan", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Admin entry button (ONLY visible to verified luckykumar222637@gmail.com)
        if (isAdmin) {
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = CyanGlow.copy(alpha = 0.6f),
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, tint = CyanGlow, modifier = Modifier.size(28.dp))
                            Column {
                                Text("Owner Admin Panel", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Manage users, UPI approvals & gift free plans",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Button(
                            onClick = onOpenAdmin,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("open_admin_panel_button")
                        ) {
                            Text("Open")
                        }
                    }
                }
            }
        }

        announcements.firstOrNull()?.let { ann ->
            item { AnnouncementBanner(ann) }
        }

        // Profile Card
        item {
            profile?.let { p ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (!p.photoUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = p.photoUrl,
                                contentDescription = "Profile photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(54.dp).clip(CircleShape)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    p.displayName.take(1).uppercase(),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(p.displayName, style = MaterialTheme.typography.titleLarge)
                                PlanBadge(p.effectiveTier, isGifted = !p.isPlanExpired && p.planStatus == "gifted")
                            }
                            Text(p.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (p.isPlanExpired) {
                                Text(
                                    "Your ${p.tier.displayName} plan expired on ${p.giftExpiresAt} — Renew below",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            } else if (p.tier != PlanTier.FREE && !p.giftExpiresAt.isNullOrBlank()) {
                                val rem = p.daysRemaining
                                val prefix = if (p.planStatus == "gifted") "Gifted plan" else "Active plan"
                                val remText = if (rem != null && rem >= 0L) " ($rem days left)" else ""
                                Text(
                                    "$prefix valid until ${p.giftExpiresAt}$remText",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldAccent
                                )
                            }
                        }
                        IconButton(onClick = {
                            nameDraft = p.displayName
                            showEditName = true
                        }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit display name")
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    UsageMeter("AI Images", p.imagesUsed, p.effectiveImageLimit, CyanGlow)
                    Spacer(Modifier.height(10.dp))
                    UsageMeter("Video Storyboards", p.videosUsed, p.effectiveVideoLimit, IndigoGlow)
                    Spacer(Modifier.height(10.dp))
                    UsageMeter("AI Chat Turns", p.chatsUsed, p.effectiveChatLimit, EmeraldAccent)
                }
            }
        }

        // Virtual Coins Wallet
        item {
            profile?.let { p ->
                val claimedToday = p.dailyClaimDate == todayStr
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = AmberCoin.copy(alpha = 0.35f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Rounded.Stars, contentDescription = null, tint = AmberCoin, modifier = Modifier.size(30.dp))
                            Column {
                                Text("${p.coins} Virtual Coins", style = MaterialTheme.typography.titleLarge, color = AmberCoin)
                                Text("Earn +10 daily login bonus coins", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Button(
                            onClick = { viewModel.claimDailyCoins() },
                            enabled = !claimedToday,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AmberCoin,
                                contentColor = MaterialTheme.colorScheme.background
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("claim_daily_coins_button")
                        ) {
                            Text(if (claimedToday) "Claimed" else "+10 Daily")
                        }
                    }
                }
            }
        }

        // Subscription Plans
        item {
            Column {
                Text("Subscription Plans", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Pay securely via UPI ($MERCHANT_UPI_ID). Plans activate after admin UTR verification.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        items(PlanTier.entries, key = { it.name }) { tier ->
            val isCurrent = profile?.effectiveTier == tier
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = when {
                    isCurrent -> EmeraldAccent
                    tier == PlanTier.PRO -> IndigoGlow.copy(alpha = 0.6f)
                    tier == PlanTier.ULTRA -> CyanGlow.copy(alpha = 0.6f)
                    else -> MaterialTheme.colorScheme.outlineVariant
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(tier.displayName, style = MaterialTheme.typography.titleLarge)
                            PlanBadge(tier)
                        }
                        Text(
                            if (tier.priceInr == 0) "₹0 / month" else "₹${tier.priceInr} / month",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (isCurrent) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = EmeraldAccent, modifier = Modifier.size(18.dp))
                            Text("Active", color = EmeraldAccent, style = MaterialTheme.typography.labelLarge)
                        }
                    } else if (tier != PlanTier.FREE) {
                        Button(
                            onClick = { paymentPlan = tier },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("upgrade_${tier.name.lowercase()}_button")
                        ) {
                            Text("Pay via UPI")
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                tier.perks.forEach { perk ->
                    Text("• $perk", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // My Payment Requests
        if (myPayments.isNotEmpty()) {
            item { Text("My UPI Verification Requests", style = MaterialTheme.typography.titleMedium) }
            items(myPayments, key = { it.id }) { pay ->
                val color = when (pay.status) {
                    "approved" -> EmeraldAccent
                    "rejected" -> MaterialTheme.colorScheme.error
                    else -> AmberCoin
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, color.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${pay.requestedPlan} • ₹${pay.amountInr}", style = MaterialTheme.typography.titleSmall)
                            Text("UTR: ${pay.utrNumber}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (!pay.couponCode.isNullOrBlank()) {
                                Text("Coupon: ${pay.couponCode} (was ₹${pay.originalAmountInr ?: pay.amountInr})", style = MaterialTheme.typography.labelSmall, color = CyanGlow)
                            }
                            if (!pay.adminNote.isNullOrBlank()) {
                                Text("Note: ${pay.adminNote}", style = MaterialTheme.typography.bodySmall, color = color)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(pay.status.uppercase(), style = MaterialTheme.typography.labelSmall, color = color, fontWeight = FontWeight.Bold)
                            IconButton(onClick = { receiptTarget = pay }) {
                                Icon(Icons.Rounded.ReceiptLong, contentDescription = "View payment receipt", tint = CyanGlow, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }

        // Credit & Coin History
        if (creditLogs.isNotEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Coins & Credit Ledger", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    creditLogs.take(10).forEachIndexed { idx, log ->
                        if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(log.reason, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Text(
                                text = if (log.delta >= 0) "+${log.delta}" else "${log.delta}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (log.delta >= 0) EmeraldAccent else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }

        // Settings & Sign Out
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(
                            if (isDarkTheme) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(if (isDarkTheme) "Obsidian Dark Mode" else "Porcelain Light Mode", style = MaterialTheme.typography.titleSmall)
                    }
                    Switch(checked = isDarkTheme, onCheckedChange = onToggleTheme)
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onSignOut,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Sign Out")
                }
            }
        }
    }

    // UPI Payment Dialog (anurag.k008@ptyes)
    paymentPlan?.let { plan ->
        var utr by remember { mutableStateOf("") }
        var couponInput by remember { mutableStateOf("") }
        val email = profile?.email.orEmpty()
        val finalAmount = appliedCoupon?.discountedPrice(plan) ?: plan.priceInr.toLong()
        AlertDialog(
            onDismissRequest = {
                viewModel.clearCoupon()
                paymentPlan = null
            },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, tint = CyanGlow)
                    Text("Pay ₹$finalAmount for ${plan.displayName}")
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (appliedCoupon != null) {
                        Text(
                            "Coupon ${appliedCoupon!!.code} applied: ₹${plan.priceInr} → ₹$finalAmount (${appliedCoupon!!.discountPercent}% off)",
                            style = MaterialTheme.typography.labelMedium,
                            color = EmeraldAccent
                        )
                    }
                    Text(
                        "1. Pay ₹$finalAmount to the official UPI ID below.\n2. Copy your 12-digit UTR / Transaction Ref and submit it for admin verification.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, CyanGlow.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = MERCHANT_UPI_ID,
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.bodyMedium,
                                color = CyanGlow
                            )
                            IconButton(onClick = { copyToClipboard(context, "UPI ID", MERCHANT_UPI_ID) }) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy UPI ID", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    // Coupon Input Row
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = couponInput,
                            onValueChange = { couponInput = it.uppercase() },
                            label = { Text("Coupon code") },
                            leadingIcon = { Icon(Icons.Rounded.LocalOffer, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("coupon_code_input")
                        )
                        if (appliedCoupon != null) {
                            TextButton(onClick = {
                                viewModel.clearCoupon()
                                couponInput = ""
                            }) { Text("Clear") }
                        } else {
                            OutlinedButton(
                                onClick = { viewModel.applyCoupon(couponInput) },
                                enabled = !isCheckingCoupon && couponInput.trim().length >= 3,
                                modifier = Modifier.testTag("apply_coupon_button")
                            ) {
                                Text(if (isCheckingCoupon) "…" else "Apply")
                            }
                        }
                    }
                    couponStatus?.let { msg ->
                        Text(
                            msg,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (appliedCoupon != null) EmeraldAccent else MaterialTheme.colorScheme.error
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            try {
                                context.startActivity(
                                    FileHelper.buildUpiPaymentIntent(
                                        plan = plan,
                                        userEmail = email,
                                        amountOverride = finalAmount,
                                        couponCode = appliedCoupon?.code
                                    )
                                )
                            } catch (_: Exception) {
                                copyToClipboard(context, "UPI ID", MERCHANT_UPI_ID)
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open UPI App (₹$finalAmount)")
                    }
                    OutlinedTextField(
                        value = utr,
                        onValueChange = { utr = it },
                        label = { Text("Enter UTR / Reference Number") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("upi_utr_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.submitUpiPayment(plan, utr, appliedCoupon)
                        paymentPlan = null
                    },
                    enabled = utr.trim().length >= 6,
                    modifier = Modifier.testTag("submit_utr_button")
                ) {
                    Text("Submit for Verification")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    viewModel.clearCoupon()
                    paymentPlan = null
                }) { Text("Cancel") }
            }
        )
    }

    // Payment Receipt Dialog
    receiptTarget?.let { pay ->
        val receiptText = buildString {
            appendLine("AETHER AI — PAYMENT RECEIPT")
            appendLine("Receipt ID: ${pay.id}")
            appendLine("Status: ${pay.status.uppercase()}")
            appendLine("Plan: ${pay.requestedPlan}")
            if (pay.couponCode != null) {
                appendLine("Original Price: ₹${pay.originalAmountInr ?: pay.amountInr}")
                appendLine("Coupon Applied: ${pay.couponCode}")
            }
            appendLine("Amount Paid: ₹${pay.amountInr}")
            appendLine("UPI ID: ${pay.upiId}")
            appendLine("UTR Ref: ${pay.utrNumber}")
            appendLine("Account: ${pay.userEmail}")
            if (!pay.reviewedBy.isNullOrBlank()) appendLine("Verified by: ${pay.reviewedBy}")
            if (!pay.adminNote.isNullOrBlank()) appendLine("Note: ${pay.adminNote}")
        }
        AlertDialog(
            onDismissRequest = { receiptTarget = null },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.ReceiptLong, contentDescription = null, tint = CyanGlow)
                    Text("Payment Receipt")
                }
            },
            text = {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = receiptText.trim(),
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    context.startActivity(FileHelper.buildShareTextIntent("Aether AI Payment Receipt", receiptText))
                }) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share")
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { copyToClipboard(context, "Receipt", receiptText) }) { Text("Copy") }
                    TextButton(onClick = { receiptTarget = null }) { Text("Close") }
                }
            }
        )
    }

    if (showEditName) {
        AlertDialog(
            onDismissRequest = { showEditName = false },
            title = { Text("Update Display Name") },
            text = {
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    singleLine = true,
                    label = { Text("Name") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.updateDisplayName(nameDraft)
                    showEditName = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditName = false }) { Text("Cancel") }
            }
        )
    }
}
