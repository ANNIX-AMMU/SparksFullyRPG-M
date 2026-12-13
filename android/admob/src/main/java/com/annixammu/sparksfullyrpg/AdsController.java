package com.annixammu.sparksfullyrpg;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.Toast;
import com.google.android.gms.ads.appopen.AppOpenAd;
import com.google.android.gms.ads.rewardedinterstitial.RewardedInterstitialAd;
import com.google.android.gms.ads.rewardedinterstitial.RewardedInterstitialAdLoadCallback;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;

import com.google.android.gms.ads.AdError;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.FullScreenContentCallback;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.MobileAds;
import com.google.android.gms.ads.interstitial.InterstitialAd;
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback;
import com.google.android.ump.ConsentInformation;
import com.google.android.ump.ConsentRequestParameters;
import com.google.android.ump.UserMessagingPlatform;

final class AdsController {
    private static final String TAG = "WompAdMob";
    private static final long[] RETRY_DELAYS = {5_000L, 15_000L, 30_000L};
    private static final long COOLDOWN = 30_000L;
    private final Activity activity;
    private final LinearLayout bar;
    private final Runnable readinessChanged;
    private ConsentInformation consent;
    private final AdEventTags tags = new AdEventTags();
    private volatile boolean adPermission;
    private int permissionRevision;
    private boolean trackingUiReady;
    private boolean consentRefreshOk;

    private boolean canRequestAds() {
        return adPermission && consentRefreshOk && !destroyed && !privacyOpen && consent != null && consent.canRequestAds();
    }
    private Button privacyOptions;
    private boolean foreground;
    private com.google.android.gms.ads.AdView banner;
    private int bannerWidth;
    private boolean bannerFailed;
    private boolean initializing;
    private boolean destroyed;
    private final View.OnLayoutChangeListener bannerLayout = (v,l,t,r,b,ol,ot,or,ob) -> { if (r-l != or-ol) { clearBanner(); bannerFailed = false; updateBanner(); } };

