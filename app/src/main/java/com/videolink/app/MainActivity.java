package com.videolink.app;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Log;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLException;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import com.yausername.youtubedl_android.mapper.VideoFormat;
import com.yausername.youtubedl_android.mapper.VideoInfo;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {

    private EditText editUrl;
    private Button btnParse;
    private TextView tvInfo, tvStatus;
    private ProgressBar progress;
    private RecyclerView recycler;
    private FormatAdapter adapter;
    private final Handler main = new Handler(Looper.getMainLooper());
    private HistoryManager history;
    private VideoInfo currentInfo;
    private volatile boolean parsing = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        getSupportActionBar().setTitle(R.string.app_name);

        editUrl = findViewById(R.id.editUrl);
        btnParse = findViewById(R.id.btnParse);
        tvInfo = findViewById(R.id.tvInfo);
        tvStatus = findViewById(R.id.tvStatus);
        progress = findViewById(R.id.progress);
        recycler = findViewById(R.id.recycler);
        history = new HistoryManager(this);

        adapter = new FormatAdapter(new FormatAdapter.OnAction() {
            @Override
            public void onPlay(VideoFormat f, int pos) {
                String url = f.getUrl() != null ? f.getUrl() : f.getManifestUrl();
                if (TextUtils.isEmpty(url)) { toast("该格式无播放地址"); return; }
                if (currentInfo == null) { toast("无视频信息"); return; }
                play(url, f);
            }
            @Override
            public void onDownload(VideoFormat f, int pos) {
                if (currentInfo == null) { toast("无视频信息"); return; }
                confirmDownload(f);
            }
        });
        recycler.setLayoutManager(new LinearLayoutManager(this));
        recycler.setAdapter(adapter);

        btnParse.setOnClickListener(v -> doParse());

        findViewById(R.id.btnPaste).setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
                CharSequence text = cm.getPrimaryClip().getItemAt(0).getText();
                if (text != null) editUrl.setText(text.toString().trim());
            }
        });

        // 处理分享进来的链接
        handleIntent(getIntent());
        requestNotifPermission();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    private void handleIntent(Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (Intent.ACTION_SEND.equals(action) && "text/plain".equals(intent.getType())) {
            String text = intent.getStringExtra(Intent.EXTRA_TEXT);
            if (text != null) {
                // 提取其中的 URL
                java.util.regex.Matcher m = java.util.regex.Pattern
                        .compile("https?://\\S+").matcher(text);
                editUrl.setText(m.find() ? m.group() : text.trim());
            }
        }
    }

    private void requestNotifPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this,
                        new String[]{Manifest.permission.POST_NOTIFICATIONS}, 100);
            }
        }
    }

    private void setBusy(boolean busy) {
        parsing = busy;
        progress.setVisibility(busy ? View.VISIBLE : View.GONE);
        btnParse.setEnabled(!busy);
        btnParse.setText(busy ? "解析中…" : "解析");
    }

    private void doParse() {
        String url = editUrl.getText().toString().trim();
        if (TextUtils.isEmpty(url)) { toast("请输入视频链接"); return; }
        if (!url.startsWith("http")) { toast("链接需以 http(s) 开头"); return; }
        if (parsing) return;

        setBusy(true);
        tvStatus.setText("正在解析，请稍候…");
        tvInfo.setText("");
        adapter.setData(null);

        App.get().executor().execute(() -> {
            try {
                App.ensureInit();
                YoutubeDLRequest req = new YoutubeDLRequest(url);
                VideoInfo info = YoutubeDL.getInstance().getInfo(req);
                final VideoInfo result = info;
                main.post(() -> onParsed(result));
            } catch (Exception e) {
                Log.e(App.TAG, "parse failed", e);
                final String msg = e.getMessage() != null ? e.getMessage() : "未知错误";
                main.post(() -> {
                    setBusy(false);
                    tvStatus.setText("解析失败: " + msg);
                    toast("解析失败: " + msg);
                });
            }
        });
    }

    private void onParsed(VideoInfo info) {
        setBusy(false);
        currentInfo = info;
        String title = !TextUtils.isEmpty(info.getTitle()) ? info.getTitle() : "(无标题)";
        String dur = info.getDuration() > 0 ? " · " + formatDuration(info.getDuration()) : "";
        String uploader = !TextUtils.isEmpty(info.getUploader()) ? " · " + info.getUploader() : "";
        tvInfo.setText(title + "\n" + info.getExtractor() + dur + uploader);
        int count = info.getFormats() != null ? info.getFormats().size() : 0;
        tvStatus.setText("共 " + count + " 个可用格式");

        // 合并 formats 与 requested_formats，去重
        List<VideoFormat> all = new ArrayList<>();
        if (info.getFormats() != null) all.addAll(info.getFormats());
        adapter.setData(all);

        history.add(new HistoryManager.Entry(
                editUrl.getText().toString().trim(),
                title,
                info.getUploader(),
                count));
    }

    private String formatDuration(int sec) {
        int h = sec / 3600, m = (sec % 3600) / 60, s = sec % 60;
        return h > 0 ? String.format("%d:%02d:%02d", h, m, s)
                : String.format("%02d:%02d", m, s);
    }

    private void play(String url, VideoFormat f) {
        Intent i = new Intent(this, PlayerActivity.class);
        i.putExtra("url", url);
        i.putExtra("title", currentInfo.getTitle());
        i.putExtra("formatId", f.getFormatId());
        if (f.getHttpHeaders() != null) {
            i.putExtra("headers", new java.util.HashMap<>(f.getHttpHeaders()));
        }
        // 设置 Referer 到来源页
        String referer = currentInfo.getWebpageUrl() != null
                ? currentInfo.getWebpageUrl() : editUrl.getText().toString().trim();
        i.putExtra("referer", referer);
        startActivity(i);
    }

    private void confirmDownload(VideoFormat f) {
        String res = f.getHeight() > 0 ? f.getWidth() + "×" + f.getHeight() : "音频";
        new AlertDialog.Builder(this)
                .setTitle("下载视频")
                .setMessage("格式: " + res + " (" + f.getExt() + ")\n标题: " + currentInfo.getTitle()
                        + "\n\n将下载到 下载/Videolink 目录")
                .setPositiveButton("开始下载", (d, w) -> startDownload(f))
                .setNegativeButton("取消", null)
                .show();
    }

    private void startDownload(VideoFormat f) {
        String url = editUrl.getText().toString().trim();
        String fmt = f.getFormatId();
        Intent i = new Intent(this, DownloadService.class);
        i.putExtra("url", url);
        i.putExtra("formatId", fmt);
        i.putExtra("title", currentInfo.getTitle());
        i.putExtra("ext", f.getExt());
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(i);
        } else {
            startService(i);
        }
        toast("已加入下载，查看通知栏");
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_main, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.menu_history) {
            startActivity(new Intent(this, HistoryActivity.class));
            return true;
        } else if (id == R.id.menu_clear) {
            adapter.setData(null);
            currentInfo = null;
            tvInfo.setText("");
            tvStatus.setText("");
            editUrl.setText("");
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void toast(String msg) { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show(); }
}
