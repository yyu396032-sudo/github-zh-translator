package com.ghzh.translator;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

/**
 * 翻译引擎：不需要任何 API key，只要联网。
 *
 * 依次尝试多个免费端点，前一个失败自动降级到下一个：
 *   1. Google 翻译 gtx 端点（质量最好）
 *   2. MyMemory 公共接口（备援）
 * 实测本机网络两个都可达；这样换网络环境也总有一个能用。
 */
public final class Translator {

    private static final String UA =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) "
                    + "Chrome/131.0.0.0 Mobile Safari/537.36";

    private static final int CONNECT_TIMEOUT = 8000;
    private static final int READ_TIMEOUT = 12000;
    /** 单次请求的最大字符数，超出的长文本按句切开分批翻 */
    private static final int CHUNK = 900;

    private Translator() {
    }

    public static String translate(String src) {
        if (src == null || src.trim().isEmpty()) {
            return null;
        }
        String cached = TranslateCache.get(src);
        if (cached != null) {
            return cached;
        }

        String result = null;
        if (src.length() <= CHUNK) {
            result = one(src);
        } else {
            result = longText(src);
        }

        if (result != null && !result.trim().isEmpty() && !result.equals(src)) {
            TranslateCache.put(src, result);
            return result;
        }
        return null;
    }

    /** 长文本：按行/句切块，逐块翻译后拼回，保留原有段落结构 */
    private static String longText(String src) {
        List<String> parts = split(src, CHUNK);
        StringBuilder sb = new StringBuilder(src.length() + 64);
        for (String p : parts) {
            if (p.trim().isEmpty()) {
                sb.append(p);
                continue;
            }
            if (!TextFilter.shouldTranslate(p)) {
                sb.append(p);
                continue;
            }
            String t = one(p);
            sb.append(t != null ? t : p);
        }
        String out = sb.toString();
        return out.equals(src) ? null : out;
    }

    private static String one(String text) {
        String r = google(text);
        if (r != null) {
            return r;
        }
        return myMemory(text);
    }

    /** Google 翻译 gtx 端点，免 key */
    private static String google(String text) {
        HttpURLConnection c = null;
        try {
            String q = URLEncoder.encode(text, "UTF-8");
            URL u = new URL("https://translate.googleapis.com/translate_a/single"
                    + "?client=gtx&sl=auto&tl=zh-CN&dt=t&q=" + q);
            c = (HttpURLConnection) u.openConnection();
            c.setRequestMethod("GET");
            c.setConnectTimeout(CONNECT_TIMEOUT);
            c.setReadTimeout(READ_TIMEOUT);
            c.setRequestProperty("User-Agent", UA);
            if (c.getResponseCode() != 200) {
                return null;
            }
            String body = read(c.getInputStream());
            // 返回形如 [[["你好","hello",null,null,10]],null,"en",...]
            JSONArray arr = new JSONArray(body);
            JSONArray seg = arr.getJSONArray(0);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < seg.length(); i++) {
                Object o = seg.get(i);
                if (o instanceof JSONArray) {
                    JSONArray line = (JSONArray) o;
                    if (line.length() > 0 && !line.isNull(0)) {
                        sb.append(line.getString(0));
                    }
                }
            }
            String out = sb.toString().trim();
            return out.isEmpty() ? null : out;
        } catch (Throwable t) {
            Log.w("google 翻译失败: " + t);
            return null;
        } finally {
            if (c != null) {
                c.disconnect();
            }
        }
    }

    /** MyMemory 公共接口，免 key，作为备援 */
    private static String myMemory(String text) {
        HttpURLConnection c = null;
        try {
            String q = URLEncoder.encode(text, "UTF-8");
            URL u = new URL("https://api.mymemory.translated.net/get?q=" + q + "&langpair=en|zh-CN");
            c = (HttpURLConnection) u.openConnection();
            c.setRequestMethod("GET");
            c.setConnectTimeout(CONNECT_TIMEOUT);
            c.setReadTimeout(READ_TIMEOUT);
            c.setRequestProperty("User-Agent", UA);
            if (c.getResponseCode() != 200) {
                return null;
            }
            String body = read(c.getInputStream());
            JSONObject o = new JSONObject(body);
            String out = o.getJSONObject("responseData").optString("translatedText", "").trim();
            if (out.isEmpty()) {
                return null;
            }
            // MyMemory 偶尔会把没译文的结果回成大写警告
            if (out.toUpperCase().contains("MYMEMORY WARNING")) {
                return null;
            }
            return out;
        } catch (Throwable t) {
            Log.w("mymemory 翻译失败: " + t);
            return null;
        } finally {
            if (c != null) {
                c.disconnect();
            }
        }
    }

    private static String read(InputStream in) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) {
            bo.write(buf, 0, n);
        }
        in.close();
        return bo.toString("UTF-8");
    }

    /** 按段落/句子切块，尽量不把一句话切断 */
    static List<String> split(String s, int limit) {
        List<String> out = new ArrayList<String>();
        int start = 0;
        while (start < s.length()) {
            int end = Math.min(start + limit, s.length());
            if (end < s.length()) {
                int cut = -1;
                for (int i = end; i > start + limit / 3; i--) {
                    char ch = s.charAt(i - 1);
                    if (ch == '\n' || ch == '.' || ch == '!' || ch == '?'
                            || ch == '。' || ch == '！' || ch == '？') {
                        cut = i;
                        break;
                    }
                }
                if (cut > start) {
                    end = cut;
                }
            }
            out.add(s.substring(start, end));
            start = end;
        }
        return out;
    }
}
