package com.videolink.app;

import android.app.Application;
import android.util.Log;

import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLException;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class App extends Application {
    public static final String TAG = "VideoLink";
    private static App instance;
    private ExecutorService executor;

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        executor = Executors.newCachedThreadPool();
        new Thread(() -> {
            try {
                YoutubeDL.getInstance().init(this);
                Log.i(TAG, "yt-dlp initialized, version=" + YoutubeDL.getInstance().versionName(this));
                // 启动时后台静默检查引擎更新（内置版本会随月份过时导致提取器失效）
                if (EngineUpdater.shouldAutoCheck(this)) {
                    EngineUpdater.update(this, (ok, msg) -> Log.i(TAG, "auto engine update: " + msg));
                }
            } catch (YoutubeDLException e) {
                Log.e(TAG, "yt-dlp init failed", e);
            }
        }, "app-init").start();
    }

    public static App get() {
        return instance;
    }

    public ExecutorService executor() {
        return executor;
    }

    /** 确保 yt-dlp 初始化完成（init 是 synchronized 且内部幂等） */
    public static void ensureInit() throws YoutubeDLException {
        YoutubeDL.getInstance().init(instance);
    }
}
