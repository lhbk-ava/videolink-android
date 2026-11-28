package com.videolink.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

/** 应用设置：代理、下载目录等 */
public class SettingsManager {
    private static final String PREF = "settings";
    private static final String KEY_PROXY = "proxy";
    private static final String KEY_DOWNLOAD_DIR = "download_dir";

    private final SharedPreferences prefs;

    public SettingsManager(Context ctx) {
        prefs = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    /** 代理地址，形如 http://127.0.0.1:7890 或 https://host:port，空字符串表示不用代理 */
    public String getProxy() {
        return prefs.getString(KEY_PROXY, "");
    }

    public void setProxy(String proxy) {
        prefs.edit().putString(KEY_PROXY, proxy == null ? "" : proxy.trim()).apply();
    }

    public boolean hasProxy() {
        return !TextUtils.isEmpty(getProxy());
    }

    /** 下载目录（相对路径），空表示默认 */
    public String getDownloadDir() {
        return prefs.getString(KEY_DOWNLOAD_DIR, "");
    }

    public void setDownloadDir(String dir) {
        prefs.edit().putString(KEY_DOWNLOAD_DIR, dir == null ? "" : dir.trim()).apply();
    }
}
