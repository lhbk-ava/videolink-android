package com.videolink.app;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 下载管理：展示正在下载和已完成的文件 */
public class DownloadsActivity extends AppCompatActivity {

    private DownloadStore store;
    private RecyclerView recycler;
    private TextView tvEmpty;
    private Adapter adapter;
    private final SimpleDateFormat sdf = new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault());
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            refresh();
            handler.postDelayed(this, 1000); // 每秒刷新进度
        }
    };
    private boolean hasDownloading = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_downloads);
        getSupportActionBar().setTitle("下载管理");
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        store = new DownloadStore(this);
        recycler = findViewById(R.id.recycler);
        tvEmpty = findViewById(R.id.tvEmpty);
        adapter = new Adapter();
        recycler.setLayoutManager(new LinearLayoutManager(this));
        recycler.setAdapter(adapter);
        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
        handler.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
    }

    private void refresh() {
        List<DownloadStore.Task> list = store.load();
        adapter.setData(list);
        tvEmpty.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
        // 有下载中任务时无需额外控制，tick 本身每秒跑；这里仅保留状态供扩展
        hasDownloading = false;
        for (DownloadStore.Task t : list) {
            if (DownloadStore.STATUS_DOWNLOADING.equals(t.status)) { hasDownloading = true; break; }
        }
    }

    /** 取消下载：通知服务杀掉进程 */
    private void cancelTask(DownloadStore.Task t) {
        try {
            Intent i = new Intent(this, DownloadService.class);
            i.setAction(DownloadService.ACTION_CANCEL);
            i.putExtra(DownloadService.EXTRA_TASK_ID, t.id);
            startService(i);
            toast("已发送取消指令");
        } catch (Exception e) {
            toast("取消失败: " + e.getMessage());
        }
    }

    /** 删除记录，可选同时删除原文件 */
    private void confirmDelete(DownloadStore.Task t) {
        boolean hasFile = !TextUtils.isEmpty(t.filePath) && new File(t.filePath).exists();
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle("删除记录")
                .setMessage("确定删除这条下载记录？");
        if (hasFile) {
            b.setNeutralButton("删除记录和文件", (d, w) -> {
                deleteFileSafe(t.filePath);
                store.remove(t.id);
                refresh();
                toast("记录和文件已删除");
            });
        }
        b.setPositiveButton("仅删除记录", (d, w) -> { store.remove(t.id); refresh(); });
        b.setNegativeButton("取消", null);
        b.show();
    }

    private void deleteFileSafe(String path) {
        try {
            File f = new File(path);
            if (f.exists()) f.delete();
        } catch (Exception e) {
            toast("删除文件失败: " + e.getMessage());
        }
    }

    /** 打开文件：优先系统查看器 */
    private void openFile(DownloadStore.Task t) {
        if (TextUtils.isEmpty(t.filePath) || !new File(t.filePath).exists()) {
            toast("文件不存在或已被移动"); return;
        }
        try {
            Uri uri = FileProvider.getUriForFile(this,
                    getPackageName() + ".fileprovider", new File(t.filePath));
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, getMime(t.ext));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i, "打开文件"));
        } catch (Exception e) {
            toast("无法打开文件: " + e.getMessage());
        }
    }

    private String getMime(String ext) {
        if (ext == null) return "*/*";
        switch (ext.toLowerCase()) {
            case "mp4": return "video/mp4";
            case "mkv": return "video/x-matroska";
            case "webm": return "video/webm";
            case "m4a": return "audio/mp4";
            case "mp3": return "audio/mpeg";
            case "flv": return "video/x-flv";
            default: return "*/*";
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_downloads, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == android.R.id.home) { finish(); return true; }
        if (id == R.id.menu_clear_done) {
            new AlertDialog.Builder(this)
                    .setTitle("清空已完成")
                    .setMessage("删除所有已完成的下载记录？（不会删除文件）")
                    .setPositiveButton("清空", (d, w) -> {
                        for (DownloadStore.Task t : store.load()) {
                            if (DownloadStore.STATUS_DONE.equals(t.status)) store.remove(t.id);
                        }
                        refresh();
                    })
                    .setNegativeButton("取消", null)
                    .show();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private class Adapter extends RecyclerView.Adapter<Adapter.VH> {
        List<DownloadStore.Task> data = new ArrayList<>();
        void setData(List<DownloadStore.Task> d) { data.clear(); data.addAll(d); notifyDataSetChanged(); }

        @Override public VH onCreateViewHolder(android.view.ViewGroup p, int t) {
            return new VH(getLayoutInflater().inflate(R.layout.item_download, p, false));
        }

        @Override public void onBindViewHolder(VH h, int pos) {
            DownloadStore.Task t = data.get(pos);
            h.tvTitle.setText(TextUtils.isEmpty(t.title) ? t.url : t.title);
            h.tvMeta.setText(sdf.format(new Date(t.time)) + " · " + t.formatId.toUpperCase()
                    + " · " + t.ext.toUpperCase());

            if (DownloadStore.STATUS_DONE.equals(t.status)) {
                h.tvStatus.setText("已完成");
                h.tvStatus.setTextColor(0xFF2E7D32);
                h.progress.setVisibility(View.GONE);
                h.btnCancel.setVisibility(View.GONE);
                h.itemView.setOnClickListener(v -> openFile(t));
            } else if (DownloadStore.STATUS_FAILED.equals(t.status)) {
                h.tvStatus.setText("失败: " + (TextUtils.isEmpty(t.error) ? "未知" : t.error));
                h.tvStatus.setTextColor(0xFFC62828);
                h.progress.setVisibility(View.GONE);
                h.btnCancel.setVisibility(View.GONE);
                h.itemView.setOnClickListener(null);
            } else {
                String speed = TextUtils.isEmpty(t.speed) ? "" : " · " + t.speed;
                h.tvStatus.setText("下载中 " + t.progress + "%" + speed);
                h.tvStatus.setTextColor(0xFF1A73E8);
                h.progress.setVisibility(View.VISIBLE);
                h.progress.setProgress(t.progress);
                h.btnCancel.setVisibility(View.VISIBLE);
                h.btnCancel.setOnClickListener(v -> cancelTask(t));
                h.itemView.setOnClickListener(null);
            }
            h.btnDelete.setOnClickListener(v -> confirmDelete(t));
        }

        @Override public int getItemCount() { return data.size(); }

        class VH extends RecyclerView.ViewHolder {
            TextView tvTitle, tvMeta, tvStatus;
            ProgressBar progress;
            ImageButton btnDelete, btnCancel;
            VH(View v) {
                super(v);
                tvTitle = v.findViewById(R.id.tvTitle);
                tvMeta = v.findViewById(R.id.tvMeta);
                tvStatus = v.findViewById(R.id.tvStatus);
                progress = v.findViewById(R.id.progress);
                btnDelete = v.findViewById(R.id.btnDelete);
                btnCancel = v.findViewById(R.id.btnCancel);
            }
        }
    }
}
