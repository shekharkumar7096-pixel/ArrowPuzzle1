package com.example.data.ads

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.BuildConfig
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback

/**
 * Complete Google AdMob Monetization Config:
 * 1. Home Screen Anchored Adaptive Banner Ad
 * 2. Lose / Optional Rewarded Video Ad (Revive +3 Hearts, +1 Hint, +100 Coins, 2x Level Coins)
 * 3. Post-Level Interstitial Ad (shown immediately every time a level finishes)
 *
 * Replace the LIVE_* constants below with your own AdMob Ad Unit IDs before Play Store release.
 * Debug builds automatically route to Google's official Test Ad Unit IDs.
 */
data class AdMobConfig(
    val bannerHomeAdUnitId: String = LIVE_BANNER_AD_UNIT_ID,
    val rewardedAdUnitId: String = LIVE_REWARDED_AD_UNIT_ID,
    val interstitialWinAdUnitId: String = LIVE_INTERSTITIAL_AD_UNIT_ID,
    val interstitialEveryNLevels: Int = 1,
    val minSecondsBetweenInterstitials: Long = 0L,
    val minSecondsAfterRewardedAd: Long = 0L,
    val allowAdsDuringActiveGameplay: Boolean = false
) {
    val isLiveAdMobConfigured: Boolean
        get() = bannerHomeAdUnitId.isNotBlank() ||
            rewardedAdUnitId.isNotBlank() ||
            interstitialWinAdUnitId.isNotBlank()

    companion object {
        // Google's official AdMob Test Ad Unit IDs (safe for testing & emulators)
        const val TEST_BANNER_AD_UNIT_ID = "ca-app-pub-3940256099942544/9214589741"
        const val TEST_REWARDED_AD_UNIT_ID = "ca-app-pub-3940256099942544/5224354917"
        const val TEST_INTERSTITIAL_AD_UNIT_ID = "ca-app-pub-3940256099942544/1033173712"

        // Live AdMob Ad Unit IDs for Google Play production:
        const val LIVE_BANNER_AD_UNIT_ID = "ca-app-pub-7700773097020018/1409412750"
        const val LIVE_INTERSTITIAL_AD_UNIT_ID = "ca-app-pub-7700773097020018/4546838294"
        const val LIVE_REWARDED_AD_UNIT_ID = "ca-app-pub-7700773097020018/8262722027"

        // Previously shared Rewarded Interstitial unit for reference:
        // ca-app-pub-7700773097020018/6921047749
    }
}

enum class RewardedOfferType(
    val title: String,
    val rewardSummary: String
) {
    EXTRA_HINT("Free Hint Offer", "+1 Free Hint"),
    BONUS_COINS("Bonus Coins Offer", "+100 Coins"),
    DOUBLE_LEVEL_COINS("Double Reward Offer", "2x Level Coins"),
    REVIVE_HEARTS("Continue Level", "+3 Hearts"),
    DAILY_BONUS_COINS("Daily Bonus Coins", "+50 Bonus Coins")
}

/**
 * Manages AdMob ad unit selection and post-level interstitial triggering:
 * - Zero ads during active puzzle solving
 * - Home screen anchored adaptive banner
 * - Opt-in Rewarded Video on Lose (+3 Hearts) & bonus offers
 * - Immediate Interstitial Ad as soon as any level finishes
 */
