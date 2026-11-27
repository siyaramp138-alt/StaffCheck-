package com.example.data

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Locale
import kotlin.math.roundToInt

enum class SubscriptionPlanTier(
    val displayName: String,
    val shortLabel: String,
    val durationDays: Int,
    val monthsCount: Int,
    val defaultPriceInr: Double,
    val badgeText: String?,
    val subtitle: String
) {
    FREE(
        displayName = "No Active Plan",
        shortLabel = "Free",
        durationDays = 0,
        monthsCount = 0,
        defaultPriceInr = 0.0,
        badgeText = null,
        subtitle = "Start your 7-Day Free Demo or choose a plan"
    ),
    DEMO_7D(
        displayName = "7-Day Free Demo",
        shortLabel = "7-Day Demo",
        durationDays = 7,
        monthsCount = 0,
        defaultPriceInr = 0.0,
        badgeText = "Free Trial",
        subtitle = "Try all StaffCheck Pro features free for 7 days"
    ),
    MONTHLY_1M(
        displayName = "1 Month Plan",
        shortLabel = "1 Month",
        durationDays = 30,
        monthsCount = 1,
        defaultPriceInr = 500.0,
        badgeText = null,
        subtitle = "30 days full StaffCheck Pro access"
    ),
    QUARTERLY_3M(
        displayName = "3 Month Plan",
        shortLabel = "3 Months",
        durationDays = 90,
        monthsCount = 3,
        defaultPriceInr = 1500.0,
        badgeText = "Popular",
        subtitle = "90 days • Unlimited staff, payroll & exports"
    ),
    YEARLY_1Y(
        displayName = "1 Year Plan",
        shortLabel = "1 Year",
        durationDays = 365,
        monthsCount = 12,
        defaultPriceInr = 4500.0,
        badgeText = "Best Value",
        subtitle = "365 days • Save ₹1,500 compared to monthly"
    ),
    THREE_YEAR_3Y(
        displayName = "3 Year Plan",
        shortLabel = "3 Years",
        durationDays = 1095,
        monthsCount = 36,
        defaultPriceInr = 12000.0,
        badgeText = null,
        subtitle = "Legacy 3-year plan"
    );

    companion object {
        val paidPlans: List<SubscriptionPlanTier> = listOf(
            MONTHLY_1M,
            QUARTERLY_3M,
            YEARLY_1Y
        )

        fun fromRaw(raw: String?): SubscriptionPlanTier {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FREE
        }
    }
}

enum class SubscriptionPaymentStatus(val label: String) {
    TRIAL("Demo Available"),
    PENDING_VERIFICATION("Payment Recorded"),
    ACTIVE("Active");

    companion object {
        fun fromRaw(raw: String?): SubscriptionPaymentStatus {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: TRIAL
        }
    }
}

@Keep
@IgnoreExtraProperties
data class SubscriptionPlanConfig(
    @DocumentId val id: String = "",
    val updatedBy: String = "",
    val merchantName: String = DEFAULT_MERCHANT_NAME,
    val monthlyPrice: Double = SubscriptionPlanTier.MONTHLY_1M.defaultPriceInr,
    val quarterlyPrice: Double? = SubscriptionPlanTier.QUARTERLY_3M.defaultPriceInr,
    val yearlyPrice: Double = SubscriptionPlanTier.YEARLY_1Y.defaultPriceInr,
    val threeYearPrice: Double? = null,
    val defaultPaymentLink: String? = null,
    val monthlyPaymentLink: String? = null,
    val quarterlyPaymentLink: String? = null,
    val yearlyPaymentLink: String? = null,
    val threeYearPaymentLink: String? = null,
    val upiId: String? = DEFAULT_UPI_ID,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    companion object {
        const val DEFAULT_MERCHANT_NAME = "StaffCheck"
        const val DEFAULT_UPI_ID = "paytmqraepd520upb@paytm"
    }
}

@Keep
@IgnoreExtraProperties
data class WorkspaceSubscription(
    @DocumentId val id: String = "",
    val userId: String = "",
    val activePlanTier: String = SubscriptionPlanTier.FREE.name,
    val paymentStatus: String = SubscriptionPaymentStatus.TRIAL.name,
    val paymentReference: String? = null,
    val paidAmount: Double? = null,
    val activatedDateKey: String? = null,
    val expiresDateKey: String? = null,
    val merchantName: String? = null,
    val monthlyPrice: Double? = null,
    val quarterlyPrice: Double? = null,
    val yearlyPrice: Double? = null,
    val threeYearPrice: Double? = null,
    val defaultPaymentLink: String? = null,
    val monthlyPaymentLink: String? = null,
    val quarterlyPaymentLink: String? = null,
    val yearlyPaymentLink: String? = null,
    val threeYearPaymentLink: String? = null,
    val upiId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedTier(): SubscriptionPlanTier = SubscriptionPlanTier.fromRaw(activePlanTier)
    fun parsedStatus(): SubscriptionPaymentStatus = SubscriptionPaymentStatus.fromRaw(paymentStatus)
}

