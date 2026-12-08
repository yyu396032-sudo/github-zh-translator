package com.ghzh.translator;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 翻译结果缓存：内存 LRU + 落盘，避免同一句话反复联网。
 * GitHub 里列表滚动时同一段文本会被反复 setText，缓存命中率很高。
 */
public final class TranslateCache {

    private static final int MEM_LIMIT = 1200;
    private static final String PREF = "ghzh_cache";

    private static final LinkedHashMap<String, String> MEM =
            new LinkedHashMap<String, String>(256, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
                    return size() > MEM_LIMIT;
                }
            };

    private static SharedPreferences prefs;

    private TranslateCache() {
    }

    public static void init(Context ctx) {
        if (prefs == null && ctx != null) {
            try {
                prefs = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
            } catch (Throwable ignored) {
            }
        }
    }

    public static synchronized String get(String src) {
        String v = MEM.get(src);
        if (v != null) {
            return v;
        }
        if (prefs != null) {
            v = prefs.getString(key(src), null);
            if (v != null) {
                MEM.put(src, v);
                return v;
            }
        }
        return null;
    }

    public static synchronized void put(String src, String dst) {
        if (src == null || dst == null || dst.isEmpty() || src.equals(dst)) {
            return;
        }
        MEM.put(src, dst);
        if (prefs != null) {
            try {
                prefs.edit().putString(key(src), dst).apply();
            } catch (Throwable ignored) {
            }
        }
    }

    /** 用文本的 hash 做键，避免超长文本撑爆 SharedPreferences 的键长度 */
    private static String key(String src) {
        return "k" + Integer.toHexString(src.hashCode()) + "_" + src.length();
    }
}
