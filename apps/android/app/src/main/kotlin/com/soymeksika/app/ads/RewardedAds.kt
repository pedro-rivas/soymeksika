package com.soymeksika.app.ads

import android.app.Activity
import android.content.Context
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import com.soymeksika.app.data.GameRepository
import com.soymeksika.app.data.firebase.CurrentActivity
import com.soymeksika.app.data.mock.DemoSettings
import com.soymeksika.app.data.model.AdResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * AdMob rewarded ads. [start] runs Google's consent flow (UMP: it only shows a form where the law
 * requires one), then starts the SDK and preloads an ad so "Ver anuncio" opens it right away.
 * [show] plays it full screen and says whether the player earned the reward.
 */
class RewardedAds(
    context: Context,
    private val currentActivity: CurrentActivity,
    private val adUnitId: String,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val ready = CompletableDeferred<Unit>()
    private var started = false
    private var initStarted = false

    /** The ad being loaded or already loaded, if any. Touched on the main thread only. */
    private var next: Deferred<RewardedAd?>? = null

    /** Called from MainActivity.onCreate. */
    fun start(activity: Activity) {
        if (started) return
        started = true
        val consent = UserMessagingPlatform.getConsentInformation(activity)
        consent.requestConsentInfoUpdate(
            activity,
            ConsentRequestParameters.Builder().build(),
            { UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { initIfAllowed(consent) } },
            { initIfAllowed(consent) },
        )
        // Consent given in an earlier session: no need to wait for the update.
        initIfAllowed(consent)
    }

    private fun initIfAllowed(consent: ConsentInformation) {
        if (initStarted || !consent.canRequestAds()) return
        initStarted = true
        scope.launch {
            // The game is rated 13+: only ads suitable for teens.
            MobileAds.setRequestConfiguration(
                RequestConfiguration.Builder().setMaxAdContentRating(RequestConfiguration.MAX_AD_CONTENT_RATING_T).build(),
            )
            withContext(Dispatchers.IO) { MobileAds.initialize(appContext) {} }
            ready.complete(Unit)
            preload()
        }
    }

    /**
     * Plays a rewarded ad. [AdResult.Rewarded] only if the player watched it to the reward.
     * [onShowing] runs right before it goes full screen; cancel before that and no ad is shown.
     */
    suspend fun show(onShowing: () -> Unit = {}): AdResult = withContext(Dispatchers.Main.immediate) {
        if (withTimeoutOrNull(INIT_TIMEOUT_MS) { ready.await() } == null) return@withContext AdResult.NoFill
        val pending = next ?: load().also { next = it }
        val ad = withTimeoutOrNull(LOAD_TIMEOUT_MS) { pending.await() }
            ?: return@withContext AdResult.NoFill.also {
                // Keep a slow load going for the retry; drop a failed one so the retry loads again.
                if (pending.isCompleted) next = null
            }
        next = null
        val activity = currentActivity.get() ?: return@withContext AdResult.NoFill.also { next = CompletableDeferred(ad) }
        // The player backed out while it loaded: keep the ad for next time and show nothing.
        if (!currentCoroutineContext().isActive) return@withContext AdResult.ClosedEarly.also { next = CompletableDeferred(ad) }
        onShowing()
        suspendCancellableCoroutine<AdResult> { cont ->
            var earned = false
            ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() {
                    if (cont.isActive) cont.resume(if (earned) AdResult.Rewarded else AdResult.ClosedEarly)
                    preload()
                }

                override fun onAdFailedToShowFullScreenContent(error: AdError) {
                    if (cont.isActive) cont.resume(AdResult.NoFill)
                    preload()
                }
            }
            ad.show(activity) { earned = true }
        }
    }

    private fun preload() {
        if (next == null) next = load()
    }

    private fun load(): Deferred<RewardedAd?> {
        val result = CompletableDeferred<RewardedAd?>()
        RewardedAd.load(
            appContext,
            adUnitId,
            AdRequest.Builder().build(),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    result.complete(ad)
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    result.complete(null)
                }
            },
        )
        return result
    }

    private companion object {
        const val INIT_TIMEOUT_MS = 10_000L
        const val LOAD_TIMEOUT_MS = 10_000L
    }
}

/**
 * Plays a real AdMob ad for "Ver anuncio y jugar otra vez" and grants the round when the player
 * earns the reward. Until AdMob server-side verification reaches the API, the round credit is
 * kept on the phone ([grantRound]).
 */
class AdMobGameRepository(
    private val inner: GameRepository,
    private val ads: RewardedAds,
    private val grantRound: () -> Unit,
) : GameRepository by inner {
    override suspend fun showRewardedAd(onShowing: () -> Unit): AdResult {
        // Modo demo (debug) can still force the "no ad" and "closed early" screens.
        if (DemoSettings.ad.value != DemoSettings.AdScenario.REWARDED) return inner.showRewardedAd(onShowing)
        return ads.show(onShowing).also { if (it == AdResult.Rewarded) grantRound() }
    }
}
