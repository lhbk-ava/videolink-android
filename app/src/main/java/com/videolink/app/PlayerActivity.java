package com.videolink.app;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.media3.common.MediaItem;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.datasource.okhttp.OkHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.source.ProgressiveMediaSource;
import androidx.media3.exoplayer.hls.HlsMediaSource;
import androidx.media3.exoplayer.dash.DashMediaSource;
import androidx.media3.ui.PlayerView;

import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.URI;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;

@UnstableApi
public class PlayerActivity extends AppCompatActivity {

    private ExoPlayer player;
    private ProgressBar progress;
    private TextView tvTitle, tvErr;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_player);

        progress = findViewById(R.id.progress);
        tvTitle = findViewById(R.id.tvTitle);
        tvErr = findViewById(R.id.tvErr);
        PlayerView playerView = findViewById(R.id.playerView);
        ImageButton btnClose = findViewById(R.id.btnClose);
        ImageButton btnExternal = findViewById(R.id.btnExternal);

        Intent i = getIntent();
        String url = i.getStringExtra("url");
        String title = i.getStringExtra("title");
        String referer = i.getStringExtra("referer");
        String proxy = i.getStringExtra("proxy");
        @SuppressWarnings("unchecked")
        HashMap<String, String> headers = (HashMap<String, String>) i.getSerializableExtra("headers");

        tvTitle.setText(title != null ? title : "播放");
        btnClose.setOnClickListener(v -> finish());
        btnExternal.setOnClickListener(v -> openExternal(url));

        if (url == null) { showError("无播放地址"); return; }

        // 构造 OkHttp 客户端（可带代理）
        OkHttpClient.Builder ok = new OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true);
        if (!TextUtils.isEmpty(proxy)) {
            try {
                URI p = URI.create(proxy);
                int port = p.getPort() > 0 ? p.getPort() : 8080;
                ok.proxy(new Proxy(Proxy.Type.HTTP, new InetSocketAddress(p.getHost(), port)));
            } catch (Exception e) {
                Log.w(App.TAG, "invalid proxy: " + proxy, e);
            }
        }

        // 请求头
        Map<String, String> h = new HashMap<>();
        if (headers != null) h.putAll(headers);
        h.putIfAbsent("User-Agent", "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 Chrome/120 Safari/537.36");
        if (referer != null) h.putIfAbsent("Referer", referer);

        OkHttpDataSource.Factory httpFactory = new OkHttpDataSource.Factory(ok.build())
                .setUserAgent(h.get("User-Agent"));
        if (h.size() > 0) httpFactory.setDefaultRequestProperties(h);

        DataSource.Factory dsFactory = new DefaultDataSource.Factory(this, httpFactory);
        MediaItem item = new MediaItem.Builder().setUri(url).build();
        MediaSource source = buildSource(url, dsFactory, item);

        player = new ExoPlayer.Builder(this).build();
        playerView.setPlayer(player);
        player.setMediaSource(source);
        player.prepare();
        player.play();

        player.addListener(new androidx.media3.common.Player.Listener() {
            @Override
            public void onIsLoadingChanged(boolean isLoading) {
                progress.setVisibility(isLoading ? View.VISIBLE : View.GONE);
            }
            @Override
            public void onPlayerError(androidx.media3.common.PlaybackException error) {
                Log.e(App.TAG, "play error", error);
                showError("播放失败: " + error.getMessage());
            }
        });
    }

    private MediaSource buildSource(String url, DataSource.Factory f, MediaItem item) {
        String lower = url.toLowerCase();
        if (lower.contains(".m3u8") || url.contains("m3u8")) {
            return new HlsMediaSource.Factory(f).createMediaSource(item);
        } else if (lower.contains(".mpd") || url.contains("dash")) {
            return new DashMediaSource.Factory(f).createMediaSource(item);
        }
        return new ProgressiveMediaSource.Factory(f).createMediaSource(item);
    }

    private void showError(String msg) {
        progress.setVisibility(View.GONE);
        tvErr.setVisibility(View.VISIBLE);
        tvErr.setText(msg);
    }

    private void openExternal(String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(Uri.parse(url), "video/*");
            startActivity(Intent.createChooser(i, "选择播放器"));
        } catch (Exception e) {
            Toast.makeText(this, "没有可用的外部播放器", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (player != null) player.pause();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (player != null) { player.release(); player = null; }
    }
}
