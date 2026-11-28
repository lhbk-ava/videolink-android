package com.videolink.app;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.MenuItem;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

/** 设置：HTTPS 代理 + 解析引擎更新 */
public class SettingsActivity extends AppCompatActivity {

    private EditText editProxy;
    private TextView tvEngineVersion;
    private SettingsManager settings;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        getSupportActionBar().setTitle("设置");
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        settings = new SettingsManager(this);
        editProxy = findViewById(R.id.editProxy);
        editProxy.setText(settings.getProxy());
        tvEngineVersion = findViewById(R.id.tvEngineVersion);
        refreshEngineVersion();

        findViewById(R.id.btnSave).setOnClickListener(v -> save());
        findViewById(R.id.btnClearProxy).setOnClickListener(v -> {
            editProxy.setText("");
            save();
        });
        findViewById(R.id.btnHelp).setOnClickListener(v -> showHelp());
        findViewById(R.id.btnUpdateEngine).setOnClickListener(v -> confirmUpdateEngine());
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshEngineVersion();
    }

    private void refreshEngineVersion() {
        tvEngineVersion.setText("当前版本：" + EngineUpdater.currentVersion(this));
    }

    private void confirmUpdateEngine() {
        new AlertDialog.Builder(this)
                .setTitle("更新解析引擎")
                .setMessage("将 yt-dlp 更新到最新版，以支持新网站解析。\n当前版本："
                        + EngineUpdater.currentVersion(this) + "\n\n需联网，可能需要几十秒。")
                .setPositiveButton("开始更新", (d, w) -> doUpdate())
                .setNegativeButton("取消", null)
                .show();
    }

    private void doUpdate() {
        tvEngineVersion.setText("当前版本：正在更新…");
        findViewById(R.id.btnUpdateEngine).setEnabled(false);
        EngineUpdater.update(this, (ok, msg) -> {
            refreshEngineVersion();
            findViewById(R.id.btnUpdateEngine).setEnabled(true);
            toast(msg);
        });
    }

    private void save() {
        String proxy = editProxy.getText().toString().trim();
        if (!TextUtils.isEmpty(proxy) && !proxy.startsWith("http://")
                && !proxy.startsWith("https://") && !proxy.startsWith("socks5://")) {
            toast("代理格式应为 http://地址:端口 或 https://地址:端口 或 socks5://地址:端口");
            return;
        }
        settings.setProxy(proxy);
        toast(TextUtils.isEmpty(proxy) ? "已关闭代理" : "代理已保存: " + proxy);
        finish();
    }

    private void showHelp() {
        new AlertDialog.Builder(this)
                .setTitle("HTTPS 代理说明")
                .setMessage("用于加速访问视频网站和下载。\n\n"
                        + "格式：协议://地址:端口\n"
                        + "例如：http://192.168.1.100:7890\n"
                        + "或：https://proxy.example.com:443\n"
                        + "或 socks5 代理。\n\n"
                        + "留空则不使用代理。\n\n"
                        + "注意：代理需在本机网络可达；部分代理需认证，本版本暂不支持账号密码。")
                .setPositiveButton("知道了", null)
                .show();
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) { finish(); return true; }
        return super.onOptionsItemSelected(item);
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
}
