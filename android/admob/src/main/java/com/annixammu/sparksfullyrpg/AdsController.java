package com.annixammu.sparksfullyrpg;

import android.app.Activity;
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
    private Button privacyOptions;
    private boolean foreground;
    private boolean initialized;
    private boolean finishedFight;
    private boolean loading;
    private boolean retryScheduled;
    private int retries;
    private boolean showing;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable retry = () -> {
        retryScheduled = false;
        preload();
    };
    private boolean privacyOpen;
    private int consentRevision;
    private int displayed;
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

    void start() {
        if (BuildConfig.INTERSTITIAL_UNIT.isEmpty()) return;
        consent = UserMessagingPlatform.getConsentInformation(activity);
        privacyOptions = new Button(activity);
        privacyOptions.setText("Ad privacy options");
        privacyOptions.setVisibility(View.GONE);
        privacyOptions.setOnClickListener(view -> openPrivacyOptions());
        bar.addView(privacyOptions);
        consent.requestConsentInfoUpdate(activity, new ConsentRequestParameters.Builder().build(),
            () -> {
                if (activity.isDestroyed()) return;
                updatePrivacyButton();
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity,
                    error -> afterConsent(error == null ? null : error.getMessage()));
            },
            error -> afterConsent(error == null ? null : error.getMessage()));
    }

    private void updatePrivacyButton() {
        privacyOptions.setVisibility(hasPrivacyOptions() ? View.VISIBLE : View.GONE);
    }

    void openPrivacyOptions() {
        if (!hasPrivacyOptions() || privacyOpen) return;
        privacyOpen = true;
        setReadyAd(null);
        consentRevision++;
        UserMessagingPlatform.showPrivacyOptionsForm(activity, error -> {
            privacyOpen = false;
            afterConsent(error == null ? null : error.getMessage());
        });
    }

    private void afterConsent(String error) {
        if (activity.isDestroyed()) return;
        updatePrivacyButton();
        if (error != null) Log.w(TAG, "Ad consent update: " + error);
        if (!consent.canRequestAds()) {
            Log.i(TAG, "Ad requests unavailable under current consent state.");
            return;
        }
        if (initialized) {
            preload();
            return;
        }
        MobileAds.initialize(activity, status -> activity.runOnUiThread(() -> {
            initialized = true;
            preload();
        }));
    }

    boolean isAvailable() { return !BuildConfig.INTERSTITIAL_UNIT.isEmpty(); }

    void setPlayback(Playback mode) {
        if (!isAvailable() || mode == playback) return;
        playback = mode;
        if (mode == Playback.STOP) {
            consentRevision++;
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
        if (foreground) {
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

    private void preload() {
        if (!canLoad() || retryScheduled) return;
        load(BuildConfig.INTERSTITIAL_UNIT, false, consentRevision);
    }

    private boolean canLoad() {
        return displayed < AdSessionReport.DISPLAY_LIMIT && finishedFight && playback == Playback.PLAY && initialized && foreground && !loading && !showing && ready == null && !privacyOpen &&
            !activity.isDestroyed() && consent.canRequestAds();
    }

    private void load(String unit, boolean fallback, int revision) {
        loading = true;
        InterstitialAd.load(activity, unit, new AdRequest.Builder().build(),
            new InterstitialAdLoadCallback() {
                @Override public void onAdLoaded(InterstitialAd ad) {
                    loading = false;
                    if (!activity.isDestroyed() && !privacyOpen && consent.canRequestAds() &&
                        revision == consentRevision) {
                        readyIsFallback = fallback;
                        ad.setOnPaidEventListener(value -> activity.runOnUiThread(() ->
                            report.paid(fallback, value.getCurrencyCode(), value.getValueMicros())));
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
    String reportingSummary() { return report.summary(); }

    boolean hasPrivacyOptions() {
        return consent != null && consent.getPrivacyOptionsRequirementStatus()
            == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED;
    }

    String status() {
        if (consent == null) return "Live ads are disabled in this build.";
        if (displayed >= AdSessionReport.DISPLAY_LIMIT) return "Session ad display limit reached.";
        if (playback == Playback.PAUSE) return "Ads paused. Tap Play to resume eligible ads.";
        if (playback == Playback.STOP) return "Ads stopped. Tap Play to request ads again.";
        if (!consent.canRequestAds()) return "Waiting for permission to request ads.";
        if (showing) return "An interstitial is displaying.";
        if (isInterstitialReady()) return "An interstitial is loaded and can show on an eligible replay.";
        if (loading) return "Loading an interstitial.";
        if (retryScheduled) return "Ad load failed. A retry is scheduled.";
        if (!initialized) return "Initializing AdMob.";
        return "No interstitial is ready. The game will continue.";
    }

    boolean isInterstitialReady() {
        return playback == Playback.PLAY && SystemClock.elapsedRealtime() < readyUntil;
    }

    private void setReadyAd(InterstitialAd ad) {
        ready = ad;
        readyUntil = ad == null ? 0 : SystemClock.elapsedRealtime() + 3_600_000L;
        readinessChanged.run();
    }

    void replayRequested() {
        if (displayed >= AdSessionReport.DISPLAY_LIMIT || playback != Playback.PLAY || consent == null || !foreground || showing || privacyOpen || !consent.canRequestAds()) return;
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
        ad.setFullScreenContentCallback(new FullScreenContentCallback() {
            @Override public void onAdImpression() { report.impression(fallback); }

            @Override public void onAdShowedFullScreenContent() {
                displayed++;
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
