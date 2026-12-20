package com.apex.bridge;

import android.content.Context;
import org.apache.commons.net.ftp.FTP;
import org.apache.commons.net.ftp.FTPClient;
import org.apache.commons.net.ftp.FTPFile;
import org.apache.commons.net.ftp.FTPReply;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Comparator;
import java.util.List;

public final class FtpClientHelper {
    private FtpClientHelper() {}

    public static String host(Context context) {
        return context.getSharedPreferences("ftp_settings", Context.MODE_PRIVATE)
            .getString("host", BuildConfig.PS4_HOST);
    }

    public static int port(Context context) {
        return context.getSharedPreferences("ftp_settings", Context.MODE_PRIVATE)
            .getInt("port", BuildConfig.PS4_PORT);
    }

    public static FTPClient connect(Context context) throws IOException {
        String host = host(context);
        int port = port(context);
        if (host == null || host.trim().isEmpty()) throw new IOException("FTP IP adresi girilmemiş.");
        FTPClient client = new FTPClient();
        client.setConnectTimeout(8000);
        client.setDefaultTimeout(8000);
        client.setDataTimeout(30000);
        client.setControlEncoding("UTF-8");
        client.setAutodetectUTF8(true);
        client.connect(host.trim(), port);
        if (!FTPReply.isPositiveCompletion(client.getReplyCode())) {
            String reply = client.getReplyString();
            disconnectQuietly(client);
            throw new IOException("PS4 FTP bağlantıyı reddetti: " + reply);
        }
        boolean loggedIn = client.login("anonymous", "");
        if (!loggedIn) loggedIn = client.login("anonymous", "anonymous@");
        if (!loggedIn) loggedIn = client.login("", "");
        if (!loggedIn) {
            String reply = client.getReplyString();
            disconnectQuietly(client);
            throw new IOException("FTP oturumu açılamadı: " + reply);
        }
        client.enterLocalPassiveMode();
        client.setFileType(FTP.BINARY_FILE_TYPE);
        client.setBufferSize(64 * 1024);
        return client;
    }

    public static JSONObject list(Context context, String requestedPath) throws Exception {
        String path = safePath(requestedPath);
        FTPClient client = connect(context);
        try {
            if (!client.changeWorkingDirectory(path)) throw new IOException("Klasör açılamadı: " + client.getReplyString());
            FTPFile[] entries = client.listFiles();
            if (!FTPReply.isPositiveCompletion(client.getReplyCode())) throw new IOException("Klasör okunamadı: " + client.getReplyString());
            List<FTPFile> sorted = new ArrayList<>();
            for (FTPFile entry : entries) {
                String name = entry.getName();
                if (name == null || name.isEmpty() || ".".equals(name) || "..".equals(name)) continue;
                sorted.add(entry);
            }
            sorted.sort(Comparator.comparing((FTPFile f) -> !f.isDirectory()).thenComparing(f -> f.getName().toLowerCase()));
            JSONArray files = new JSONArray();
            for (FTPFile entry : sorted) {
                JSONObject item = new JSONObject();
                item.put("name", entry.getName());
                item.put("directory", entry.isDirectory());
                item.put("size", Math.max(0L, entry.getSize()));
                Calendar modified = entry.getTimestamp();
                item.put("modified", modified == null ? 0L : modified.getTimeInMillis());
                files.put(item);
            }
            JSONObject result = new JSONObject();
            result.put("path", path);
            result.put("items", files);
            result.put("count", files.length());
            return result;
        } finally { disconnectQuietly(client); }
    }

    public static void upload(Context context, String remotePath, InputStream input) throws IOException {
        FTPClient client = connect(context);
        try {
            if (!client.storeFile(safeFilePath(remotePath), input)) throw new IOException("Dosya yüklenemedi: " + client.getReplyString());
        } finally { disconnectQuietly(client); }
    }

    public static void download(Context context, String remotePath, OutputStream output) throws IOException {
        FTPClient client = connect(context);
        try {
            if (!client.retrieveFile(safeFilePath(remotePath), output)) throw new IOException("Dosya indirilemedi: " + client.getReplyString());
        } finally { disconnectQuietly(client); }
    }

    public static String safePath(String input) throws IOException {
        if (input == null || input.trim().isEmpty()) return "/";
        String path = input.trim();
        if (!path.startsWith("/") || path.indexOf('\\') >= 0 || path.indexOf('\0') >= 0) throw new IOException("Geçersiz FTP klasör yolu.");
        for (String part : path.split("/")) if ("..".equals(part)) throw new IOException("Üst klasör dışına çıkan yollar engellendi.");
        return path.length() > 1 && path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
    }

    private static String safeFilePath(String input) throws IOException {
        String path = safePath(input);
        if ("/".equals(path)) throw new IOException("Dosya yolu boş olamaz.");
        return path;
    }

    public static void disconnectQuietly(FTPClient client) {
        if (client == null) return;
        try {
            if (client.isConnected()) {
                try { client.logout(); } catch (Exception ignored) {}
                client.disconnect();
            }
        } catch (Exception ignored) {}
    }
}
