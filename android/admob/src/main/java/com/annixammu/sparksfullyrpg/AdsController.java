package com.annixammu.sparksfullyrpg;

import android.app.Activity;
import android.os.SystemClock;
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
    private static final long COOLDOWN = 180_000L;
    private static final int QUESTS_PER_AD = 3;
    private final Activity activity;
    private final LinearLayout bar;
    private ConsentInformation consent;
    private Button privacyOptions;
    private boolean foreground;
    private boolean initialized;
    private boolean loading;
    private boolean privacyOpen;
    private int consentRevision;
    private int completed;
    private long nextAdTime;
    private long loadedAt;
    private InterstitialAd ready;

    AdsController(Activity activity, LinearLayout bar) {
        this.activity = activity;
        this.bar = bar;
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
                    error -> afterConsent());
            },
            error -> afterConsent());
    }

    private void updatePrivacyButton() {
        boolean required = consent.getPrivacyOptionsRequirementStatus()
            == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED;
        privacyOptions.setVisibility(required ? View.VISIBLE : View.GONE);
    }

    private void openPrivacyOptions() {
        if (privacyOpen) return;
        privacyOpen = true;
        ready = null;
        consentRevision++;
        UserMessagingPlatform.showPrivacyOptionsForm(activity, error -> {
            privacyOpen = false;
            afterConsent();
        });
    }

    private void afterConsent() {
        if (activity.isDestroyed()) return;
        updatePrivacyButton();
        if (!consent.canRequestAds()) return;
        if (initialized) {
            preload();
            return;
        }
        MobileAds.initialize(activity, status -> activity.runOnUiThread(() -> {
            initialized = true;
            preload();
        }));
    }

    void setForeground(boolean foreground) {
        this.foreground = foreground;
        if (foreground) preload();
    }

    private void preload() {
        if (!initialized || !foreground || loading || ready != null || privacyOpen ||
            activity.isDestroyed() || !consent.canRequestAds()) return;
        loading = true;
        int revision = consentRevision;
        InterstitialAd.load(activity, BuildConfig.INTERSTITIAL_UNIT, new AdRequest.Builder().build(),
            new InterstitialAdLoadCallback() {
                @Override public void onAdLoaded(InterstitialAd ad) {
                    loading = false;
                    if (!activity.isDestroyed() && !privacyOpen && consent.canRequestAds() &&
                        revision == consentRevision) {
                        ready = ad;
                        loadedAt = SystemClock.elapsedRealtime();
                    }
                }
                @Override public void onAdFailedToLoad(LoadAdError error) { loading = false; }
            });
    }

    void completedQuest() {
        if (consent == null || !foreground || privacyOpen || !consent.canRequestAds()) return;
        completed++;
        long now = SystemClock.elapsedRealtime();
        if (ready != null && now - loadedAt >= 3_600_000L) ready = null;
        if (ready == null || completed < QUESTS_PER_AD || now < nextAdTime) {
            preload();
            return;
        }
        InterstitialAd ad = ready;
        ready = null;
        completed = 0;
        nextAdTime = now + COOLDOWN;
        ad.setFullScreenContentCallback(new FullScreenContentCallback() {
            @Override public void onAdDismissedFullScreenContent() { preload(); }
            @Override public void onAdFailedToShowFullScreenContent(AdError error) { preload(); }
        });
        ad.show(activity);
    }
}
