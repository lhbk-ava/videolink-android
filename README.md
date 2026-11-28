# Videolink

极简安卓视频解析下载 APP。粘贴链接 → 列出全部清晰度 → 在线播放 / 复制直链 / 下载 / 历史记录。

核心引擎为 [yt-dlp](https://github.com/yt-dlp/yt-dlp)（内置 Python 运行时），支持数千个视频站点；播放器用 ExoPlayer，支持 mp4 / m3u8 / dash。界面为原生 Android，无花哨效果。

## 功能

- **粘贴链接解析**：列出全部可用清晰度（分辨率、格式、码率、帧率、大小）
- **在线播放**：内置 ExoPlayer，可切换外部播放器
- **复制**：点击格式条目可复制「视频直链」或「yt-dlp 命令」
- **下载**：后台下载 + 通知栏进度
- **下载管理**：展示正在下载与已完成的文件；删除记录时可选择「同时删除原文件」；点击已完成项可直接打开
- **HTTPS 代理**：设置页可配置 http/https/socks5 代理，解析、下载、播放均走代理，用于加速访问视频站点
- **历史记录**：单条删除、清空、导出/导入 JSON
- **分享接收**：浏览器分享链接到本 App 自动填入

## v1.1 更新

- 修复「开始解析」按钮文字不显示
- 新增 HTTPS 代理设置（解析/下载/播放全链路支持）
- 修复下载点击无响应、补充存储权限申请流程
- 新增下载管理页（进度、历史、删除记录可选删原文件、打开文件）

## 下载安装

到 [Releases](https://github.com/lhbk-ava/videolink-android/releases) 页面下载 APK：

| APK | 适用设备 |
|-----|---------|
| `arm64-v8a` | 2017 年后的绝大多数手机（推荐） |
| `armeabi-v7a` | 老旧 32 位手机 |
| `universal` | 通用版（体积最大） |

## 自行编译

```bash
# 需要 Android SDK（compileSdk 35 / build-tools 35.0.0）与 JDK 17+
./gradlew assembleRelease
# 产物在 app/build/outputs/apk/release/
```

默认使用 debug 密钥签名，保证任何人都能编译。正式发行可通过环境变量注入自己的密钥：

```bash
export VIDEOLINK_STORE_FILE=/path/to/your.jks
export VIDEOLINK_STORE_PASSWORD=xxx
export VIDEOLINK_KEY_ALIAS=xxx
export VIDEOLINK_KEY_PASSWORD=xxx
./gradlew assembleRelease
```

## 已知限制

1. **DRM 加密内容无法解析**：各平台 VIP、Netflix、Disney+ 等受版权保护的内容，任何工具都无法绕过，本 App 同样不支持。
2. **站点规则会失效**：网站改版可能导致 yt-dlp 提取规则失效；App 内置的是发布时的 yt-dlp 版本。
3. **下载目录**：Android 11+ 受存储沙盒限制，文件在 `Android/data/com.videolink.app/files/Download/Videolink/`。
4. **首次解析较慢**：启动后需后台解压 Python 运行时（约 1–3 秒）。

## 合法使用

请仅用于下载**你有权保存的内容**（自己的视频、公开授权视频、个人备份）。尊重版权与网站服务条款。本项目仅供学习交流，不承担任何使用后果。

## License

MIT
