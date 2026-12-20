package com.apex.bridge;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

public class MainActivity extends Activity {
    private WebView web;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(0xFF000000);
        getWindow().setNavigationBarColor(0xFF000000);
        web = new WebView(this);
        web.setBackgroundColor(0xFF000000);
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        web.addJavascriptInterface(new BridgeUi(), "ApexBridge");
        web.setWebViewClient(new WebViewClient());
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");
    }

    @Override protected void onResume() {
        super.onResume();
        if (web != null) syncState();
    }

    private void syncState() {
        boolean active = getSharedPreferences("secure", MODE_PRIVATE).getBoolean("active", false);
        web.post(() -> web.evaluateJavascript("window.setBridgeActive(" + active + ")", null));
    }

    private class BridgeUi {
        @JavascriptInterface public boolean isActive() {
            return getSharedPreferences("secure", MODE_PRIVATE).getBoolean("active", false);
        }
        @JavascriptInterface public void toggle() {
            runOnUiThread(() -> {
                boolean active = getSharedPreferences("secure", MODE_PRIVATE).getBoolean("active", false);
                if (active) {
                    stopService(new Intent(MainActivity.this, BridgeService.class));
                    getSharedPreferences("secure", MODE_PRIVATE).edit().putBoolean("active", false).apply();
                    syncState();
                } else {
                    startActivity(new Intent(MainActivity.this, AuthActivity.class));
                }
            });
        }
    }

    @Override public void onBackPressed() {
        // Tek ekranli uygulama: geri tusu WebView icinde gezinme yapmaz.
        super.onBackPressed();
    }
}