class AdManager(
    val config: AdMobConfig = AdMobConfig()
) {
    private var completedLevelsSinceInterstitial = 0
    private var lastInterstitialShownMillis = 0L
    private var lastRewardedWatchedMillis = 0L

    fun bannerUnitId(): String = config.bannerHomeAdUnitId

    fun rewardedUnitIdFor(offer: RewardedOfferType): String = config.rewardedAdUnitId

    fun interstitialUnitId(): String = config.interstitialWinAdUnitId

    fun effectiveBannerUnitId(): String =
        if (BuildConfig.DEBUG) AdMobConfig.TEST_BANNER_AD_UNIT_ID else bannerUnitId()

    fun effectiveRewardedUnitId(offer: RewardedOfferType): String =
        if (BuildConfig.DEBUG) AdMobConfig.TEST_REWARDED_AD_UNIT_ID else rewardedUnitIdFor(offer)

    fun effectiveInterstitialUnitId(): String =
        if (BuildConfig.DEBUG) AdMobConfig.TEST_INTERSTITIAL_AD_UNIT_ID else interstitialUnitId()

    fun recordRewardedAdWatched(nowMillis: Long = System.currentTimeMillis()) {
        lastRewardedWatchedMillis = nowMillis
        if (config.minSecondsAfterRewardedAd > 0L) {
            completedLevelsSinceInterstitial = 0
        }
    }

    /**
     * Evaluates whether a post-level interstitial should show as soon as a level finishes.
     * With default config (every 1 level, 0s cooldown), every completed level triggers an ad.
     */
    fun shouldShowPostLevelInterstitial(
        completedLevelNumber: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (completedLevelNumber < 1 || config.interstitialWinAdUnitId.isBlank()) return false

        val secSinceRewarded = (nowMillis - lastRewardedWatchedMillis) / 1000L
        if (config.minSecondsAfterRewardedAd > 0L &&
            lastRewardedWatchedMillis > 0L &&
            secSinceRewarded < config.minSecondsAfterRewardedAd
        ) {
            return false
        }

        completedLevelsSinceInterstitial++
        val elapsedSec = (nowMillis - lastInterstitialShownMillis) / 1000L
        val meetsLevelCap = completedLevelsSinceInterstitial >= config.interstitialEveryNLevels.coerceAtLeast(1)
        val meetsTimeCap = config.minSecondsBetweenInterstitials <= 0L ||
            lastInterstitialShownMillis == 0L ||
            elapsedSec >= config.minSecondsBetweenInterstitials

        return if (meetsLevelCap && meetsTimeCap) {
            completedLevelsSinceInterstitial = 0
            lastInterstitialShownMillis = nowMillis
            true
        } else {
            false
        }
    }

    fun getStatusDescription(): String {
        return "AdMob Active: Home Banner • Lose Rewarded • Post-Level Interstitial (Zero Gameplay Ads)"
    }
}

/**
 * Unified Google Mobile Ads SDK controller managing initialization, preloading, and display
 * for both Rewarded Ads (on Lose / Bonuses) and Interstitial Ads (immediately on level completion).
 */
