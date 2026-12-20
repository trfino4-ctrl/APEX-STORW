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

    public interface TransferControl {
        boolean shouldStop();
        void setActiveConnection(HttpURLConnection connection);
    }

    private static void ensureRunning(TransferControl control) throws IOException {
        if (control != null && control.shouldStop()) {
            throw new IOException("Aktarım sistem tarafından durduruldu.");
        }
    }

    private static final class ProgressInputStream extends FilterInputStream {
        private final TransferProgress listener;
        private final TransferControl control;
        private final long total;
        private long transferred;
        private long lastReported;

        ProgressInputStream(InputStream input, long alreadyTransferred, long total,
                            TransferProgress listener, TransferControl control) {
            super(input);
            this.total = total;
            this.listener = listener;
            this.control = control;
            this.transferred = Math.max(0L, alreadyTransferred);
            this.lastReported = this.transferred;
        }

        private void report() {
            if (listener != null && (transferred - lastReported >= 2L * 1024L * 1024L ||
                    (total >= 0 && transferred >= total))) {
                lastReported = transferred;
                listener.onProgress(transferred, total);
            }
        }

        @Override public int read() throws IOException {
            ensureRunning(control);
            int value = super.read();
            ensureRunning(control);
            if (value >= 0) { transferred++; report(); }
            return value;
        }

        @Override public int read(byte[] buffer, int offset, int length) throws IOException {
            ensureRunning(control);
            int count = super.read(buffer, offset, length);
            ensureRunning(control);
            if (count > 0) { transferred += count; report(); }
            return count;
        }

        long getTransferred() { return transferred; }

        void finish() {
            if (listener != null) listener.onProgress(transferred, total);
        }
    }

    private static long contentRangeTotal(HttpURLConnection connection, long expectedStart)
            throws IOException {
        String header = connection.getHeaderField("Content-Range");
        if (header == null) throw new IOException("İndirme sunucusu geçerli Content-Range bilgisi göndermedi.");
        Matcher matcher = Pattern.compile("(?i)^\\s*bytes\\s+(\\d+)-(\\d+)/(\\d+|\\*)\\s*$").matcher(header);
        if (!matcher.find()) throw new IOException("İndirme sunucusunun Content-Range yanıtı geçersiz.");
        long first;
        try { first = Long.parseLong(matcher.group(1)); }
        catch (NumberFormatException e) { throw new IOException("İndirme sunucusunun aralık bilgisi geçersiz."); }
        if (first != expectedStart) {
            throw new IOException("İndirme sunucusu yanlış bayt konumundan devam etmek istedi.");
        }
        if ("*".equals(matcher.group(3))) return -1L;
        try { return Long.parseLong(matcher.group(3)); }
        catch (NumberFormatException e) { throw new IOException("İndirme boyutu okunamadı."); }
    }

    private static HttpURLConnection openHttpsDownload(URL original, long offset,
                                                         TransferControl control) throws IOException {
        URL current = original;
        for (int redirect = 0; redirect <= 5; redirect++) {
            ensureRunning(control);
            if (!"https".equalsIgnoreCase(current.getProtocol()) ||
                    current.getUserInfo() != null || current.getHost() == null ||
                    current.getHost().isEmpty()) {
                throw new IOException("Yalnızca kullanıcı bilgisi içermeyen HTTPS indirme bağlantılarına izin veriliyor.");
            }

            HttpURLConnection connection = (HttpURLConnection) current.openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(20000);
            connection.setReadTimeout(20000);
            connection.setRequestProperty("User-Agent", "APEX-Bridge/1.9");
            connection.setRequestProperty("Accept", "application/octet-stream,*/*;q=0.8");
            connection.setRequestProperty("Accept-Encoding", "identity");
            if (offset > 0) connection.setRequestProperty("Range", "bytes=" + offset + "-");

            int status;
            try {
                status = connection.getResponseCode();
            } catch (IOException e) {
                connection.disconnect();
                throw e;
            }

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

            if (offset > 0 && status != HttpURLConnection.HTTP_PARTIAL) {
                connection.disconnect();
                throw new IOException("İndirme sunucusu HTTP Range desteği vermiyor; kaldığı yerden devam edilemiyor.");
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
            if (status == HttpURLConnection.HTTP_PARTIAL) {
                contentRangeTotal(connection, offset);
            }
            if (control != null) control.setActiveConnection(connection);
            ensureRunning(control);
            return connection;
        }
        throw new IOException("İndirme bağlantısı çok fazla yönlendirme yaptı.");
    }

    private static String pkgFileName(URL url, HttpURLConnection connection) throws IOException {
        String candidate = null;
        String disposition = connection.getHeaderField("Content-Disposition");
        if (disposition != null) {
            Matcher matcher = Pattern.compile("(?i)filename\\s*=\\s*\\\"?([^\\\";]+)").matcher(disposition);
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
        return uploadPkgFromUrl(context, source, targetDirectory, progress, new TransferControl() {
            @Override public boolean shouldStop() { return false; }
            @Override public void setActiveConnection(HttpURLConnection connection) {}
        });
    }

    public static String uploadPkgFromUrl(Context context, String source, String targetDirectory,
                                           TransferProgress progress, TransferControl control)
            throws IOException {
        if (source == null || source.trim().isEmpty() || source.length() > 8192) {
            throw new IOException("PKG indirme bağlantısı boş veya çok uzun.");
        }
        URL sourceUrl;
        try { sourceUrl = new URL(source.trim()); }
        catch (Exception e) { throw new IOException("Geçerli bir HTTPS bağlantısı gir."); }

        HttpURLConnection probe = null;
        HttpURLConnection http = null;
        FTPClient ftp = null;
        try {
            // First read only response headers to learn the real filename and total size.
            probe = openHttpsDownload(sourceUrl, 0L, control);
            URL resolvedUrl = probe.getURL();
            String fileName = pkgFileName(resolvedUrl, probe);
            long probedTotal = probe.getResponseCode() == HttpURLConnection.HTTP_PARTIAL
                    ? contentRangeTotal(probe, 0L) : probe.getContentLengthLong();
            probe.disconnect();
            probe = null;
            if (control != null) control.setActiveConnection(null);
            ensureRunning(control);

            String directory = safePath(targetDirectory);
            if ("/".equals(directory)) throw new IOException("Hedef klasör geçersiz.");
            String remotePath = safeFilePath(directory + "/" + fileName);
            String partName = fileName + ".apex-part";
            String partPath = safeFilePath(directory + "/" + partName);

            ftp = connect(context);
            ftp.setDataTimeout(30000);
            if (!ftp.changeWorkingDirectory(directory)) {
                throw new IOException("PS4'te hedef klasör bulunamadı: " + directory);
            }

            long offset = 0L;
            FTPFile[] existing = ftp.listFiles();
            if (existing != null) {
                for (FTPFile entry : existing) {
                    if (fileName.equals(entry.getName())) {
                        throw new IOException("Bu PKG zaten PS4'te var: " + fileName + ". Üzerine yazılmadı.");
                    }
                    if (partName.equals(entry.getName()) && !entry.isDirectory()) {
                        offset = Math.max(0L, entry.getSize());
                    }
                }
            }

            if (probedTotal > 0 && offset > probedTotal) {
                if (!ftp.deleteFile(partPath)) {
                    throw new IOException("Eski kısmi PKG dosyası temizlenemedi: " + ftp.getReplyString());
                }
                offset = 0L;
            }

            // A transfer can be interrupted after every byte has reached the PS4 but before
            // the final FTP reply. In that case, finish by renaming the already-complete part.
            if (probedTotal > 0 && offset == probedTotal) {
                if (!ftp.rename(partPath, remotePath)) {
                    throw new IOException("Tamamlanan PKG dosyası yeniden adlandırılamadı: " + ftp.getReplyString());
                }
                return remotePath;
            }

            http = openHttpsDownload(sourceUrl, offset, control);
            String secondFileName = pkgFileName(http.getURL(), http);
            if (!fileName.equals(secondFileName)) {
                throw new IOException("İndirme yönlendirmesi sırasında dosya adı değişti; güvenlik için aktarım durduruldu.");
            }
            long total = http.getResponseCode() == HttpURLConnection.HTTP_PARTIAL
                    ? contentRangeTotal(http, offset) : http.getContentLengthLong();
            if (total < 0) total = probedTotal;
            if (probedTotal > 0 && total > 0 && probedTotal != total) {
                throw new IOException("İndirme kaynağının dosya boyutu aktarım sırasında değişti.");
            }
            if (offset > 0 && total > 0 && offset >= total) {
                throw new IOException("Kısmi dosya boyutu beklenen boyutla uyuşmuyor; aktarım güvenli biçimde devam ettirilemedi.");
            }

            try (PushbackInputStream input = new PushbackInputStream(
                    new BufferedInputStream(http.getInputStream()), 4)) {
                if (offset == 0L) {
                    byte[] magic = new byte[4];
                    int read = 0;
                    while (read < magic.length) {
                        ensureRunning(control);
                        int count = input.read(magic, read, magic.length - read);
                        if (count < 0) break;
                        read += count;
                    }
                    if (read != 4 || (magic[0] & 0xFF) != 0x7F ||
                            magic[1] != 0x43 || magic[2] != 0x4E || magic[3] != 0x54) {
                        throw new IOException("Bağlantı geçerli bir PS4 PKG dosyası döndürmedi. Dosya içeriği doğrulanamadı.");
                    }
                    input.unread(magic, 0, read);
                }

                ProgressInputStream monitored =
                        new ProgressInputStream(input, offset, total, progress, control);
                if (offset > 0) ftp.setRestartOffset(offset);
                if (!ftp.storeFile(partPath, monitored)) {
                    String reply = ftp.getReplyString();
                    if (offset > 0) {
                        throw new IOException("PS4 FTP sunucusu REST+STOR devam komutunu kabul etmedi: " + reply);
                    }
                    throw new IOException("PKG PS4'e aktarılamadı: " + reply);
                }
                monitored.finish();
                if (total > 0 && monitored.getTransferred() != total) {
                    throw new IOException("Aktarılan bayt sayısı beklenen PKG boyutuna ulaşmadı; kısmi dosya korundu.");
                }
            }

            ensureRunning(control);
            if (!ftp.rename(partPath, remotePath)) {
                throw new IOException("PKG aktarıldı ancak PS4 üzerinde son dosya adına çevrilemedi: " + ftp.getReplyString());
            }
            return remotePath;
        } finally {
            if (probe != null) probe.disconnect();
            if (http != null) http.disconnect();
            if (control != null) control.setActiveConnection(null);
            disconnectQuietly(ftp);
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
