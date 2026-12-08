package com.ghzh.translator;

import android.app.Application;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.widget.TextView;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ConcurrentHashMap;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam;

/**
 * 模块入口。
 *
 * 只对 com.github.android 生效（LSPosed 里也只勾这一个作用域），
 * hook Android 原生 TextView.setText 的私有四参重载 —— 所有公开的
 * setText 重载最终都汇到它。GitHub App 的 React Native 文本控件
 * 最终也是 TextView，所以文字都从这里过。
 *
 * 策略：先显示原文，异步翻译完之后再把该控件换成中文（耗时 1~2 秒），
 * 不阻塞主线程、不冻界面。
 */
public final class MainHook implements IXposedHookLoadPackage {

    static final String TARGET_PKG = "com.github.android";

    private static volatile boolean installed;

    /** 当前线程正在由本模块 setText，用于防止自己触发自己 */
    private static final ThreadLocal<Boolean> IN_HOOK = new ThreadLocal<Boolean>();

    /** 正在翻译中的原文，避免同一句并发重复请求 */
    private static final Set<String> IN_FLIGHT =
            Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());

    private static final ExecutorService POOL = Executors.newFixedThreadPool(3);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    @Override
    public void handleLoadPackage(LoadPackageParam lp) {
        if (lp == null || !TARGET_PKG.equals(lp.packageName)) {
            return;
        }
        try {
            hookTextView(lp);
            installed = true;
            Log.i("已注入 " + TARGET_PKG + "，开始翻译");
        } catch (Throwable t) {
            Log.e("注入失败: " + t);
        }
    }

    private void hookTextView(LoadPackageParam lp) {
        try {
            Class<?> appCls = XposedHelpers.findClassIfExists(
                    "android.app.Application", lp.classLoader);
            if (appCls != null) {
                XposedHelpers.findAndHookMethod(appCls, "onCreate", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            TranslateCache.init((Application) param.thisObject);
                        } catch (Throwable ignored) {
                        }
                    }
                });
            }
        } catch (Throwable ignored) {
        }

        // 私有四参 setText：所有公开重载最终都到这里
        XposedHelpers.findAndHookMethod(
                TextView.class,
                "setText",
                CharSequence.class,
                TextView.BufferType.class,
                boolean.class,
                int.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        handleSetText(param);
                    }
                });
    }

    private void handleSetText(XC_MethodHook.MethodHookParam param) {
        try {
            if (Boolean.TRUE.equals(IN_HOOK.get())) {
                return;
            }
            Object a0 = param.args[0];
            if (!(a0 instanceof CharSequence)) {
                return;
            }
            final String src = a0.toString();
            if (!TextFilter.shouldTranslate(src)) {
                return;
            }

            // 命中缓存：直接在主线程外改参数，零延迟
            String cached = TranslateCache.get(src);
            if (cached != null) {
                param.args[0] = cached;
                return;
            }

            final TextView view = (TextView) param.thisObject;
            schedule(view, src);
        } catch (Throwable t) {
            Log.w("setText hook 异常: " + t);
        }
    }

    private void schedule(final TextView view, final String src) {
        if (!IN_FLIGHT.add(src)) {
            return; // 同一句已经在翻了
        }
        POOL.execute(new Runnable() {
            @Override
            public void run() {
                String dst = null;
                try {
                    dst = Translator.translate(src);
                } catch (Throwable t) {
                    Log.w("翻译异常: " + t);
                } finally {
                    IN_FLIGHT.remove(src);
                }
                if (dst == null || dst.isEmpty()) {
                    return;
                }
                final String out = dst;
                MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        apply(view, src, out);
                    }
                });
            }
        });
    }

    /** 回填译文。控件可能已被 RecyclerView 复用，必须确认还显示着原文才替换 */
    private static void apply(TextView view, String src, String dst) {
        try {
            if (view == null) {
                return;
            }
            CharSequence now = view.getText();
            if (now == null || !src.contentEquals(now)) {
                return; // 已被复用/内容变了，放弃
            }
            IN_HOOK.set(Boolean.TRUE);
            try {
                view.setText(dst);
            } finally {
                IN_HOOK.set(Boolean.FALSE);
            }
        } catch (Throwable t) {
            Log.w("回填失败: " + t);
        }
    }
}
