package com.videolink.app;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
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
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.source.ProgressiveMediaSource;
import androidx.media3.exoplayer.hls.HlsMediaSource;
import androidx.media3.exoplayer.dash.DashMediaSource;
import androidx.media3.ui.PlayerView;

import java.util.HashMap;
import java.util.Map;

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
        String formatId = i.getStringExtra("formatId");
        String referer = i.getStringExtra("referer");
        @SuppressWarnings("unchecked")
        HashMap<String, String> headers = (HashMap<String, String>) i.getSerializableExtra("headers");

        tvTitle.setText(title != null ? title : "播放");
        btnClose.setOnClickListener(v -> finish());
        btnExternal.setOnClickListener(v -> openExternal(url));

        if (url == null) { showError("无播放地址"); return; }

        DefaultHttpDataSource.Factory httpFactory = new DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(15000)
                .setReadTimeoutMs(15000);
        Map<String, String> h = new HashMap<>();
        if (headers != null) h.putAll(headers);
        h.putIfAbsent("User-Agent", "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36");
        if (referer != null) h.putIfAbsent("Referer", referer);
        httpFactory.setDefaultRequestProperties(h);

        DefaultDataSource.Factory dsFactory = new DefaultDataSource.Factory(this, httpFactory);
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

    private MediaSource buildSource(String url, DefaultDataSource.Factory f, MediaItem item) {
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