data class EffectiveSubscriptionPlans(
    val merchantName: String = SubscriptionPlanConfig.DEFAULT_MERCHANT_NAME,
    val monthlyPrice: Double = SubscriptionPlanTier.MONTHLY_1M.defaultPriceInr,
    val quarterlyPrice: Double = SubscriptionPlanTier.QUARTERLY_3M.defaultPriceInr,
    val yearlyPrice: Double = SubscriptionPlanTier.YEARLY_1Y.defaultPriceInr,
    val defaultPaymentLink: String? = null,
    val monthlyPaymentLink: String? = null,
    val quarterlyPaymentLink: String? = null,
    val yearlyPaymentLink: String? = null,
    val upiId: String = SubscriptionPlanConfig.DEFAULT_UPI_ID,
    val activePlanTier: SubscriptionPlanTier = SubscriptionPlanTier.FREE,
    val paymentStatus: SubscriptionPaymentStatus = SubscriptionPaymentStatus.TRIAL,
    val paymentReference: String? = null,
    val paidAmount: Double? = null,
    val activatedDateKey: String? = null,
    val expiresDateKey: String? = null,
    val hasGlobalConfig: Boolean = false
) {
    fun priceFor(tier: SubscriptionPlanTier): Double = when (tier) {
        SubscriptionPlanTier.FREE, SubscriptionPlanTier.DEMO_7D -> 0.0
        SubscriptionPlanTier.MONTHLY_1M -> monthlyPrice
        SubscriptionPlanTier.QUARTERLY_3M -> quarterlyPrice
        SubscriptionPlanTier.YEARLY_1Y -> yearlyPrice
        SubscriptionPlanTier.THREE_YEAR_3Y -> SubscriptionPlanTier.THREE_YEAR_3Y.defaultPriceInr
    }

    fun monthlyEquivalentFor(tier: SubscriptionPlanTier): Double {
        if (tier.monthsCount <= 0) return 0.0
        return priceFor(tier) / tier.monthsCount
    }

    fun savingsPercentFor(tier: SubscriptionPlanTier): Int {
        if (tier.monthsCount <= 1 || monthlyPrice <= 0.0) return 0
        val regularTotal = monthlyPrice * tier.monthsCount
        val planPrice = priceFor(tier)
        if (planPrice >= regularTotal) return 0
        return (((regularTotal - planPrice) / regularTotal) * 100.0)
            .roundToInt()
            .coerceIn(0, 95)
    }

    fun specificLinkFor(tier: SubscriptionPlanTier): String? = when (tier) {
        SubscriptionPlanTier.MONTHLY_1M -> monthlyPaymentLink
        SubscriptionPlanTier.QUARTERLY_3M -> quarterlyPaymentLink
        SubscriptionPlanTier.YEARLY_1Y -> yearlyPaymentLink
        else -> null
    }?.takeIf { PaymentLinkValidator.isValidHttpsPaymentLink(it) }

    fun paymentLinkFor(tier: SubscriptionPlanTier): String? {
        return specificLinkFor(tier)
            ?: defaultPaymentLink?.takeIf { PaymentLinkValidator.isValidHttpsPaymentLink(it) }
    }

    val validUpiId: String?
        get() = PaymentLinkValidator.normalizeUpiId(upiId)

    val isDefaultPaytmQrActive: Boolean
        get() = validUpiId.equals(SubscriptionPlanConfig.DEFAULT_UPI_ID, ignoreCase = true)

    val isDemoActive: Boolean
        get() = activePlanTier == SubscriptionPlanTier.DEMO_7D && paymentStatus == SubscriptionPaymentStatus.ACTIVE

    val canStartFreeDemo: Boolean
        get() = activePlanTier == SubscriptionPlanTier.FREE

    val hasAnyPaymentLink: Boolean
        get() = listOfNotNull(
            defaultPaymentLink,
            monthlyPaymentLink,
            quarterlyPaymentLink,
            yearlyPaymentLink
        ).any { PaymentLinkValidator.isValidHttpsPaymentLink(it) }

    val hasAnyPaymentMethod: Boolean
        get() = hasAnyPaymentLink || validUpiId != null

    companion object {
        fun merge(
            globalConfig: SubscriptionPlanConfig?,
            workspace: WorkspaceSubscription?
        ): EffectiveSubscriptionPlans {
            val resolvedMerchant = workspace?.merchantName?.takeIf { it.isNotBlank() }
                ?: globalConfig?.merchantName?.takeIf { it.isNotBlank() }
                ?: SubscriptionPlanConfig.DEFAULT_MERCHANT_NAME

            val resolvedMonthly = workspace?.monthlyPrice?.takeIf { it in 1.0..10_000_000.0 }
                ?: globalConfig?.monthlyPrice?.takeIf { it in 1.0..10_000_000.0 }
                ?: SubscriptionPlanTier.MONTHLY_1M.defaultPriceInr

            val resolvedQuarterly = workspace?.quarterlyPrice?.takeIf { it in 1.0..10_000_000.0 }
                ?: globalConfig?.quarterlyPrice?.takeIf { it in 1.0..10_000_000.0 }
                ?: SubscriptionPlanTier.QUARTERLY_3M.defaultPriceInr

            val resolvedYearly = workspace?.yearlyPrice?.takeIf { it in 1.0..10_000_000.0 }
                ?: globalConfig?.yearlyPrice?.takeIf { it in 1.0..10_000_000.0 }
                ?: SubscriptionPlanTier.YEARLY_1Y.defaultPriceInr

            val resolvedDefaultLink = PaymentLinkValidator.normalizeHttpsLink(workspace?.defaultPaymentLink)
                ?: PaymentLinkValidator.normalizeHttpsLink(globalConfig?.defaultPaymentLink)

            val resolvedMonthlyLink = PaymentLinkValidator.normalizeHttpsLink(workspace?.monthlyPaymentLink)
                ?: PaymentLinkValidator.normalizeHttpsLink(globalConfig?.monthlyPaymentLink)

            val resolvedQuarterlyLink = PaymentLinkValidator.normalizeHttpsLink(workspace?.quarterlyPaymentLink)
                ?: PaymentLinkValidator.normalizeHttpsLink(globalConfig?.quarterlyPaymentLink)

            val resolvedYearlyLink = PaymentLinkValidator.normalizeHttpsLink(workspace?.yearlyPaymentLink)
                ?: PaymentLinkValidator.normalizeHttpsLink(globalConfig?.yearlyPaymentLink)

            val resolvedUpi = PaymentLinkValidator.normalizeUpiId(workspace?.upiId)
                ?: PaymentLinkValidator.normalizeUpiId(globalConfig?.upiId)
                ?: SubscriptionPlanConfig.DEFAULT_UPI_ID

            return EffectiveSubscriptionPlans(
                merchantName = resolvedMerchant,
                monthlyPrice = resolvedMonthly,
                quarterlyPrice = resolvedQuarterly,
                yearlyPrice = resolvedYearly,
                defaultPaymentLink = resolvedDefaultLink,
                monthlyPaymentLink = resolvedMonthlyLink,
                quarterlyPaymentLink = resolvedQuarterlyLink,
                yearlyPaymentLink = resolvedYearlyLink,
                upiId = resolvedUpi,
                activePlanTier = workspace?.parsedTier() ?: SubscriptionPlanTier.FREE,
                paymentStatus = workspace?.parsedStatus() ?: SubscriptionPaymentStatus.TRIAL,
                paymentReference = workspace?.paymentReference?.takeIf { it.isNotBlank() },
                paidAmount = workspace?.paidAmount,
                activatedDateKey = workspace?.activatedDateKey,
                expiresDateKey = workspace?.expiresDateKey,
                hasGlobalConfig = globalConfig != null
            )
        }
    }
}

