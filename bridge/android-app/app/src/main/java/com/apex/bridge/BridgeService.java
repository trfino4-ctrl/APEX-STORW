package com.apex.bridge;

import android.app.*;
import android.content.Intent;
import android.os.IBinder;
import java.net.*;
import java.io.*;
import org.json.*;

public class BridgeService extends Service {
    private volatile boolean running;

    @Override public void onCreate() {
        super.onCreate();
        NotificationChannel ch = new NotificationChannel("apex_bridge", "APEX Bridge", NotificationManager.IMPORTANCE_LOW);
        getSystemService(NotificationManager.class).createNotificationChannel(ch);
        getSharedPreferences("secure", MODE_PRIVATE).edit().putBoolean("active", true).apply();
        startForeground(7, new Notification.Builder(this, "apex_bridge")
            .setContentTitle("APEX Bridge aktif")
            .setContentText("APEX CHAT ve PS4 komutları izleniyor")
            .setSmallIcon(android.R.drawable.stat_sys_upload).build());
    }

    @Override public int onStartCommand(Intent i, int f, int id) {
        if (!running) { running = true; new Thread(this::loop).start(); }
        return START_STICKY;
    }

    private void loop() {
        String token = TokenStore.load(this);
        if (token.isEmpty()) { stopSelf(); return; }
        long since = getSharedPreferences("secure", MODE_PRIVATE).getLong("lastCommentId", 0L);
        boolean initialized = getSharedPreferences("secure", MODE_PRIVATE).contains("lastCommentId");

        while (running) {
            HttpURLConnection c = null;
            try {
                URL u = new URL("https://api.github.com/repos/" + BuildConfig.GITHUB_OWNER + "/" +
                    BuildConfig.GITHUB_REPO + "/issues/" + BuildConfig.GITHUB_ISSUE + "/comments?per_page=100&sort=created&direction=desc");
                c = (HttpURLConnection) u.openConnection();
                c.setRequestProperty("Authorization", "Bearer " + token);
                c.setRequestProperty("Accept", "application/vnd.github+json");
                c.setConnectTimeout(10000);
                c.setReadTimeout(10000);
                int status = c.getResponseCode();

                if (status == 401) {
                    TokenStore.clear(this);
                    getSharedPreferences("secure", MODE_PRIVATE).edit().putBoolean("active", false).apply();
                    stopSelf();
                    return;
                }

                if (status >= 200 && status < 300) {
                    JSONArray comments = new JSONArray(new String(c.getInputStream().readAllBytes(), "UTF-8"));
                    if (!initialized) {
                        for (int n = 0; n < comments.length(); n++) {
                            since = Math.max(since, comments.getJSONObject(n).getLong("id"));
                        }
                        initialized = true;
                        getSharedPreferences("secure", MODE_PRIVATE).edit().putLong("lastCommentId", since).apply();
                    } else {
                        // The API is sorted newest-first; process unseen comments oldest-first.
                        for (int n = comments.length() - 1; n >= 0; n--) {
                            JSONObject item = comments.getJSONObject(n);
                            long id = item.getLong("id");
                            if (id <= since) continue;
                            since = Math.max(since, id);
                            getSharedPreferences("secure", MODE_PRIVATE).edit().putLong("lastCommentId", since).apply();

                            if (!isAllowedComment(item)) continue;
                            String body = item.optString("body", "").trim();
                            String command = null;

                            // Ordinary chat traffic is displayed in APEX CHAT, never executed.
                            if (body.startsWith("<!-- APEX_CHAT:v1:USER -->") ||
                                body.startsWith("<!-- APEX_CHAT:v1:ASSISTANT -->")) {
                                continue;
                            }
                            if (body.startsWith("<!-- APEX_COMMAND:v1 -->")) {
                                command = body.substring("<!-- APEX_COMMAND:v1 -->".length()).trim();
                            } else if (body.equals("!ps4 help") || body.startsWith("!ps4 ")) {
                                // Keep compatibility with commands posted directly to the GitHub issue.
                                command = body;
                            }

                            if (command != null) {
                                String output = execute(command);
                                if (output != null) {
                                    comment(token, "<!-- APEX_SYSTEM:v1 -->\nAPEX Bridge: " + output);
                                }
                            }
                        }
                    }
                }
            } catch (Exception ignored) {
            } finally {
                if (c != null) c.disconnect();
            }
            try { Thread.sleep(10000); } catch (InterruptedException e) { break; }
        }
        stopSelf();
    }

