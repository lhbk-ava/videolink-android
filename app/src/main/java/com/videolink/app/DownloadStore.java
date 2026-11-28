package com.videolink.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 下载任务记录：持久化到 SharedPreferences（正在下载 + 已完成） */
public class DownloadStore {
    private static final String PREF = "downloads";
    private static final String KEY = "items";
    private final SharedPreferences prefs;

    public static final String STATUS_DOWNLOADING = "downloading";
    public static final String STATUS_DONE = "done";
    public static final String STATUS_FAILED = "failed";

    public static class Task {
        public String id;
        public String url;
        public String title;
        public String formatId;
        public String ext;
        public String filePath = "";
        public String status = STATUS_DOWNLOADING;
        public int progress = 0;
        public long time;
        public String error = "";
        public String speed = "";

        public Task() {}

        public Task(String url, String title, String formatId, String ext) {
            this.id = UUID.randomUUID().toString();
            this.url = url;
            this.title = title;
            this.formatId = formatId;
            this.ext = ext;
            this.time = System.currentTimeMillis();
        }

        JSONObject toJson() {
            JSONObject o = new JSONObject();
            try {
                o.put("id", id); o.put("url", url); o.put("title", title);
                o.put("formatId", formatId); o.put("ext", ext);
                o.put("filePath", filePath); o.put("status", status);
                o.put("progress", progress); o.put("time", time); o.put("error", error);
                o.put("speed", speed);
            } catch (JSONException ignored) {}
            return o;
        }

        static Task fromJson(JSONObject o) {
            Task t = new Task();
            t.id = o.optString("id", UUID.randomUUID().toString());
            t.url = o.optString("url", "");
            t.title = o.optString("title", "");
            t.formatId = o.optString("formatId", "");
            t.ext = o.optString("ext", "");
            t.filePath = o.optString("filePath", "");
            t.status = o.optString("status", STATUS_DOWNLOADING);
            t.progress = o.optInt("progress", 0);
            t.time = o.optLong("time", System.currentTimeMillis());
            t.error = o.optString("error", "");
            t.speed = o.optString("speed", "");
            return t;
        }
    }

    public DownloadStore(Context ctx) {
        prefs = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public List<Task> load() {
        List<Task> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY, "[]"));
            for (int i = 0; i < arr.length(); i++) list.add(Task.fromJson(arr.getJSONObject(i)));
        } catch (JSONException ignored) {}
        list.sort((a, b) -> Long.compare(b.time, a.time));
        return list;
    }

    private void save(List<Task> list) {
        JSONArray arr = new JSONArray();
        for (Task t : list) arr.put(t.toJson());
        prefs.edit().putString(KEY, arr.toString()).apply();
    }

    public void add(Task t) {
        List<Task> list = load();
        list.removeIf(x -> x.id.equals(t.id));
        list.add(0, t);
        save(list);
    }

    public void update(Task t) {
        List<Task> list = load();
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id.equals(t.id)) { list.set(i, t); break; }
        }
        save(list);
    }

    public void remove(String id) {
        List<Task> list = load();
        list.removeIf(x -> x.id.equals(id));
        save(list);
    }

    public void clear() { save(new ArrayList<>()); }

    public Task find(String id) {
        for (Task t : load()) if (t.id.equals(id)) return t;
        return null;
    }
}