class GameAdController(
    private val adManager: AdManager
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var initialized = false

    private var rewardedAd: RewardedAd? = null
    private var isPreloadingRewarded = false

    private var interstitialAd: InterstitialAd? = null
    private var isPreloadingInterstitial = false
    private var pendingInterstitialReady: ((InterstitialAd?) -> Unit)? = null

    private fun runOnMainThread(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private fun ensureSdkInitialized(context: Context, onReady: () -> Unit) {
        val appContext = context.applicationContext
        if (initialized) {
            onReady()
            return
        }
        initialized = true
        try {
            if (BuildConfig.DEBUG) {
                MobileAds.setRequestConfiguration(
                    RequestConfiguration.Builder()
                        .setTestDeviceIds(listOf(AdRequest.DEVICE_ID_EMULATOR))
                        .build()
                )
            }
            MobileAds.initialize(appContext) {
                runOnMainThread(onReady)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "MobileAds initialization skipped: ${t.message}")
            onReady()
        }
    }

    fun initializeAndPreload(context: Context) {
        val appContext = context.applicationContext
        runOnMainThread {
            ensureSdkInitialized(appContext) {
                preloadRewardedAd(appContext)
                preloadInterstitialAd(appContext)
            }
        }
    }

    fun preloadRewardedAd(
        context: Context,
        adUnitId: String = adManager.effectiveRewardedUnitId(RewardedOfferType.REVIVE_HEARTS)
    ) {
        val appContext = context.applicationContext
        runOnMainThread {
            if (adUnitId.isBlank() || rewardedAd != null || isPreloadingRewarded) return@runOnMainThread
            isPreloadingRewarded = true
            try {
                RewardedAd.load(
                    appContext,
                    adUnitId,
                    AdRequest.Builder().build(),
                    object : RewardedAdLoadCallback() {
                        override fun onAdLoaded(ad: RewardedAd) {
                            Log.d(TAG, "Rewarded ad preloaded ($adUnitId).")
                            rewardedAd = ad
                            isPreloadingRewarded = false
                        }

                        override fun onAdFailedToLoad(error: LoadAdError) {
                            Log.w(TAG, "Rewarded preload failed (${error.code}): ${error.message}")
                            rewardedAd = null
                            isPreloadingRewarded = false
                        }
                    }
                )
            } catch (t: Throwable) {
                Log.w(TAG, "Rewarded preload exception: ${t.message}")
                isPreloadingRewarded = false
            }
        }
    }

    fun preloadInterstitialAd(
        context: Context,
        adUnitId: String = adManager.effectiveInterstitialUnitId()
    ) {
        val appContext = context.applicationContext
        runOnMainThread {
            if (adUnitId.isBlank() || interstitialAd != null || isPreloadingInterstitial) return@runOnMainThread
            isPreloadingInterstitial = true
            ensureSdkInitialized(appContext) {
                if (interstitialAd != null) {
                    isPreloadingInterstitial = false
                    return@ensureSdkInitialized
                }
                try {
                    InterstitialAd.load(
                        appContext,
                        adUnitId,
                        AdRequest.Builder().build(),
                        object : InterstitialAdLoadCallback() {
                            override fun onAdLoaded(ad: InterstitialAd) {
                                Log.d(TAG, "Win interstitial ad preloaded ($adUnitId).")
                                isPreloadingInterstitial = false
                                val pending = pendingInterstitialReady
                                if (pending != null) {
                                    pendingInterstitialReady = null
                                    pending(ad)
                                } else {
                                    interstitialAd = ad
                                }
                            }

                            override fun onAdFailedToLoad(error: LoadAdError) {
                                Log.w(TAG, "Interstitial preload failed (${error.code}): ${error.message}")
                                interstitialAd = null
                                isPreloadingInterstitial = false
                                val pending = pendingInterstitialReady
                                if (pending != null) {
                                    pendingInterstitialReady = null
                                    pending(null)
                                }
                            }
                        }
                    )
                } catch (t: Throwable) {
                    Log.w(TAG, "Interstitial preload exception: ${t.message}")
                    isPreloadingInterstitial = false
                    val pending = pendingInterstitialReady
                    if (pending != null) {
                        pendingInterstitialReady = null
                        pending(null)
                    }
                }
            }
        }
    }

    /**
     * Shows the post-level Interstitial Ad immediately when a level finishes.
     * If a preload is still in flight (e.g., player cleared Level 1 quickly), waits briefly
     * up to [INTERSTITIAL_WAIT_TIMEOUT_MS] so the ad still displays, then falls back cleanly
     * to [onComplete] if offline or no-fill.
     */
    fun showWinInterstitialIfReady(
        activity: Activity?,
        onComplete: () -> Unit
    ) {
        runOnMainThread {
            if (activity == null || activity.isFinishing || activity.isDestroyed) {
                onComplete()
                return@runOnMainThread
            }
            val unitId = adManager.effectiveInterstitialUnitId()
            if (unitId.isBlank()) {
                onComplete()
                return@runOnMainThread
            }

            var finished = false
            fun finishOnce() {
                if (!finished) {
                    finished = true
                    onComplete()
                }
            }

            fun displayAd(ad: InterstitialAd) {
                if (activity.isFinishing || activity.isDestroyed) {
                    interstitialAd = ad
                    finishOnce()
                    return
                }
                ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                    override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                        Log.w(TAG, "Win interstitial failed to show: ${adError.message}")
                        preloadInterstitialAd(activity.applicationContext, unitId)
                        finishOnce()
                    }

                    override fun onAdDismissedFullScreenContent() {
                        preloadInterstitialAd(activity.applicationContext, unitId)
                        finishOnce()
                    }
                }
                try {
                    ad.show(activity)
                } catch (t: Throwable) {
                    Log.w(TAG, "Win interstitial show exception: ${t.message}")
                    preloadInterstitialAd(activity.applicationContext, unitId)
                    finishOnce()
                }
            }

            val cached = interstitialAd
            if (cached != null) {
                interstitialAd = null
                displayAd(cached)
                return@runOnMainThread
            }

            val timeoutRunnable = Runnable {
                pendingInterstitialReady = null
                finishOnce()
            }
            pendingInterstitialReady = { loadedAd ->
                mainHandler.removeCallbacks(timeoutRunnable)
                if (loadedAd != null) {
                    displayAd(loadedAd)
                } else {
                    finishOnce()
                }
            }
            mainHandler.postDelayed(timeoutRunnable, INTERSTITIAL_WAIT_TIMEOUT_MS)

            ensureSdkInitialized(activity.applicationContext) {
                if (!finished) {
                    val readyAfterInit = interstitialAd
                    if (readyAfterInit != null) {
                        interstitialAd = null
                        pendingInterstitialReady = null
                        mainHandler.removeCallbacks(timeoutRunnable)
                        displayAd(readyAfterInit)
                    } else {
                        preloadInterstitialAd(activity.applicationContext, unitId)
                    }
                }
            }
        }
    }

    fun loadAndShowRewardedAd(
        activity: Activity,
        offer: RewardedOfferType,
        onLoadingStarted: () -> Unit,
        onAdOpened: () -> Unit,
        onRewardEarned: () -> Unit,
        onDismissedWithoutReward: () -> Unit,
        onFailed: (String) -> Unit
    ) {
        runOnMainThread {
            val unitId = adManager.effectiveRewardedUnitId(offer)
            val cached = rewardedAd
            if (cached != null) {
                rewardedAd = null
                showLoadedRewardedAd(
                    activity = activity,
                    ad = cached,
                    unitId = unitId,
                    onAdOpened = onAdOpened,
                    onRewardEarned = onRewardEarned,
                    onDismissedWithoutReward = onDismissedWithoutReward,
                    onFailed = onFailed
                )
                return@runOnMainThread
            }

            onLoadingStarted()
            ensureSdkInitialized(activity.applicationContext) {
                if (activity.isFinishing || activity.isDestroyed) {
                    onFailed("Screen is no longer active.")
                    return@ensureSdkInitialized
                }
                try {
                    RewardedAd.load(
                        activity,
                        unitId,
                        AdRequest.Builder().build(),
                        object : RewardedAdLoadCallback() {
                            override fun onAdLoaded(ad: RewardedAd) {
                                showLoadedRewardedAd(
                                    activity = activity,
                                    ad = ad,
                                    unitId = unitId,
                                    onAdOpened = onAdOpened,
                                    onRewardEarned = onRewardEarned,
                                    onDismissedWithoutReward = onDismissedWithoutReward,
                                    onFailed = onFailed
                                )
                            }

                            override fun onAdFailedToLoad(error: LoadAdError) {
                                Log.w(TAG, "Rewarded ad failed to load (${error.code}): ${error.message}")
                                val detail = when (error.code) {
                                    AdRequest.ERROR_CODE_NETWORK_ERROR -> "Network error. Check internet connection."
                                    AdRequest.ERROR_CODE_NO_FILL -> "No ad available right now. Please try again shortly."
                                    AdRequest.ERROR_CODE_INVALID_REQUEST -> "Invalid AdMob App/Unit ID configuration."
                                    else -> error.message.ifBlank { "Unable to load rewarded ad (code ${error.code})." }
                                }
                                onFailed(detail)
                            }
                        }
                    )
                } catch (t: Throwable) {
                    onFailed(t.message ?: "Unable to initialize Google Mobile Ads.")
                }
            }
        }
    }

    private fun showLoadedRewardedAd(
        activity: Activity,
        ad: RewardedAd,
        unitId: String,
        onAdOpened: () -> Unit,
        onRewardEarned: () -> Unit,
        onDismissedWithoutReward: () -> Unit,
        onFailed: (String) -> Unit
    ) {
        if (activity.isFinishing || activity.isDestroyed) {
            onFailed("Unable to show ad because screen closed.")
            return
        }
        var rewardGranted = false
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                onAdOpened()
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                Log.w(TAG, "Rewarded ad failed to show: ${adError.message}")
                preloadRewardedAd(activity.applicationContext, unitId)
                onFailed(adError.message.ifBlank { "Unable to display rewarded ad." })
            }

            override fun onAdDismissedFullScreenContent() {
                preloadRewardedAd(activity.applicationContext, unitId)
                if (!rewardGranted) {
                    onDismissedWithoutReward()
                }
            }
        }

        onAdOpened()
        ad.show(activity) {
            rewardGranted = true
            adManager.recordRewardedAdWatched()
            onRewardEarned()
        }
    }

    companion object {
        private const val TAG = "GameAdController"
        private const val INTERSTITIAL_WAIT_TIMEOUT_MS = 2500L
    }
}
