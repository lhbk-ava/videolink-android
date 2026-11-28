package com.videolink.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

import androidx.core.app.NotificationCompat;

import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import com.yausername.youtubedl_android.YoutubeDLResponse;

import java.io.File;

public class DownloadService extends Service {
    private static final String CHANNEL = "videolink_download";
    private static final int NOTIF_ID = 1001;

    @Override
    public void onCreate() {
        super.onCreate();
        createChannel();
        startForeground(NOTIF_ID, buildNotification("准备下载…", 0, false));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) { stopSelf(); return START_NOT_STICKY; }
        String url = intent.getStringExtra("url");
        String formatId = intent.getStringExtra("formatId");
        String title = intent.getStringExtra("title");
        String ext = intent.getStringExtra("ext");
        if (url == null || formatId == null) { stopSelf(); return START_NOT_STICKY; }

        final String safeTitle = sanitize(title != null ? title : "video");
        final String finalExt = ext != null ? ext : "mp4";

        App.get().executor().execute(() -> {
            try {
                App.ensureInit();
                update("正在下载: " + safeTitle, -1);

                File dir = new File(getExternalFilesDir("Download"), "Videolink");
                if (!dir.exists()) dir.mkdirs();
                String outTmpl = new File(dir, safeTitle + ".%(ext)s").getAbsolutePath();

                YoutubeDLRequest req = new YoutubeDLRequest(url);
                req.addOption("-f", formatId);
                req.addOption("-o", outTmpl);
                req.addOption("--no-mtime");

                kotlin.jvm.functions.Function3<Float, Long, String, kotlin.Unit> cb =
                        (progress, eta, line) -> {
                            if (progress != null && progress > 0) {
                                update("下载中 " + (int) (float) progress + "%"
                                        + (eta != null && eta > 0 ? " · 剩余 " + eta + "s" : ""),
                                        Math.round((float) progress));
                            }
                            return kotlin.Unit.INSTANCE;
                        };
                YoutubeDLResponse resp = YoutubeDL.getInstance().execute(req, null, false, cb);

                if (resp != null && resp.getExitCode() == 0) {
                    update("下载完成: " + safeTitle, 100);
                    Log.i(App.TAG, "download done: " + resp.getOut());
                } else {
                    String err = resp != null ? resp.getErr() : "未知错误";
                    update("下载失败: " + (err != null && err.length() > 120 ? err.substring(err.length()-120) : err), 0);
                }
            } catch (Exception e) {
                Log.e(App.TAG, "download failed", e);
                update("下载失败: " + (e.getMessage() != null ? e.getMessage() : "错误"), 0);
            } finally {
                new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(this::stopSelf, 3000);
            }
        });
        return START_NOT_STICKY;
    }

    private String sanitize(String s) {
        return s.replaceAll("[\\\\/:*?\"<>|\\r\\n]", "_").trim();
    }

    private void update(String text, int progress) {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        nm.notify(NOTIF_ID, buildNotification(text, progress, progress >= 0 && progress < 100));
    }

    private Notification buildNotification(String text, int progress, boolean ongoing) {
        NotificationCompat.Builder b = new NotificationCompat.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle("Videolink 下载")
                .setContentText(text)
                .setOnlyAlertOnce(true)
                .setOngoing(ongoing);
        if (progress >= 0) b.setProgress(100, progress, progress == 0);
        return b.build();
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "下载通知",
                    NotificationManager.IMPORTANCE_LOW);
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            nm.createNotificationChannel(ch);
        }
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
