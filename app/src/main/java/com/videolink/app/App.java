package com.videolink.app;

import android.app.Application;
import android.util.Log;

import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLException;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import com.yausername.youtubedl_android.mapper.VideoInfo;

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
                Log.i(TAG, "yt-dlp initialized");
            } catch (YoutubeDLException e) {
                Log.e(TAG, "yt-dlp init failed", e);
            }
        }).start();
    }

    public static App get() {
        return instance;
    }

    public ExecutorService executor() {
        return executor;
    }

    /** 确保 yt-dlp 初始化完成（阻塞最多一小会儿） */
    public static void ensureInit() throws YoutubeDLException {
        // init 是 synchronized 的，调用 getInfo 前再触发一次可保证完成
        YoutubeDL.getInstance().init(instance);
    }
}
