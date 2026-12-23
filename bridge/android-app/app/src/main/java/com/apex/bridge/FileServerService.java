package com.apex.bridge;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.net.Socket;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import fi.iki.elonen.NanoHTTPD;

public class FileServerService extends Service {
    public static final String ACTION_START = "com.apex.bridge.files.START";
    public static final String ACTION_STATE = "com.apex.bridge.files.STATE";
    public static final String PREFS = "apex_files_server";
    private static final String CHANNEL = "apex_files_server";
    private static final int NOTIFICATION_ID = 8765;
    private static final int PORT = 8765;

    private volatile boolean stopping;
    private volatile long tunnelContext;
    private volatile Thread tunnelThread;
    private FileServer server;

    private native long quick_tunnel_start(int port);
    private native String quick_tunnel_url(long context);
    private native void quick_tunnel_stop(long context);

    @Override public void onCreate() {
        super.onCreate();
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.createNotificationChannel(new NotificationChannel(
                CHANNEL, "APEX FILES sunucusu", NotificationManager.IMPORTANCE_LOW));
        }
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        startAsForeground();
        stopping = false;
        if (server == null) {
            try {
                File shared = new File(getFilesDir(), "shared");
                if (!shared.exists() && !shared.mkdirs()) {
                    publish("error", "", "Dosya alanı oluşturulamadı.");
                    return START_NOT_STICKY;
                }
                server = new FileServer(shared);
                server.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false);
            } catch (Exception e) {
                publish("error", "", "Yerel sunucu açılamadı: " + messageOf(e));
                return START_NOT_STICKY;
            }
        }

        Thread current = tunnelThread;
        if (tunnelContext == 0L && (current == null || !current.isAlive())) {
            publish("starting", "", "Sunucu ve güvenli internet tüneli başlatılıyor...");
            tunnelThread = new Thread(this::openTunnel, "APEX-FILES-Tunnel");
            tunnelThread.start();
        }
        return START_STICKY;
    }

    private void startAsForeground() {
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent pending = PendingIntent.getActivity(
            this, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification notification = new Notification.Builder(this, CHANNEL)
            .setContentTitle("APEX FILES aktif")
            .setContentText("Dosya sunucusu çalışıyor")
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setContentIntent(pending)
            .setOngoing(true)
            .build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private void openTunnel() {
        long context = 0L;
        try {
            System.loadLibrary("qttunnel");
            System.loadLibrary("qttunnel_jni");
            if (!waitForLocalServer()) throw new IllegalStateException("8765 numaralı yerel port açılamadı.");

            context = quick_tunnel_start(PORT);
            if (context == 0L) throw new IllegalStateException("Tünel başlatılamadı.");
            tunnelContext = context;

            String publicUrl = null;
            for (int attempt = 0; attempt < 75 && !stopping; attempt++) {
                publicUrl = quick_tunnel_url(context);
                if (publicUrl != null && publicUrl.startsWith("https://")) break;
                Thread.sleep(800L);
            }
            if (stopping) {
                quick_tunnel_stop(context);
                tunnelContext = 0L;
                return;
            }
            if (publicUrl == null || !publicUrl.startsWith("https://")) {
                quick_tunnel_stop(context);
                tunnelContext = 0L;
                throw new IllegalStateException("Cloudflare bağlantısı zaman aşımına uğradı.");
            }
            publish("active", publicUrl, "Sunucu çalışıyor · İnternetten erişilebilir");
        } catch (Throwable error) {
            if (context != 0L && tunnelContext == context) {
                try { quick_tunnel_stop(context); } catch (Throwable ignored) {}
                tunnelContext = 0L;
            }
            if (!stopping) publish("error", "", "Bağlantı kurulamadı: " + messageOf(error));
        }
    }

    private boolean waitForLocalServer() throws InterruptedException {
        for (int attempt = 0; attempt < 30 && !stopping; attempt++) {
            try (Socket socket = new Socket("127.0.0.1", PORT)) {
                return true;
            } catch (Exception ignored) {
                Thread.sleep(300L);
            }
        }
        return false;
    }

    private void publish(String state, String url, String message) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putString("state", state)
            .putString("url", url == null ? "" : url)
            .putString("message", message == null ? "" : message)
            .apply();
        Intent event = new Intent(ACTION_STATE).setPackage(getPackageName())
            .putExtra("state", state)
            .putExtra("url", url == null ? "" : url)
            .putExtra("message", message == null ? "" : message);
        sendBroadcast(event);
    }

    @Override public void onDestroy() {
        stopping = true;
        long context = tunnelContext;
        tunnelContext = 0L;
        if (context != 0L) {
            try { quick_tunnel_stop(context); } catch (Throwable ignored) {}
        }
        if (server != null) {
            try { server.stop(); } catch (Exception ignored) {}
            server = null;
        }
        publish("stopped", "", "Sunucu şu anda kapalı");
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE);
        else stopForeground(true);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    private static String messageOf(Throwable error) {
        String message = error.getMessage();
        return message == null || message.trim().isEmpty()
            ? error.getClass().getSimpleName() : message;
    }

    private final class FileServer extends NanoHTTPD {
        private final File directory;

        FileServer(File directory) {
            super("0.0.0.0", PORT);
            this.directory = directory;
        }

        @Override public Response serve(IHTTPSession session) {
            String path = session.getUri() == null ? "/" : session.getUri();
            if (Method.GET.equals(session.getMethod()) && "/".equals(path)) {
                try (InputStream input = getAssets().open("server.html")) {
                    byte[] page = input.readAllBytes();
                    return newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8",
                        new java.io.ByteArrayInputStream(page), page.length);
                } catch (Exception e) {
                    return json("{\"error\":\"صفحه بارگذاری نشد\"}", Response.Status.INTERNAL_ERROR);
                }
            }

            if (Method.GET.equals(session.getMethod()) && "/api/files".equals(path)) {
                File[] files = directory.listFiles(File::isFile);
                StringBuilder items = new StringBuilder();
                if (files != null) {
                    java.util.Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
                    for (File file : files) {
                        if (items.length() > 0) items.append(',');
                        items.append("{\"name\":").append(JSONObject.quote(file.getName()))
                            .append(",\"size\":").append(file.length()).append('}');
                    }
                }
                return json("{\"files\":[" + items + "],\"freeBytes\":" + directory.getUsableSpace() + "}");
            }

            if (Method.POST.equals(session.getMethod()) && "/api/upload".equals(path)) {
                String encodedName = header(session, "x-file-name");
                if (encodedName == null || encodedName.trim().isEmpty()) {
                    return json("{\"error\":\"Dosya adı eksik\"}", Response.Status.BAD_REQUEST);
                }
                Map<String, String> temporary = new HashMap<>();
                File output = null;
                try {
                    String decoded = URLDecoder.decode(encodedName, "UTF-8");
                    String safeName = decoded.replaceAll("[\\p{Cntrl}/\\\\]", "_").trim();
                    if (safeName.isEmpty()) safeName = "upload.bin";
                    if (safeName.length() > 150) safeName = safeName.substring(0, 150);
                    session.parseBody(temporary);
                    String tempPath = temporary.get("postData");
                    if (tempPath == null) throw new IllegalStateException("Yükleme verisi alınamadı.");
                    output = new File(directory, System.currentTimeMillis() + "_" + safeName);
                    long free = directory.getUsableSpace();
                    long total = 0L;
                    try (InputStream input = new FileInputStream(tempPath);
                         java.io.OutputStream stream = new java.io.FileOutputStream(output)) {
                        byte[] buffer = new byte[65536];
                        int count;
                        while ((count = input.read(buffer)) != -1) {
                            total += count;
                            if (total > Math.max(0L, free - 1024L * 1024L)) {
                                throw new IllegalStateException("Telefonda yeterli boş alan yok.");
                            }
                            stream.write(buffer, 0, count);
                        }
                    }
                    return json("{\"ok\":true,\"name\":" + JSONObject.quote(output.getName()) +
                        ",\"size\":" + output.length() + "}");
                } catch (Exception e) {
                    if (output != null) output.delete();
                    return json("{\"error\":" + JSONObject.quote(messageOf(e)) + "}",
                        Response.Status.INTERNAL_ERROR);
                } finally {
                    String tempPath = temporary.get("postData");
                    if (tempPath != null) new File(tempPath).delete();
                }
            }

            if (Method.GET.equals(session.getMethod()) && path.startsWith("/download/")) {
                try {
                    String name = URLDecoder.decode(path.substring("/download/".length()), "UTF-8");
                    File file = new File(directory, name);
                    String root = directory.getCanonicalPath() + File.separator;
                    if (!file.getCanonicalPath().startsWith(root) || !file.isFile()) {
                        return json("{\"error\":\"Dosya bulunamadı\"}", Response.Status.NOT_FOUND);
                    }
                    Response response = newFixedLengthResponse(Response.Status.OK,
                        "application/octet-stream", new FileInputStream(file), file.length());
                    response.addHeader("Content-Disposition",
                        "attachment; filename*=UTF-8''" + URLEncoder.encode(file.getName(), "UTF-8")
                            .replace("+", "%20"));
                    response.addHeader("Cache-Control", "no-store");
                    return response;
                } catch (Exception e) {
                    return json("{\"error\":\"Dosya bulunamadı\"}", Response.Status.NOT_FOUND);
                }
            }
            return json("{\"error\":\"Bulunamadı\"}", Response.Status.NOT_FOUND);
        }

        private String header(IHTTPSession session, String key) {
            for (Map.Entry<String, String> entry : session.getHeaders().entrySet()) {
                if (key.equalsIgnoreCase(entry.getKey())) return entry.getValue();
            }
            return null;
        }

        private Response json(String body) {
            return json(body, Response.Status.OK);
        }

        private Response json(String body, Response.IStatus status) {
            return newFixedLengthResponse(status, "application/json; charset=utf-8", body);
        }
    }
}
