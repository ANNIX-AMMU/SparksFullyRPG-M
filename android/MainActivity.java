package com.annixammu.sparksfullyrpg;

import android.app.Activity;
import android.os.Bundle;
import android.webkit.WebView;

public final class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        WebView game = new WebView(this);
        game.setBackgroundColor(0xff151217);
        game.getSettings().setJavaScriptEnabled(true);
        game.getSettings().setAllowFileAccess(false);
        game.getSettings().setAllowContentAccess(false);
        game.getSettings().setBlockNetworkLoads(true);
        setContentView(game);
        game.loadUrl("file:///android_asset/index.html");
    }
}