    private boolean isAllowedComment(JSONObject item) {
        JSONObject user = item.optJSONObject("user");
        if (user != null) {
            String login = user.optString("login");
            if (BuildConfig.GITHUB_OWNER.equals(login) || TokenStore.login(this).equals(login)) {
                return true;
            }
        }

        // Accept comments created through the official ChatGPT GitHub Connector app.
        JSONObject app = item.optJSONObject("performed_via_github_app");
        return app != null
            && app.optInt("id", -1) == BuildConfig.GITHUB_ALLOWED_APP_ID
            && BuildConfig.GITHUB_ALLOWED_APP_SLUG.equals(app.optString("slug"));
    }

    private String execute(String command) {
        if ("!ps4 ping".equals(command)) {
            try (Socket socket = new Socket()) {
                socket.connect(new InetSocketAddress(FtpClientHelper.host(this), FtpClientHelper.port(this)), 3000);
                return "PS4 FTP bağlantısı açık (" + FtpClientHelper.host(this) + ":" + FtpClientHelper.port(this) + ").";
            } catch (Exception e) {
                return "PS4 FTP bağlantısı başarısız: " + e.getMessage();
            }
        }

        if (command.startsWith("!ps4 list ") || command.startsWith("!ps4 ls ")) {
            String path = command.startsWith("!ps4 list ")
                ? command.substring("!ps4 list ".length()).trim()
                : command.substring("!ps4 ls ".length()).trim();
            try {
                JSONObject listing = FtpClientHelper.list(this, path);
                JSONArray items = listing.getJSONArray("items");
                StringBuilder result = new StringBuilder("FTP klasörü: ").append(listing.optString("path"))
                    .append("\nÖğe sayısı: ").append(items.length()).append("\n");
                int limit = Math.min(items.length(), 35);
                for (int i = 0; i < limit; i++) {
                    JSONObject entry = items.getJSONObject(i);
                    result.append(entry.optBoolean("directory") ? "[KLASÖR] " : "[DOSYA] ")
                        .append(entry.optString("name"));
                    if (!entry.optBoolean("directory")) result.append(" (").append(entry.optLong("size")).append(" B)");
                    result.append("\n");
                }
                if (items.length() > limit) result.append("... ve ").append(items.length() - limit).append(" öğe daha.");
                return result.toString();
            } catch (Exception e) {
                return "FTP klasör listeleme hatası: " + e.getMessage();
            }
        }

        if ("!ps4 help".equals(command)) {
            return "Desteklenen komutlar:\n!ps4 ping\n!ps4 list /\n!ps4 ls /data";
        }
        return null;
    }

    private void comment(String token, String body) throws Exception {
        URL u = new URL("https://api.github.com/repos/" + BuildConfig.GITHUB_OWNER + "/" +
            BuildConfig.GITHUB_REPO + "/issues/" + BuildConfig.GITHUB_ISSUE + "/comments");
        HttpURLConnection c = (HttpURLConnection) u.openConnection();
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("Authorization", "Bearer " + token);
        c.setRequestProperty("Accept", "application/vnd.github+json");
        c.setRequestProperty("Content-Type", "application/json");
        c.getOutputStream().write(new JSONObject().put("body", body).toString().getBytes("UTF-8"));
        int status = c.getResponseCode();
        if (status >= 400) {
            InputStream error = c.getErrorStream();
            if (error != null) error.close();
        } else {
            c.getInputStream().close();
        }
        c.disconnect();
    }

    @Override public void onDestroy() {
        running = false;
        getSharedPreferences("secure", MODE_PRIVATE).edit().putBoolean("active", false).apply();
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
