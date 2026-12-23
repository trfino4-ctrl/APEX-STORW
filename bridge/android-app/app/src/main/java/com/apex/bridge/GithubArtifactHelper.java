package com.apex.bridge;

import android.content.Context;
import org.apache.commons.net.ftp.FTPClient;
import org.json.JSONObject;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public final class GithubArtifactHelper {
    private static final Pattern LINK = Pattern.compile(
        "^https://github\\.com/([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+)/actions/runs/(\\d+)/artifacts/(\\d+)/?(?:\\?.*)?$",
        Pattern.CASE_INSENSITIVE);
    private GithubArtifactHelper() {}

    public static String uploadArtifactPkg(Context context, String link,
            FtpClientHelper.TransferProgress progress) throws Exception {
        Matcher match = LINK.matcher(link == null ? "" : link.trim());
        if (!match.matches()) throw new IOException("GitHub Actions artifact bağlantısı tanınmadı.");
        String owner = match.group(1), repo = match.group(2);
        String runId = match.group(3), artifactId = match.group(4);
        String token = TokenStore.load(context);
        if (token.isEmpty()) throw new IOException("GitHub hesabı bağlı değil.");

        String base = "https://api.github.com/repos/" + owner + "/" + repo +
            "/actions/artifacts/" + artifactId;
        HttpURLConnection metadata = (HttpURLConnection) new URL(base).openConnection();
        metadata.setRequestProperty("Authorization", "Bearer " + token);
        metadata.setRequestProperty("Accept", "application/vnd.github+json");
        metadata.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
        metadata.setRequestProperty("User-Agent", "APEX-Bridge-Android");
        metadata.setConnectTimeout(15000);
        metadata.setReadTimeout(20000);
        try {
            int status = metadata.getResponseCode();
            if (status != 200) throw new IOException("GitHub artifact bilgisi alınamadı (HTTP " + status + ").");
            JSONObject info = new JSONObject(new String(metadata.getInputStream().readAllBytes(), "UTF-8"));
            if (info.optBoolean("expired", false)) throw new IOException("GitHub artifact süresi dolmuş.");
            JSONObject run = info.optJSONObject("workflow_run");
            if (run == null || !runId.equals(String.valueOf(run.optLong("id", -1L)))) {
                throw new IOException("Artifact, bağlantıdaki Actions çalıştırmasına ait değil.");
            }
        } finally { metadata.disconnect(); }

        HttpURLConnection download = (HttpURLConnection) new URL(base + "/zip").openConnection();
        download.setInstanceFollowRedirects(false);
        download.setRequestProperty("Authorization", "Bearer " + token);
        download.setRequestProperty("Accept", "application/vnd.github+json");
        download.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
        download.setRequestProperty("User-Agent", "APEX-Bridge-Android");
        download.setConnectTimeout(15000);
        download.setReadTimeout(60000);
        String zipUrl;
        try {
            int status = download.getResponseCode();
            if (status != 302 && status != 301 && status != 307) {
                throw new IOException("GitHub artifact indirme bağlantısı alınamadı (HTTP " + status + ").");
            }
            zipUrl = download.getHeaderField("Location");
            if (zipUrl == null || !zipUrl.startsWith("https://")) throw new IOException("GitHub geçici indirme bağlantısı geçersiz.");
        } finally { download.disconnect(); }

        HttpURLConnection zipConnection = (HttpURLConnection) new URL(zipUrl).openConnection();
        zipConnection.setConnectTimeout(15000);
        zipConnection.setReadTimeout(60000);
        FTPClient ftp = null;
        try (InputStream raw = zipConnection.getInputStream();
             ZipInputStream zip = new ZipInputStream(raw)) {
            ftp = FtpClientHelper.connect(context);
            if (!ftp.changeWorkingDirectory("/data/pkg")) throw new IOException("PS4 üzerinde /data/pkg klasörü açılamadı.");
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.isDirectory() || !entry.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".pkg")) {
                    zip.closeEntry();
                    continue;
                }
                String name = entry.getName();
                int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
                name = slash >= 0 ? name.substring(slash + 1) : name;
                name = name.replaceAll("[^A-Za-z0-9._-]", "_");
                if (name.isEmpty() || name.equals(".") || name.equals("..")) name = "github-artifact.pkg";
                long total = entry.getSize();
                if (progress != null) progress.onProgress(0L, total);
                final long[] moved = {0L};
                InputStream counted = new java.io.FilterInputStream(zip) {
                    @Override public int read() throws IOException {
                        int value = super.read(); if (value >= 0) moved[0]++;
                        if (progress != null && (moved[0] % (1024 * 1024) == 0 || value < 0))
                            progress.onProgress(moved[0], total);
                        return value;
                    }
                    @Override public int read(byte[] b, int off, int len) throws IOException {
                        int n = super.read(b, off, len); if (n > 0) moved[0] += n;
                        if (progress != null && (moved[0] % (1024 * 1024) < n || n < 0))
                            progress.onProgress(moved[0], total);
                        return n;
                    }
                };
                if (!ftp.storeFile(name, counted)) throw new IOException("PKG PS4'e yazılamadı: " + ftp.getReplyString());
                if (progress != null) progress.onProgress(moved[0], total);
                return "/data/pkg/" + name;
            }
            throw new IOException("Artifact ZIP içinde .pkg dosyası bulunamadı.");
        } finally {
            if (ftp != null) FtpClientHelper.disconnectQuietly(ftp);
            zipConnection.disconnect();
        }
    }
}
