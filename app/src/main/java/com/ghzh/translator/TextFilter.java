package com.ghzh.translator;

import java.util.regex.Pattern;

/**
 * 判断一段文本要不要送去翻译。
 *
 * 设计目标：只翻「人写的自然语言」，不碰任何一旦改动就会坏掉的东西
 * （URL、路径、SHA、代码标识符、纯数字）。
 * 另外：GitHub App 自带简体中文界面，界面文案本来就是中文，会被这里挡掉，
 * 于是实际被翻译的正好是 Issue / PR / 评论 / README 这些永远是英文的用户内容。
 */
public final class TextFilter {

    private static final Pattern URL = Pattern.compile(
            "^(https?://|www\\.)\\S+$", Pattern.CASE_INSENSITIVE);
    private static final Pattern EMAIL = Pattern.compile(
            "^[\\w.+-]+@[\\w-]+\\.[\\w.]+$");
    private static final Pattern AT_USER = Pattern.compile("^@[\\w-]+$");
    private static final Pattern HEX_SHA = Pattern.compile(
            "^[0-9a-f]{7,40}$", Pattern.CASE_INSENSITIVE);
    /** 文件路径，如 app/src/main/AndroidManifest.xml */
    private static final Pattern FILE_PATH = Pattern.compile(
            "^(\\S+/)*[\\w.-]+\\.[A-Za-z0-9]{1,8}(:\\d+)?$");
    /** 单个代码标识符：snake_case / camelCase / CONSTANT_CASE */
    private static final Pattern IDENTIFIER = Pattern.compile(
            "^[A-Za-z_][A-Za-z0-9_.-]*$");
    /** 纯数字、日期、版本号、百分比 */
    private static final Pattern NUMERIC = Pattern.compile(
            "^[\\d\\s.,:%+\\-/()]+$");

    private TextFilter() {
    }

    public static boolean shouldTranslate(String raw) {
        if (raw == null) {
            return false;
        }
        String t = raw.trim();

        // 太短没有翻译价值（"+", "OK", 单个字母）
        if (t.length() < 2) {
            return false;
        }
        // 超长文本交给上层分段，这里先放行由调用方切片
        if (t.length() > 4000) {
            return false;
        }
        // 已经是中文（含日文汉字也算），不重复翻
        if (isMostlyCjk(t)) {
            return false;
        }
        // 必须至少含两个连续的英文字母，否则没有可翻的词
        if (!hasLatinWord(t)) {
            return false;
        }

        if (URL.matcher(t).matches()) {
            return false;
        }
        if (EMAIL.matcher(t).matches()) {
            return false;
        }
        if (AT_USER.matcher(t).matches()) {
            return false;
        }
        if (HEX_SHA.matcher(t).matches()) {
            return false;
        }
        if (NUMERIC.matcher(t).matches()) {
            return false;
        }
        if (FILE_PATH.matcher(t).matches()) {
            return false;
        }
        // 无空格的单段英文：只有长度够、且不是全大写常量/None 这类，才当作词翻
        if (!t.contains(" ") && IDENTIFIER.matcher(t).matches()) {
            // "Issues"、"Settings" 这类普通词仍值得翻；"getUserById" 这种不翻
            return !looksLikeCodeIdentifier(t);
        }
        return true;
    }

    /** camelCase / snake_case / 全大写常量 视为代码，不翻译 */
    static boolean looksLikeCodeIdentifier(String t) {
        if (t.contains("_") || t.contains(".") || t.contains("/")) {
            return true;
        }
        int upper = 0;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (Character.isUpperCase(c)) {
                upper++;
                // 第二个大写字母出现在中间 → camelCase
                if (i > 0 && i < t.length() - 1) {
                    return true;
                }
            }
        }
        // 全大写且长度 > 3：常量
        return upper == t.length() && t.length() > 3;
    }

    static boolean isMostlyCjk(String t) {
        int cjk = 0;
        int counted = 0;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (Character.isWhitespace(c)) {
                continue;
            }
            counted++;
            if (c >= 0x4E00 && c <= 0x9FFF) {      // CJK 统一表意文字
                cjk++;
            } else if (c >= 0x3040 && c <= 0x30FF) { // 日文假名
                cjk++;
            } else if (c >= 0xAC00 && c <= 0xD7AF) { // 韩文
                cjk++;
            }
        }
        if (counted == 0) {
            return true;
        }
        return cjk * 100 / counted >= 30;
    }

    private static boolean hasLatinWord(String t) {
        int run = 0;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) {
                run++;
                if (run >= 2) {
                    return true;
                }
            } else {
                run = 0;
            }
        }
        return false;
    }
}
