package com.annixammu.sparksfullyrpg;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

public final class MainActivity extends Activity {
    private static final Object PATCH_LOCK = new Object();
    private Thread patchThread;
    private Button patchButton;
    private ProgressBar patchProgress;
    private TextView patchStatus;
    private WebView game;
    private AdsController ads;
    private AlertDialog adManagerDialog;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        game = new WebView(this);
        game.setBackgroundColor(0xff151217);
        game.getSettings().setJavaScriptEnabled(true);
        game.getSettings().setAllowFileAccess(false);
        game.getSettings().setBlockNetworkLoads(true);
        game.getSettings().setAllowContentAccess(false);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.addView(createUpdateBar());
        layout.addView(game, new LinearLayout.LayoutParams(-1, 0, 1));
        layout.addView(createBottomBar());
        setContentView(layout);
        game.addJavascriptInterface(new InstalledMeshPack(getFilesDir(), getAssets()), "WompInstalledMeshes");
        game.addJavascriptInterface(new GameTransitions(), "WompGameTransitions");
        ads.start();
        game.loadUrl("file:///android_asset/index.html");
    }

    private View createBottomBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(0xff231c23);
        ImageButton manager = new ImageButton(this);
        manager.setImageResource(android.R.drawable.ic_menu_manage);
        manager.setContentDescription("Ad Manager");
        int size = Math.round(48 * getResources().getDisplayMetrics().density);
        bar.addView(manager, new LinearLayout.LayoutParams(size, size));
        manager.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) { showAdManager(); }
        });
        return bar;
    }

    private void showAdManager() {
        if (adManagerDialog != null) return;
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(24 * getResources().getDisplayMetrics().density);
        panel.setPadding(pad, 0, pad, 0);
        final TextView status = new TextView(this);
        panel.addView(status);
        refreshAdStatus(status);
        LinearLayout controls = new LinearLayout(this);
        for (final AdsController.Playback mode : AdsController.Playback.values()) {
            Button control = new Button(this);
            switch (mode) {
                case PLAY: control.setText("Play"); break;
                case PAUSE: control.setText("Pause"); break;
                case STOP: control.setText("Stop"); break;
            }
            control.setEnabled(ads.isAvailable());
            control.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View view) {
                    ads.setPlayback(mode);
                    refreshAdStatus(status);
                }
            });
            controls.addView(control, new LinearLayout.LayoutParams(0, -2, 1));
        }
        panel.addView(controls);
        if (ads.isAvailable()) {
            Button boost = new Button(this);
            boost.setText("Watch ad for gold boost");
            boost.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View view) {
                    if (adManagerDialog != null) adManagerDialog.dismiss();
                    ads.watchBoost(new Runnable() {
                        @Override public void run() {
                            if (!isDestroyed()) game.evaluateJavascript("window.startGoldBoost()", null);
                        }
                    });
                }
            });
            panel.addView(boost);
        }
        AlertDialog.Builder dialog = new AlertDialog.Builder(this)
            .setTitle("Ad Manager")
            .setView(panel)
            .setPositiveButton("Close", null);
        if (ads.hasPrivacyOptions()) {
            dialog.setNeutralButton("Ad privacy options", new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface dialog, int which) {
                    ads.openPrivacyOptions();
                }
            });
        }
        adManagerDialog = dialog.create();
        final Runnable refresh = new Runnable() {
            @Override public void run() {
                if (adManagerDialog == null || isDestroyed()) return;
                refreshAdStatus(status);
                status.postDelayed(this, 1_000L);
            }
        };
        adManagerDialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface dialog) {
                status.removeCallbacks(refresh);
                adManagerDialog = null;
            }
        });
        adManagerDialog.show();
        status.post(refresh);
    }

    private void refreshAdStatus(TextView status) {
        String summary = ads.reportingSummary();
        String text = ads.status() + "\n\nInterstitials shown this session: " + ads.displayCount() +
            (summary.isEmpty() ? "" : "\n\nLive Ad Reporting (USD)\n" + summary);
        if (!TextUtils.equals(status.getText(), text)) status.setText(text);
    }

    private View createUpdateBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setBackgroundColor(0xff231c23);
        int pad = Math.round(12 * getResources().getDisplayMetrics().density);
        bar.setPadding(pad, 0, pad, pad);

        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("3D Edition Resource Updates");
        title.setTextColor(0xfffff4df);
        title.setTextSize(16);
        row.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        patchButton = new Button(this);
        patchButton.setText("Check GitHub");
        patchButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) {
                new AlertDialog.Builder(MainActivity.this)
                    .setTitle("Install a 3D resource patch?")
                    .setMessage("Production patches can download up to 70 GB. Keep the app open. Verified chunks are reused if the download is interrupted.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Check GitHub", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface dialog, int choice) { fetchPatch(); }
                    }).show();
            }
        });
        row.addView(patchButton);
        bar.addView(row);

        patchProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        patchProgress.setMax(100);
        patchProgress.setContentDescription("3D resource download progress");
        bar.addView(patchProgress, new LinearLayout.LayoutParams(-1, -2));
        patchStatus = new TextView(this);
        patchStatus.setText("Ready to check for 3D resources.");
        patchStatus.setTextColor(0xffe6bd91);
        bar.addView(patchStatus);
        ads = new AdsController(this, bar, new Runnable() {
            @Override public void run() {
                if (!isDestroyed()) {
                    game.evaluateJavascript("window.onWompAdReady && window.onWompAdReady(" +
                        ads.isInterstitialReady() + ")", null);
                }
            }
        });
        return bar;
    }

    private void fetchPatch() {
        patchButton.setEnabled(false);
        patchProgress.setProgress(0);
        showProgress("Checking GitHub…", 0, 0);
        patchThread = new Thread(new Runnable() {
            @Override public void run() { installPatch(); }
        }, "rpg-resource-update");
        patchThread.start();
    }

    private void showProgress(String status, long bytes, long total) {
        patchProgress.setIndeterminate(total == 0);
        if (total > 0) {
            int percent = (int) (100L * bytes / total);
            patchProgress.setProgress(percent);
            patchStatus.setText(status + " · " + percent + "%");
        } else {
            patchStatus.setText(status);
        }
    }

    private void installPatch() {
        String message;
        boolean success;
        try {
            synchronized (PATCH_LOCK) {
                if (Thread.currentThread().isInterrupted()) return;
                message = new LivePatchReceiver(getFilesDir()).install(new LivePatchReceiver.Progress() {
                    @Override public void report(final String status, final long bytes, final long total) {
                        runOnUiThread(new Runnable() {
                            @Override public void run() {
                                if (!isDestroyed()) showProgress(status, bytes, total);
                            }
                        });
                    }
                });
            }
            success = true;
        } catch (Exception failure) {
            message = failure.getMessage() == null ? "Resource update failed." : failure.getMessage();
            success = false;
        }
        final String result = message;
        final boolean completed = success;
        runOnUiThread(new Runnable() {
            @Override public void run() {
                if (isDestroyed()) return;
                patchProgress.setIndeterminate(false);
                if (completed) {
                    patchProgress.setProgress(100);
                    game.evaluateJavascript("window.refreshEmberMesh && window.refreshEmberMesh()", null);
                }
                patchStatus.setText(result);
                patchStatus.announceForAccessibility(result);
                patchButton.setEnabled(true);
            }
        });
    }

    public final class GameTransitions {
        @JavascriptInterface
        public void configureProgress(int level, String difficulty, String mode) {
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    if (!isDestroyed()) ads.configureProgress(level, difficulty, mode);
                }
            });
        }
        @JavascriptInterface
        public boolean isInterstitialReady() {
            return ads.isInterstitialReady();
        }

        @JavascriptInterface
        public void combatEnded() {
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    if (!isDestroyed()) ads.combatEnded();
                }
            });
        }

        @JavascriptInterface
        public void replayRequested() {
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    if (!isDestroyed()) ads.replayRequested();
                }
            });
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (ads != null) ads.setForeground(true);
    }

    @Override
    protected void onStop() {
        if (ads != null) ads.backgrounded();
        super.onStop();
    }

    @Override
    protected void onPause() {
        if (ads != null) ads.setForeground(false);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (ads != null) ads.destroy();
        if (adManagerDialog != null) adManagerDialog.dismiss();
        if (patchThread != null) patchThread.interrupt();
        if (game != null) {
            game.removeJavascriptInterface("WompInstalledMeshes");
            game.removeJavascriptInterface("WompGameTransitions");
        }
        super.onDestroy();
    }
}
