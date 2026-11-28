package com.videolink.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Log;

import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLException;

/**
 * 解析引擎（yt-dlp）更新管理。
 * 内置版本会随时间过时导致网站提取器失效，需要在线更新到最新版。
 */
public class EngineUpdater {
    private static final String PREF = "engine";
    private static final String KEY_LAST_CHECK = "last_check";
    private static final long CHECK_INTERVAL = 24 * 60 * 60 * 1000L; // 自动检查间隔 24 小时

    /** 更新结果回调：success=是否成功, message=描述 */
    public interface Callback {
        void onResult(boolean success, String message);
    }

    /** 当前 yt-dlp 版本字符串，未知返回 "未知" */
    public static String currentVersion(Context ctx) {
        try {
            String v = YoutubeDL.getInstance().versionName(ctx);
            return TextUtils.isEmpty(v) ? "未知" : v;
        } catch (Exception e) {
            return "未知";
        }
    }

    /** 是否需要自动检查更新（距上次超过 24 小时） */
    public static boolean shouldAutoCheck(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        long last = p.getLong(KEY_LAST_CHECK, 0);
        return System.currentTimeMillis() - last > CHECK_INTERVAL;
    }

    private static void markChecked(Context ctx) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply();
    }

    /**
     * 后台执行更新（在调用方提供的线程池中运行）。回调切回主线程。
     * 使用 STABLE 通道（官方稳定版），这是最可靠的方式——
     * 因为 yt-dlp 的 -U 自更新在 Android 上会因输出流被库接管而失败。
     */
    public static void update(Context ctx, Callback callback) {
        new Thread(() -> {
            boolean ok = false;
            String msg;
            try {
                markChecked(ctx);
                YoutubeDL.UpdateStatus status = YoutubeDL.getInstance()
                        .updateYoutubeDL(ctx, YoutubeDL.UpdateChannel._STABLE);
                ok = true;
                String v = currentVersion(ctx);
                msg = (status == YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE)
                        ? "已是最新版本 (" + v + ")"
                        : "更新成功，当前版本 " + v;
                Log.i(App.TAG, "yt-dlp update: " + msg);
            } catch (YoutubeDLException e) {
                msg = "更新失败: " + (e.getMessage() != null ? e.getMessage() : "网络错误");
                Log.e(App.TAG, "yt-dlp update failed", e);
            } catch (Exception e) {
                msg = "更新失败: " + (e.getMessage() != null ? e.getMessage() : "未知错误");
                Log.e(App.TAG, "yt-dlp update failed", e);
            }
            final boolean fOk = ok;
            final String fMsg = msg;
            new Handler(Looper.getMainLooper()).post(() -> {
                if (callback != null) callback.onResult(fOk, fMsg);
            });
        }, "engine-update").start();
    }
}
