package com.pingback.core.billing

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.pingback.core.model.AppShellPreferencesRepository
import com.pingback.core.model.BillingRepository
import com.pingback.core.model.ProState
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Google Play Billing integration for the optional one-time lifetime Pro unlock.
 * Never fabricates a successful purchase; reports unavailable/offline errors honestly.
 */
@Singleton
class PlayBillingRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val shellPrefs: AppShellPreferencesRepository,
) : BillingRepository, PurchasesUpdatedListener {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var cachedProductDetails: ProductDetails? = null

    private val _proState = MutableStateFlow(ProState())
    override val proState: StateFlow<ProState> = _proState.asStateFlow()

    private val billingClient: BillingClient = BillingClient.newBuilder(context)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .build(),
        )
        .build()

    init {
        scope.launch {
            val verifiedOffline = shellPrefs.cachedProVerified.first()
            if (verifiedOffline) {
                _proState.update { it.copy(isProUnlocked = true) }
            }
        }
    }

    override fun startConnectionAndRefresh() {
        if (billingClient.isReady) {
            queryProductDetails()
            queryOwnedPurchases(userInitiated = false)
            return
        }
        _proState.update { it.copy(isLoading = true, statusMessage = null, isError = false) }
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    _proState.update { it.copy(billingAvailable = true, isLoading = false) }
                    queryProductDetails()
                    queryOwnedPurchases(userInitiated = false)
                } else {
                    _proState.update {
                        it.copy(
                            isLoading = false,
                            billingAvailable = false,
                            statusMessage = mapBillingError(result.responseCode),
                            isError = false,
                        )
                    }
                }
            }

            override fun onBillingServiceDisconnected() {
                _proState.update { it.copy(isLoading = false) }
            }
        })
    }

    override fun launchPurchaseFlow(activityHost: Any) {
        val activity = activityHost as? Activity ?: return
        if (!billingClient.isReady) {
            _proState.update {
                it.copy(
                    statusMessage = "Google Play Billing is not connected right now. Check your connection and try again.",
                    isError = true,
                )
            }
            startConnectionAndRefresh()
            return
        }
        val details = cachedProductDetails
        if (details == null) {
            _proState.update {
                it.copy(
                    statusMessage = "Pro product pricing is not available yet from Google Play.",
                    isError = true,
                )
            }
            queryProductDetails()
            return
        }

        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(
                    BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(details)
                        .build(),
                ),
            )
            .build()
        val launchResult = billingClient.launchBillingFlow(activity, params)
        if (launchResult.responseCode != BillingClient.BillingResponseCode.OK) {
            _proState.update {
                it.copy(
                    statusMessage = mapBillingError(launchResult.responseCode),
                    isError = true,
                )
            }
        }
    }

    override fun restorePurchases() {
        if (!billingClient.isReady) {
            _proState.update {
                it.copy(
                    isLoading = true,
                    statusMessage = "Connecting to Google Play to check purchases…",
                    isError = false,
                )
            }
            startConnectionAndRefresh()
            return
        }
        queryOwnedPurchases(userInitiated = true)
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                if (purchases.isNullOrEmpty()) return
                purchases.forEach { handlePurchase(it, userInitiated = true) }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                _proState.update { it.copy(statusMessage = "Purchase canceled.", isError = false) }
            }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                queryOwnedPurchases(userInitiated = true)
            }
            else -> {
                _proState.update {
                    it.copy(statusMessage = mapBillingError(result.responseCode), isError = true)
                }
            }
        }
    }

    private fun queryProductDetails() {
        val product = QueryProductDetailsParams.Product.newBuilder()
            .setProductId(BuildConfig.PRO_PRODUCT_ID)
            .setProductType(BillingClient.ProductType.INAPP)
            .build()
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(listOf(product))
            .build()

        billingClient.queryProductDetailsAsync(params) { result, detailsResult ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                val list = detailsResult.productDetailsList
                val details = list.firstOrNull { it.productId == BuildConfig.PRO_PRODUCT_ID }
                cachedProductDetails = details
                _proState.update {
                    it.copy(
                        formattedPrice = details?.oneTimePurchaseOfferDetails?.formattedPrice,
                        productTitle = details?.name,
                    )
                }
            } else {
                Log.w(TAG, "Product details query failed: code=${result.responseCode}")
            }
        }
    }

    private fun queryOwnedPurchases(userInitiated: Boolean) {
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()

        billingClient.queryPurchasesAsync(params) { result, purchases ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                if (userInitiated) {
                    _proState.update {
                        it.copy(
                            isLoading = false,
                            statusMessage = mapBillingError(result.responseCode),
                            isError = true,
                        )
                    }
                }
                return@queryPurchasesAsync
            }

            val proPurchase = purchases.firstOrNull {
                BuildConfig.PRO_PRODUCT_ID in it.products
            }
            if (proPurchase != null) {
                handlePurchase(proPurchase, userInitiated = userInitiated)
            } else {
                scope.launch { shellPrefs.setCachedProVerified(false) }
                _proState.update {
                    it.copy(
                        isProUnlocked = false,
                        isLoading = false,
                        statusMessage = if (userInitiated) "No previous PingBack Pro purchase found for this Google Play account." else it.statusMessage,
                        isError = false,
                    )
                }
            }
        }
    }

    private fun handlePurchase(purchase: Purchase, userInitiated: Boolean) {
        if (BuildConfig.PRO_PRODUCT_ID !in purchase.products) return
        when (purchase.purchaseState) {
            Purchase.PurchaseState.PURCHASED -> {
                if (!purchase.isAcknowledged) {
                    val ackParams = AcknowledgePurchaseParams.newBuilder()
                        .setPurchaseToken(purchase.purchaseToken)
                        .build()
                    billingClient.acknowledgePurchase(ackParams) { ackResult ->
                        if (ackResult.responseCode == BillingClient.BillingResponseCode.OK) {
                            scope.launch { shellPrefs.setCachedProVerified(true) }
                            _proState.update {
                                it.copy(
                                    isProUnlocked = true,
                                    isLoading = false,
                                    statusMessage = "PingBack Pro is active on this device.",
                                    isError = false,
                                )
                            }
                        } else {
                            _proState.update {
                                it.copy(
                                    isLoading = false,
                                    statusMessage = "Purchase received, waiting for Play acknowledgment.",
                                    isError = true,
                                )
                            }
                        }
                    }
                } else {
                    scope.launch { shellPrefs.setCachedProVerified(true) }
                    _proState.update {
                        it.copy(
                            isProUnlocked = true,
                            isLoading = false,
                            statusMessage = if (userInitiated) "PingBack Pro purchase restored." else null,
                            isError = false,
                        )
                    }
                }
            }
            Purchase.PurchaseState.PENDING -> {
                _proState.update {
                    it.copy(
                        isLoading = false,
                        statusMessage = "Purchase is pending confirmation in Google Play.",
                        isError = false,
                    )
                }
            }
            else -> Unit
        }
    }

    private fun mapBillingError(code: Int): String = when (code) {
        BillingClient.BillingResponseCode.BILLING_UNAVAILABLE ->
            "Google Play Billing is unavailable on this device."
        BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE,
        BillingClient.BillingResponseCode.NETWORK_ERROR,
        -> "Unable to reach Google Play right now. Core reminders remain fully available offline."
        BillingClient.BillingResponseCode.ITEM_UNAVAILABLE ->
            "PingBack Pro is not currently published in this Google Play track."
        BillingClient.BillingResponseCode.ERROR ->
            "Google Play returned an error. Please try again later."
        else -> "Purchase unavailable right now (code $code)."
    }

    private companion object {
        const val TAG = "PingBackBilling"
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class BillingModule {
    @Binds
    @Singleton
    abstract fun bindBillingRepository(impl: PlayBillingRepository): BillingRepository
}