object PaymentLinkValidator {
    const val APP_OWNER_EMAIL = "siyaramp138@gmail.com"

    private val httpsUrlPattern = Regex("^https://[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}(/.*)?$")
    private val upiIdPattern = Regex("^[a-zA-Z0-9._\\-]{2,64}@[a-zA-Z0-9]{2,32}$")
    private val ipv4Pattern = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")

    fun isAppOwnerEmail(rawEmail: String?): Boolean {
        return DateHelper.normalizeEmail(rawEmail) == APP_OWNER_EMAIL
    }

    fun isValidHttpsPaymentLink(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.length !in 12..500) return false
        if (trimmed.any { it.isWhitespace() }) return false
        if (!httpsUrlPattern.matches(trimmed)) return false

        val uri = try {
            Uri.parse(trimmed)
        } catch (_: Exception) {
            return false
        }

        if (!"https".equals(uri.scheme, ignoreCase = true)) return false
        if (!uri.userInfo.isNullOrEmpty()) return false

        val host = uri.host?.lowercase(Locale.US) ?: return false
        if (host.isBlank() || !host.contains('.') || host.startsWith('.') || host.endsWith('.')) {
            return false
        }
        if (host.contains("..")) return false
        if (isDisallowedPrivateHost(host)) return false

        return true
    }

    fun normalizeHttpsLink(raw: String?): String? {
        val trimmed = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return trimmed.takeIf { isValidHttpsPaymentLink(it) }
    }

    fun isValidUpiId(raw: String): Boolean {
        val trimmed = raw.trim()
        return trimmed.length in 5..100 && upiIdPattern.matches(trimmed)
    }

    fun normalizeUpiId(raw: String?): String? {
        val trimmed = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return trimmed.takeIf { isValidUpiId(it) }
    }

    fun buildUpiPaymentUri(
        upiId: String,
        merchantName: String,
        amountInr: Double,
        planLabel: String
    ): Uri? {
        val cleanUpi = normalizeUpiId(upiId) ?: return null
        if (amountInr.isNaN() || amountInr.isInfinite() || amountInr < 1.0 || amountInr > 10_000_000.0) {
            return null
        }
        val cleanMerchant = merchantName.trim().ifBlank { SubscriptionPlanConfig.DEFAULT_MERCHANT_NAME }.take(60)
        val cleanNote = "StaffCheck $planLabel".take(80)
        val formattedAmount = String.format(Locale.US, "%.2f", amountInr)

        return Uri.Builder()
            .scheme("upi")
            .authority("pay")
            .appendQueryParameter("pa", cleanUpi)
            .appendQueryParameter("pn", cleanMerchant)
            .appendQueryParameter("am", formattedAmount)
            .appendQueryParameter("cu", "INR")
            .appendQueryParameter("tn", cleanNote)
            .build()
    }

    fun openPaymentLink(context: Context, rawUrl: String): Result<Unit> {
        val safeUrl = normalizeHttpsLink(rawUrl)
            ?: return Result.failure(IllegalArgumentException("Please enter a valid https:// payment link."))
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            Result.success(Unit)
        } catch (_: ActivityNotFoundException) {
            Result.failure(IllegalStateException("No browser app found to open this payment link."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun openUpiPayment(
        context: Context,
        upiId: String,
        merchantName: String,
        amountInr: Double,
        planLabel: String
    ): Result<Unit> {
        val upiUri = buildUpiPaymentUri(upiId, merchantName, amountInr, planLabel)
            ?: return Result.failure(IllegalArgumentException("Invalid UPI ID or plan amount."))
        return try {
            val intent = Intent(Intent.ACTION_VIEW, upiUri)
            val chooser = Intent.createChooser(intent, "Pay with Paytm / UPI App").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            Result.success(Unit)
        } catch (_: ActivityNotFoundException) {
            Result.failure(IllegalStateException("No UPI app installed on this device. Scan the QR code or copy the UPI ID instead."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun sharePlanPaymentDetails(
        context: Context,
        merchantName: String,
        tier: SubscriptionPlanTier,
        priceInr: Double,
        paymentLink: String?,
        upiId: String?
    ): Result<Unit> {
        val safeLink = normalizeHttpsLink(paymentLink)
        val safeUpi = normalizeUpiId(upiId)
        val upiDeepLink = safeUpi?.let {
            buildUpiPaymentUri(it, merchantName, priceInr, tier.displayName)?.toString()
        }
        val lines = buildList {
            add("$merchantName — ${tier.displayName} (${DateHelper.formatInr(priceInr)})")
            add(tier.subtitle)
            if (safeLink != null) {
                add("Payment Link: $safeLink")
            }
            if (safeUpi != null) {
                add("Paytm / UPI ID: $safeUpi")
            }
            if (upiDeepLink != null) {
                add("Direct UPI Pay: $upiDeepLink")
            }
        }
        return try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "$merchantName ${tier.displayName}")
                putExtra(Intent.EXTRA_TEXT, lines.joinToString("\n"))
            }
            val chooser = Intent.createChooser(intent, "Share Payment Details").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun isDisallowedPrivateHost(host: String): Boolean {
        if (host == "localhost" || host.endsWith(".local") || host.endsWith(".internal") || host == "::1") {
            return true
        }
        if (ipv4Pattern.matches(host)) {
            val parts = host.split('.').mapNotNull { it.toIntOrNull() }
            if (parts.size != 4) return true
            val first = parts[0]
            val second = parts[1]
            if (first == 0 || first == 10 || first == 127) return true
            if (first == 169 && second == 254) return true
            if (first == 192 && second == 168) return true
            if (first == 172 && second in 16..31) return true
            if (first == 100 && second in 64..127) return true
            return true
        }
        return false
    }
}
