package com.ghzh.translator;

import de.robv.android.xposed.XposedBridge;

/** 统一日志出口，同时写 Xposed 日志便于排查 */
public final class Log {

    private static final String TAG = "GitHubZh: ";

    private Log() {
    }

    public static void i(String msg) {
        try {
            XposedBridge.log(TAG + msg);
        } catch (Throwable ignored) {
        }
    }

    public static void w(String msg) {
        try {
            XposedBridge.log(TAG + msg);
        } catch (Throwable ignored) {
        }
    }

    public static void e(String msg) {
        w(msg);
    }
}
