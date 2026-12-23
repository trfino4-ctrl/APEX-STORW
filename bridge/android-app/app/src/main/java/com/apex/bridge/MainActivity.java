package com.apex.bridge;

import android.app.Activity;
import android.content.Intent;
import android.content.BroadcastReceiver;
import android.content.IntentFilter;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Build;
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
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int PICK_UPLOAD = 2101;
    private static final int PICK_DOWNLOAD = 2102;
    private static final int PICK_PHONE_FOLDER = 2103;

    private WebView web;
    private final ExecutorService ftpExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService chatExecutor = Executors.newSingleThreadExecutor();
    private String pendingUploadDirectory = "/";
    private String pendingDownloadPath = "";

    private boolean pkgTransferReceiverRegistered;
    private final BroadcastReceiver pkgTransferReceiver = new BroadcastReceiver() {
        @Override public void onReceive(android.content.Context context, Intent intent) {
            String payload = intent == null ? null : intent.getStringExtra(PkgTransferJobService.EXTRA_PAYLOAD);
            if (payload == null || payload.isEmpty()) return;
            try { sendFtpEvent("onFtpUrlTransfer", new JSONObject(payload)); }
            catch (Exception ignored) {}
        }
    };

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(0xFF000000);
        getWindow().setNavigationBarColor(0xFF000000);
        web = new WebView(this);
        web.setBackgroundColor(0xFF000000);
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        // The setup wizard and app preferences use localStorage. WebView disables DOM storage by default.
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        web.addJavascriptInterface(new BridgeUi(), "ApexBridge");
        web.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView view, String url) {
                syncState();
                syncPkgTransferState();
            }
        });
        setContentView(web);
        IntentFilter pkgFilter = new IntentFilter(PkgTransferJobService.ACTION_PROGRESS);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(pkgTransferReceiver, pkgFilter, android.content.Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(pkgTransferReceiver, pkgFilter);
        }
        pkgTransferReceiverRegistered = true;
        web.loadUrl("file:///android_asset/index.html");
        verifySavedAccount();
    }

    @Override protected void onResume() {
        super.onResume();
        if (web != null) {
            syncState();
            syncPkgTransferState();
        }
    }

    private void syncPkgTransferState() {
        if (web == null) return;
        String state = PkgTransferJobService.getLastState(this);
        if (state == null || state.isEmpty()) return;
        web.post(() -> web.evaluateJavascript(
            "window.onFtpUrlTransfer && window.onFtpUrlTransfer(" + state + ")", null));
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

    private void sendChatEvent(String functionName, JSONObject payload) {
        if (web == null) return;
        String script = "window." + functionName + "(" + payload.toString() + ");";
        runOnUiThread(() -> {
            if (web != null) web.evaluateJavascript(script, null);
        });
    }

    private String githubApiRequest(String method, String endpoint, JSONObject body) throws Exception {
        String token = TokenStore.load(this);
        if (token.isEmpty()) throw new IOException("GitHub hesabı bağlı değil. Önce giriş yap.");
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(endpoint).openConnection();
            connection.setRequestMethod(method);
            connection.setRequestProperty("Authorization", "Bearer " + token);
            connection.setRequestProperty("Accept", "application/vnd.github+json");
            connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
            connection.setRequestProperty("User-Agent", "APEX-Bridge-Android");
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(20000);
            if (body != null) {
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                try (OutputStream output = connection.getOutputStream()) {
                    output.write(body.toString().getBytes("UTF-8"));
                }
            }
            int status = connection.getResponseCode();
            InputStream stream = status >= 200 && status < 400
                ? connection.getInputStream() : connection.getErrorStream();
            String response = stream == null ? "" : new String(stream.readAllBytes(), "UTF-8");
            if (stream != null) stream.close();
            if (status < 200 || status >= 300) {
                String detail = "HTTP " + status;
                try { detail = new JSONObject(response).optString("message", detail); }
                catch (Exception ignored) {}
                throw new IOException("GitHub: " + detail);
            }
            return response;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private String issueCommentsEndpoint(int page) {
        return "https://api.github.com/repos/" + BuildConfig.GITHUB_OWNER + "/" +
            BuildConfig.GITHUB_REPO + "/issues/" + BuildConfig.GITHUB_ISSUE +
            "/comments?per_page=100&sort=created&direction=desc&page=" + page;
    }

    private boolean isTrustedChatComment(JSONObject item) {
        JSONObject user = item.optJSONObject("user");
        if (user != null) {
            String login = user.optString("login");
            if (BuildConfig.GITHUB_OWNER.equals(login) || TokenStore.login(this).equals(login)) return true;
        }
        JSONObject app = item.optJSONObject("performed_via_github_app");
        return app != null
            && app.optInt("id", -1) == BuildConfig.GITHUB_ALLOWED_APP_ID
            && BuildConfig.GITHUB_ALLOWED_APP_SLUG.equals(app.optString("slug"));
    }

    private void fetchChatPageOnWorker(int page) {
        try {
            JSONArray comments = new JSONArray(githubApiRequest("GET", issueCommentsEndpoint(page), null));
            JSONArray messages = new JSONArray();
            for (int i = 0; i < comments.length(); i++) {
                JSONObject item = comments.getJSONObject(i);
                if (!isTrustedChatComment(item)) continue;
                String body = item.optString("body", "");
                String role = null;
                String content = body;
                if (body.startsWith("<!-- APEX_CHAT:v1:USER -->")) {
                    role = "user";
                    content = body.substring("<!-- APEX_CHAT:v1:USER -->".length()).trim();
                } else if (body.startsWith("<!-- APEX_CHAT:v1:ASSISTANT -->")) {
                    role = "assistant";
                    content = body.substring("<!-- APEX_CHAT:v1:ASSISTANT -->".length()).trim();
                } else if (body.startsWith("<!-- APEX_COMMAND:v1 -->")) {
                    role = "command";
                    content = body.substring("<!-- APEX_COMMAND:v1 -->".length()).trim();
                } else if (body.startsWith("<!-- APEX_SYSTEM:v1 -->")) {
                    role = "system";
                    content = body.substring("<!-- APEX_SYSTEM:v1 -->".length()).trim();
                }
                if (role == null || content.isEmpty()) continue;
                JSONObject message = new JSONObject();
                message.put("id", item.optLong("id"));
                message.put("role", role);
                message.put("content", content);
                message.put("createdAt", item.optString("created_at", ""));
                messages.put(message);
            }
            JSONObject result = new JSONObject();
            result.put("page", page);
            result.put("hasMore", comments.length() >= 100);
            result.put("messages", messages);
            sendChatEvent("onChatData", result);
        } catch (Exception e) {
            sendChatError(e.getMessage());
        }
    }

    private void sendChatError(String message) {
        JSONObject result = new JSONObject();
        try { result.put("message", message == null ? "Sohbet bağlantısı kurulamadı." : message); }
        catch (Exception ignored) {}
        sendChatEvent("onChatError", result);
    }

    private void sendChatCommentOnWorker(String marker, String content) {
        try {
            JSONObject body = new JSONObject();
            body.put("body", marker + "\n" + content);
            String response = githubApiRequest("POST",
                "https://api.github.com/repos/" + BuildConfig.GITHUB_OWNER + "/" +
                BuildConfig.GITHUB_REPO + "/issues/" + BuildConfig.GITHUB_ISSUE + "/comments",
                body);
            JSONObject created = new JSONObject(response);
            JSONObject result = new JSONObject();
            result.put("success", true);
            result.put("commentId", created.optLong("id"));
            result.put("message", "Mesaj GitHub'a gönderildi.");
            sendChatEvent("onChatSendResult", result);
            fetchChatPageOnWorker(1);
        } catch (Exception e) {
            JSONObject result = new JSONObject();
            try {
                result.put("success", false);
                result.put("message", e.getMessage() == null ? "Mesaj gönderilemedi." : e.getMessage());
            } catch (Exception ignored) {}
            sendChatEvent("onChatSendResult", result);
        }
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
        if (requestCode == PICK_PHONE_FOLDER) {
            JSONObject result = new JSONObject();
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                Uri treeUri = data.getData();
                try {
                    int flags = data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                    getContentResolver().takePersistableUriPermission(treeUri, flags);
                    getSharedPreferences("phone_access", MODE_PRIVATE).edit()
                        .putString("tree_uri", treeUri.toString()).apply();
                    result.put("success", true);
                    result.put("folder", treeUri.getLastPathSegment() == null ? "Seçilen klasör" : treeUri.getLastPathSegment());
                } catch (Exception e) {
                    try { result.put("success", false); result.put("message", e.getMessage()); } catch (Exception ignored) {}
                }
            } else {
                try { result.put("success", false); result.put("cancelled", true); } catch (Exception ignored) {}
            }
            sendFtpEvent("onPhoneFolderSelected", result);
            return;
        }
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

    private void sendPkgUrlTransferEvent(long transferred, long total, boolean success, boolean finished, String message) {
        JSONObject result = new JSONObject();
        try {
            result.put("success", success);
            result.put("finished", finished);
            result.put("transferredBytes", transferred);
            result.put("totalBytes", total);
            result.put("percent", total > 0
                ? Math.max(0, Math.min(100, (int) ((transferred * 100L) / total)))
                : (success ? 100 : -1));
            result.put("message", message == null ? "" : message);
        } catch (Exception ignored) {}
        sendFtpEvent("onFtpUrlTransfer", result);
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

        @JavascriptInterface public void choosePhoneFolder() {
            runOnUiThread(() -> {
                try {
                    Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION |
                        Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                    startActivityForResult(intent, PICK_PHONE_FOLDER);
                } catch (Exception e) {
                    JSONObject result = new JSONObject();
                    try { result.put("success", false); result.put("message", e.getMessage()); } catch (Exception ignored) {}
                    sendFtpEvent("onPhoneFolderSelected", result);
                }
            });
        }

        @JavascriptInterface public boolean hasPhoneFolderPermission() {
            String uri = getSharedPreferences("phone_access", MODE_PRIVATE).getString("tree_uri", "");
            if (uri.isEmpty()) return false;
            for (android.content.UriPermission permission : getContentResolver().getPersistedUriPermissions()) {
                if (permission.getUri().toString().equals(uri) && permission.isReadPermission()) return true;
            }
            return false;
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

        @JavascriptInterface public void chatFetch(int page) {
            if (page < 1 || page > 1000) {
                sendChatError("Geçersiz sohbet sayfası.");
                return;
            }
            chatExecutor.execute(() -> fetchChatPageOnWorker(page));
        }

        @JavascriptInterface public void chatSend(String message) {
            String value = message == null ? "" : message.trim();
            if (value.isEmpty()) { sendChatError("Mesaj boş olamaz."); return; }
            if (value.length() > 4000) { sendChatError("Mesaj en fazla 4000 karakter olabilir."); return; }
            chatExecutor.execute(() -> sendChatCommentOnWorker("<!-- APEX_CHAT:v1:USER -->", value));
        }

        @JavascriptInterface public void chatSendCommand(String command) {
            String value = command == null ? "" : command.trim();
            boolean valid = "!ps4 ping".equals(value) || "!ps4 help".equals(value);
            if (value.startsWith("!ps4 list ") || value.startsWith("!ps4 ls ")) {
                try {
                    String prefix = value.startsWith("!ps4 list ") ? "!ps4 list " : "!ps4 ls ";
                    String safe = FtpClientHelper.safePath(value.substring(prefix.length()).trim());
                    value = prefix + safe;
                    valid = true;
                } catch (Exception ignored) {}
            }
            if (!valid) { sendChatError("Bu PS4 komutuna izin verilmiyor."); return; }
            final String commandToSend = value;
            chatExecutor.execute(() -> sendChatCommentOnWorker("<!-- APEX_COMMAND:v1 -->", commandToSend));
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

        @JavascriptInterface public void ftpUploadPkgFromUrl(String sourceUrl) {
            String value = sourceUrl == null ? "" : sourceUrl.trim();
            if (value.isEmpty() || value.length() > 8192 || !value.toLowerCase(java.util.Locale.ROOT).startsWith("https://")) {
                sendPkgUrlTransferEvent(0, -1, false, true, "Doğrudan HTTPS .pkg indirme bağlantısı gir.");
                return;
            }
            boolean githubArtifact = value.matches("(?i)^https://github\\.com/[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+/actions/runs/[0-9]+/artifacts/[0-9]+/?(?:\\?.*)?$");
            if (githubArtifact) {
                ftpExecutor.execute(() -> {
                    try {
                        sendPkgUrlTransferEvent(0, -1, false, false, "GitHub Actions artifact doğrulanıyor ve ZIP içindeki PKG aranıyor...");
                        String remotePath = GithubArtifactHelper.uploadArtifactPkg(
                            MainActivity.this, value,
                            (transferred, total) -> sendPkgUrlTransferEvent(
                                transferred, total, false, false, "GitHub artifact içindeki PKG PS4'e aktarılıyor..."));
                        sendPkgUrlTransferEvent(-1, -1, true, true, "Tamamlandı: " + remotePath);
                        ftpListOnWorker("/data/pkg");
                    } catch (Exception e) {
                        sendPkgUrlTransferEvent(0, -1, false, true,
                            e.getMessage() == null ? "GitHub artifact aktarımı başarısız." : e.getMessage());
                    }
                });
                return;
            }
            if (Build.VERSION.SDK_INT >= 34) {
                try {
                    PkgTransferJobService.schedule(MainActivity.this, value);
                } catch (Exception e) {
                    sendPkgUrlTransferEvent(0, -1, false, true,
                        e.getMessage() == null ? "Arka plan aktarımı başlatılamadı." : e.getMessage());
                }
                return;
            }
            ftpExecutor.execute(() -> {
                try {
                    sendPkgUrlTransferEvent(0, -1, false, false, "PKG indiriliyor ve PS4'e aktarılıyor...");
                    String remotePath = FtpClientHelper.uploadPkgFromUrl(
                        MainActivity.this, value, "/data/pkg",
                        (transferred, total) -> sendPkgUrlTransferEvent(
                            transferred, total, false, false, "PKG indiriliyor ve PS4'e aktarılıyor..."));
                    sendPkgUrlTransferEvent(-1, -1, true, true, "Tamamlandı: " + remotePath);
                    ftpListOnWorker("/data/pkg");
                } catch (Exception e) {
                    sendPkgUrlTransferEvent(0, -1, false, true,
                        e.getMessage() == null ? "PKG aktarımı başarısız." : e.getMessage());
                }
            });
        }

        @JavascriptInterface public void ftpCancelPkgTransfer() {
            PkgTransferJobService.cancel(MainActivity.this);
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
        if (pkgTransferReceiverRegistered) {
            try { unregisterReceiver(pkgTransferReceiver); } catch (Exception ignored) {}
            pkgTransferReceiverRegistered = false;
        }
        ftpExecutor.shutdownNow();
        chatExecutor.shutdownNow();
        if (web != null) {
            web.stopLoading();
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
