package com.pingback.core.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.android.gms.ads.MobileAds
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import com.pingback.core.model.AdState
import com.pingback.core.model.AdsRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

@Singleton
class GoogleAdsRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : AdsRepository {

    private val isMobileAdsInitialized = AtomicBoolean(false)

    private val _adState = MutableStateFlow(
        AdState(
            isSdkInitialized = false,
            canRequestAds = false,
            privacyOptionsRequired = false,
            isBannerConfigured = BuildConfig.ADMOB_CONFIGURED && BuildConfig.BANNER_AD_UNIT_ID.isNotBlank(),
        ),
    )
    override val adState: StateFlow<AdState> = _adState.asStateFlow()

    override val bannerAdUnitId: String
        get() = BuildConfig.BANNER_AD_UNIT_ID

    override fun refreshConsentAndInitialize(activityHost: Any, onComplete: () -> Unit) {
        val activity = activityHost as? Activity ?: run {
            onComplete()
            return
        }
        if (!BuildConfig.ADMOB_CONFIGURED) {
            _adState.update { it.copy(canRequestAds = false, isBannerConfigured = false) }
            onComplete()
            return
        }

        val consentInfo = UserMessagingPlatform.getConsentInformation(activity)
        val params = ConsentRequestParameters.Builder()
            .setTagForUnderAgeOfConsent(false)
            .build()

        consentInfo.requestConsentInfoUpdate(
            activity,
            params,
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { loadError ->
                    if (loadError != null) {
                        Log.w(TAG, "Consent form unavailable: code=${loadError.errorCode}")
                    }
                    syncConsentState(consentInfo)
                    onComplete()
                }
            },
            { requestError ->
                Log.w(TAG, "Consent refresh failed (offline or unavailable): code=${requestError.errorCode}")
                syncConsentState(consentInfo)
                onComplete()
            },
        )

        // Allow already-valid cached consent immediately without blocking offline users.
        if (consentInfo.canRequestAds()) {
            initializeSdkIfAllowed(consentInfo)
        }
    }

    override fun showPrivacyOptionsForm(activityHost: Any, onDismissed: (String?) -> Unit) {
        val activity = activityHost as? Activity ?: run {
            onDismissed("Unavailable outside an active screen.")
            return
        }
        val consentInfo = UserMessagingPlatform.getConsentInformation(activity)
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { formError ->
            syncConsentState(consentInfo)
            onDismissed(formError?.message)
        }
    }

    private fun syncConsentState(consentInfo: ConsentInformation) {
        val privacyRequired = consentInfo.privacyOptionsRequirementStatus ==
            ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
        val canRequest = consentInfo.canRequestAds() && BuildConfig.ADMOB_CONFIGURED
        _adState.update {
            it.copy(
                canRequestAds = canRequest,
                privacyOptionsRequired = privacyRequired,
            )
        }
        if (canRequest) {
            initializeSdkIfAllowed(consentInfo)
        }
    }

    private fun initializeSdkIfAllowed(consentInfo: ConsentInformation) {
        if (!BuildConfig.ADMOB_CONFIGURED || !consentInfo.canRequestAds()) return
        if (isMobileAdsInitialized.compareAndSet(false, true)) {
            runCatching {
                MobileAds.initialize(context) {
                    _adState.update { it.copy(isSdkInitialized = true, canRequestAds = true) }
                }
            }.onFailure {
                isMobileAdsInitialized.set(false)
                Log.w(TAG, "MobileAds init skipped: ${it.javaClass.simpleName}")
            }
        } else {
            _adState.update { it.copy(canRequestAds = true) }
        }
    }

    private companion object {
        const val TAG = "PingBackAds"
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class AdsModule {
    @Binds
    @Singleton
    abstract fun bindAdsRepository(impl: GoogleAdsRepository): AdsRepository
}
