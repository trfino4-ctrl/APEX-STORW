package com.apex.bridge;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.apache.commons.net.ftp.FTPClient;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int PICK_UPLOAD = 2101;
    private static final int PICK_DOWNLOAD = 2102;

    private WebView web;
    private final ExecutorService ftpExecutor = Executors.newSingleThreadExecutor();
    private String pendingUploadDirectory = "/";
    private String pendingDownloadPath = "";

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
        verifySavedAccount();
    }

    @Override protected void onResume() {
        super.onResume();
        if (web != null) syncState();
    }

    private void syncState() {
        boolean active = getSharedPreferences("secure", MODE_PRIVATE).getBoolean("active", false);
        String login = TokenStore.login(this);
        boolean connected = !TokenStore.load(this).isEmpty() && !login.isEmpty();
        web.post(() -> web.evaluateJavascript(
            "window.setBridgeActive(" + active + ");window.setGithubAccount(" +
            JSONObject.quote(login) + "," + connected + ")", null));
    }

    private void verifySavedAccount() {
        String token = TokenStore.load(this);
        if (token.isEmpty()) { syncState(); return; }
        new Thread(() -> {
            java.net.HttpURLConnection c = null;
            try {
                c = (java.net.HttpURLConnection) new java.net.URL("https://api.github.com/user").openConnection();
                c.setRequestProperty("Authorization", "Bearer " + token);
                c.setRequestProperty("Accept", "application/vnd.github+json");
                c.setConnectTimeout(10000);
                c.setReadTimeout(10000);
                if (c.getResponseCode() == 200) {
                    JSONObject user = new JSONObject(new String(c.getInputStream().readAllBytes(), "UTF-8"));
                    String login = user.optString("login", "");
                    if (!login.isEmpty()) TokenStore.save(this, token, login);
                } else if (c.getResponseCode() == 401 || c.getResponseCode() == 403) {
                    TokenStore.clear(this);
                    stopService(new Intent(this, BridgeService.class));
                    getSharedPreferences("secure", MODE_PRIVATE).edit().putBoolean("active", false).apply();
                }
            } catch (Exception ignored) {
            } finally {
                if (c != null) c.disconnect();
            }
            runOnUiThread(this::syncState);
        }).start();
    }

    private void sendFtpEvent(String functionName, JSONObject payload) {
        if (web == null) return;
        String script = "window." + functionName + "(" + payload.toString() + ");";
        runOnUiThread(() -> {
            if (web != null) web.evaluateJavascript(script, null);
        });
    }

    private void sendFtpError(String message) {
        JSONObject data = new JSONObject();
        try { data.put("message", message == null ? "Bilinmeyen FTP hatası." : message); }
        catch (Exception ignored) {}
        sendFtpEvent("onFtpError", data);
    }

    private String displayName(Uri uri) {
        String name = null;
        Cursor cursor = null;
        try {
            cursor = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) name = cursor.getString(index);
            }
        } catch (Exception ignored) {
        } finally {
            if (cursor != null) cursor.close();
        }
        if (name == null || name.trim().isEmpty()) {
            String last = uri.getLastPathSegment();
            name = last == null ? "upload.bin" : last;
        }
        name = name.replace("/", "_").replace("\\", "_").trim();
        if (name.isEmpty() || ".".equals(name) || "..".equals(name)) name = "upload.bin";
        return name;
    }

    private String joinRemotePath(String directory, String name) {
        String dir = directory == null || directory.isEmpty() ? "/" : directory;
        return ("/".equals(dir) ? "" : dir) + "/" + name;
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            sendFtpEvent("onFtpTransfer", new JSONObject());
            return;
        }
        Uri uri = data.getData();
        if (requestCode == PICK_UPLOAD) {
            String remotePath = joinRemotePath(pendingUploadDirectory, displayName(uri));
            sendTransferStatus("Telefondan PS4'e yükleniyor...");
            ftpExecutor.execute(() -> {
                try (InputStream input = getContentResolver().openInputStream(uri)) {
                    if (input == null) throw new Exception("Seçilen dosya okunamadı.");
                    FtpClientHelper.upload(MainActivity.this, remotePath, input);
                    JSONObject result = new JSONObject();
                    result.put("success", true);
                    result.put("message", "Yüklendi: " + remotePath);
                    sendFtpEvent("onFtpTransfer", result);
                    ftpListOnWorker(pendingUploadDirectory);
                } catch (Exception e) {
                    sendFtpError(e.getMessage());
                }
            });
        } else if (requestCode == PICK_DOWNLOAD) {
            String remotePath = pendingDownloadPath;
            sendTransferStatus("PS4'ten telefona indiriliyor...");
            ftpExecutor.execute(() -> {
                try (OutputStream output = getContentResolver().openOutputStream(uri)) {
                    if (output == null) throw new Exception("Telefonda hedef dosya açılamadı.");
                    FtpClientHelper.download(MainActivity.this, remotePath, output);
                    JSONObject result = new JSONObject();
                    result.put("success", true);
                    result.put("message", "İndirildi: " + remotePath);
                    sendFtpEvent("onFtpTransfer", result);
                } catch (Exception e) {
                    sendFtpError(e.getMessage());
                }
            });
        }
    }

    private void sendTransferStatus(String message) {
        JSONObject result = new JSONObject();
        try { result.put("success", false); result.put("message", message); }
        catch (Exception ignored) {}
        sendFtpEvent("onFtpTransfer", result);
    }

    private void ftpListOnWorker(String path) {
        try {
            JSONObject result = FtpClientHelper.list(MainActivity.this, path);
            sendFtpEvent("onFtpListing", result);
        } catch (Exception e) {
            sendFtpError(e.getMessage());
        }
    }

    private class BridgeUi {
        @JavascriptInterface public boolean isActive() {
            return getSharedPreferences("secure", MODE_PRIVATE).getBoolean("active", false);
        }

        @JavascriptInterface public String getAccountName() {
            return TokenStore.login(MainActivity.this);
        }

        @JavascriptInterface public boolean isConnected() {
            return !TokenStore.load(MainActivity.this).isEmpty() &&
                   !TokenStore.login(MainActivity.this).isEmpty();
        }

        @JavascriptInterface public void toggle() {
            runOnUiThread(() -> {
                boolean active = getSharedPreferences("secure", MODE_PRIVATE).getBoolean("active", false);
                if (active) {
                    stopService(new Intent(MainActivity.this, BridgeService.class));
                    getSharedPreferences("secure", MODE_PRIVATE).edit().putBoolean("active", false).apply();
                    syncState();
                } else if (isConnected()) {
                    startForegroundService(new Intent(MainActivity.this, BridgeService.class));
                    syncState();
                } else {
                    startActivity(new Intent(MainActivity.this, AuthActivity.class));
                }
            });
        }

        @JavascriptInterface public void disconnect() {
            runOnUiThread(() -> {
                stopService(new Intent(MainActivity.this, BridgeService.class));
                TokenStore.clear(MainActivity.this);
                getSharedPreferences("secure", MODE_PRIVATE).edit().putBoolean("active", false).apply();
                syncState();
            });
        }

        @JavascriptInterface public String getFtpHost() {
            return FtpClientHelper.host(MainActivity.this);
        }

        @JavascriptInterface public int getFtpPort() {
            return FtpClientHelper.port(MainActivity.this);
        }

        @JavascriptInterface public boolean saveFtpSettings(String host, int port) {
            if (host == null) return false;
            String value = host.trim();
            if (value.isEmpty() || value.length() > 253 || port < 1 || port > 65535) return false;
            if (!value.matches("[A-Za-z0-9.:-]+")) return false;
            return getSharedPreferences("ftp_settings", MODE_PRIVATE).edit()
                .putString("host", value).putInt("port", port).commit();
        }

        @JavascriptInterface public void ftpTest() {
            ftpExecutor.execute(() -> {
                FTPClient client = null;
                try {
                    client = FtpClientHelper.connect(MainActivity.this);
                    JSONObject result = new JSONObject();
                    result.put("connected", true);
                    result.put("host", FtpClientHelper.host(MainActivity.this));
                    result.put("port", FtpClientHelper.port(MainActivity.this));
                    sendFtpEvent("onFtpConnection", result);
                } catch (Exception e) {
                    sendFtpError(e.getMessage());
                } finally {
                    FtpClientHelper.disconnectQuietly(client);
                }
            });
        }

        @JavascriptInterface public void ftpList(String path) {
            ftpExecutor.execute(() -> ftpListOnWorker(path));
        }

        @JavascriptInterface public void ftpChooseUpload(String directory) {
            runOnUiThread(() -> {
                try {
                    pendingUploadDirectory = FtpClientHelper.safePath(directory);
                    Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType("*/*");
                    startActivityForResult(intent, PICK_UPLOAD);
                } catch (Exception e) {
                    sendFtpError(e.getMessage());
                }
            });
        }

        @JavascriptInterface public void ftpChooseDownload(String remotePath, String fileName) {
            runOnUiThread(() -> {
                try {
                    pendingDownloadPath = FtpClientHelper.safePath(remotePath);
                    if ("/".equals(pendingDownloadPath)) throw new Exception("Geçersiz dosya yolu.");
                    String safeName = fileName == null ? "download.bin" : fileName.replace("/", "_").replace("\\", "_");
                    Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType("application/octet-stream");
                    intent.putExtra(Intent.EXTRA_TITLE, safeName);
                    startActivityForResult(intent, PICK_DOWNLOAD);
                } catch (Exception e) {
                    sendFtpError(e.getMessage());
                }
            });
        }
    }

    @Override public void onBackPressed() {
        if (web != null) {
            web.evaluateJavascript("window.handleAndroidBack && window.handleAndroidBack()", null);
        } else {
            super.onBackPressed();
        }
    }

    @Override protected void onDestroy() {
        ftpExecutor.shutdownNow();
        if (web != null) {
            web.stopLoading();
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