    private void clearBanner() {
        if (banner != null) { bar.removeView(banner); banner.destroy(); banner = null; }
    }
    private void updateBanner() {
        if (destroyed || !initialized || !foreground || privacyOpen || showing || playback != Playback.PLAY || activity.isDestroyed() || consent == null || !canRequestAds()) { clearBanner(); return; }
        int width = (int)((bar.getWidth()-bar.getPaddingLeft()-bar.getPaddingRight()) / bar.getResources().getDisplayMetrics().density);
        if (width <= 0 || bannerFailed || (banner != null && bannerWidth == width)) return;
        clearBanner();
        bannerWidth = width;
        com.google.android.gms.ads.AdView view = new com.google.android.gms.ads.AdView(activity);
        banner = view;
        view.setAdUnitId(BuildConfig.BANNER_UNIT);
        view.setAdSize(com.google.android.gms.ads.AdSize.getLargeAnchoredAdaptiveBannerAdSize(activity, width));
        final long source = tags.generation();
        view.setAdListener(new com.google.android.gms.ads.AdListener() {
            @Override public void onAdImpression() {
                if (banner == view && canRequestAds()) tags.record(AdEventTags.Event.BANNER_IMPRESSION, source);
            }
            @Override public void onAdLoaded() { if (banner == view) view.setVisibility(View.VISIBLE); }
            @Override public void onAdFailedToLoad(LoadAdError error) { if (banner == view) { bannerFailed = true; clearBanner(); } }
        });
        view.setVisibility(View.GONE);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2,-2);
        params.gravity = android.view.Gravity.CENTER_HORIZONTAL;
        bar.addView(view, params);
        view.loadAd(new AdRequest.Builder().build());
    }
    void destroy() { destroyed = true; foreground = false; consentRevision++; handler.removeCallbacksAndMessages(null); bar.removeOnLayoutChangeListener(bannerLayout); clearBanner(); }
    private boolean initialized;
    private boolean finishedFight;
    private boolean loading;
    private boolean retryScheduled;
    private int retries;
    private boolean showing;
    private long backgroundAt;
    private long openLoadedAt;
    private long rewardLoadedAt;
    private boolean openLoading, rewardLoading;
    private AppOpenAd openAd;
    private RewardedInterstitialAd rewardAd;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable retry = () -> {
        retryScheduled = false;
        preload();
    };
    private boolean privacyOpen;
    private int consentRevision;
    private int displayed;
    private int tier=1, transitions;
    private boolean rotation;
    private String difficulty="Medium";
    void configureProgress(int level, String difficulty, String mode) {
        tier=level<=15?1:level<=30?2:3;
        this.difficulty="Hard".equals(difficulty)?"Hard":"Easy".equals(difficulty)?"Easy":"Medium";
        rotation="Rotation".equals(mode);
    }
    private int transitionInterval() { return Math.max(2, 6-tier-("Hard".equals(difficulty)?1:0)+("Easy".equals(difficulty)?1:0)); }
    private int rewardMultiplier() { return "Hard".equals(difficulty)?4:"Easy".equals(difficulty)?2:3; }
    private final AdSessionReport report = new AdSessionReport();
    private boolean readyIsFallback;
    enum Playback { PLAY, PAUSE, STOP }
    private volatile Playback playback = Playback.PLAY;
    private long nextAdTime;
    private volatile long readyUntil;
    private InterstitialAd ready;

    AdsController(Activity activity, LinearLayout bar, Runnable readinessChanged) {
        this.activity = activity;
        this.bar = bar;
        this.readinessChanged = readinessChanged;
    }

    void setAdPermission(boolean allow) {
        if (destroyed || !isAvailable() ||
            (adPermission == allow && (!allow || privacyOpen || consentRefreshOk))) return;
        adPermission = allow;
        consentRefreshOk = false;
        backgroundAt = 0;
        int revision = ++permissionRevision;
        consentRevision++;
        tags.setAllowed(allow);
        if (!allow) {
            privacyOpen = false;
            clearBanner();
            openAd = null;
            rewardAd = null;
            setReadyAd(null);
            handler.removeCallbacks(retry);
            retryScheduled = false;
            retries = 0;
            displayed = 0;
            report.clear();
            updatePrivacyButton();
            return;
        }
        if (!trackingUiReady) {
            trackingUiReady = true;
            bar.addOnLayoutChangeListener(bannerLayout);
            privacyOptions = new Button(activity);
            privacyOptions.setText("Google ad privacy options");
            privacyOptions.setVisibility(View.GONE);
            privacyOptions.setOnClickListener(view -> openPrivacyOptions());
            bar.addView(privacyOptions);
        }
        bannerFailed = false;
        privacyOpen = true; // No ad requests while UMP refreshes or shows a form.
        consent = UserMessagingPlatform.getConsentInformation(activity);
        consent.requestConsentInfoUpdate(activity, new ConsentRequestParameters.Builder().build(),
            () -> {
                if (!samePermission(revision)) return;
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity,
                    error -> finishConsent(revision, error == null ? null : error.getMessage()));
            },
            error -> finishConsent(revision, error.getMessage()));
    }

    private boolean samePermission(int revision) {
        return adPermission && !destroyed && !activity.isDestroyed() && revision == permissionRevision;
    }

    private void finishConsent(int revision, String error) {
        if (!samePermission(revision)) return;
        privacyOpen = false;
        consentRefreshOk = error == null;
        afterConsent(error);
    }

    private void updatePrivacyButton() {
        if (privacyOptions == null) return;
        privacyOptions.setVisibility(hasPrivacyOptions() ? View.VISIBLE : View.GONE);
    }

    void openPrivacyOptions() {
        if (!hasPrivacyOptions() || privacyOpen) return;
        privacyOpen = true;
        clearBanner();
        openAd = null;
        rewardAd = null;
        setReadyAd(null);
        consentRevision++;
        final int revision = permissionRevision;
        UserMessagingPlatform.showPrivacyOptionsForm(activity,
            error -> finishConsent(revision, error == null ? null : error.getMessage()));
    }

    private void afterConsent(String error) {
        if (activity.isDestroyed()) return;
        updatePrivacyButton();
        if (error != null) Log.w(TAG, "Ad consent update: " + error);
        if (!canRequestAds()) {
            clearBanner();
            Log.i(TAG, "Ad requests unavailable under current consent state.");
            return;
        }
        if (initialized) {
            preload();
            return;
        }
        if (initializing) return;
        initializing = true;
        MobileAds.initialize(activity, status -> activity.runOnUiThread(() -> {
            if (activity.isDestroyed()) return;
            initialized = true;
            initializing = false;
            preload();
        }));
    }

    boolean isAvailable() { return !BuildConfig.BANNER_UNIT.isEmpty(); }

    void setPlayback(Playback mode) {
        if (!isAvailable() || mode == playback) return;
        playback = mode;
        if (mode != Playback.PLAY) clearBanner(); else bannerFailed = false;
        if (mode == Playback.STOP) {
            consentRevision++;
            openAd = null;
            rewardAd = null;
            setReadyAd(null);
        }
        if (mode == Playback.PLAY) {
            retries = 0;
            if (ready != null && !isInterstitialReady()) setReadyAd(null);
            preload();
        } else {
            handler.removeCallbacks(retry);
            retryScheduled = false;
        }
        readinessChanged.run();
    }

    void setForeground(boolean foreground) {
        this.foreground = foreground;
        if (!foreground) { if (banner != null) banner.pause(); } else { if (banner != null) banner.resume(); }
        if (foreground) {
            long now = SystemClock.elapsedRealtime();
            boolean returning = backgroundAt != 0 && now - backgroundAt >= 60_000L;
            backgroundAt = 0;
            if (returning && !rotation && canUseExtras() && now >= nextAdTime && openAd != null &&
                now - openLoadedAt < 14_400_000L) {
                AppOpenAd ad = openAd;
                openAd = null;
                showing = true;
        clearBanner();
                ad.setFullScreenContentCallback(extraCallbacks(AdEventTags.Event.APP_OPEN_IMPRESSION));
                ad.show(activity);
            }
            preload();
        } else {
            handler.removeCallbacks(retry);
            retryScheduled = false;
        }
    }

    void combatEnded() {
        finishedFight = true;
        if (ready != null && SystemClock.elapsedRealtime() >= readyUntil) setReadyAd(null);
        preload();
    }

    void backgrounded() {
        if (!showing && !privacyOpen) backgroundAt = SystemClock.elapsedRealtime();
    }

    private boolean canUseExtras() {
        return !destroyed && initialized && foreground && !activity.isDestroyed() && !showing && !privacyOpen &&
            playback == Playback.PLAY && canRequestAds() && displayed < AdSessionReport.DISPLAY_LIMIT;
    }

    private void loadExtras() {
        if (!canUseExtras()) return;
        long now = SystemClock.elapsedRealtime();
        if (now - openLoadedAt >= 14_400_000L) openAd = null;
        if (now - rewardLoadedAt >= 3_600_000L) rewardAd = null;
        int revision = consentRevision;
        if (openAd == null && !openLoading && !BuildConfig.OPEN_UNIT.isEmpty()) {
            openLoading = true;
            AppOpenAd.load(activity, BuildConfig.OPEN_UNIT, new AdRequest.Builder().build(),
                new AppOpenAd.AppOpenAdLoadCallback() {
                    @Override public void onAdLoaded(AppOpenAd ad) {
                        openLoading = false;
                        if (revision == consentRevision && !activity.isDestroyed()) {
                            openAd = ad;
                            openLoadedAt = SystemClock.elapsedRealtime();
                        }
                    }
                    @Override public void onAdFailedToLoad(LoadAdError error) { openLoading = false; }
                });
        }
    }

    void watchBoost(Runnable reward) {
        if (!canUseExtras() || BuildConfig.REWARD_UNIT.isEmpty()) {
            Toast.makeText(activity, "Reward ad unavailable.", Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(activity)
            .setTitle(rewardMultiplier()+"× gold for 3 minutes")
            .setMessage("Complete a rewarded ad to earn "+rewardMultiplier()+"× gold from quest victories for 3 minutes.")
            .setNegativeButton("Skip", null)
            .setPositiveButton("Watch ad", (dialog, which) -> showBoost(reward))
            .show();
    }

    private void showBoost(Runnable reward) {
        if (!canUseExtras() || rewardLoading) return;
        if (SystemClock.elapsedRealtime() - rewardLoadedAt >= 3_600_000L) rewardAd = null;
        if (rewardAd == null) {
            rewardLoading = true;
            int revision = consentRevision;
            RewardedInterstitialAd.load(activity, BuildConfig.REWARD_UNIT, new AdRequest.Builder().build(),
                new RewardedInterstitialAdLoadCallback() {
                    @Override public void onAdLoaded(RewardedInterstitialAd ad) {
                        rewardLoading = false;
                        if (revision == consentRevision && !activity.isDestroyed()) {
                            rewardAd = ad;
                            rewardLoadedAt = SystemClock.elapsedRealtime();
                            Toast.makeText(activity, "Reward ad ready. Tap the boost button again.", Toast.LENGTH_SHORT).show();
                        }
                    }
                    @Override public void onAdFailedToLoad(LoadAdError error) {
                        rewardLoading = false;
                        if (!activity.isDestroyed()) Toast.makeText(activity, "Reward ad unavailable.", Toast.LENGTH_SHORT).show();
                    }
                });
            return;
        }
        RewardedInterstitialAd ad = rewardAd;
        rewardAd = null;
        showing = true;
        clearBanner();
        ad.setFullScreenContentCallback(extraCallbacks(AdEventTags.Event.REWARDED_IMPRESSION));
        final long source = tags.generation();
        ad.show(activity, item -> {
            if (canRequestAds()) tags.record(AdEventTags.Event.REWARD_EARNED, source);
            reward.run();
        });
    }

    private FullScreenContentCallback extraCallbacks(AdEventTags.Event event) {
        final long source = tags.generation();
        return new FullScreenContentCallback() {
            @Override public void onAdImpression() {
                if (canRequestAds()) tags.record(event, source);
            }
            @Override public void onAdShowedFullScreenContent() {
                if (canRequestAds() && source == tags.generation()) displayed++;
                nextAdTime = SystemClock.elapsedRealtime() + COOLDOWN;
            }
            @Override public void onAdDismissedFullScreenContent() { showing = false; preload(); }
            @Override public void onAdFailedToShowFullScreenContent(AdError error) { showing = false; preload(); }
        };
    }

    private void preload() {
        updateBanner();
        loadExtras();
        if (!canLoad() || retryScheduled) return;
        load(BuildConfig.INTERSTITIAL_UNIT, false, consentRevision);
    }

    private boolean canLoad() {
        return !destroyed && !BuildConfig.INTERSTITIAL_UNIT.isEmpty() && displayed < AdSessionReport.DISPLAY_LIMIT && finishedFight && playback == Playback.PLAY && initialized && foreground && !loading && !showing && ready == null && !privacyOpen &&
            !activity.isDestroyed() && canRequestAds();
    }

    private void load(String unit, boolean fallback, int revision) {
        loading = true;
        InterstitialAd.load(activity, unit, new AdRequest.Builder().build(),
            new InterstitialAdLoadCallback() {
                @Override public void onAdLoaded(InterstitialAd ad) {
                    loading = false;
                    if (!activity.isDestroyed() && !privacyOpen && canRequestAds() &&
                        revision == consentRevision) {
                        readyIsFallback = fallback;
                        final long source = tags.generation();
                        ad.setOnPaidEventListener(value -> activity.runOnUiThread(() -> {
                            if (canRequestAds() && source == tags.generation() && revision == consentRevision)
                                report.paid(fallback, value.getCurrencyCode(), value.getValueMicros());
                        }));
                        setReadyAd(ad);
                        retries = 0;
                        Log.i(TAG, fallback ? "Fallback interstitial ready." : "Primary interstitial ready.");
                    } else if (revision != consentRevision) {
                        preload();
                    }
                }
                @Override public void onAdFailedToLoad(LoadAdError error) {
                    loading = false;
                    Log.w(TAG, (fallback ? "Fallback" : "Primary") + " interstitial load failed: " +
                        error.getDomain() + "/" + error.getCode() + " " + error.getMessage());
                    if (revision != consentRevision) {
                        preload();
                        return;
                    }
                    if (!canLoad()) return;
                    String alternate = BuildConfig.INTERSTITIAL_FALLBACK_UNIT;
                    if (!fallback && !alternate.isEmpty() && !alternate.equals(unit)) {
                        load(alternate, true, revision);
                    } else if (retries < RETRY_DELAYS.length) {
                        retryScheduled = true;
                        handler.postDelayed(retry, RETRY_DELAYS[retries++]);
                    }
                }
            });
    }

    int displayCount() { return displayed; }
    String reportingSummary() { return canRequestAds() ? tags.summary() + "\n\n" + report.summary() : ""; }

    boolean hasPrivacyOptions() {
        return adPermission && consent != null && consent.getPrivacyOptionsRequirementStatus()
            == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED;
    }

    String status() {
        if (!adPermission) return "Optional ads and local ad counters are off. Change this in Privacy choices.";
        if (displayed >= AdSessionReport.DISPLAY_LIMIT) return "Session ad display limit reached.";
        if (playback == Playback.PAUSE) return "Ads paused. Tap Play to resume eligible ads.";
        if (playback == Playback.STOP) return "Ads stopped. Tap Play to request ads again.";
        if (!consentRefreshOk && !privacyOpen) return "Privacy check did not finish. In Privacy choices, tap Allow to retry.";
        if (!canRequestAds()) return "Waiting for permission to request ads.";
        if (showing) return "An interstitial is displaying.";
        if (isInterstitialReady()) return "An interstitial is loaded and can show on an eligible replay.";
        if (loading) return "Loading an interstitial.";
        if (retryScheduled) return "Ad load failed. A retry is scheduled.";
        if (!initialized) return "Initializing AdMob.";
        return "No interstitial is ready. The game will continue.";
    }

    boolean isInterstitialReady() {
        return adPermission && playback == Playback.PLAY && SystemClock.elapsedRealtime() < readyUntil;
    }

    private void setReadyAd(InterstitialAd ad) {
        ready = ad;
        readyUntil = ad == null ? 0 : SystemClock.elapsedRealtime() + 3_600_000L;
        readinessChanged.run();
    }

    void replayRequested() {
        if (displayed >= AdSessionReport.DISPLAY_LIMIT || playback != Playback.PLAY || consent == null || !foreground || showing || privacyOpen || !canRequestAds()) return;
        if (rotation && ++transitions % transitionInterval() != 0) return;
        long now = SystemClock.elapsedRealtime();
        if (ready != null && !isInterstitialReady()) setReadyAd(null);
        if (ready == null || now < nextAdTime) {
            preload();
            return;
        }
        InterstitialAd ad = ready;
        boolean fallback = readyIsFallback;
        setReadyAd(null);
        showing = true;
        clearBanner();
        final long source = tags.generation();
        ad.setFullScreenContentCallback(new FullScreenContentCallback() {
            @Override public void onAdImpression() {
                if (canRequestAds() && source == tags.generation()) {
                    tags.record(AdEventTags.Event.REPLAY_IMPRESSION, source);
                    report.impression(fallback);
                }
            }

            @Override public void onAdShowedFullScreenContent() {
                if (canRequestAds() && source == tags.generation()) displayed++;
                nextAdTime = SystemClock.elapsedRealtime() + COOLDOWN;
            }
            @Override public void onAdDismissedFullScreenContent() {
                showing = false;
                preload();
            }
            @Override public void onAdFailedToShowFullScreenContent(AdError error) {
                showing = false;
                Log.w(TAG, "Interstitial display failed: " + error.getCode() + " " + error.getMessage());
                preload();
            }
        });
        ad.show(activity);
    }
}
