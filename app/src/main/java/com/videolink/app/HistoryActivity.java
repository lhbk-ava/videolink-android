package com.videolink.app;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

public class HistoryActivity extends AppCompatActivity {

    private static final int REQ_EXPORT = 11;
    private static final int REQ_IMPORT = 12;

    private HistoryManager manager;
    private RecyclerView recycler;
    private Adapter adapter;
    private TextView tvEmpty;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_history);
        getSupportActionBar().setTitle("历史记录");
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        manager = new HistoryManager(this);
        recycler = findViewById(R.id.recycler);
        tvEmpty = findViewById(R.id.tvEmpty);
        adapter = new Adapter();
        recycler.setLayoutManager(new LinearLayoutManager(this));
        recycler.setAdapter(adapter);
        refresh();

        findViewById(R.id.btnExport).setOnClickListener(v -> exportHistory());
        findViewById(R.id.btnImport).setOnClickListener(v -> importHistory());
    }

    private void refresh() {
        List<HistoryManager.Entry> list = manager.load();
        adapter.setData(list);
        tvEmpty.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void exportHistory() {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/json");
        i.putExtra(Intent.EXTRA_TITLE, "videolink_history.json");
        try { startActivityForResult(i, REQ_EXPORT); }
        catch (Exception e) { Toast.makeText(this, "无法打开文件选择器", Toast.LENGTH_SHORT).show(); }
    }

    private void importHistory() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        try { startActivityForResult(i, REQ_IMPORT); }
        catch (Exception e) { Toast.makeText(this, "无法打开文件选择器", Toast.LENGTH_SHORT).show(); }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        try {
            if (req == REQ_EXPORT) {
                OutputStream os = getContentResolver().openOutputStream(uri);
                if (os != null) {
                    os.write(manager.exportJson().getBytes("UTF-8"));
                    os.close();
                    Toast.makeText(this, "已导出历史记录", Toast.LENGTH_SHORT).show();
                }
            } else if (req == REQ_IMPORT) {
                InputStream is = getContentResolver().openInputStream(uri);
                if (is != null) {
                    StringBuilder sb = new StringBuilder();
                    BufferedReader br = new BufferedReader(new InputStreamReader(is, "UTF-8"));
                    String line;
                    while ((line = br.readLine()) != null) sb.append(line);
                    br.close();
                    int added = manager.importJson(sb.toString());
                    if (added >= 0) {
                        Toast.makeText(this, "导入成功，新增 " + added + " 条", Toast.LENGTH_SHORT).show();
                        refresh();
                    } else {
                        Toast.makeText(this, "文件格式无效", Toast.LENGTH_SHORT).show();
                    }
                }
            }
        } catch (Exception e) {
            Toast.makeText(this, "操作失败: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_history, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == android.R.id.home) { finish(); return true; }
        if (id == R.id.menu_clearall) {
            new AlertDialog.Builder(this)
                    .setTitle("清空历史")
                    .setMessage("确定删除全部历史记录？此操作不可撤销。")
                    .setPositiveButton("清空", (d, w) -> { manager.clear(); refresh(); })
                    .setNegativeButton("取消", null)
                    .show();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private class Adapter extends RecyclerView.Adapter<Adapter.VH> {
        List<HistoryManager.Entry> data = new ArrayList<>();
        void setData(List<HistoryManager.Entry> d) { data.clear(); data.addAll(d); notifyDataSetChanged(); }

        @Override public VH onCreateViewHolder(android.view.ViewGroup p, int t) {
            return new VH(getLayoutInflater().inflate(R.layout.item_history, p, false));
        }
        @Override public void onBindViewHolder(VH h, int pos) {
            HistoryManager.Entry e = data.get(pos);
            h.tvTitle.setText(TextUtils.isEmpty(e.title) ? e.url : e.title);
            h.tvMeta.setText(e.timeText() + (e.formatCount > 0 ? " · " + e.formatCount + " 个格式" : ""));
            h.tvUrl.setText(e.url);
            h.btnDelete.setOnClickListener(v -> {
                new AlertDialog.Builder(v.getContext())
                        .setTitle("删除记录")
                        .setMessage("删除这条历史记录？")
                        .setPositiveButton("删除", (d, w) -> { manager.remove(e.id); refresh(); })
                        .setNegativeButton("取消", null)
                        .show();
            });
        }
        @Override public int getItemCount() { return data.size(); }

        class VH extends RecyclerView.ViewHolder {
            TextView tvTitle, tvMeta, tvUrl;
            ImageButton btnDelete;
            VH(View v) {
                super(v);
                tvTitle = v.findViewById(R.id.tvTitle);
                tvMeta = v.findViewById(R.id.tvMeta);
                tvUrl = v.findViewById(R.id.tvUrl);
                btnDelete = v.findViewById(R.id.btnDelete);
            }
        }
    }
}
