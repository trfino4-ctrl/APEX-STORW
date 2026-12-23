package com.apex.bridge;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityManager;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import org.json.JSONObject;

public class MainActivity extends Activity {
    private WebView web;
    private boolean receiverRegistered;

    private final BroadcastReceiver stateReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (intent == null || web == null) return;
            String state = intent.getStringExtra("state");
            String url = intent.getStringExtra("url");
            String message = intent.getStringExtra("message");
            applyState(state, url, message);
        }
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(0xFF08070F);
        getWindow().setNavigationBarColor(0xFF08070F);

        web = new WebView(this);
        web.setBackgroundColor(0xFF08070F);
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(false);
        web.addJavascriptInterface(new FilesBridge(), "ApexFiles");
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView view, String url) {
                syncState();
            }
        });
        setContentView(web);
        IntentFilter filter = new IntentFilter(FileServerService.ACTION_STATE);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(stateReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(stateReceiver, filter);
        }
        receiverRegistered = true;
        web.loadUrl("file:///android_asset/index.html");

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 4001);
        }
    }

    private boolean isServiceRunning() {
        ActivityManager manager = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        if (manager == null) return false;
        for (ActivityManager.RunningServiceInfo info : manager.getRunningServices(Integer.MAX_VALUE)) {
            if (FileServerService.class.getName().equals(info.service.getClassName())) return true;
        }
        return false;
    }

    private void syncState() {
        if (web == null) return;
        String state = "stopped";
        String url = "";
        String message = "Sunucu şu anda kapalı";
        if (isServiceRunning()) {
            android.content.SharedPreferences prefs = getSharedPreferences(FileServerService.PREFS, MODE_PRIVATE);
            state = prefs.getString("state", "starting");
            url = prefs.getString("url", "");
            message = prefs.getString("message", "Sunucu çalışıyor");
        }
        applyState(state, url, message);
    }

    private void applyState(String state, String url, String message) {
        if (web == null) return;
        String safeState = JSONObject.quote(state == null ? "stopped" : state);
        String safeUrl = JSONObject.quote(url == null ? "" : url);
        String safeMessage = JSONObject.quote(message == null ? "" : message);
        web.post(() -> web.evaluateJavascript(
            "window.setServerState && window.setServerState(" +
            safeState + "," + safeUrl + "," + safeMessage + ")", null));
    }

    @Override protected void onResume() {
        super.onResume();
        syncState();
    }

    @Override protected void onDestroy() {
        if (receiverRegistered) {
            try { unregisterReceiver(stateReceiver); } catch (Exception ignored) {}
        }
        if (web != null) {
            web.stopLoading();
            web.removeJavascriptInterface("ApexFiles");
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }

    private final class FilesBridge {
        @JavascriptInterface public void startServer() {
            runOnUiThread(() -> {
                Intent intent = new Intent(MainActivity.this, FileServerService.class)
                    .setAction(FileServerService.ACTION_START);
                try {
                    if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent);
                    else startService(intent);
                } catch (Exception e) {
                    applyState("error", "", "Android sunucusu başlatılamadı: " + e.getMessage());
                }
            });
        }

        @JavascriptInterface public void stopServer() {
            runOnUiThread(() -> stopService(new Intent(MainActivity.this, FileServerService.class)));
        }

        @JavascriptInterface public void copyText(String value) {
            runOnUiThread(() -> {
                if (value == null || !value.startsWith("https://")) {
                    Toast.makeText(MainActivity.this, "Önce sunucuyu başlat", Toast.LENGTH_SHORT).show();
                    return;
                }
                ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                clipboard.setPrimaryClip(ClipData.newPlainText("APEX FILES bağlantısı", value));
                Toast.makeText(MainActivity.this, "Bağlantı kopyalandı", Toast.LENGTH_SHORT).show();
            });
        }

        @JavascriptInterface public void requestState() {
            runOnUiThread(MainActivity.this::syncState);
        }
    }
}
