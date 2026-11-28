package com.videolink.app;

import android.Manifest;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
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
import com.yausername.youtubedl_android.YoutubeDLRequest;
import com.yausername.youtubedl_android.mapper.VideoFormat;
import com.yausername.youtubedl_android.mapper.VideoInfo;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {

    private static final int REQ_PERMISSIONS = 100;
    private static final int REQ_MANAGE_STORAGE = 101;

    private EditText editUrl;
    private Button btnParse;
    private TextView tvInfo, tvStatus;
    private ProgressBar progress;
    private RecyclerView recycler;
    private FormatAdapter adapter;
    private final Handler main = new Handler(Looper.getMainLooper());
    private HistoryManager history;
    private SettingsManager settings;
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
        settings = new SettingsManager(this);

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
        findViewById(R.id.btnPaste).setOnClickListener(v -> pasteFromClipboard());
        findViewById(R.id.btnDownloads).setOnClickListener(v ->
                startActivity(new Intent(this, DownloadsActivity.class)));
        findViewById(R.id.btnSettings).setOnClickListener(v ->
                startActivity(new Intent(this, SettingsActivity.class)));

        handleIntent(getIntent());
        requestPermissionsIfNeeded();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 从设置页返回后无需特殊处理，代理在每次请求时读取
    }

    private void pasteFromClipboard() {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
            CharSequence text = cm.getPrimaryClip().getItemAt(0).getText();
            if (text != null) editUrl.setText(text.toString().trim());
        }
    }

    private void handleIntent(Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (Intent.ACTION_SEND.equals(action) && "text/plain".equals(intent.getType())) {
            String text = intent.getStringExtra(Intent.EXTRA_TEXT);
            if (text != null) {
                java.util.regex.Matcher m = java.util.regex.Pattern
                        .compile("https?://\\S+").matcher(text);
                editUrl.setText(m.find() ? m.group() : text.trim());
            }
        }
    }

    /** 申请通知权限 + 存储权限；Android 11+ 引导申请"所有文件访问" */
    private void requestPermissionsIfNeeded() {
        List<String> perms = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            perms.add(Manifest.permission.WRITE_EXTERNAL_STORAGE);
            perms.add(Manifest.permission.READ_EXTERNAL_STORAGE);
        }
        if (!perms.isEmpty()) {
            boolean need = false;
            for (String p : perms) {
                if (ContextCompat.checkSelfPermission(this, p) != PackageManager.PERMISSION_GRANTED) {
                    need = true; break;
                }
            }
            if (need) ActivityCompat.requestPermissions(this, perms.toArray(new String[0]), REQ_PERMISSIONS);
        }
    }

    /** 下载前确保存储权限（Android 11+ 用 ALL_FILES_ACCESS，失败则回退到 app 专属目录） */
    private boolean ensureStoragePermission(Runnable onGranted) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager()) {
                new AlertDialog.Builder(this)
                        .setTitle("需要存储权限")
                        .setMessage("为下载到公共「下载」目录，需要「所有文件访问」权限。\n\n"
                                + "点击「去设置」开启后返回；若不开启，文件将保存到 App 专属目录。")
                        .setPositiveButton("去设置", (d, w) -> {
                            try {
                                Intent i = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                                i.setData(Uri.parse("package:" + getPackageName()));
                                startActivityForResult(i, REQ_MANAGE_STORAGE);
                            } catch (Exception e) {
                                startActivityForResult(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION), REQ_MANAGE_STORAGE);
                            }
                        })
                        .setNegativeButton("用专属目录", (d, w) -> onGranted.run())
                        .show();
                return false;
            }
        }
        return true;
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_MANAGE_STORAGE) {
            toast("存储权限已更新，可继续下载");
        }
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] grantResults) {
        super.onRequestPermissionsResult(req, perms, grantResults);
        if (req == REQ_PERMISSIONS) {
            boolean allGranted = true;
            for (int r : grantResults) if (r != PackageManager.PERMISSION_GRANTED) { allGranted = false; break; }
            if (!allGranted) toast("部分权限被拒绝，下载可能保存到 App 专属目录");
        }
    }

    private void setBusy(boolean busy) {
        parsing = busy;
        progress.setVisibility(busy ? View.VISIBLE : View.GONE);
        btnParse.setEnabled(!busy);
        btnParse.setText(busy ? "解析中…" : "开始解析");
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

        final String proxy = settings.getProxy();
        App.get().executor().execute(() -> {
            try {
                App.ensureInit();
                YoutubeDLRequest req = new YoutubeDLRequest(url);
                if (!TextUtils.isEmpty(proxy)) req.addOption("--proxy", proxy);
                // 禁止 yt-dlp 每次解析时输出"版本过时"警告，避免污染错误信息
                req.addOption("--no-update");
                VideoInfo info = YoutubeDL.getInstance().getInfo(req);
                final VideoInfo result = info;
                main.post(() -> onParsed(result));
            } catch (Exception e) {
                Log.e(App.TAG, "parse failed", e);
                final String raw = e.getMessage() != null ? e.getMessage() : "未知错误";
                // 提取最后一行有效错误，去掉冗长的警告文本
                String msg = raw;
                String[] lines = raw.split("\\n");
                for (int i = lines.length - 1; i >= 0; i--) {
                    String line = lines[i].trim();
                    if (line.startsWith("ERROR:") || line.startsWith("ERROR ")) { msg = line; break; }
                }
                final String finalMsg = msg;
                main.post(() -> {
                    setBusy(false);
                    tvStatus.setText("解析失败: " + finalMsg);
                    // 版本过时/提取器失效的典型错误，引导用户更新引擎
                    if (raw.contains("older than 90 days") || finalMsg.contains("I/O operation on closed file")
                            || finalMsg.contains("Unsupported URL") || finalMsg.contains("Extractor not found")) {
                        new AlertDialog.Builder(MainActivity.this)
                                .setTitle("解析引擎可能已过时")
                                .setMessage("当前引擎版本较旧，可能无法解析该网站。\n当前版本: "
                                        + EngineUpdater.currentVersion(MainActivity.this)
                                        + "\n\n是否更新解析引擎到最新版？（需联网，可能需要几十秒）")
                                .setPositiveButton("更新引擎", (d, w) -> updateEngine())
                                .setNegativeButton("取消", null)
                                .show();
                    }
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

        List<VideoFormat> all = new ArrayList<>();
        if (info.getFormats() != null) all.addAll(info.getFormats());
        adapter.setData(all);

        history.add(new HistoryManager.Entry(
                editUrl.getText().toString().trim(), title, info.getUploader(), count));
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
        String referer = currentInfo.getWebpageUrl() != null
                ? currentInfo.getWebpageUrl() : editUrl.getText().toString().trim();
        i.putExtra("referer", referer);
        i.putExtra("proxy", settings.getProxy());
        startActivity(i);
    }

    private void confirmDownload(VideoFormat f) {
        String res = f.getHeight() > 0 ? f.getWidth() + "×" + f.getHeight() : "音频";
        new AlertDialog.Builder(this)
                .setTitle("下载视频")
                .setMessage("格式: " + res + " (" + f.getExt() + ")\n标题: " + currentInfo.getTitle()
                        + "\n\n点击「开始下载」后在「下载管理」查看进度")
                .setPositiveButton("开始下载", (d, w) -> {
                    if (ensureStoragePermission(() -> startDownload(f))) startDownload(f);
                })
                .setNegativeButton("取消", null)
                .show();
    }

    /** 更新 yt-dlp 解析引擎到最新版 */
    private void updateEngine() {
        tvStatus.setText("正在更新解析引擎，请稍候…");
        setBusy(true);
        EngineUpdater.update(this, (ok, msg) -> {
            setBusy(false);
            tvStatus.setText(msg);
            toast(msg);
        });
    }

    private void startDownload(VideoFormat f) {
        String url = editUrl.getText().toString().trim();
        Intent i = new Intent(this, DownloadService.class);
        i.putExtra("url", url);
        i.putExtra("formatId", f.getFormatId());
        i.putExtra("title", currentInfo.getTitle());
        i.putExtra("ext", f.getExt());
        i.putExtra("proxy", settings.getProxy());
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(i);
            else startService(i);
            toast("已加入下载，可在「下载管理」查看");
        } catch (Exception e) {
            Log.e(App.TAG, "start download failed", e);
            toast("启动下载失败: " + e.getMessage());
        }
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
        } else if (id == R.id.menu_downloads) {
            startActivity(new Intent(this, DownloadsActivity.class));
            return true;
        } else if (id == R.id.menu_settings) {
            startActivity(new Intent(this, SettingsActivity.class));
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
