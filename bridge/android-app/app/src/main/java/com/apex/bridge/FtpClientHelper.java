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
import java.io.FilterInputStream;
import java.io.BufferedInputStream;
import java.io.PushbackInputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLDecoder;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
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

    public interface TransferProgress {
        void onProgress(long transferred, long total);
    }

    private static final class ProgressInputStream extends FilterInputStream {
        private final TransferProgress listener;
        private final long total;
        private long transferred;
        private long lastReported;

        ProgressInputStream(InputStream input, long total, TransferProgress listener) {
            super(input);
            this.total = total;
            this.listener = listener;
        }

        private void report() {
            if (listener != null && (transferred - lastReported >= 512 * 1024 ||
                    (total >= 0 && transferred >= total))) {
                lastReported = transferred;
                listener.onProgress(transferred, total);
            }
        }

        @Override public int read() throws IOException {
            int value = super.read();
            if (value >= 0) { transferred++; report(); }
            return value;
        }

        @Override public int read(byte[] buffer, int offset, int length) throws IOException {
            int count = super.read(buffer, offset, length);
            if (count > 0) { transferred += count; report(); }
            return count;
        }

        void finish() {
            if (listener != null) listener.onProgress(transferred, total);
        }
    }

    private static HttpURLConnection openHttpsDownload(URL original) throws IOException {
        URL current = original;
        for (int redirect = 0; redirect <= 5; redirect++) {
            if (!"https".equalsIgnoreCase(current.getProtocol()) ||
                    current.getUserInfo() != null || current.getHost() == null ||
                    current.getHost().isEmpty()) {
                throw new IOException("Yalnızca kullanıcı bilgisi içermeyen HTTPS indirme bağlantılarına izin veriliyor.");
            }

            HttpURLConnection connection = (HttpURLConnection) current.openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(20000);
            connection.setReadTimeout(90000);
            connection.setRequestProperty("User-Agent", "APEX-Bridge/1.5");
            connection.setRequestProperty("Accept", "application/octet-stream,*/*;q=0.8");

            int status = connection.getResponseCode();
            if (status == HttpURLConnection.HTTP_MOVED_PERM ||
                    status == HttpURLConnection.HTTP_MOVED_TEMP ||
                    status == HttpURLConnection.HTTP_SEE_OTHER ||
                    status == 307 || status == 308) {
                String location = connection.getHeaderField("Location");
                connection.disconnect();
                if (location == null || location.trim().isEmpty()) {
                    throw new IOException("İndirme sunucusu geçersiz yönlendirme gönderdi.");
                }
                current = new URL(current, location);
                continue;
            }

            if (status < 200 || status >= 300) {
                String detail = "HTTP " + status;
                try {
                    InputStream error = connection.getErrorStream();
                    if (error != null) {
                        byte[] bytes = new byte[512];
                        int count = error.read(bytes);
                        if (count > 0) detail += " — " + new String(bytes, 0, count, "UTF-8");
                        error.close();
                    }
                } catch (Exception ignored) {}
                connection.disconnect();
                throw new IOException("PKG bağlantısı açılamadı: " + detail);
            }
            return connection;
        }
        throw new IOException("İndirme bağlantısı çok fazla yönlendirme yaptı.");
    }

    private static String pkgFileName(URL url, HttpURLConnection connection) throws IOException {
        String candidate = null;
        String disposition = connection.getHeaderField("Content-Disposition");
        if (disposition != null) {
                        Matcher matcher = Pattern.compile("(?i)filename\\s*=\\s*\"?([^\";]+)").matcher(disposition);
            if (matcher.find()) candidate = matcher.group(1).trim();
        }
        if (candidate == null || candidate.isEmpty()) {
            String path = url.getPath();
            int slash = path == null ? -1 : path.lastIndexOf('/');
            candidate = path == null ? "" : path.substring(slash + 1);
            try { candidate = URLDecoder.decode(candidate, "UTF-8"); }
            catch (Exception ignored) {}
        }
                int slash = Math.max(candidate.lastIndexOf('/'), candidate.lastIndexOf('\\'));
        if (slash >= 0) candidate = candidate.substring(slash + 1);
        candidate = candidate.replaceAll("[^A-Za-z0-9._-]", "_");
        if (candidate.isEmpty() || ".".equals(candidate) || "..".equals(candidate) ||
                !candidate.toLowerCase(java.util.Locale.ROOT).endsWith(".pkg")) {
            throw new IOException("Bağlantı .pkg uzantılı bir dosya adı vermiyor. Doğrudan PKG dosya bağlantısı kullan.");
        }
        return candidate;
    }

    public static String uploadPkgFromUrl(Context context, String source, String targetDirectory,
                                           TransferProgress progress) throws IOException {
        if (source == null || source.trim().isEmpty() || source.length() > 8192) {
            throw new IOException("PKG indirme bağlantısı boş veya çok uzun.");
        }

        URL sourceUrl;
        try { sourceUrl = new URL(source.trim()); }
        catch (Exception e) { throw new IOException("Geçerli bir HTTPS bağlantısı gir."); }

        HttpURLConnection http = openHttpsDownload(sourceUrl);
        FTPClient ftp = null;
        try {
            long total = http.getContentLengthLong();
            String fileName = pkgFileName(http.getURL(), http);
            String directory = safePath(targetDirectory);
            if ("/".equals(directory)) throw new IOException("Hedef klasör geçersiz.");
            String remotePath = safeFilePath(directory + "/" + fileName);

            ftp = connect(context);
            ftp.setDataTimeout(120000);
            if (!ftp.changeWorkingDirectory(directory)) {
                throw new IOException("PS4'te hedef klasör bulunamadı: " + directory);
            }
            FTPFile[] existing = ftp.listFiles();
            if (existing != null) {
                for (FTPFile entry : existing) {
                    if (fileName.equals(entry.getName())) {
                        throw new IOException("Bu PKG zaten PS4'te var: " + fileName + ". Üzerine yazılmadı.");
                    }
                }
            }

            try (PushbackInputStream input = new PushbackInputStream(
                    new BufferedInputStream(http.getInputStream()), 4)) {
                byte[] magic = new byte[4];
                int read = 0;
                while (read < magic.length) {
                    int count = input.read(magic, read, magic.length - read);
                    if (count < 0) break;
                    read += count;
                }
                if (read != 4 || (magic[0] & 0xFF) != 0x7F ||
                        magic[1] != 0x43 || magic[2] != 0x4E || magic[3] != 0x54) {
                    throw new IOException("Bağlantı geçerli bir PS4 PKG dosyası döndürmedi. Dosya içeriği doğrulanamadı.");
                }
                input.unread(magic, 0, read);

                ProgressInputStream monitored = new ProgressInputStream(input, total, progress);
                try {
                    if (!ftp.storeFile(remotePath, monitored)) {
                        throw new IOException("PKG PS4'e aktarılamadı: " + ftp.getReplyString());
                    }
                    monitored.finish();
                } catch (IOException transferError) {
                    try { ftp.deleteFile(remotePath); } catch (Exception ignored) {}
                    throw transferError;
                }
            }
            return remotePath;
        } finally {
            disconnectQuietly(ftp);
            http.disconnect();
        }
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
