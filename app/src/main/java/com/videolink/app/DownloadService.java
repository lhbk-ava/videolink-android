package com.videolink.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import android.text.TextUtils;
import android.util.Log;

import androidx.core.app.NotificationCompat;

import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import com.yausername.youtubedl_android.YoutubeDLResponse;

import java.io.File;

public class DownloadService extends Service {
    private static final String CHANNEL = "videolink_download";
    private static final int NOTIF_ID = 1001;

    private DownloadStore store;
    private DownloadStore.Task task;
    private String processId;

    @Override
    public void onCreate() {
        super.onCreate();
        createChannel();
        startForeground(NOTIF_ID, buildNotification("准备下载…", 0, true));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || intent.getStringExtra("url") == null) {
            stopSelf(); return START_NOT_STICKY;
        }
        store = new DownloadStore(this);
        String url = intent.getStringExtra("url");
        String formatId = intent.getStringExtra("formatId");
        String title = intent.getStringExtra("title");
        String ext = intent.getStringExtra("ext");
        String proxy = intent.getStringExtra("proxy");

        if (TextUtils.isEmpty(formatId)) { stopSelf(); return START_NOT_STICKY; }

        task = new DownloadStore.Task(url, safe(title), formatId, ext != null ? ext : "mp4");
        processId = "pid_" + task.id;
        store.add(task); // 立即写入，下载页可见
        updateNotif("准备下载: " + task.title, 0, true);

        App.get().executor().execute(() -> {
            try {
                App.ensureInit();
                // 下载到 app 专属外部目录（无需存储权限即可写）
                File dir = new File(getExternalFilesDir("Download"), "Videolink");
                if (!dir.exists() && !dir.mkdirs()) throw new Exception("无法创建下载目录");
                String outTmpl = new File(dir, sanitize(task.title) + ".%(ext)s").getAbsolutePath();

                YoutubeDLRequest req = new YoutubeDLRequest(url);
                req.addOption("-f", formatId);
                req.addOption("-o", outTmpl);
                req.addOption("--no-mtime");
                req.addOption("--no-playlist");
                req.addOption("--no-update");
                if (!TextUtils.isEmpty(proxy)) req.addOption("--proxy", proxy);

                kotlin.jvm.functions.Function3<Float, Long, String, kotlin.Unit> cb = (p, eta, line) -> {
                    if (p != null && p > 0) {
                        int pct = Math.round(p);
                        task.progress = pct;
                        store.update(task);
                        updateNotif("下载中 " + pct + "%"
                                + (eta != null && eta > 0 ? " · 剩余 " + eta + "s" : ""), pct, true);
                    }
                    return kotlin.Unit.INSTANCE;
                };

                YoutubeDLResponse resp = YoutubeDL.getInstance().execute(req, processId, false, cb);

                if (resp != null && resp.getExitCode() == 0) {
                    // 找到实际生成的文件
                    File found = findNewestFile(dir, sanitize(task.title));
                    task.filePath = found != null ? found.getAbsolutePath() : outTmpl.replace("%(ext)s", task.ext);
                    task.status = DownloadStore.STATUS_DONE;
                    task.progress = 100;
                    task.error = "";
                    store.update(task);
                    updateNotif("下载完成: " + task.title, 100, false);
                    Log.i(App.TAG, "download done: " + task.filePath);
                } else {
                    String err = resp != null ? resp.getErr() : "未知错误";
                    task.status = DownloadStore.STATUS_FAILED;
                    task.error = err != null && err.length() > 200 ? err.substring(err.length() - 200) : err;
                    store.update(task);
                    updateNotif("下载失败: " + task.title, 0, false);
                    Log.e(App.TAG, "download failed: " + task.error);
                }
            } catch (Exception e) {
                Log.e(App.TAG, "download exception", e);
                task.status = DownloadStore.STATUS_FAILED;
                task.error = e.getMessage() != null ? e.getMessage() : "异常";
                store.update(task);
                updateNotif("下载失败: " + task.title, 0, false);
            } finally {
                stopSelf();
            }
        });
        return START_NOT_STICKY;
    }

    private File findNewestFile(File dir, String baseName) {
        File[] files = dir.listFiles();
        if (files == null) return null;
        File best = null;
        for (File f : files) {
            if (f.getName().startsWith(baseName)) {
                if (best == null || f.lastModified() > best.lastModified()) best = f;
            }
        }
        return best;
    }

    private String safe(String s) { return s == null ? "video" : s; }

    private String sanitize(String s) {
        return s.replaceAll("[\\\\/:*?\"<>|\\r\\n]", "_").trim();
    }

    private void updateNotif(String text, int progress, boolean ongoing) {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        nm.notify(NOTIF_ID, buildNotification(text, progress, ongoing));
    }

    private Notification buildNotification(String text, int progress, boolean ongoing) {
        NotificationCompat.Builder b = new NotificationCompat.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle("Videolink 下载")
                .setContentText(text)
                .setOnlyAlertOnce(true)
                .setOngoing(ongoing);
        if (progress >= 0) b.setProgress(100, progress, progress == 0 && ongoing);
        return b.build();
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "下载通知", NotificationManager.IMPORTANCE_LOW);
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            nm.createNotificationChannel(ch);
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        // 若被系统杀死且仍在下载，标记为失败
        if (task != null && DownloadStore.STATUS_DOWNLOADING.equals(task.status)) {
            task.status = DownloadStore.STATUS_FAILED;
            task.error = "下载被中断";
            if (store != null) store.update(task);
        }
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
