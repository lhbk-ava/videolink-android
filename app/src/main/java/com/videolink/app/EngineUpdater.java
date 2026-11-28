package com.videolink.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Log;

import com.yausername.youtubedl_android.YoutubeDL;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * 解析引擎（yt-dlp）更新管理。
 *
 * 不依赖库自带的 updateYoutubeDL（它直连 GitHub 下载，国内很慢）。
 * 而是：请求 GitHub API 拿最新版本 → 用 gh-proxy.com 加速下载 yt-dlp 二进制
 * → 替换到库的目录 → 更新版本号，让库的 version() 显示最新。
 */
public class EngineUpdater {
    private static final String PREF = "engine";
    private static final String KEY_LAST_CHECK = "last_check";
    private static final long CHECK_INTERVAL = 24 * 60 * 60 * 1000L;

    private static final String API_LATEST = "https://api.github.com/repos/yt-dlp/yt-dlp/releases/latest";
    private static final String[] PROXIES = {
            "https://gh-proxy.com/",   // 主力加速源
            "https://ghfast.top/",     // 备用
            ""                         // 直连兜底
    };

    /** 更新结果回调：success=是否成功, message=描述 */
    public interface Callback {
        void onResult(boolean success, String message);
    }

    /** 当前 yt-dlp 版本字符串，未知返回 "未知" */
    public static String currentVersion(Context ctx) {
        try {
            String v = YoutubeDL.getInstance().versionName(ctx);
            if (!TextUtils.isEmpty(v)) return v;
        } catch (Exception ignored) {}
        // 兜底：从 SharedPrefs 读
        try {
            SharedPreferences p = ctx.getSharedPreferences("youtubedl-android", Context.MODE_PRIVATE);
            String v = p.getString("dlpVersionName", null);
            if (!TextUtils.isEmpty(v)) return v;
            String tag = p.getString("dlpVersion", null);
            if (!TextUtils.isEmpty(tag)) return tag;
        } catch (Exception ignored) {}
        return "内置版本";
    }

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
     * 后台执行：检查 GitHub 最新版本，若比内置新则下载并替换。回调切回主线程。
     */
    public static void update(Context ctx, Callback callback) {
        new Thread(() -> {
            boolean ok = false;
            String msg;
            try {
                markChecked(ctx);
                String before = currentVersion(ctx);

                // 1) 请求 GitHub API 拿最新 release 信息
                String jsonStr = httpGet(API_LATEST, 15000);
                if (TextUtils.isEmpty(jsonStr)) throw new Exception("无法连接更新服务器");
                JSONObject rel = new JSONObject(jsonStr);
                String tag = rel.optString("tag_name", "");
                String name = rel.optString("name", tag);
                if (TextUtils.isEmpty(tag)) throw new Exception("版本信息解析失败");

                // 2) 已是最新版？
                SharedPreferences yp = ctx.getSharedPreferences("youtubedl-android", Context.MODE_PRIVATE);
                if (tag.equals(yp.getString("dlpVersion", ""))) {
                    ok = true;
                    msg = "已是最新版本 (" + (name.isEmpty() ? tag : name) + ")";
                    Log.i(App.TAG, "engine update: " + msg);
                    finish(callback, ok, msg);
                    return;
                }

                // 3) 找 yt-dlp 资产的下载 URL
                JSONArray assets = rel.optJSONArray("assets");
                String downloadUrl = "";
                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject a = assets.optJSONObject(i);
                        if (a != null && "yt-dlp".equals(a.optString("name"))) {
                            downloadUrl = a.optString("browser_download_url", "");
                            break;
                        }
                    }
                }
                if (TextUtils.isEmpty(downloadUrl)) throw new Exception("未找到引擎文件");

                // 4) 通过 gh-proxy 加速下载（多源重试）
                byte[] binary = null;
                Exception lastEx = null;
                for (String proxy : PROXIES) {
                    try {
                        String url = proxy + downloadUrl;
                        Log.i(App.TAG, "engine download via: " + (proxy.isEmpty() ? "direct" : proxy));
                        binary = httpGetBytes(url, 60000);
                        if (binary != null && binary.length > 500000) break; // yt-dlp 约 3MB
                        binary = null;
                    } catch (Exception e) {
                        lastEx = e;
                        Log.w(App.TAG, "download via " + proxy + " failed: " + e.getMessage());
                    }
                }
                if (binary == null) {
                    throw (lastEx != null) ? lastEx : new Exception("所有下载源均失败");
                }

                // 5) 替换库目录中的 yt-dlp 二进制
                File baseDir = new File(ctx.getNoBackupFilesDir(), "youtubedl-android");
                File ytdlpDir = new File(baseDir, "yt-dlp");
                File binaryFile = new File(ytdlpDir, "yt-dlp");
                if (!ytdlpDir.exists() && !ytdlpDir.mkdirs()) throw new Exception("无法创建引擎目录");
                // 先写临时文件，再原子替换，避免写一半被读取
                File tmp = new File(ytdlpDir, "yt-dlp.tmp");
                OutputStream os = new FileOutputStream(tmp);
                os.write(binary);
                os.flush();
                os.close();
                if (binaryFile.exists() && !binaryFile.delete()) Log.w(App.TAG, "delete old binary failed");
                if (!tmp.renameTo(binaryFile)) {
                    OutputStream os2 = new FileOutputStream(binaryFile);
                    os2.write(binary);
                    os2.flush();
                    os2.close();
                    tmp.delete();
                }
                if (!binaryFile.setExecutable(true)) Log.w(App.TAG, "setExecutable failed");

                // 6) 更新版本记录（与库 SharedPrefsHelper 一致）
                yp.edit().putString("dlpVersion", tag).putString("dlpVersionName", name).apply();

                ok = true;
                msg = "更新成功: " + before + " → " + (name.isEmpty() ? tag : name);
                Log.i(App.TAG, msg);
            } catch (Exception e) {
                msg = "更新失败: " + (e.getMessage() != null ? e.getMessage() : "网络错误");
                Log.e(App.TAG, "engine update failed", e);
            }
            finish(callback, ok, msg);
        }, "engine-update").start();
    }

    private static void finish(Callback callback, boolean ok, String msg) {
        final boolean fOk = ok;
        final String fMsg = msg;
        new Handler(Looper.getMainLooper()).post(() -> {
            if (callback != null) callback.onResult(fOk, fMsg);
        });
    }

    private static String httpGet(String urlStr, int timeout) throws Exception {
        byte[] b = httpGetBytes(urlStr, timeout);
        return b == null ? "" : new String(b, StandardCharsets.UTF_8);
    }

    private static byte[] httpGetBytes(String urlStr, int timeout) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(timeout);
        conn.setReadTimeout(timeout);
        conn.setInstanceFollowRedirects(true);
        conn.setRequestProperty("User-Agent", "Videolink-Engine-Updater");
        try {
            int code = conn.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) throw new Exception("HTTP " + code);
            InputStream in = conn.getInputStream();
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) bos.write(buf, 0, n);
            in.close();
            return bos.toByteArray();
        } finally {
            conn.disconnect();
        }
    }
}
