package com.annixammu.sparksfullyrpg;

import android.app.Activity;
import android.widget.LinearLayout;

final class AdsController {
    void destroy() {}
    void configureProgress(int level, String difficulty, String mode) {}
    AdsController(Activity activity, LinearLayout bar, Runnable readinessChanged) {}
    enum Playback { PLAY, PAUSE, STOP }
    boolean isAvailable() { return false; }
    void setPlayback(Playback mode) {}
    void setAdPermission(boolean allow) {}
    void backgrounded() {}
    void watchBoost(Runnable reward) {}
    void setForeground(boolean foreground) {}
    boolean isInterstitialReady() { return false; }
    String reportingSummary() { return ""; }
    int displayCount() { return 0; }
    String status() { return "Live ads are disabled in this build."; }
    boolean hasPrivacyOptions() { return false; }
    void openPrivacyOptions() {}
    void combatEnded() {}
    void replayRequested() {}
}
