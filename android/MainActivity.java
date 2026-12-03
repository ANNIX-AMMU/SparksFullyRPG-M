package com.annixammu.sparksfullyrpg;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.view.View;
import android.os.Bundle;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.LinearLayout;

public final class MainActivity extends Activity {
    private static final Object PATCH_LOCK = new Object();
    private Thread patchThread;
    private Button patchButton;
    private WebView game;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        game = new WebView(this);
        game.setBackgroundColor(0xff151217);
        game.getSettings().setJavaScriptEnabled(true);
        game.getSettings().setAllowFileAccess(false);
        game.getSettings().setAllowContentAccess(false);
        game.getSettings().setBlockNetworkLoads(true);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        patchButton = new Button(this);
        patchButton.setText("Resource updates");
        patchButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) {
                new AlertDialog.Builder(MainActivity.this)
            .setTitle("Install a resource patch?")
            .setMessage("Production patches can download up to 70 GB. If no production patch is available, the app checks for the small Ember Road starter patch. Keep the app open. Verified chunks are reused if the download is interrupted.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Check GitHub", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface dialog, int choice) { fetchPatch(); }
                    }).show();
            }
        });
        layout.addView(patchButton);
        layout.addView(game, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(layout);
        game.addJavascriptInterface(new InstalledMeshPack(getFilesDir(), getAssets()), "WompInstalledMeshes");
        game.loadUrl("file:///android_asset/index.html");
    }
    private void fetchPatch() {
        patchButton.setEnabled(false);
        patchButton.setText("Checking GitHub…");
        patchThread = new Thread(new Runnable() {
            @Override public void run() { installPatch(); }
        }, "rpg-resource-update");
        patchThread.start();
    }

    private void installPatch() {
            String message;
            try {
                synchronized (PATCH_LOCK) {
                    if (Thread.currentThread().isInterrupted()) return;
                    message = new LivePatchReceiver(getFilesDir()).install(new LivePatchReceiver.Progress() {
                        @Override public void report(final String status) {
                            runOnUiThread(new Runnable() {
                                @Override public void run() {
                                    if (!isDestroyed()) patchButton.setText(status);
                                }
                            });
                        }
                    });
                }
            } catch (Exception failure) {
                message = failure.getMessage() == null ? "Resource update failed." : failure.getMessage();
            }
            final String result = message;
            runOnUiThread(new Runnable() {
                @Override public void run() {
                if (isDestroyed()) return;
                game.evaluateJavascript("window.refreshEmberMesh && window.refreshEmberMesh()", null);
                patchButton.setEnabled(true);
                patchButton.setText("Resource updates");
                new AlertDialog.Builder(MainActivity.this).setMessage(result).setPositiveButton("OK", null).show();
                }
            });
    }

    @Override
    protected void onDestroy() {
        if (patchThread != null) patchThread.interrupt();
        if (game != null) game.removeJavascriptInterface("WompInstalledMeshes");
        super.onDestroy();
    }
}
