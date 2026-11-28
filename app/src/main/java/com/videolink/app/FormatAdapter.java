package com.videolink.app;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.yausername.youtubedl_android.mapper.VideoFormat;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class FormatAdapter extends RecyclerView.Adapter<FormatAdapter.VH> {

    public interface OnAction {
        void onPlay(VideoFormat f, int position);
        void onDownload(VideoFormat f, int position);
    }

    private final List<VideoFormat> formats = new ArrayList<>();
    private final OnAction callback;

    public FormatAdapter(OnAction cb) { this.callback = cb; }

    public void setData(List<VideoFormat> data) {
        formats.clear();
        if (data != null) formats.addAll(data);
        notifyDataSetChanged();
    }

    @NonNull @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_format, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int pos) {
        VideoFormat f = formats.get(pos);
        String res = (f.getHeight() > 0)
                ? f.getWidth() + "×" + f.getHeight()
                : (f.getWidth() > 0 ? f.getWidth() + "p" : "音频");
        h.tvRes.setText(res);

        StringBuilder desc = new StringBuilder();
        desc.append(f.getExt().toUpperCase());
        if (f.getFps() > 0) desc.append(" · ").append(f.getFps()).append("fps");
        if (f.getTbr() > 0) desc.append(" · ").append(f.getTbr()).append(" kbps");
        if (f.getAbr() > 0) desc.append(" · ").append(f.getAbr()).append(" kbps");
        if (f.getVcodec() != null && !f.getVcodec().equals("none")) {
            desc.append(" · ").append(f.getVcodec());
        }
        if (f.getAcodec() != null && !f.getAcodec().equals("none")) {
            if (!desc.toString().contains(f.getAcodec())) {
                desc.append(" + ").append(f.getAcodec());
            }
        }
        h.tvDesc.setText(desc.toString());

        String size;
        long fs = f.getFileSize() > 0 ? f.getFileSize() : f.getFileSizeApproximate();
        if (fs > 0) size = fs > 1024 * 1024
                ? String.format(Locale.getDefault(), "%.1f MB", fs / 1024.0 / 1024.0)
                : (fs / 1024) + " KB";
        else size = "大小未知";
        h.tvSize.setText(size);

        String note = f.getFormatNote();
        h.tvTag.setText(note != null && !note.isEmpty() ? note : f.getFormatId());

        h.btnPlay.setOnClickListener(v -> callback.onPlay(f, pos));
        h.btnDownload.setOnClickListener(v -> callback.onDownload(f, pos));

        h.itemView.setOnClickListener(v -> {
            String text = "格式ID: " + f.getFormatId() + "\n"
                    + "直链: " + (f.getUrl() != null ? f.getUrl() : f.getManifestUrl());
            new android.app.AlertDialog.Builder(v.getContext())
                    .setTitle("格式详情")
                    .setMessage(text)
                    .setPositiveButton("复制直链", (d, w) -> {
                        copy(v, f.getUrl() != null ? f.getUrl() : f.getManifestUrl());
                    })
                    .setNeutralButton("复制 yt-dlp 命令", (d, w) -> {
                        String cmd = "yt-dlp -f \"" + f.getFormatId() + "\" \"" + f.getUrl() + "\"";
                        copy(v, cmd);
                    })
                    .setNegativeButton("关闭", null)
                    .show();
        });
    }

    private void copy(android.view.View v, String text) {
        if (text == null) { Toast.makeText(v.getContext(), "无直链", Toast.LENGTH_SHORT).show(); return; }
        android.content.ClipboardManager cm = (android.content.ClipboardManager)
                v.getContext().getSystemService(android.content.Context.CLIPBOARD_SERVICE);
        cm.setPrimaryClip(android.content.ClipData.newPlainText("video", text));
        Toast.makeText(v.getContext(), "已复制", Toast.LENGTH_SHORT).show();
    }

    @Override
    public int getItemCount() { return formats.size(); }

    static class VH extends RecyclerView.ViewHolder {
        TextView tvRes, tvDesc, tvSize, tvTag;
        ImageButton btnPlay, btnDownload;
        VH(View v) {
            super(v);
            tvRes = v.findViewById(R.id.tvRes);
            tvDesc = v.findViewById(R.id.tvDesc);
            tvSize = v.findViewById(R.id.tvSize);
            tvTag = v.findViewById(R.id.tvTag);
            btnPlay = v.findViewById(R.id.btnPlay);
            btnDownload = v.findViewById(R.id.btnDownload);
        }
    }
}
