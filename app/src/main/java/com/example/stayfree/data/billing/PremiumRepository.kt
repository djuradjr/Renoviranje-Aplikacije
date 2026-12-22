package com.example.stayfree.data.billing

import android.app.Activity
import android.content.Context
import android.util.Base64
import android.util.Log
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.InAppMessageParams
import com.android.billingclient.api.InAppMessageResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.example.stayfree.data.local.preferences.AppPreferences
import com.example.stayfree.worker.TrialReminderWorker
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * The only writer of the premium state. With no backend, Play is asked on app start, on
 * every resume and periodically while the process lives — the a11y service keeps it alive
 * for days, and a lapsed subscription must stop blocking without the user opening the app.
 * The verified result lands in [AppPreferences.premiumActive], which the app observes.
 */
@Singleton
class PremiumRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val prefs: AppPreferences
) : PurchasesUpdatedListener {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshLock = Mutex()
    private val connectLock = Mutex()
    /** Tokens being acknowledged right now: two refreshes in a row must not both send one. */
    private val acknowledging: MutableSet<String> = ConcurrentHashMap.newKeySet()

    @Volatile private var connected = false
    /** Whether the subscription will charge again; null until Play has said. */
    @Volatile private var renews: Boolean? = null
    // Needed to launch the purchase sheet for a plan picked from the last loadPlans().
    @Volatile private var premiumDetails: ProductDetails? = null

    /** Current premium state for UI gates; follows every refresh. */
    val isPremium: StateFlow<Boolean> =
        prefs.premiumActive.stateIn(scope, SharingStarted.Eagerly, false)

    private val _purchasePending = MutableStateFlow(false)
    /** A purchase paid by a slow method (cash, bank transfer) that Play hasn't confirmed yet. */
    val purchasePending: StateFlow<Boolean> = _purchasePending

    private val billingClient: BillingClient = BillingClient.newBuilder(context)
        .setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    private val licenseKey: ByteArray? by lazy { decodeBase64(LICENSE_KEY) }

    fun start() {
        scope.launch {
            while (isActive) {
                refreshNow()
                delay(PERIODIC_REFRESH_MS)
            }
        }
    }

    fun refresh() {
        scope.launch { refreshNow() }
    }

    /** Null when Play can't list the plans (no Play Store, signed out, products not live). */
    suspend fun loadPlans(): List<PremiumPlan>? = withContext(Dispatchers.IO) {
        DebugPremium.fakePlans(context) ?: withTimeoutOrNull(PLAY_TIMEOUT_MS) {
            // One retry: a "no plans" screen loses the sale, and Play is often ready a second later.
            queryPlans() ?: run {
                delay(PLANS_RETRY_MS)
                queryPlans()
            }
        }
    }

    /** Main thread only. False when the Play purchase sheet could not open. */
    fun launchPurchase(activity: Activity, plan: PremiumPlan): Boolean {
        DebugPremium.fakePurchase(context)?.let { boughtAt ->
            scope.launch {
                prefs.setTrialOffer(trialOffer(plan, boughtAt))
                noteTrialStart(boughtAt)
                refreshNow()
            }
            return true
        }
        val details = premiumDetails ?: return false
        // Stored before the sheet opens: the app may not live to see the purchase come back.
        scope.launch { prefs.setTrialOffer(trialOffer(plan, System.currentTimeMillis())) }
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(
                    BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(details)
                        .setOfferToken(plan.offerToken)
                        .build()
                )
            )
            .build()
        val code = billingClient.launchBillingFlow(activity, params).responseCode
        if (code != BillingResponseCode.OK) Log.w(TAG, "Purchase sheet failed: $code")
        return code == BillingResponseCode.OK
    }

    /** Asks Play right now whether this Google account already owns premium. */
    suspend fun restore(): RestoreResult = withContext(Dispatchers.IO) {
        val answer = refreshNow()
        RestoreResult.of(answer, cached = prefs.premiumActive.first())
    }

    /**
     * Play's own snackbar for a declined renewal, with a link to fix the payment method.
     * Play decides whether there is anything to show, at most once a day; without it a
     * subscription on hold would just silently stop being premium.
     */
    suspend fun showPaymentProblem(activity: Activity) {
        val ready = withContext(Dispatchers.IO) { withTimeoutOrNull(PLAY_TIMEOUT_MS) { connect() } }
        if (ready != true) return
        val params = InAppMessageParams.newBuilder()
            .addInAppMessageCategoryToShow(InAppMessageParams.InAppMessageCategoryId.TRANSACTIONAL)
            .build()
        withContext(Dispatchers.Main) {
            // Posted: Play draws over the activity's window, so that has to be attached first.
            activity.window.decorView.post {
                if (activity.isFinishing || activity.isDestroyed) return@post
                billingClient.showInAppMessages(activity, params) { result ->
                    if (result.responseCode == InAppMessageResult.InAppMessageResponseCode.SUBSCRIPTION_STATUS_UPDATED) {
                        refresh()
                    }
                }
            }
        }
    }

    // ---- Trial reminder ------------------------------------------------------------

    suspend fun trial(): Trial? = prefs.trial.first()

    /** The trial to remind about now, or null: not due, already done, or cancelled in Play. */
    suspend fun trialToRemind(): Trial? = withContext(Dispatchers.IO) {
        val trial = trial()?.takeIf { it.isReminderDue(System.currentTimeMillis()) } ?: return@withContext null
        // Without an answer from Play the promise still holds: better one reminder too many.
        refreshNow()
        trial.takeIf { renews != false }
    }

    suspend fun markTrialReminded() = prefs.setTrialReminded()

    private fun trialOffer(plan: PremiumPlan, launchedAt: Long): TrialOffer? =
        if (plan.trialDays <= 0) null else TrialOffer(plan.trialDays, plan.price, plan.months, launchedAt)

    private suspend fun noteTrialStart(purchaseTime: Long) {
        val trial = prefs.startTrial(purchaseTime) ?: return
        if (Trial.reminderDay(((trial.endsAt - purchaseTime) / Trial.DAY_MS).toInt()) != null) {
            TrialReminderWorker.schedule(context, trial)
        }
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        // Only carries the purchases just made; a full query keeps one code path.
        if (result.responseCode == BillingResponseCode.OK) refresh()
    }

    private suspend fun refreshNow(): Boolean? = refreshLock.withLock { queryAndPublish() }

    /** What Play said, or null when it could not answer. */
    private suspend fun queryAndPublish(): Boolean? {
        // A Play call that never answers must not hold the lock for the life of the process.
        val active = DebugPremium.override(context)
            ?: withTimeoutOrNull(PLAY_TIMEOUT_MS) { queryPlay() }
            ?: return null
        prefs.setPremiumActive(active)
        Log.i(TAG, "Premium refreshed: active=$active")
        return active
    }

    /** Null when Play could not answer: the cached state stays rather than revoking a payer. */
    private suspend fun queryPlay(): Boolean? {
        if (!connect()) return null
        val subscriptions = queryPurchases(BillingClient.ProductType.SUBS) ?: return null
        _purchasePending.value = subscriptions.any {
            PREMIUM_PRODUCT_ID in it.products && it.purchaseState == Purchase.PurchaseState.PENDING
        }
        val subscription = owned(subscriptions, PREMIUM_PRODUCT_ID)
        renews = subscription?.isAutoRenewing ?: false
        if (subscription != null) {
            noteTrialStart(subscription.purchaseTime)
            return true
        }
        // Google's reviewers won't take a free trial, and a subscription promo code is one.
        // This one-time product is never offered in the app; only a Play promo code grants it.
        val oneTime = queryPurchases(BillingClient.ProductType.INAPP) ?: return null
        return owned(oneTime, REVIEW_PRODUCT_ID) != null
    }

    /** The paid, genuine purchase of [productId], or null. Acknowledges what still needs it. */
    private fun owned(purchases: List<Purchase>, productId: String): Purchase? {
        val purchased = purchases.filter {
            productId in it.products && it.purchaseState == Purchase.PurchaseState.PURCHASED
        }
        val genuine = purchased.filter(::isSignedByPlay)
        if (genuine.size < purchased.size) {
            Log.w(TAG, "Rejected ${purchased.size - genuine.size} purchase(s) with a bad signature")
        }
        // In the background: a slow acknowledgement must not keep premium from a payer.
        genuine.filterNot { it.isAcknowledged }.forEach(::acknowledgeInBackground)
        return genuine.firstOrNull()
    }

    private suspend fun queryPlans(): List<PremiumPlan>? {
        if (!connect()) return null
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                listOf(
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(PREMIUM_PRODUCT_ID)
                        .setProductType(BillingClient.ProductType.SUBS)
                        .build()
                )
            )
            .build()
        val (result, details) = suspendCancellableCoroutine { cont ->
            billingClient.queryProductDetailsAsync(params) { result, found ->
                if (cont.isActive) cont.resume(result to found.productDetailsList.firstOrNull())
            }
        }
        if (result.responseCode != BillingResponseCode.OK || details == null) {
            Log.w(TAG, "No plans: code=${result.responseCode}, product found=${details != null}")
            return null
        }
        premiumDetails = details
        return details.subscriptionOfferDetails.orEmpty()
            .groupBy { it.basePlanId }
            .mapNotNull { (_, offers) -> toPlan(offers) }
            .sortedBy { it.months }
            .ifEmpty { null }
    }

    // Play returns only the offers this user is eligible for, so a free-phase offer here is a
    // trial they can actually take; without one the plain base plan is sold.
    private fun toPlan(offers: List<ProductDetails.SubscriptionOfferDetails>): PremiumPlan? {
        val offer = offers.firstOrNull { o -> o.pricingPhases.pricingPhaseList.any { it.priceAmountMicros == 0L } }
            ?: offers.firstOrNull { it.offerId == null }
            ?: return null
        val phases = offer.pricingPhases.pricingPhaseList
        val recurring = phases.lastOrNull() ?: return null
        val months = PremiumPlan.months(recurring.billingPeriod) ?: return null
        val trialDays = phases.firstOrNull { it.priceAmountMicros == 0L }
            ?.let { PremiumPlan.days(it.billingPeriod) } ?: 0
        return PremiumPlan(
            months = months,
            price = recurring.formattedPrice,
            priceMicros = recurring.priceAmountMicros,
            currencyCode = recurring.priceCurrencyCode,
            trialDays = trialDays,
            offerToken = offer.offerToken
        )
    }

    // One attempt at a time: a second startConnection while the first is still connecting is
    // refused at once (DEVELOPER_ERROR), so the second caller waits for the first instead.
    private suspend fun connect(): Boolean = connectLock.withLock {
        // After the first setup, auto-reconnection heals dropped connections on the next call.
        if (connected) return true
        suspendCancellableCoroutine { cont ->
            billingClient.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    val ok = result.responseCode == BillingResponseCode.OK
                    if (ok) connected = true else Log.w(TAG, "Billing setup failed: ${result.responseCode}")
                    if (cont.isActive) cont.resume(ok)
                }

                override fun onBillingServiceDisconnected() = Unit
            })
        }
    }

    // Null when Play could not answer. Suspended (payment-hold) subscriptions are excluded
    // by default — exactly the "not entitled" case.
    private suspend fun queryPurchases(type: String): List<Purchase>? =
        suspendCancellableCoroutine { cont ->
            val params = QueryPurchasesParams.newBuilder().setProductType(type).build()
            billingClient.queryPurchasesAsync(params) { result, purchases ->
                val ok = result.responseCode == BillingResponseCode.OK
                if (!ok) Log.w(TAG, "Purchase query failed ($type): ${result.responseCode}")
                if (cont.isActive) cont.resume(purchases.takeIf { ok })
            }
        }

    // Play refunds anything unacknowledged after 3 days; a failure retries here a few times,
    // then on every later refresh.
    private fun acknowledgeInBackground(purchase: Purchase) {
        if (!acknowledging.add(purchase.purchaseToken)) return
        scope.launch {
            try {
                for (pause in ACK_RETRY_MS) {
                    delay(pause)
                    if (acknowledge(purchase)) break
                }
            } finally {
                acknowledging.remove(purchase.purchaseToken)
            }
        }
    }

    private suspend fun acknowledge(purchase: Purchase): Boolean {
        val params = AcknowledgePurchaseParams.newBuilder()
            .setPurchaseToken(purchase.purchaseToken)
            .build()
        val code = suspendCancellableCoroutine { cont ->
            billingClient.acknowledgePurchase(params) { result ->
                if (cont.isActive) cont.resume(result.responseCode)
            }
        }
        if (code != BillingResponseCode.OK) Log.w(TAG, "Acknowledge failed: $code")
        return code == BillingResponseCode.OK
    }

    private fun isSignedByPlay(purchase: Purchase): Boolean {
        val key = licenseKey ?: return false
        val signature = decodeBase64(purchase.signature) ?: return false
        return PurchaseVerifier.verify(key, purchase.originalJson, signature)
    }

    private fun decodeBase64(value: String): ByteArray? =
        if (value.isBlank()) null
        else try {
            Base64.decode(value, Base64.DEFAULT)
        } catch (e: IllegalArgumentException) {
            null
        }

    companion object {
        private const val TAG = "PremiumBilling"
        const val PREMIUM_PRODUCT_ID = "premium"
        const val REVIEW_PRODUCT_ID = "premium_review"
        private const val PERIODIC_REFRESH_MS = 6 * 60 * 60 * 1000L
        private const val PLAY_TIMEOUT_MS = 30_000L
        private const val PLANS_RETRY_MS = 1_000L
        /** Pause before each acknowledgement attempt. */
        private val ACK_RETRY_MS = listOf(0L, 5_000L, 30_000L)

        // Play Console → Monetize with Play → Monetization setup → Licensing. A public
        // key, safe to ship; a broken one makes every purchase fail verification.
        internal const val LICENSE_KEY =
            "MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEA6re054AeCK8u8b1N/JHw" +
            "PQXIjEsyUeXY4fo2sLU4WIS2O/vyyihhNUA0AIvx3m38QKbnXPtrRlvM/Gi7CkX/" +
            "uS+MOg6t0nACtMvQn2Met4FxUQngYX7OwMHOHB7V8LYIg3wsDDCC7acvT94whGbf" +
            "HpFnHatcZhCJHsFKALQCnufnhzznvNh9FaieOzDl17J8UZaV567NOALHD4MfZMEo" +
            "PWDNW1+OyRiVEVgg0LPmFEqeoFn7dGLV/FxaL5eYyZtg0ak6F4zdpVclQmgcsnHQ" +
            "LviDEIdhLCde+gjWdOOjES8Tzq+5pOS6e0Hpa5bOXXPnXsXCYCViNkknSvIzwZOV" +
            "lwIDAQAB"
    }
}
