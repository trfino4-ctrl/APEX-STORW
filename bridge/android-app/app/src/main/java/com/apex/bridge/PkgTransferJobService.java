package com.apex.bridge;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.PersistableBundle;

import org.json.JSONObject;

import java.io.IOException;
import java.net.HttpURLConnection;

public class PkgTransferJobService extends JobService {
    public static final String ACTION_PROGRESS = "com.apex.bridge.PKG_TRANSFER_PROGRESS";
    public static final String EXTRA_PAYLOAD = "payload";
    private static final int JOB_ID = 19017;
    private static final int NOTIFICATION_ID = 19018;
    private static final String CHANNEL_ID = "apex_pkg_transfer";
    private static final String PREFS = "pkg_transfer_state";

    private volatile boolean stopping;
    private volatile RunControl runControl;
    private volatile JobParameters currentParams;
    private volatile long lastTransferred;
    private volatile long lastTotal = -1L;
    private volatile long lastNotificationAt;

    public static synchronized void schedule(Context context, String url) throws IOException {
        if (Build.VERSION.SDK_INT < 34) {
            throw new IOException("Arka plan aktarımı için Android 14 veya daha yenisi gerekiyor.");
        }
        Context app = context.getApplicationContext();
        android.content.SharedPreferences prefs = app.getSharedPreferences(PREFS, MODE_PRIVATE);
        if (prefs.getBoolean("active", false)) {
            throw new IOException("Zaten devam eden veya bağlantı bekleyen bir PKG aktarımı var.");
        }
        // A previous cancelled job must not poison a newly started transfer.
        prefs.edit().putBoolean("cancelled", false).apply();

        PersistableBundle extras = new PersistableBundle();
        extras.putString("source_url", url);

        JobInfo job = new JobInfo.Builder(JOB_ID,
                new ComponentName(app, PkgTransferJobService.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setExtras(extras)
                .setUserInitiated(true)
                .build();

        JobScheduler scheduler = (JobScheduler) app.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (scheduler == null || scheduler.schedule(job) != JobScheduler.RESULT_SUCCESS) {
            throw new IOException("Android arka plan aktarım görevini başlatamadı.");
        }

        JSONObject state = state(0L, -1L, -1, false, false, true,
                "Android arka plan aktarımı kuyruğa alındı.", "queued");
        saveAndBroadcast(app, state);
    }

    public static void cancel(Context context) {
        Context app = context.getApplicationContext();
        app.getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putBoolean("cancelled", true).putBoolean("active", false).apply();
        JobScheduler scheduler = (JobScheduler) app.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (scheduler != null) scheduler.cancel(JOB_ID);
        JSONObject state = state(0L, -1L, -1, false, true, false,
                "PKG aktarımı kullanıcı tarafından iptal edildi. PS4'teki kısmi dosya korundu.", "cancelled");
        saveAndBroadcast(app, state);
    }

    public static String getLastState(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREFS, MODE_PRIVATE)
                .getString("json", "");
    }

    private static JSONObject state(long moved, long total, int percent, boolean success,
                                    boolean finished, boolean active, String message, String status) {
        JSONObject data = new JSONObject();
        try {
            data.put("transferredBytes", Math.max(0L, moved));
            data.put("totalBytes", total);
            data.put("percent", percent);
            data.put("success", success);
            data.put("finished", finished);
            data.put("active", active);
            data.put("message", message == null ? "" : message);
            data.put("status", status == null ? "" : status);
        } catch (Exception ignored) {}
        return data;
    }

    private static void saveAndBroadcast(Context context, JSONObject data) {
        context.getApplicationContext().getSharedPreferences(PREFS, MODE_PRIVATE)
                .edit()
                .putString("json", data.toString())
                .putBoolean("active", data.optBoolean("active", false))
                .apply();
        Intent update = new Intent(ACTION_PROGRESS);
        update.setPackage(context.getPackageName());
        update.putExtra(EXTRA_PAYLOAD, data.toString());
        context.sendBroadcast(update);
    }

    private void publish(long moved, long total, boolean success, boolean finished,
                         boolean active, String message, String status) {
        lastTransferred = Math.max(0L, moved);
        lastTotal = total;
        int percent = total > 0L
                ? (int) Math.max(0L, Math.min(100L, Math.round((moved * 100.0d) / total)))
                : (success ? 100 : -1);
        JSONObject data = state(moved, total, percent, success, finished, active, message, status);
        saveAndBroadcast(this, data);
        updateJobNotification(data);
    }

    @Override public boolean onStartJob(JobParameters params) {
        currentParams = params;
        stopping = false;
        lastNotificationAt = 0L;
        String url = params.getExtras() == null ? "" : params.getExtras().getString("source_url", "");
        if (url.isEmpty()) {
            publish(0L, -1L, false, true, false, "Aktarım bağlantısı kayboldu; görev başlatılamadı.", "error");
            jobFinished(params, false);
            return false;
        }

        createNotificationChannel();
        publish(lastTransferred, lastTotal, false, false, true,
                "PKG aktarımı başlatılıyor; telefon depolaması kullanılmayacak.", "running");
        workerThread(params, url);
        return true;
    }

    private void workerThread(JobParameters params, String url) {
        Thread worker = new Thread(() -> runTransfer(params, url), "APEX-PKG-Transfer");
        worker.setDaemon(true);
        worker.start();
    }

    private void runTransfer(JobParameters params, String url) {
        RunControl control = new RunControl();
        runControl = control;
        int attempt = 0;

        try {
            while (!control.shouldStop()) {
                if (!hasValidatedInternet()) {
                    publish(lastTransferred, lastTotal, false, false, true,
                            "İnternet bağlantısı bekleniyor. PS4'teki kısmi dosya korunuyor.", "waiting");
                    sleepQuietly(3000L);
                    continue;
                }

                try {
                    String remotePath = FtpClientHelper.uploadPkgFromUrl(
                            this, url, "/data/pkg",
                            (transferred, total) -> {
                                lastTransferred = transferred;
                                lastTotal = total;
                                publish(transferred, total, false, false, true,
                                        "PKG doğrudan PS4'e aktarılıyor...", "running");
                            },
                            control);

                    if (control.shouldStop()) return;
                    publish(lastTotal > 0 ? lastTotal : lastTransferred,
                            lastTotal, true, true, false, "Tamamlandı: " + remotePath, "completed");
                    getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                            .putBoolean("cancelled", false).apply();
                    jobFinished(params, false);
                    return;
                } catch (Exception e) {
                    if (control.shouldStop()) return;
                    String message = e.getMessage() == null ? "Bilinmeyen aktarım hatası." : e.getMessage();
                    if (isPermanentFailure(message)) {
                        publish(lastTransferred, lastTotal, false, true, false, message, "error");
                        jobFinished(params, false);
                        return;
                    }
                    attempt++;
                    publish(lastTransferred, lastTotal, false, false, true,
                            "Bağlantı sorunu; PS4'teki kısmi dosyadan devam tekrar denenecek. " + message,
                            "retrying");
                    long delay = Math.min(30000L, 3000L * (1L << Math.min(3, attempt - 1)));
                    sleepQuietly(delay);
                }
            }
        } finally {
            runControl = null;
        }
    }

    private boolean isPermanentFailure(String message) {
        String value = message.toLowerCase(java.util.Locale.ROOT);
        if (value.contains("range desteği") || value.contains("content-range") ||
                value.contains("rest+stor") || value.contains("geçerli bir ps4 pkg") ||
                value.contains(".pkg uzantılı") || value.contains("dosya adı değişti") ||
                value.contains("boyutu aktarım sırasında değişti") ||
                value.contains("bu pkg zaten ps4'te var") ||
                value.contains("hedef klasör bulunamadı") ||
                value.contains("yeniden adlandırılamadı")) return true;
        if (value.contains("http 4") && !value.contains("http 408") &&
                !value.contains("http 429")) return true;
        return false;
    }

    private boolean hasValidatedInternet() {
        try {
            ConnectivityManager manager = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (manager == null) return false;
            Network active = manager.getActiveNetwork();
            if (active == null) return false;
            NetworkCapabilities caps = manager.getNetworkCapabilities(active);
            return caps != null &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        } catch (Exception ignored) {
            return false;
        }
    }

    private void updateJobNotification(JSONObject data) {
        JobParameters params = currentParams;
        if (params == null || Build.VERSION.SDK_INT < 34) return;
        long now = android.os.SystemClock.elapsedRealtime();
        boolean terminal = data.optBoolean("finished", false);
        if (!terminal && now - lastNotificationAt < 1500L) return;
        lastNotificationAt = now;
        int percent = data.optInt("percent", -1);
        Notification notification = buildNotification(data.optString("message", "PKG aktarılıyor..."), percent);
        try {
            setNotification(params, NOTIFICATION_ID, notification, JOB_END_NOTIFICATION_POLICY_DETACH);
        } catch (Exception ignored) {}
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                NotificationChannel channel = new NotificationChannel(
                        CHANNEL_ID, "APEX PKG aktarımı", NotificationManager.IMPORTANCE_LOW);
                channel.setDescription("PS4'e doğrudan PKG aktarım durumu");
                manager.createNotificationChannel(channel);
            }
        }
    }

    private Notification buildNotification(String message, int percent) {
        Intent open = new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pending = PendingIntent.getActivity(this, 19018, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        builder.setSmallIcon(android.R.drawable.stat_sys_upload)
                .setContentTitle("APEX Bridge · PKG aktarımı")
                .setContentText(message)
                .setContentIntent(pending)
                .setOngoing(true)
                .setOnlyAlertOnce(true);
        if (percent >= 0) builder.setProgress(100, Math.max(0, Math.min(100, percent)), false);
        else builder.setProgress(100, 0, true);
        return builder.build();
    }

    private void sleepQuietly(long millis) {
        try { Thread.sleep(millis); }
        catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
    }

    @Override public boolean onStopJob(JobParameters params) {
        stopping = true;
        RunControl control = runControl;
        if (control != null) control.stop();
        boolean cancelled = getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean("cancelled", false);
        if (!cancelled) {
            publish(lastTransferred, lastTotal, false, false, true,
                    "Bağlantı kesildi veya Android görevi durdurdu. PS4'teki kısmi dosya korunuyor; yeniden başlayınca kaldığı yerden denenecek.",
                    "waiting");
        }
        currentParams = null;
        return !cancelled;
    }

    private final class RunControl implements FtpClientHelper.TransferControl {
        private volatile boolean stopped;
        private volatile HttpURLConnection activeConnection;

        @Override public boolean shouldStop() {
            return stopped || stopping ||
                    getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean("cancelled", false);
        }

        @Override public void setActiveConnection(HttpURLConnection connection) {
            activeConnection = connection;
            if (shouldStop() && connection != null) connection.disconnect();
        }

        void stop() {
            stopped = true;
            HttpURLConnection connection = activeConnection;
            if (connection != null) {
                try { connection.disconnect(); } catch (Exception ignored) {}
            }
        }
    }
}
