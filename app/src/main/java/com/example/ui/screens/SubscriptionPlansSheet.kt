package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.DateHelper
import com.example.data.EffectiveSubscriptionPlans
import com.example.data.PaymentLinkValidator
import com.example.data.SubscriptionPaymentStatus
import com.example.data.SubscriptionPlanConfig
import com.example.data.SubscriptionPlanTier
import com.example.ui.theme.LocalAttendanceColors
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionPlansSheet(
    plans: EffectiveSubscriptionPlans,
    isAppOwner: Boolean,
    isSaving: Boolean,
    initialSetupTab: Boolean = false,
    onStartFreeDemo: (onSuccess: () -> Unit) -> Unit,
    onSaveConfig: (
        merchantName: String,
        monthlyPrice: Double,
        quarterlyPrice: Double,
        yearlyPrice: Double,
        defaultPaymentLink: String?,
        monthlyPaymentLink: String?,
        quarterlyPaymentLink: String?,
        yearlyPaymentLink: String?,
        upiId: String?,
        onSuccess: () -> Unit
    ) -> Unit,
    onSubmitPaymentReference: (
        planTier: SubscriptionPlanTier,
        paidAmount: Double,
        paymentReference: String,
        onSuccess: () -> Unit
    ) -> Unit,
    onMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember(initialSetupTab) { mutableIntStateOf(if (initialSetupTab) 1 else 0) }
    var selectedTier by remember { mutableStateOf(SubscriptionPlanTier.YEARLY_1Y) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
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
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WorkspacePremium,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .padding(9.dp)
                                .size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.title_subscription_plans),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "7-Day Free Demo • 1 Month • 3 Months • 1 Year",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_subscription_sheet_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_close)
                    )
                }
            }

            // Tab Switcher: Plans & QR Pay | Payment Link Setup
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    modifier = Modifier.testTag("subscription_tab_plans")
                ) {
                    Text(stringResource(R.string.tab_plans_and_pay))
                }
                SegmentedButton(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    modifier = Modifier.testTag("subscription_tab_setup")
                ) {
                    Text(stringResource(R.string.tab_payment_link_setup))
                }
            }

            if (selectedTab == 0) {
                PlansAndPayTabContent(
                    plans = plans,
                    selectedTier = selectedTier,
                    isSaving = isSaving,
                    onSelectTier = { selectedTier = it },
                    onStartFreeDemo = onStartFreeDemo,
                    onSubmitPaymentReference = onSubmitPaymentReference,
                    onMessage = onMessage
                )
            } else {
                PaymentLinkSetupTabContent(
                    plans = plans,
                    isAppOwner = isAppOwner,
                    isSaving = isSaving,
                    onSaveConfig = { merchant, p1m, p3m, p1y, defLink, mLink, qLink, yLink, upi ->
                        onSaveConfig(merchant, p1m, p3m, p1y, defLink, mLink, qLink, yLink, upi) {
                            selectedTab = 0
                        }
                    },
                    onMessage = onMessage
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun PlansAndPayTabContent(
    plans: EffectiveSubscriptionPlans,
    selectedTier: SubscriptionPlanTier,
    isSaving: Boolean,
    onSelectTier: (SubscriptionPlanTier) -> Unit,
    onStartFreeDemo: (onSuccess: () -> Unit) -> Unit,
    onSubmitPaymentReference: (
        planTier: SubscriptionPlanTier,
        paidAmount: Double,
        paymentReference: String,
        onSuccess: () -> Unit
    ) -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val semantic = LocalAttendanceColors.current
    var showUtrSection by remember { mutableStateOf(false) }
    var showZoomedQrDialog by remember { mutableStateOf(false) }
    var utrInput by remember { mutableStateOf(plans.paymentReference.orEmpty()) }
    var utrError by remember { mutableStateOf<String?>(null) }

    val activePrice = plans.priceFor(selectedTier)
    val activeLink = plans.paymentLinkFor(selectedTier)
    val activeUpi = plans.validUpiId ?: SubscriptionPlanConfig.DEFAULT_UPI_ID

    // 7-Day Free Demo Hero Card
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("free_seven_day_demo_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (plans.isDemoActive) {
                semantic.presentContainer
            } else {
                MaterialTheme.colorScheme.secondaryContainer
            }
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (plans.isDemoActive) {
                semantic.present.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = if (plans.isDemoActive) semantic.present else MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.title_seven_day_free_demo),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val demoDesc = when {
                            plans.isDemoActive && !plans.expiresDateKey.isNullOrBlank() ->
                                "Active till ${DateHelper.formatDisplayDate(plans.expiresDateKey)} • Full access unlocked"
                            plans.activePlanTier != SubscriptionPlanTier.FREE ->
                                "Current plan: ${plans.activePlanTier.displayName} (${plans.paymentStatus.label})"
                            else ->
                                "Use all attendance, GPS & payroll features free for 7 days — no payment needed"
                        }
                        Text(
                            text = demoDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (plans.isDemoActive) semantic.present else MaterialTheme.colorScheme.surface
                ) {
                    Text(
                        text = if (plans.isDemoActive) "ACTIVE" else "₹0 FREE",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (plans.isDemoActive) Color.White else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            if (plans.canStartFreeDemo) {
                Button(
                    onClick = { onStartFreeDemo {} },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("start_free_demo_button")
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(stringResource(R.string.action_start_free_demo))
                }
            } else if (!plans.paymentReference.isNullOrBlank() && plans.activePlanTier != SubscriptionPlanTier.DEMO_7D) {
                Text(
                    text = "UTR / Ref: ${plans.paymentReference}" +
                        (plans.expiresDateKey?.let { " • Valid till ${DateHelper.formatDisplayDate(it)}" } ?: ""),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }

    // 3 Paid Plan Cards: 1 Month (₹500), 3 Months (₹1,500), 1 Year (₹4,500)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SubscriptionPlanTier.paidPlans.forEach { tier ->
            val isSelected = selectedTier == tier
            val price = plans.priceFor(tier)
            val monthlyEq = plans.monthlyEquivalentFor(tier)
            val savingsPercent = plans.savingsPercentFor(tier)

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectTier(tier) }
                    .testTag("plan_card_${tier.name.lowercase()}"),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
                ),
                border = BorderStroke(
                    width = if (isSelected) 2.dp else 1.dp,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = if (isSelected) "Selected plan" else "Select plan",
                        tint = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                        modifier = Modifier.size(24.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = tier.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            if (tier.badgeText != null) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (tier == SubscriptionPlanTier.YEARLY_1Y) {
                                        semantic.presentContainer
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    }
                                ) {
                                    Text(
                                        text = tier.badgeText,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (tier == SubscriptionPlanTier.YEARLY_1Y) {
                                            semantic.present
                                        } else {
                                            MaterialTheme.colorScheme.onPrimary
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = tier.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (tier.monthsCount > 1) {
                                Text(
                                    text = "${DateHelper.formatInr(monthlyEq)}/month",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            if (savingsPercent > 0) {
                                Text(
                                    text = "• Save $savingsPercent%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = semantic.present,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = DateHelper.formatInr(price),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${tier.durationDays} days",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    // Paytm QR Code + Direct UPI Payment Card
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("payment_qr_checkout_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.QrCode2,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.title_scan_qr_to_pay),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "${selectedTier.shortLabel} • ${DateHelper.formatInr(activePrice)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            if (plans.isDefaultPaytmQrActive) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .clickable { showZoomedQrDialog = true }
                        .testTag("paytm_qr_preview_image")
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(10.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.payment_qr_paytm),
                            contentDescription = stringResource(R.string.cd_paytm_payment_qr),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .height(220.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Tap QR code to zoom & scan",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF334155)
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Verified,
                    contentDescription = null,
                    tint = semantic.present,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "UPI ID: $activeUpi",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // Primary 1-Tap Paytm / UPI Pay Button
            Button(
                onClick = {
                    PaymentLinkValidator.openUpiPayment(
                        context = context,
                        upiId = activeUpi,
                        merchantName = plans.merchantName,
                        amountInr = activePrice,
                        planLabel = selectedTier.displayName
                    ).onFailure { err ->
                        onMessage(err.localizedMessage ?: "Unable to open UPI app")
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("subscription_pay_now_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.AccountBalanceWallet,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Pay ${DateHelper.formatInr(activePrice)} via Paytm / UPI")
            }

            // Optional HTTPS Web Payment Link Button (if owner also added one)
            if (activeLink != null) {
                val hostPreview = try {
                    Uri.parse(activeLink).host ?: activeLink
                } catch (_: Exception) {
                    activeLink
                }
                FilledTonalButton(
                    onClick = {
                        PaymentLinkValidator.openPaymentLink(context, activeLink)
                            .onFailure { err ->
                                onMessage(err.localizedMessage ?: "Unable to open payment link")
                            }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("subscription_pay_link_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Pay via Link ($hostPreview)",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Copy UPI & Share Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(ClipData.newPlainText("UPI ID", activeUpi))
                        onMessage("UPI ID copied: $activeUpi")
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("copy_payment_link_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copy UPI")
                }
                OutlinedButton(
                    onClick = {
                        PaymentLinkValidator.sharePlanPaymentDetails(
                            context = context,
                            merchantName = plans.merchantName,
                            tier = selectedTier,
                            priceInr = activePrice,
                            paymentLink = activeLink,
                            upiId = activeUpi
                        ).onFailure { err ->
                            onMessage(err.localizedMessage ?: "Could not share payment details")
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("share_payment_link_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share Pay Link")
                }
            }
        }
    }

    // Expandable Already Paid? Record UTR / Transaction ID
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showUtrSection = !showUtrSection }
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("toggle_utr_section_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ReceiptLong,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Already Paid? Save UTR / Transaction ID",
                        style = MaterialTheme.typography.titleSmall
                    )
                }
                Icon(
                    imageVector = if (showUtrSection) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (showUtrSection) "Collapse" else "Expand"
                )
            }
            AnimatedVisibility(visible = showUtrSection) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider()
                    OutlinedTextField(
                        value = utrInput,
                        onValueChange = {
                            utrInput = it.take(120)
                            utrError = null
                        },
                        label = { Text("UTR / Paytm Transaction ID") },
                        placeholder = { Text("e.g. 432198765432") },
                        singleLine = true,
                        isError = utrError != null,
                        supportingText = utrError?.let { msg -> { Text(msg) } },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("subscription_utr_input")
                    )
                    FilledTonalButton(
                        onClick = {
                            val clean = utrInput.trim()
                            if (clean.length < 4) {
                                utrError = "Enter at least 4 characters from your payment receipt."
                            } else {
                                onSubmitPaymentReference(selectedTier, activePrice, clean) {
                                    showUtrSection = false
                                }
                            }
                        },
                        enabled = !isSaving,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("submit_payment_ref_button")
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text("Save Receipt for ${selectedTier.shortLabel} (${DateHelper.formatInr(activePrice)})")
                    }
                }
            }
        }
    }

    if (showZoomedQrDialog) {
        AlertDialog(
            onDismissRequest = { showZoomedQrDialog = false },
            title = {
                Text(
                    text = "Scan & Pay ${DateHelper.formatInr(activePrice)}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.payment_qr_paytm),
                            contentDescription = stringResource(R.string.cd_paytm_payment_qr),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(320.dp)
                                .padding(8.dp)
                                .background(Color.White)
                        )
                    }
                    Text(
                        text = "${selectedTier.displayName} • UPI: $activeUpi",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showZoomedQrDialog = false
                        PaymentLinkValidator.openUpiPayment(
                            context = context,
                            upiId = activeUpi,
                            merchantName = plans.merchantName,
                            amountInr = activePrice,
                            planLabel = selectedTier.displayName
                        ).onFailure { err ->
                            onMessage(err.localizedMessage ?: "Unable to open UPI app")
                        }
                    }
                ) {
                    Text("Open UPI App")
                }
            },
            dismissButton = {
                TextButton(onClick = { showZoomedQrDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun PaymentLinkSetupTabContent(
    plans: EffectiveSubscriptionPlans,
    isAppOwner: Boolean,
    isSaving: Boolean,
    onSaveConfig: (
        merchantName: String,
        monthlyPrice: Double,
        quarterlyPrice: Double,
        yearlyPrice: Double,
        defaultPaymentLink: String?,
        monthlyPaymentLink: String?,
        quarterlyPaymentLink: String?,
        yearlyPaymentLink: String?,
        upiId: String?
    ) -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current

    var merchantName by remember { mutableStateOf(plans.merchantName) }
    var monthlyPriceText by remember { mutableStateOf(plans.monthlyPrice.roundToLong().toString()) }
    var quarterlyPriceText by remember { mutableStateOf(plans.quarterlyPrice.roundToLong().toString()) }
    var yearlyPriceText by remember { mutableStateOf(plans.yearlyPrice.roundToLong().toString()) }
    var defaultLink by remember { mutableStateOf(plans.defaultPaymentLink.orEmpty()) }
    var upiId by remember { mutableStateOf(plans.upiId) }
    var monthlyLink by remember { mutableStateOf(plans.monthlyPaymentLink.orEmpty()) }
    var quarterlyLink by remember { mutableStateOf(plans.quarterlyPaymentLink.orEmpty()) }
    var yearlyLink by remember { mutableStateOf(plans.yearlyPaymentLink.orEmpty()) }
    var showPerPlanLinks by remember {
        mutableStateOf(
            !plans.monthlyPaymentLink.isNullOrBlank() ||
                !plans.quarterlyPaymentLink.isNullOrBlank() ||
                !plans.yearlyPaymentLink.isNullOrBlank()
        )
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(plans) {
        if (defaultLink.isBlank() && !plans.defaultPaymentLink.isNullOrBlank()) {
            defaultLink = plans.defaultPaymentLink
        }
    }

    // Guide Card
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "Paytm QR UPI Active & Ready",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Your Paytm QR UPI (${SubscriptionPlanConfig.DEFAULT_UPI_ID}) is pre-configured with 1 Month (₹500), 3 Months (₹1,500), 1 Year (₹4,500), and 7-Day Free Demo. " +
                    if (isAppOwner) {
                        "Edit prices, UPI ID, or add an optional HTTPS payment link below and tap Save to sync live for all users."
                    } else {
                        "Customize plan prices or payment links for your workspace below."
                    },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }

    OutlinedTextField(
        value = merchantName,
        onValueChange = { merchantName = it.take(60) },
        label = { Text("Business / Merchant Name") },
        placeholder = { Text("StaffCheck") },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("setup_merchant_name_input")
    )

    // 3 Plan Prices Row: 1 Month, 3 Months, 1 Year
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Plan Prices (₹ INR)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = monthlyPriceText,
                onValueChange = { monthlyPriceText = it.filter { ch -> ch.isDigit() }.take(7) },
                label = { Text("1 Month ₹") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .weight(1f)
                    .testTag("setup_monthly_price_input")
            )
            OutlinedTextField(
                value = quarterlyPriceText,
                onValueChange = { quarterlyPriceText = it.filter { ch -> ch.isDigit() }.take(7) },
                label = { Text("3 Months ₹") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .weight(1f)
                    .testTag("setup_quarterly_price_input")
            )
            OutlinedTextField(
                value = yearlyPriceText,
                onValueChange = { yearlyPriceText = it.filter { ch -> ch.isDigit() }.take(7) },
                label = { Text("1 Year ₹") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .weight(1f)
                    .testTag("setup_yearly_price_input")
            )
        }
    }

    // Paytm / UPI ID
    OutlinedTextField(
        value = upiId,
        onValueChange = {
            upiId = it.take(100)
            validationError = null
        },
        label = { Text("Paytm / UPI ID (QR & 1-Tap UPI Checkout)") },
        placeholder = { Text(SubscriptionPlanConfig.DEFAULT_UPI_ID) },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("setup_upi_id_input")
    )

    // Optional HTTPS Payment Link
    OutlinedTextField(
        value = defaultLink,
        onValueChange = {
            defaultLink = it.take(500)
            validationError = null
        },
        label = { Text("Optional Web Payment Link (HTTPS)") },
        placeholder = { Text("https://rzp.io/l/your-link") },
        supportingText = { Text("Optional Razorpay / Paytm / Cashfree link for web checkout") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("setup_default_link_input")
    )

    // Optional Separate Links Per Plan
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showPerPlanLinks = !showPerPlanLinks }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("toggle_per_plan_links_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Separate HTTPS Link per Plan (Optional)",
                    style = MaterialTheme.typography.titleSmall
                )
                Icon(
                    imageVector = if (showPerPlanLinks) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (showPerPlanLinks) "Hide separate links" else "Show separate links"
                )
            }
            AnimatedVisibility(visible = showPerPlanLinks) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = monthlyLink,
                        onValueChange = {
                            monthlyLink = it.take(500)
                            validationError = null
                        },
                        label = { Text("1 Month Payment Link (Optional)") },
                        placeholder = { Text("https://rzp.io/l/1-month") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_monthly_link_input")
                    )
                    OutlinedTextField(
                        value = quarterlyLink,
                        onValueChange = {
                            quarterlyLink = it.take(500)
                            validationError = null
                        },
                        label = { Text("3 Month Payment Link (Optional)") },
                        placeholder = { Text("https://rzp.io/l/3-months") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_quarterly_link_input")
                    )
                    OutlinedTextField(
                        value = yearlyLink,
                        onValueChange = {
                            yearlyLink = it.take(500)
                            validationError = null
                        },
                        label = { Text("1 Year Payment Link (Optional)") },
                        placeholder = { Text("https://rzp.io/l/1-year") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_yearly_link_input")
                    )
                }
            }
        }
    }

    if (validationError != null) {
        Text(
            text = validationError.orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val sampleLinkToTest = listOf(defaultLink, yearlyLink, quarterlyLink, monthlyLink)
            .map { it.trim() }
            .firstOrNull { it.isNotBlank() }

        OutlinedButton(
            onClick = {
                val cleanUpi = upiId.trim().takeIf { it.isNotBlank() }
                if (sampleLinkToTest != null) {
                    if (!PaymentLinkValidator.isValidHttpsPaymentLink(sampleLinkToTest)) {
                        validationError = "Payment link must start with https:// and use a valid public website domain."
                    } else {
                        validationError = null
                        PaymentLinkValidator.openPaymentLink(context, sampleLinkToTest)
                            .onFailure { err -> onMessage(err.localizedMessage ?: "Unable to open link") }
                    }
                } else if (cleanUpi != null && PaymentLinkValidator.isValidUpiId(cleanUpi)) {
                    validationError = null
                    PaymentLinkValidator.openUpiPayment(
                        context = context,
                        upiId = cleanUpi,
                        merchantName = merchantName.ifBlank { "StaffCheck" },
                        amountInr = monthlyPriceText.toDoubleOrNull() ?: 500.0,
                        planLabel = "1 Month Plan"
                    ).onFailure { err -> onMessage(err.localizedMessage ?: "Unable to open UPI app") }
                } else {
                    validationError = "Enter a valid UPI ID or https:// link first to test."
                }
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .height(50.dp)
                .testTag("test_payment_link_button")
        ) {
            Text("Test Pay")
        }

        Button(
            onClick = {
                val p1m = monthlyPriceText.trim().toDoubleOrNull()
                val p3m = quarterlyPriceText.trim().toDoubleOrNull()
                val p1y = yearlyPriceText.trim().toDoubleOrNull()
                val cleanDefault = defaultLink.trim().takeIf { it.isNotBlank() }
                val cleanMonthly = monthlyLink.trim().takeIf { it.isNotBlank() }
                val cleanQuarterly = quarterlyLink.trim().takeIf { it.isNotBlank() }
                val cleanYearly = yearlyLink.trim().takeIf { it.isNotBlank() }
                val cleanUpi = upiId.trim().takeIf { it.isNotBlank() }

                val err = when {
                    p1m == null || p1m !in 1.0..10_000_000.0 -> "Enter a valid 1 Month price (₹1 or more)."
                    p3m == null || p3m !in 1.0..10_000_000.0 -> "Enter a valid 3 Month price (₹1 or more)."
                    p1y == null || p1y !in 1.0..10_000_000.0 -> "Enter a valid 1 Year price (₹1 or more)."
                    cleanDefault != null && !PaymentLinkValidator.isValidHttpsPaymentLink(cleanDefault) ->
                        "Default Payment Link must start with https:// (valid public domain)."
                    cleanMonthly != null && !PaymentLinkValidator.isValidHttpsPaymentLink(cleanMonthly) ->
                        "1 Month Payment Link must start with https:// (valid public domain)."
                    cleanQuarterly != null && !PaymentLinkValidator.isValidHttpsPaymentLink(cleanQuarterly) ->
                        "3 Month Payment Link must start with https:// (valid public domain)."
                    cleanYearly != null && !PaymentLinkValidator.isValidHttpsPaymentLink(cleanYearly) ->
                        "1 Year Payment Link must start with https:// (valid public domain)."
                    cleanUpi != null && !PaymentLinkValidator.isValidUpiId(cleanUpi) ->
                        "Enter a valid UPI ID (e.g. paytmqraepd520upb@paytm)."
                    else -> null
                }

                if (err != null) {
                    validationError = err
                } else {
                    validationError = null
                    onSaveConfig(
                        merchantName.trim().ifBlank { "StaffCheck" },
                        p1m!!,
                        p3m!!,
                        p1y!!,
                        cleanDefault,
                        cleanMonthly,
                        cleanQuarterly,
                        cleanYearly,
                        cleanUpi
                    )
                }
            },
            enabled = !isSaving,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .weight(1f)
                .height(50.dp)
                .testTag("save_subscription_config_button")
        ) {
            if (isSaving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(stringResource(R.string.action_save_payment_link))
        }
    }
}
