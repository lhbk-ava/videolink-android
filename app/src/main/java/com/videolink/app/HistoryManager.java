package com.videolink.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** 历史记录：本地 SharedPreferences 保存，支持 JSON 导入导出 */
public class HistoryManager {
    private static final String PREF = "history";
    private static final String KEY_ITEMS = "items";
    private final SharedPreferences prefs;
    private static final SimpleDateFormat SDF =
            new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault());

    public static class Entry {
        public String id;
        public String url;
        public String title;
        public String author;
        public int formatCount;
        public long time;

        public Entry() {}

        public Entry(String url, String title, String author, int formatCount) {
            this.id = UUID.randomUUID().toString();
            this.url = url;
            this.title = title;
            this.author = author;
            this.formatCount = formatCount;
            this.time = System.currentTimeMillis();
        }

        public String timeText() {
            return SDF.format(new Date(time));
        }

        JSONObject toJson() {
            JSONObject o = new JSONObject();
            try {
                o.put("id", id);
                o.put("url", url);
                o.put("title", title);
                o.put("author", author);
                o.put("formatCount", formatCount);
                o.put("time", time);
            } catch (JSONException ignored) {}
            return o;
        }

        static Entry fromJson(JSONObject o) {
            Entry e = new Entry();
            e.id = o.optString("id", UUID.randomUUID().toString());
            e.url = o.optString("url", "");
            e.title = o.optString("title", "");
            e.author = o.optString("author", "");
            e.formatCount = o.optInt("formatCount", 0);
            e.time = o.optLong("time", System.currentTimeMillis());
            return e;
        }
    }

    public HistoryManager(Context ctx) {
        prefs = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public List<Entry> load() {
        List<Entry> list = new ArrayList<>();
        String raw = prefs.getString(KEY_ITEMS, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                list.add(Entry.fromJson(arr.getJSONObject(i)));
            }
        } catch (JSONException ignored) {}
        list.sort((a, b) -> Long.compare(b.time, a.time));
        return list;
    }

    private void save(List<Entry> list) {
        JSONArray arr = new JSONArray();
        for (Entry e : list) arr.put(e.toJson());
        prefs.edit().putString(KEY_ITEMS, arr.toString()).apply();
    }

    public void add(Entry entry) {
        List<Entry> list = load();
        // 同 URL 去重：移除旧的后插入新的
        list.removeIf(e -> e.url.equals(entry.url));
        list.add(0, entry);
        save(list);
    }

    public void remove(String id) {
        List<Entry> list = load();
        list.removeIf(e -> e.id.equals(id));
        save(list);
    }

    public void clear() {
        save(new ArrayList<>());
    }

    /** 导出为 JSON 字符串 */
    public String exportJson() {
        JSONArray arr = new JSONArray();
        for (Entry e : load()) arr.put(e.toJson());
        try { return arr.toString(2); }
        catch (JSONException e) { return arr.toString(); }
    }

    /** 从 JSON 字符串导入（合并，按 id 去重） */
    public int importJson(String json) {
        try {
            JSONArray arr = new JSONArray(json);
            List<Entry> current = load();
            int added = 0;
            for (int i = 0; i < arr.length(); i++) {
                Entry e = Entry.fromJson(arr.getJSONObject(i));
                if (e.url == null || e.url.isEmpty()) continue;
                boolean exists = false;
                for (Entry c : current) {
                    if (c.id.equals(e.id) || c.url.equals(e.url)) { exists = true; break; }
                }
                if (!exists) { current.add(e); added++; }
            }
            save(current);
            return added;
        } catch (JSONException e) {
            return -1;
        }
    }
}
